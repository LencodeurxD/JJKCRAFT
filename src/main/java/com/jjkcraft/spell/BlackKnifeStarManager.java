package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.entity.BlackKnifeConeEntity;
import com.jjkcraft.entity.BlackKnifeStarEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.BlackKnifeStarAnimPayload;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Orchestre serveur de l'attaque [1] du Roaring Knight (Black Knife) :
 * - Le lanceur est immobilise pendant l'attaque (0..116t).
 * - Les etoiles partent en flux continu a travers le cone et depassent la zone cible (18..88t).
 * - Au snap (88t), seules les etoiles encore dans le cone sont attirees, verrouillees en rouge et detonees (113t).
 */
public final class BlackKnifeStarManager {
	private static final AtomicInteger NEXT_CAST_ID = new AtomicInteger(1);

	private static final class ActiveCast {
		final int castId;
		final Vec3 anchorPos;
		final Vec3 origin;
		final Vec3 aimDir;
		final long startTick;
		int spawnedStars = 0;
		boolean lockSoundPlayed = false;
		boolean burstEffectsPlayed = false;

		ActiveCast(int castId, Vec3 anchorPos, Vec3 origin, Vec3 aimDir, long startTick) {
			this.castId = castId;
			this.anchorPos = anchorPos;
			this.origin = origin;
			this.aimDir = aimDir;
			this.startTick = startTick;
		}
	}

	private static final Map<UUID, ActiveCast> ACTIVE = new ConcurrentHashMap<>();
	private static final Map<Integer, Map<UUID, Float>> DAMAGE_BUDGETS = new ConcurrentHashMap<>();

	private BlackKnifeStarManager() {}

	public static boolean isBusy(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	public static float consumeDamageBudget(int castId, UUID targetId, float desiredDamage) {
		Map<UUID, Float> map = DAMAGE_BUDGETS.computeIfAbsent(castId, ignored -> new ConcurrentHashMap<>());
		float used = map.getOrDefault(targetId, 0.0f);
		float remaining = Math.max(0.0f, BlackKnifeParameters.STAR_MAX_DAMAGE_PER_TARGET - used);
		float applied = Math.min(desiredDamage, remaining);
		if (applied > 0.0f) {
			map.put(targetId, used + applied);
		}
		return applied;
	}

	public static void startStarAttack(ServerPlayer player, @Nullable Vec3 aimDirection) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.BLACK_KNIFE
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		if (ACTIVE.containsKey(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) {
			return;
		}

		Vec3 dir = (aimDirection != null && aimDirection.lengthSqr() > 1.0e-5)
			? aimDirection.normalize()
			: player.getLookAngle().normalize();
		Vec3 anchorPos = player.position();
		Vec3 origin = player.getEyePosition().add(dir.scale(1.10)).subtract(0.0, 0.25, 0.0);
		player.setDeltaMovement(Vec3.ZERO);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));

		int castId = NEXT_CAST_ID.getAndIncrement();
		ActiveCast cast = new ActiveCast(castId, anchorPos, origin, dir, now);
		ACTIVE.put(player.getUUID(), cast);
		DAMAGE_BUDGETS.put(castId, new ConcurrentHashMap<>());

		BlackKnifeConeEntity cone = new BlackKnifeConeEntity(ModEntityTypes.BLACK_KNIFE_CONE, level);
		cone.configure(player, origin, dir);
		level.addFreshEntity(cone);

		level.playSound(null, origin.x, origin.y, origin.z,
			ModSounds.KNIGHT_STAR_CHARGE, SoundSource.PLAYERS, 1.0f, 1.0f);

		BlackKnifeStarAnimPayload anim = new BlackKnifeStarAnimPayload(
			player.getId(), BlackKnifeParameters.STAR_TOTAL_TICKS);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, anim);
		}
		ServerPlayNetworking.send(player, anim);
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		for (Map.Entry<UUID, ActiveCast> entry : ACTIVE.entrySet()) {
			UUID playerId = entry.getKey();
			ActiveCast cast = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (player == null || !player.isAlive()
				|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.BLACK_KNIFE) {
				ACTIVE.remove(playerId);
				DAMAGE_BUDGETS.remove(cast.castId);
				continue;
			}

			ServerLevel level = player.level();
			long elapsed = level.getGameTime() - cast.startTick;

			// Immobilisation stricte du lanceur jusqu'au declenchement de l'explosion
			if (elapsed < BlackKnifeParameters.STAR_CASTER_FREEZE_TICKS) {
				player.setDeltaMovement(Vec3.ZERO);
				player.resetFallDistance();
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
				if (player.position().distanceToSqr(cast.anchorPos) > 0.0025) {
					player.teleportTo(cast.anchorPos.x, cast.anchorPos.y, cast.anchorPos.z);
				}
			}

			int emitSpan = Math.max(1, BlackKnifeParameters.STAR_EMIT_END_TICK - BlackKnifeParameters.STAR_EMIT_START_TICK);
			while (cast.spawnedStars < BlackKnifeParameters.STAR_COUNT) {
				float frac = cast.spawnedStars / (float) Math.max(1, BlackKnifeParameters.STAR_COUNT - 1);
				long spawnAt = BlackKnifeParameters.STAR_EMIT_START_TICK + Math.round(frac * emitSpan);
				if (elapsed < spawnAt) {
					break;
				}
				spawnStar(player, level, cast, cast.spawnedStars, (int) elapsed);
				cast.spawnedStars++;
			}

			if (!cast.lockSoundPlayed && elapsed >= BlackKnifeParameters.STAR_LOCK_START_TICK) {
				cast.lockSoundPlayed = true;
				Vec3 mid = cast.origin.add(cast.aimDir.scale(10.0));
				level.playSound(null, mid.x, mid.y, mid.z,
					ModSounds.KNIGHT_STAR_LOCK, SoundSource.PLAYERS, 1.0f, 1.0f);
			}

			if (!cast.burstEffectsPlayed && elapsed >= BlackKnifeParameters.STAR_EXPLODE_TICK) {
				cast.burstEffectsPlayed = true;
				Vec3 mid = cast.origin.add(cast.aimDir.scale(11.0));
				level.playSound(null, mid.x, mid.y, mid.z,
					ModSounds.KNIGHT_STAR_BURST, SoundSource.PLAYERS, 1.15f, 1.0f);
				ServerPlayNetworking.send(player, new SukunaM1ImpactPayload(BlackKnifeParameters.STAR_BURST_CAMERA_SHAKE));
			}

			if (elapsed >= BlackKnifeParameters.STAR_TOTAL_TICKS) {
				ACTIVE.remove(playerId);
				DAMAGE_BUDGETS.remove(cast.castId);
			}
		}
	}

	private static void spawnStar(ServerPlayer owner, ServerLevel level, ActiveCast cast, int index, int castTick) {
		double hAngle = hash01(index * 31 + 7);
		double hElev = hash01(index * 53 + 13);
		double hSpeed = hash01(index * 71 + 29);

		double forwardSpeed = 0.56 + hSpeed * 0.18;
		double slopeR = (hAngle - 0.5) * 2.0 * 0.23;
		// Hauteur calibree a taille de joueur/entite pour toucher facilement en jeu
		double slopeU = -0.04 + (hElev - 0.5) * 0.14;

		Vec3 up = Math.abs(cast.aimDir.y) > 0.95 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = cast.aimDir.cross(up).normalize();
		Vec3 camUp = right.cross(cast.aimDir).normalize();

		Vec3 startPos = cast.origin.add(cast.aimDir.scale(0.8));
		Vec3 rayVelocity = cast.aimDir.scale(forwardSpeed)
			.add(right.scale(slopeR * forwardSpeed))
			.add(camUp.scale(slopeU * forwardSpeed));

		BlackKnifeStarEntity star = new BlackKnifeStarEntity(ModEntityTypes.BLACK_KNIFE_STAR, level);
		star.configure(owner, cast.castId, index, castTick, cast.origin, startPos, rayVelocity, cast.aimDir);
		level.addFreshEntity(star);
	}

	private static double hash01(int seed) {
		int x = seed ^ 0x9e3779b9;
		x = (x ^ (x >>> 16)) * 0x85ebca6b;
		x = (x ^ (x >>> 13)) * 0xc2b2ae35;
		x = x ^ (x >>> 16);
		return ((x & 0x7fffffff) / (double) 0x7fffffff);
	}

	public static void clear(UUID playerId) {
		ActiveCast removed = ACTIVE.remove(playerId);
		if (removed != null) {
			DAMAGE_BUDGETS.remove(removed.castId);
		}
	}

	public static void clearAll() {
		ACTIVE.clear();
		DAMAGE_BUDGETS.clear();
	}
}
