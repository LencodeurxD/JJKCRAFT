package com.jjkcraft.spell;

import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gère le maintien côté serveur du Sort 1 (Contrôle Infini) :
 * - Maintien clic droit : orbe bleue entre les mains, attire doucement (4x moins fort) les mobs dans le champ de vision vers le joueur.
 * - Maintien clic gauche : orbe rouge entre les mains, repousse doucement (4x moins fort) les mobs loin du joueur.
 */
public final class LimitlessHoldManager {
	private static final double EFFECT_RADIUS = 10.0;
	private static final double BLUE_STOP_DISTANCE = 1.75;
	private static final double BLUE_PULL_STRENGTH = 0.07;
	private static final double RED_PUSH_STRENGTH = 0.155;
	// Champ de vision devant le joueur (cos(49°) ≈ 0.65)
	private static final double FOV_MIN_DOT = 0.65;
	// Gravité : vitesse de chute (blocs/tick) à partir de laquelle l'élan est considéré « maximal » (~1 s de chute libre)
	private static final double FALL_SPEED_REF = 1.0;
	// Bleu : à pleine vitesse de chute, la composante verticale de l'attraction est réduite de moitié (le mob est lourd à retenir)
	private static final double BLUE_FALL_RESIST = 0.5;
	// Rouge : poussée vers le bas ajoutée en l'air (en plus de la gravité) pour que le mob parte plus vite qu'une chute normale
	private static final double RED_AIR_DOWNFORCE = 0.06;

	private static final Map<UUID, ChannelSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();

	private LimitlessHoldManager() {
	}

	private static final class ChannelSession {
		boolean redMode;
		int ticksActive;

		ChannelSession(boolean redMode) {
			this.redMode = redMode;
		}
	}

	public static void handleChannelPacket(
		ServerPlayer player,
		int slotIndex,
		boolean active,
		boolean leftClick,
		Map<UUID, long[]> cooldownMap
	) {
		CombatSpell spell = CombatSpell.bySlot(slotIndex);
		if (spell == null || !spell.isChanneled()) {
			stopForPlayer(player);
			return;
		}

		UUID playerId = player.getUUID();
		if (!active) {
			ChannelSession removed = ACTIVE_SESSIONS.remove(playerId);
			if (removed != null) {
				long nowTick = player.level().getGameTime();
				long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
				cooldowns[slotIndex] = nowTick + spell.cooldownTicks(removed.redMode);
				broadcastState(player, false, false);
				Vec3 handPos = computeHandOrbPos(player);
				player.level().playSound(
					null,
					handPos.x,
					handPos.y,
					handPos.z,
					removed.redMode ? ModSounds.RED_HOLD_CLOSE : ModSounds.BLUE_CLOSE,
					SoundSource.PLAYERS,
					0.75f,
					1.25f
				);
			}
			return;
		}

		ChannelSession existing = ACTIVE_SESSIONS.get(playerId);
		if (existing == null) {
			long nowTick = player.level().getGameTime();
			long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
			if (nowTick < cooldowns[slotIndex]) {
				return;
			}
			ChannelSession created = new ChannelSession(leftClick);
			ACTIVE_SESSIONS.put(playerId, created);
			broadcastState(player, true, leftClick);
			Vec3 handPos = computeHandOrbPos(player);
			player.level().playSound(
				null,
				handPos.x,
				handPos.y,
				handPos.z,
				leftClick ? ModSounds.RED_HOLD_OPEN : ModSounds.BLUE_OPEN,
				SoundSource.PLAYERS,
				0.8f,
				leftClick ? 1.2f : 1.25f
			);
		} else if (existing.redMode != leftClick) {
			existing.redMode = leftClick;
			existing.ticksActive = 0;
			broadcastState(player, true, leftClick);
			Vec3 handPos = computeHandOrbPos(player);
			player.level().playSound(
				null,
				handPos.x,
				handPos.y,
				handPos.z,
				leftClick ? ModSounds.RED_HOLD_OPEN : ModSounds.BLUE_OPEN,
				SoundSource.PLAYERS,
				0.75f,
				1.2f
			);
		}
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE_SESSIONS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ChannelSession>> it = ACTIVE_SESSIONS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ChannelSession> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive() || player.isSpectator()) {
				if (player != null) {
					broadcastState(player, false, false);
				}
				it.remove();
				continue;
			}

			ChannelSession session = entry.getValue();
			session.ticksActive++;
			ServerLevel level = player.level();
			Vec3 playerCenter = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
			Vec3 eyePos = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			Vec3 handPos = computeHandOrbPos(player);

			if (session.redMode) {
				applyRedPush(player, level, playerCenter, eyePos, look, handPos, session);
			} else {
				applyBluePull(player, level, playerCenter, eyePos, look, handPos, session);
			}
		}
	}

	private static void applyBluePull(
		ServerPlayer caster,
		ServerLevel level,
		Vec3 playerCenter,
		Vec3 eyePos,
		Vec3 look,
		Vec3 handPos,
		ChannelSession session
	) {
		List<Entity> targets = findMobTargets(level, caster, playerCenter);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (!isInFieldOfView(eyePos, look, targetCenter)) {
				continue;
			}

			Vec3 toPlayer = playerCenter.subtract(targetCenter);
			double dist = toPlayer.length();
			if (dist > EFFECT_RADIUS) {
				continue;
			}

			Vec3 vel = target.getDeltaMovement();
			// 0 = immobile / qui monte, 1 = en pleine chute rapide : plus le mob tombe vite, plus il est dur à retenir
			double fall = fallFactor(vel.y);

			if (dist > BLUE_STOP_DISTANCE) {
				Vec3 pullDir = toPlayer.scale(1.0 / dist);
				double strength = BLUE_PULL_STRENGTH * Math.min(1.4, 0.65 + dist * 0.08);
				double pullY = pullDir.y * strength;
				if (pullY > 0.0) {
					// attirer vers le haut un mob qui tombe : l'attraction lutte contre son élan
					pullY *= 1.0 - BLUE_FALL_RESIST * fall;
				}
				target.setDeltaMovement(
					vel.x * 0.82 + pullDir.x * strength,
					vel.y * dampY(vel.y, 0.82, fall) + pullY + 0.01 * (1.0 - fall),
					vel.z * 0.82 + pullDir.z * strength
				);
			} else {
				target.setDeltaMovement(
					vel.x * 0.65,
					vel.y * dampY(vel.y, 0.65, fall),
					vel.z * 0.65
				);
			}

			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 0.65f, 1.25f);
		}
	}

	private static void applyRedPush(
		ServerPlayer caster,
		ServerLevel level,
		Vec3 playerCenter,
		Vec3 eyePos,
		Vec3 look,
		Vec3 handPos,
		ChannelSession session
	) {
		List<Entity> targets = findMobTargets(level, caster, playerCenter);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (!isInFieldOfView(eyePos, look, targetCenter)) {
				continue;
			}

			Vec3 awayFromPlayer = targetCenter.subtract(playerCenter);
			double dist = awayFromPlayer.length();
			if (dist > EFFECT_RADIUS) {
				continue;
			}

			Vec3 pushDir = dist > 1.0e-4 ? awayFromPlayer.scale(1.0 / dist) : look;
			double falloff = Math.max(0.35, 1.0 - (dist / (EFFECT_RADIUS + 0.5)));
			double power = RED_PUSH_STRENGTH * falloff;

			Vec3 vel = target.getDeltaMovement();
			double fall = fallFactor(vel.y);

			double pushY;
			if (target.onGround()) {
				// au sol : petit décollage pour qu'il ne reste pas collé par la friction
				pushY = Math.max(0.025, pushDir.y * power + 0.04 * falloff);
			} else {
				// en l'air : plus de portance artificielle, la gravité s'applique et la poussée s'y ajoute.
				// Un mob déjà en chute est écrasé encore plus vite qu'une chute normale.
				pushY = pushDir.y * power - RED_AIR_DOWNFORCE * falloff * (1.0 + fall);
			}

			target.setDeltaMovement(
				vel.x * 0.75 + pushDir.x * power,
				vel.y * dampY(vel.y, 0.75, fall) + pushY,
				vel.z * 0.75 + pushDir.z * power
			);

			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.RED_HOLD_LOOP, SoundSource.PLAYERS, 0.65f, 1.25f);
		}
	}

	/** 0 si le mob ne tombe pas, 1 s'il tombe à {@link #FALL_SPEED_REF} blocs/tick ou plus. */
	private static double fallFactor(double velY) {
		if (velY >= 0.0) {
			return 0.0;
		}
		return Math.min(1.0, -velY / FALL_SPEED_REF);
	}

	/**
	 * Amortissement vertical : celui du sort quand le mob monte ou tombe lentement, mais qui disparaît
	 * progressivement quand il tombe vite (la gravité et l'élan de la chute ne sont plus freinés par le sort).
	 */
	private static double dampY(double velY, double baseDamp, double fall) {
		if (velY >= 0.0) {
			return baseDamp;
		}
		return baseDamp + (1.0 - baseDamp) * fall;
	}

	private static boolean isInFieldOfView(Vec3 eyePos, Vec3 look, Vec3 targetCenter) {
		Vec3 toTarget = targetCenter.subtract(eyePos);
		double lenSq = toTarget.lengthSqr();
		if (lenSq < 1.0e-5) {
			return true;
		}
		Vec3 dir = toTarget.scale(1.0 / Math.sqrt(lenSq));
		return look.dot(dir) >= FOV_MIN_DOT;
	}

	private static List<Entity> findMobTargets(ServerLevel level, ServerPlayer caster, Vec3 center) {
		AABB searchBox = new AABB(
			center.x - EFFECT_RADIUS, center.y - EFFECT_RADIUS, center.z - EFFECT_RADIUS,
			center.x + EFFECT_RADIUS, center.y + EFFECT_RADIUS, center.z + EFFECT_RADIUS
		);
		return level.getEntities(
			caster,
			searchBox,
			e -> e != caster
				&& e instanceof LivingEntity
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof RedOrbEntity)
				&& !e.isSpectator()
		);
	}

	private static Vec3 computeHandOrbPos(ServerPlayer player) {
		Vec3 look = player.getLookAngle().normalize();
		return player.getEyePosition().add(look.scale(0.75)).subtract(0.0, 0.22, 0.0);
	}

	private static void broadcastState(ServerPlayer player, boolean active, boolean redMode) {
		PlayerSpellChannelPayload payload = new PlayerSpellChannelPayload(player.getId(), active, redMode);
		ServerPlayNetworking.send(player, payload);
		for (ServerPlayer tracker : PlayerLookup.tracking(player)) {
			if (tracker != player) {
				ServerPlayNetworking.send(tracker, payload);
			}
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		ChannelSession removed = ACTIVE_SESSIONS.remove(player.getUUID());
		if (removed != null) {
			broadcastState(player, false, false);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : List.copyOf(ACTIVE_SESSIONS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		ACTIVE_SESSIONS.clear();
	}

	public static void clearAll() {
		ACTIVE_SESSIONS.clear();
	}
}
