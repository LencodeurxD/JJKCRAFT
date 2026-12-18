package com.jjkcraft.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SukunaSlashEntity;
import com.jjkcraft.network.BlackKnifeM1SyncPayload;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.BlackKnifeStarManager;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * M1 de Black Knife (Roaring Knight) base sur le systeme de Sukuna :
 * - Deux coups d'epee lourds qui alternent (0 <-> 1) sans reset de combo
 * - Elan vers la cible + gros recul + etourdissement + secousse de camera
 * - Meme slash rapide que Sukuna M1, mais entierement blanc (sans rouge ni noir)
 */
public final class BlackKnifeM1Manager {
	private static final int[] DURATIONS = BlackKnifeM1Timing.DURATIONS;
	private static final int[] HIT_FRAMES = BlackKnifeM1Timing.HIT_FRAMES;
	private static final int[] CHAIN_FROM = BlackKnifeM1Timing.CHAIN_FROM;
	private static final double REACH = BlackKnifeParameters.M1_REACH;
	private static final float[] DAMAGE = BlackKnifeParameters.M1_DAMAGE;
	private static final double[] LUNGE_SPEED = BlackKnifeParameters.M1_LUNGE_SPEED;
	private static final float[] SHAKE = BlackKnifeParameters.M1_CAMERA_SHAKE;
	private static final DustParticleOptions WHITE_FLASH_DUST = new DustParticleOptions(0xFFFFFFFF, 1.05f);

	private static final class State {
		int nextIndex;
		int activeIndex;
		long lastStartTick = -1000L;
		long pendingHitTick = -1L;
		int pendingIndex;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private BlackKnifeM1Manager() {}

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (!level.isClientSide()
					&& player instanceof ServerPlayer serverPlayer
					&& PlayerCharacterManager.getCharacter(serverPlayer) == JjkCharacter.BLACK_KNIFE) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	public static void handle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.BLACK_KNIFE
			|| BlackKnifeStarManager.isBusy(player)
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) {
			return;
		}

		State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
		long elapsed = now - state.lastStartTick;
		int minWait = Math.max(1, CHAIN_FROM[state.activeIndex] - BlackKnifeM1Timing.SERVER_SLACK_TICKS);
		if (elapsed >= 0L && elapsed < minWait) {
			return;
		}

		// Alternance stricte 0 <-> 1 (pas de combo qui repart a zero)
		int index = state.nextIndex % BlackKnifeM1Timing.COMBO_LENGTH;
		state.activeIndex = index;
		state.pendingIndex = index;
		state.nextIndex = (index + 1) % BlackKnifeM1Timing.COMBO_LENGTH;
		state.lastStartTick = now;
		state.pendingHitTick = now + HIT_FRAMES[index];

		BlackKnifeM1SyncPayload sync = new BlackKnifeM1SyncPayload(player.getId(), index, DURATIONS[index]);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, sync);
		}

		playSwingSound(level, player, index);
		applyLunge(player, index);
	}

	public static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, State> entry : STATES.entrySet()) {
			State state = entry.getValue();
			if (state.pendingHitTick < 0L) {
				continue;
			}
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()
				|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.BLACK_KNIFE) {
				state.pendingHitTick = -1L;
				continue;
			}
			long now = player.level().getGameTime();
			if (now < state.pendingHitTick) {
				continue;
			}
			state.pendingHitTick = -1L;
			if (HitstunManager.isStunned(player.getUUID(), now)) {
				continue;
			}
			resolveHit(player, state.pendingIndex);
		}
		long gameTime = server.overworld().getGameTime();
		if (gameTime % 200L == 0L) {
			STATES.entrySet().removeIf(e -> e.getValue().pendingHitTick < 0L
				&& gameTime - e.getValue().lastStartTick > 1200L);
		}
	}

	private static void applyLunge(ServerPlayer player, int index) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		if (flat.lengthSqr() < 1.0e-4) {
			return;
		}
		flat = flat.normalize();

		boolean grounded = player.onGround();
		double travelFactor = grounded ? 2.2 : 5.0;
		double maxSpeed = grounded ? 0.95 : 0.36;
		double targetDistance = nearestTargetDistance(player, flat, 6.5);
		double speed;
		if (targetDistance < 0.0) {
			speed = LUNGE_SPEED[index] * (grounded ? 0.55 : 0.25);
		} else {
			speed = Mth.clamp((targetDistance - 1.5) / travelFactor, 0.0, maxSpeed);
		}
		if (!grounded) {
			speed *= 0.5;
		}

		Vec3 velocity = player.getDeltaMovement();
		double vx = flat.x * speed + velocity.x * 0.25;
		double vz = flat.z * speed + velocity.z * 0.25;
		player.setDeltaMovement(vx, velocity.y, vz);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	private static double nearestTargetDistance(ServerPlayer player, Vec3 flatLook, double range) {
		ServerLevel level = player.level();
		List<Entity> candidates = level.getEntities(player, player.getBoundingBox().inflate(range, 2.0, range),
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		double best = -1.0;
		for (Entity entity : candidates) {
			Vec3 delta = new Vec3(entity.getX() - player.getX(), 0.0, entity.getZ() - player.getZ());
			double dist = delta.length();
			if (dist < 1.0e-3 || dist > range) {
				continue;
			}
			if (delta.scale(1.0 / dist).dot(flatLook) < 0.55) {
				continue;
			}
			if (best < 0.0 || dist < best) {
				best = dist;
			}
		}
		return best;
	}

	private static void playSwingSound(ServerLevel level, ServerPlayer player, int index) {
		float pitch = (index == 0 ? 0.98f : 1.02f) + level.getRandom().nextFloat() * 0.03f;
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			ModSounds.BLACK_KNIFE_M1, SoundSource.PLAYERS, 1.0f, pitch);
	}

	private static void resolveHit(ServerPlayer player, int index) {
		ServerLevel level = player.level();
		spawnWhiteSlash(player, index);

		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		List<Entity> candidates = level.getEntities(player, player.getBoundingBox().inflate(REACH + 0.6),
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));

		for (Entity entity : candidates) {
			LivingEntity target = (LivingEntity) entity;
			Vec3 center = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 delta = center.subtract(eye);
			double distance = delta.length();
			if (distance > REACH + target.getBbWidth() * 0.5) {
				continue;
			}
			Vec3 direction = distance > 1.0e-4 ? delta.scale(1.0 / distance) : look;
			if (look.dot(direction) < 0.30) {
				continue;
			}
			HitResult obstruction = level.clip(new ClipContext(
				eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (obstruction.getType() == HitResult.Type.BLOCK
				&& obstruction.getLocation().distanceToSqr(eye) < delta.lengthSqr() - 0.20) {
				continue;
			}

			if (CombatHit.hit(level, player, target, DAMAGE[index], direction,
				BlackKnifeParameters.M1_KNOCKBACK[index],
				BlackKnifeParameters.M1_KNOCKBACK_UP[index],
				BlackKnifeParameters.M1_STUN_TICKS[index])) {
				impactEffects(level, player, target, index);
			}
			return;
		}
	}

	private static void impactEffects(ServerLevel level, ServerPlayer player, LivingEntity target, int index) {
		Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);

		level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 20, 0.24, 0.24, 0.24, 0.55);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 16, 0.14, 0.14, 0.14, 0.65);
		level.sendParticles(WHITE_FLASH_DUST, c.x, c.y, c.z, 10, 0.28, 0.28, 0.28, 0.05);
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
		level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);

		SukunaM1ImpactPayload shake = new SukunaM1ImpactPayload(SHAKE[index]);
		ServerPlayNetworking.send(player, shake);
		if (target instanceof ServerPlayer victim) {
			ServerPlayNetworking.send(victim, new SukunaM1ImpactPayload(SHAKE[index] * 0.8f));
		}
	}

	/** Meme slash visuel rapide que Sukuna pendant ses M1, mais entierement blanc (sans rouge ni noir). */
	private static void spawnWhiteSlash(ServerPlayer player, int index) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition().add(look.scale(1.30)).add(0.0, -0.14, 0.0);
		// M1 #1 (index 1) : large coupe diagonale qui balaie de bas-gauche vers haut-droite
		float angle = (index == 0) ? (-0.45f + (float) Math.PI) : ((float) Math.PI + 0.78f);
		float scale = (index == 0) ? 1.18f : 1.45f;

		SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
		slash.setPos(origin.x, origin.y, origin.z);
		slash.configure(player, SukunaSlashEntity.MODE_BLACK_KNIFE_M1, look, angle, 0, scale);
		level.addFreshEntity(slash);
	}

	public static void clear(UUID playerId) {
		STATES.remove(playerId);
	}

	public static void clearAll() {
		STATES.clear();
	}
}
