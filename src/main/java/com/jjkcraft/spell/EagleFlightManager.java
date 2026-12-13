package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.network.EagleStatePayload;
import com.jjkcraft.network.EntityEagleFlightPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestionnaire serveur du pouvoir Eagle :
 * - Jauge "Feather" (0..100%) qui se vide en volant et coupe le vol à 0.
 * - Vol activé/désactivé via [F], coupé immédiatement si le joueur touche un liquide.
 * - Vitesse de vol constante = 1.8x la vitesse par défaut du vol créatif (0.05f * 1.8 = 0.09f, -40% par rapport à 3x).
 * - Empêche l'arrêt par double-espace et le sprint aérien.
 */
public final class EagleFlightManager {
	public static final float MAX_FEATHER = 100.0f;
	public static final float FEATHER_SHOT_COST = EagleMovementHelper.FEATHER_SHOT_COST;
	public static final float VANILLA_FLY_SPEED = 0.05f;
	public static final float EAGLE_FLY_SPEED = VANILLA_FLY_SPEED * 1.8f;
	public static final float DRAIN_PER_TICK = 0.20f; // 25 secondes de vol continu
	public static final float REGEN_PER_TICK = 0.50f; // 10 secondes de recharge complète
	private static final int REGEN_DELAY_TICKS = 10;

	private static final class EagleState {
		boolean flying = false;
		boolean suspendedForAction = false;
		float feather = MAX_FEATHER;
		int regenDelay = 0;
		int actionFallImmuneTicks = 0;
		float lastSyncedFeather = MAX_FEATHER;
	}

	private static final Map<UUID, EagleState> STATES = new ConcurrentHashMap<>();
	private static final ThreadLocal<Boolean> APPLYING_REDUCED_FALL = ThreadLocal.withInitial(() -> false);

	private EagleFlightManager() {
	}

	/** Réduit de façon permanente les dégâts de chute par 3 lorsque le joueur possède le pouvoir Eagle (et protège pendant C/V). */
	public static void registerFallDamageProtection() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer defender
					&& PlayerCharacterManager.getCharacter(defender) == JjkCharacter.EAGLE
					&& source.is(DamageTypeTags.IS_FALL)
					&& amount > 0.0f
					&& !APPLYING_REDUCED_FALL.get()) {
				EagleState state = STATES.get(defender.getUUID());
				if (state != null && (state.actionFallImmuneTicks > 0 || state.suspendedForAction)) {
					return false;
				}
				APPLYING_REDUCED_FALL.set(true);
				try {
					defender.hurtServer((ServerLevel) defender.level(), source, amount / 3.0f);
				} finally {
					APPLYING_REDUCED_FALL.set(false);
				}
				return false;
			}
			return true;
		});
	}

	public static boolean isFlying(ServerPlayer player) {
		if (player == null) {
			return false;
		}
		EagleState state = STATES.get(player.getUUID());
		return state != null && state.flying;
	}

	public static float getFeather(ServerPlayer player) {
		EagleState state = STATES.get(player.getUUID());
		return state != null ? state.feather : MAX_FEATHER;
	}

	/**
	 * Consomme de la jauge Feather pour l'attaque [Z]. Aucun cooldown.
	 * Retourne false si la jauge est insuffisante.
	 */
	public static boolean consumeFeatherForShot(ServerPlayer player, float cost) {
		if (player == null || PlayerCharacterManager.getCharacter(player) != JjkCharacter.EAGLE) {
			return false;
		}
		EagleState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new EagleState());
		if (state.feather < cost) {
			notifyOwner(player, state.flying, state.feather, EagleStatePayload.REASON_EMPTY);
			return false;
		}
		state.feather = Math.max(0.0f, state.feather - cost);
		state.regenDelay = REGEN_DELAY_TICKS;
		if (state.flying && state.feather <= 0.0f) {
			state.feather = 0.0f;
			stopFlight(player, state, EagleStatePayload.REASON_EMPTY);
			return true;
		}
		state.lastSyncedFeather = state.feather;
		notifyOwner(player, state.flying, state.feather, EagleStatePayload.REASON_SYNC);
		return true;
	}

	/**
	 * Met en pause proprement la physique de vol créatif pendant X, C ou V sans perdre l'état de vol.
	 */
	public static boolean suspendFlightForAction(ServerPlayer player) {
		if (player == null) {
			return false;
		}
		EagleState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new EagleState());
		boolean wasFlying = state.flying;
		state.suspendedForAction = true;
		state.actionFallImmuneTicks = Math.max(state.actionFallImmuneTicks, 30);
		if (wasFlying) {
			Abilities abilities = player.getAbilities();
			abilities.flying = false;
			player.onUpdateAbilities();
		}
		return wasFlying;
	}

	/**
	 * Restaure le vol fluide dès la fin de X, C ou V si Flight [F] était actif avant l'attaque.
	 */
	public static void resumeFlightAfterAction(ServerPlayer player, boolean wasFlying, int extraFallGraceTicks) {
		if (player == null) {
			return;
		}
		EagleState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new EagleState());
		state.suspendedForAction = false;
		state.actionFallImmuneTicks = Math.max(state.actionFallImmuneTicks, extraFallGraceTicks);
		player.resetFallDistance();

		if (!wasFlying || PlayerCharacterManager.getCharacter(player) != JjkCharacter.EAGLE) {
			return;
		}
		if (isTouchingLiquid(player)) {
			stopFlight(player, state, EagleStatePayload.REASON_LIQUID);
			return;
		}
		if (state.feather <= 0.5f) {
			stopFlight(player, state, EagleStatePayload.REASON_EMPTY);
			return;
		}
		state.flying = true;
		Abilities abilities = player.getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(EAGLE_FLY_SPEED);
		player.onUpdateAbilities();
		state.lastSyncedFeather = state.feather;
		notifyOwner(player, true, state.feather, EagleStatePayload.REASON_SYNC);
		broadcastFlight(player, true);
	}

	public static void toggleFlight(ServerPlayer player) {
		if (player == null || player.isSpectator()) {
			return;
		}
		if (PlayerCharacterManager.getCharacter(player) != JjkCharacter.EAGLE) {
			return;
		}
		if (EagleAttackManager.hasActiveAction(player)) {
			return;
		}
		EagleState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new EagleState());
		if (state.flying) {
			stopFlight(player, state, EagleStatePayload.REASON_OFF);
			return;
		}
		if (isTouchingLiquid(player)) {
			notifyOwner(player, false, state.feather, EagleStatePayload.REASON_LIQUID);
			return;
		}
		if (state.feather <= 0.5f) {
			notifyOwner(player, false, state.feather, EagleStatePayload.REASON_EMPTY);
			return;
		}
		startFlight(player, state);
	}

	private static void startFlight(ServerPlayer player, EagleState state) {
		state.flying = true;
		state.suspendedForAction = false;
		state.regenDelay = REGEN_DELAY_TICKS;

		// Impulsion de décollage si le joueur est au sol ou proche du sol
		if (player.onGround() || player.getDeltaMovement().y < 0.25) {
			Vec3 current = player.getDeltaMovement();
			player.setDeltaMovement(current.x, Math.max(current.y, 0.48), current.z);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}

		player.setSprinting(false);
		Abilities abilities = player.getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(EAGLE_FLY_SPEED);
		player.onUpdateAbilities();

		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.jjkcraft.sound.ModSounds.EAGLE_FLIGHT_START, net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 1.0f);
		state.lastSyncedFeather = state.feather;
		notifyOwner(player, true, state.feather, EagleStatePayload.REASON_ON);
		broadcastFlight(player, true);
	}

	private static void stopFlight(ServerPlayer player, EagleState state, int reason) {
		boolean wasFlying = state.flying;
		state.flying = false;
		state.suspendedForAction = false;
		state.regenDelay = REGEN_DELAY_TICKS;
		restoreAbilities(player, false);
		state.lastSyncedFeather = state.feather;
		notifyOwner(player, false, state.feather, reason);
		if (wasFlying) {
			broadcastFlight(player, false);
		}
	}

	public static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			JjkCharacter character = PlayerCharacterManager.getCharacter(player);
			if (character != JjkCharacter.EAGLE) {
				continue;
			}
			EagleState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new EagleState());
			if (state.actionFallImmuneTicks > 0) {
				state.actionFallImmuneTicks--;
				player.resetFallDistance();
			}

			if (!player.isAlive() || player.isSpectator()) {
				if (state.flying) {
					stopFlight(player, state, EagleStatePayload.REASON_SYNC);
				}
				continue;
			}

			if (state.suspendedForAction) {
				player.resetFallDistance();
				continue;
			}

			if (state.flying) {
				if (isTouchingLiquid(player)) {
					stopFlight(player, state, EagleStatePayload.REASON_LIQUID);
					continue;
				}
				state.feather = Math.max(0.0f, state.feather - DRAIN_PER_TICK);
				if (state.feather <= 0.0f) {
					state.feather = 0.0f;
					stopFlight(player, state, EagleStatePayload.REASON_EMPTY);
					continue;
				}

				if (player.isSprinting()) {
					player.setSprinting(false);
				}
				Abilities abilities = player.getAbilities();
				boolean dirty = false;
				if (!abilities.mayfly) {
					abilities.mayfly = true;
					dirty = true;
				}
				if (!abilities.flying) {
					abilities.flying = true;
					dirty = true;
				}
				if (Math.abs(abilities.getFlyingSpeed() - EAGLE_FLY_SPEED) > 0.0001f) {
					abilities.setFlyingSpeed(EAGLE_FLY_SPEED);
					dirty = true;
				}
				if (dirty) {
					player.onUpdateAbilities();
				}

				if (Math.abs(state.feather - state.lastSyncedFeather) >= 0.4f) {
					state.lastSyncedFeather = state.feather;
					notifyOwner(player, true, state.feather, EagleStatePayload.REASON_SYNC);
				}
			} else {
				// Hors vol Eagle : empêcher le double-espace d'activer le vol en survie
				if (!player.isCreative() && !player.isSpectator()) {
					Abilities abilities = player.getAbilities();
					if (abilities.mayfly || abilities.flying || Math.abs(abilities.getFlyingSpeed() - VANILLA_FLY_SPEED) > 0.0001f) {
						restoreAbilities(player, false);
					}
				}
				if (state.regenDelay > 0) {
					state.regenDelay--;
				} else if (state.feather < MAX_FEATHER) {
					state.feather = Math.min(MAX_FEATHER, state.feather + REGEN_PER_TICK);
					if (state.feather >= MAX_FEATHER || Math.abs(state.feather - state.lastSyncedFeather) >= 0.5f) {
						state.lastSyncedFeather = state.feather;
						notifyOwner(player, false, state.feather, EagleStatePayload.REASON_SYNC);
					}
				}
			}
		}
	}

	public static void syncForCharacter(ServerPlayer player, JjkCharacter character, boolean resetState) {
		UUID id = player.getUUID();
		if (character != JjkCharacter.EAGLE) {
			EagleState existing = STATES.remove(id);
			if (existing != null && existing.flying) {
				restoreAbilities(player, false);
				broadcastFlight(player, false);
			}
			notifyOwner(player, false, MAX_FEATHER, EagleStatePayload.REASON_SYNC);
			return;
		}
		EagleState state = STATES.computeIfAbsent(id, ignored -> new EagleState());
		if (resetState) {
			state.flying = false;
			state.feather = MAX_FEATHER;
			state.regenDelay = 0;
			state.lastSyncedFeather = MAX_FEATHER;
			restoreAbilities(player, false);
		}
		notifyOwner(player, state.flying, state.feather, EagleStatePayload.REASON_SYNC);
		broadcastFlight(player, state.flying);
	}

	public static void syncAllToPlayer(ServerPlayer recipient) {
		MinecraftServer server = recipient.level().getServer();
		if (server == null) {
			return;
		}
		for (ServerPlayer other : server.getPlayerList().getPlayers()) {
			if (PlayerCharacterManager.getCharacter(other) == JjkCharacter.EAGLE) {
				ServerPlayNetworking.send(recipient, new EntityEagleFlightPayload(other.getId(), isFlying(other)));
			}
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		if (player == null) {
			return;
		}
		EagleState state = STATES.remove(player.getUUID());
		if (state != null && state.flying) {
			restoreAbilities(player, false);
			broadcastFlight(player, false);
		}
		notifyOwner(player, false, MAX_FEATHER, EagleStatePayload.REASON_SYNC);
	}

	public static void forgetPlayer(UUID playerId) {
		STATES.remove(playerId);
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : java.util.List.copyOf(STATES.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		STATES.clear();
	}

	public static void clearAll() {
		STATES.clear();
	}

	private static boolean isTouchingLiquid(ServerPlayer player) {
		return player.isInWater()
			|| player.isInLava()
			|| !player.level().getFluidState(player.blockPosition()).isEmpty();
	}

	private static void restoreAbilities(ServerPlayer player, boolean keepFlyingInCreative) {
		Abilities abilities = player.getAbilities();
		boolean changed = false;
		if (Math.abs(abilities.getFlyingSpeed() - VANILLA_FLY_SPEED) > 0.0001f) {
			abilities.setFlyingSpeed(VANILLA_FLY_SPEED);
			changed = true;
		}
		if (player.isCreative() || player.isSpectator()) {
			if (!keepFlyingInCreative && abilities.flying) {
				abilities.flying = false;
				changed = true;
			}
		} else {
			if (abilities.mayfly || abilities.flying) {
				abilities.mayfly = false;
				abilities.flying = false;
				changed = true;
			}
		}
		if (changed) {
			player.onUpdateAbilities();
		}
	}

	private static void notifyOwner(ServerPlayer player, boolean flying, float feather, int reason) {
		ServerPlayNetworking.send(player, new EagleStatePayload(flying, feather, reason));
	}

	private static void broadcastFlight(ServerPlayer subject, boolean flying) {
		MinecraftServer server = subject.level().getServer();
		if (server == null) {
			return;
		}
		EntityEagleFlightPayload payload = new EntityEagleFlightPayload(subject.getId(), flying);
		for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(recipient, payload);
		}
	}
}
