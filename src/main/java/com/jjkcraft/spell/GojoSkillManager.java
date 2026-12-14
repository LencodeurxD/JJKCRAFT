package com.jjkcraft.spell;

import com.jjkcraft.combat.ActionManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.HollowPurpleEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.network.GojoSkillAnimPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrateur serveur des 8 techniques de Gojo (touches 1 à 8).
 * Garantit l'autorité serveur sur les dégâts, déplacements collision-safe,
 * hitstops temporisés, synchronisation d'animations 1P/3P et multijoueur.
 */
public final class GojoSkillManager {
	public static final int SKILL_RED_REPULSE = 1;
	public static final int SKILL_BLUE_GRASP = 2;
	public static final int SKILL_INFINITY_FLASH = 3;
	public static final int SKILL_RED_DETONATION = 4;
	public static final int SKILL_BLUE_SINGULARITY = 5;
	public static final int SKILL_CRIMSON_ORBIT = 6;
	public static final int SKILL_HOLLOW_PURPLE = 7;
	public static final int SKILL_UNLIMITED_VOID = 8;

	// Skill 1 — Red: Repulse (touche 1)
	public static final double REPULSE_DETECT_RADIUS = GojoParameters.REPULSE_DETECT_RADIUS;
	public static final double REPULSE_TARGET_DISTANCE = GojoParameters.REPULSE_TARGET_DISTANCE;
	public static final float REPULSE_DAMAGE = GojoParameters.REPULSE_DAMAGE;
	public static final int REPULSE_VICTIM_STUN_TICKS = GojoParameters.REPULSE_VICTIM_STUN_TICKS;
	public static final int REPULSE_CASTER_LOCK_TICKS = GojoParameters.REPULSE_CASTER_LOCK_TICKS;
	private static final int REPULSE_EXPLODE_TICK = GojoParameters.REPULSE_EXPLODE_TICK;
	private static final int REPULSE_TOTAL_TICKS = GojoParameters.REPULSE_TOTAL_TICKS;

	// Skill 2 — Blue: Grasp (touche 2)
	public static final double GRASP_MAX_RANGE = GojoParameters.GRASP_MAX_RANGE;
	public static final double GRASP_MIN_AIM_DOT = GojoParameters.GRASP_MIN_AIM_DOT;
	public static final float GRASP_SLAM_DAMAGE = GojoParameters.GRASP_SLAM_DAMAGE;
	public static final int GRASP_HITSTOP_TICKS = GojoParameters.GRASP_HITSTOP_TICKS;
	private static final int GRASP_PULL_START_TICK = GojoParameters.GRASP_PULL_START_TICK;
	private static final int GRASP_CATCH_TICK = GojoParameters.GRASP_CATCH_TICK;
	private static final int GRASP_SLAM_TICK = GojoParameters.GRASP_SLAM_TICK;
	private static final int GRASP_IMPACT_TICK = GojoParameters.GRASP_IMPACT_TICK;
	private static final int GRASP_TOTAL_TICKS = GojoParameters.GRASP_TOTAL_TICKS;

	// Skill 3 — Infinity: Flash (touche 3)
	public static final double FLASH_MAX_DISTANCE = GojoParameters.FLASH_MAX_DISTANCE;
	private static final int FLASH_PULL_START_TICK = GojoParameters.FLASH_PULL_START_TICK;
	private static final int FLASH_PULL_END_TICK = GojoParameters.FLASH_PULL_END_TICK;
	private static final int FLASH_TOTAL_TICKS = GojoParameters.FLASH_TOTAL_TICKS;
	private static final double[] FLASH_PULL_CURVE = GojoParameters.FLASH_PULL_CURVE;

	// Skill 4 — Red: Detonation (touche 4)
	private static final int DETONATION_LAUNCH_TICK = GojoParameters.DETONATION_LAUNCH_TICK;
	private static final int DETONATION_TOTAL_TICKS = GojoParameters.DETONATION_TOTAL_TICKS;

	// Skill 5 — Blue: Singularity (touche 5)
	private static final int SINGULARITY_LAUNCH_TICK = GojoParameters.SINGULARITY_LAUNCH_TICK;
	private static final int SINGULARITY_TOTAL_TICKS = GojoParameters.SINGULARITY_TOTAL_TICKS;

	// Skill 6 — Crimson Orbit (touche 6)
	private static final int ORBIT_RELEASE_TICK = GojoParameters.ORBIT_RELEASE_TICK;
	private static final int ORBIT_TOTAL_TICKS = GojoParameters.ORBIT_TOTAL_TICKS;

	// Skill 7 — Hollow Purple (touche 7)
	private static final int PURPLE_LAUNCH_TICK = 47;
	public static final int PURPLE_RECOIL_TICKS = GojoParameters.PURPLE_RECOIL_TICKS;
	private static final int PURPLE_TOTAL_TICKS = GojoParameters.PURPLE_TOTAL_TICKS;

	private static final DustParticleOptions RED_CORE_DUST = new DustParticleOptions(0xFF8A9E, 1.8f);
	private static final DustParticleOptions RED_RING_DUST = new DustParticleOptions(0xEF4444, 1.55f);
	private static final DustParticleOptions BLUE_CORE_DUST = new DustParticleOptions(0xBAE6FD, 1.6f);
	private static final DustParticleOptions BLUE_RING_DUST = new DustParticleOptions(0x38BDF8, 1.5f);
	private static final DustParticleOptions PURPLE_FUSION_DUST = new DustParticleOptions(0xC026D3, 1.8f);
	private static final DustParticleOptions WHITE_FLASH_DUST = new DustParticleOptions(0xFFFFFF, 1.4f);

	private static final Map<UUID, ActiveCast> ACTIVE_CASTS = new ConcurrentHashMap<>();

	private static final class ActiveCast {
		final int skillId;
		final int totalTicks;
		final Vec3 initialLook;
		final Vec3 originPos;
		@Nullable
		final UUID targetUuid;
		int targetEntityId = -1;
		Vec3 graspSlamGround = Vec3.ZERO;
		Vec3 flashDest = Vec3.ZERO;
		int ticks = 0;
		int lastPhase = -1;

		ActiveCast(int skillId, int totalTicks, Vec3 initialLook, Vec3 originPos, @Nullable UUID targetUuid, int targetEntityId) {
			this.skillId = skillId;
			this.totalTicks = totalTicks;
			this.initialLook = initialLook.lengthSqr() > 1.0e-5 ? initialLook.normalize() : new Vec3(0.0, 0.0, 1.0);
			this.originPos = originPos;
			this.targetUuid = targetUuid;
			this.targetEntityId = targetEntityId;
		}
	}

	private GojoSkillManager() {}

	public static boolean startRedRepulse(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_RED_REPULSE, REPULSE_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 0.9f, 1.25f);
		broadcastAnim(caster, SKILL_RED_REPULSE, 0, 0, REPULSE_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startBlueGrasp(ServerPlayer caster, long[] cooldowns, int slot) {
		LivingEntity target = findGraspTarget(caster);
		if (target == null) {
			cooldowns[slot] = 0L;
			ActionManager.clear(caster.getUUID());
			ServerPlayNetworking.send(caster, new ActionRejectPayload(slot));
			caster.sendOverlayMessage(Component.translatable("hud.jjkcraft.blue_grasp_no_target"));
			return false;
		}
		long nowTick = caster.level().getGameTime();
		HitstunManager.applyParalysis(target, GRASP_IMPACT_TICK + GRASP_HITSTOP_TICKS, nowTick);
		ActiveCast cast = new ActiveCast(SKILL_BLUE_GRASP, GRASP_TOTAL_TICKS, caster.getLookAngle(), caster.position(), target.getUUID(), target.getId());
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 0.95f, 1.15f);
		broadcastAnim(caster, SKILL_BLUE_GRASP, 0, 0, GRASP_TOTAL_TICKS, target.getId(), caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startInfinityFlash(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_INFINITY_FLASH, FLASH_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 0.65f, 1.65f);
		broadcastAnim(caster, SKILL_INFINITY_FLASH, 0, 0, FLASH_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startRedDetonation(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_RED_DETONATION, DETONATION_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 0.8f, 1.35f);
		broadcastAnim(caster, SKILL_RED_DETONATION, 0, 0, DETONATION_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startBlueSingularity(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_BLUE_SINGULARITY, SINGULARITY_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 1.05f, 0.85f);
		broadcastAnim(caster, SKILL_BLUE_SINGULARITY, 0, 0, SINGULARITY_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startCrimsonOrbit(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_CRIMSON_ORBIT, ORBIT_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 1.15f, 0.72f);
		broadcastAnim(caster, SKILL_CRIMSON_ORBIT, 0, 0, ORBIT_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static boolean startHollowPurple(ServerPlayer caster) {
		Vec3 look = caster.getLookAngle();
		ActiveCast cast = new ActiveCast(SKILL_HOLLOW_PURPLE, PURPLE_TOTAL_TICKS, look, caster.position(), null, -1);
		ACTIVE_CASTS.put(caster.getUUID(), cast);
		caster.level().playSound(null, caster.getX(), caster.getY() + 1.0, caster.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 0.85f, 1.05f);
		broadcastAnim(caster, SKILL_HOLLOW_PURPLE, 0, 0, PURPLE_TOTAL_TICKS, -1, caster.position(), cast.initialLook, 0.0f);
		return true;
	}

	public static void broadcastDomainAnim(ServerPlayer caster, int phase, int ageTicks, int totalTicks) {
		if (caster == null) {
			return;
		}
		Vec3 look = caster.getLookAngle();
		broadcastAnim(caster, SKILL_UNLIMITED_VOID, phase, ageTicks, totalTicks, -1, caster.position(), look, phase == 2 ? 0.4f : 0.0f);
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE_CASTS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveCast>> it = ACTIVE_CASTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveCast> entry = it.next();
			UUID playerId = entry.getKey();
			ActiveCast cast = entry.getValue();
			ServerPlayer caster = server.getPlayerList().getPlayer(playerId);

			if (caster == null || !caster.isAlive() || caster.isSpectator()) {
				if (caster != null) {
					broadcastClear(caster);
				}
				it.remove();
				continue;
			}

			cast.ticks++;
			int t = cast.ticks;
			ServerLevel level = caster.level();
			boolean finished = switch (cast.skillId) {
				case SKILL_RED_REPULSE -> tickRedRepulse(caster, level, cast, t);
				case SKILL_BLUE_GRASP -> tickBlueGrasp(caster, level, cast, t);
				case SKILL_INFINITY_FLASH -> tickInfinityFlash(caster, level, cast, t);
				case SKILL_RED_DETONATION -> tickRedDetonation(caster, level, cast, t);
				case SKILL_BLUE_SINGULARITY -> tickBlueSingularity(caster, level, cast, t);
				case SKILL_CRIMSON_ORBIT -> tickCrimsonOrbit(caster, level, cast, t);
				case SKILL_HOLLOW_PURPLE -> tickHollowPurple(caster, level, cast, t);
				default -> true;
			};

			if (finished || t >= cast.totalTicks) {
				broadcastClear(caster);
				it.remove();
			}
		}
	}

	private static boolean tickRedRepulse(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase = t <= 3 ? 0 : (t < REPULSE_EXPLODE_TICK ? 1 : (t < 14 ? 2 : 3));
		float shake = (t == REPULSE_EXPLODE_TICK) ? 0.55f : 0.0f;

		if (t < REPULSE_EXPLODE_TICK) {
			Vec3 orbPoint = chestPos(caster).add(caster.getLookAngle().scale(0.62));
			double spread = phase == 0 ? 0.22 : 0.12;
			level.sendParticles(RED_RING_DUST, orbPoint.x, orbPoint.y, orbPoint.z, 5, spread, spread, spread, 0.02);
			if (phase == 1) {
				level.sendParticles(RED_CORE_DUST, orbPoint.x, orbPoint.y, orbPoint.z, 4, 0.07, 0.07, 0.07, 0.01);
			}
		}

		if (t == REPULSE_EXPLODE_TICK) {
			executeRedRepulseBlast(caster, level);
		}

		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_RED_REPULSE, phase, t, cast.totalTicks, -1, caster.position(), caster.getLookAngle(), shake);
		}
		return t >= cast.totalTicks;
	}

	private static void executeRedRepulseBlast(ServerPlayer caster, ServerLevel level) {
		Vec3 center = chestPos(caster);
		long nowTick = level.getGameTime();

		// Immobilisation courte du lanceur (0,2s = 4 ticks)
		HitstunManager.applyParalysis(caster, REPULSE_CASTER_LOCK_TICKS, nowTick);

		AABB searchBox = new AABB(center, center).inflate(REPULSE_DETECT_RADIUS + 0.75);
		List<LivingEntity> victims = level.getEntitiesOfClass(
			LivingEntity.class,
			searchBox,
			e -> e != caster && e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
		);

		DamageSource ds = level.damageSources().indirectMagic(caster, caster);
		for (LivingEntity victim : victims) {
			Vec3 victimCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			Vec3 offset = victimCenter.subtract(center);
			double initialDist = offset.length();
			if (initialDist > REPULSE_DETECT_RADIUS) {
				continue;
			}

			Vec3 horizDir = new Vec3(offset.x, 0.0, offset.z);
			if (horizDir.lengthSqr() < 1.0e-5) {
				Vec3 look = caster.getLookAngle();
				horizDir = new Vec3(look.x, 0.0, look.z);
			}
			horizDir = horizDir.lengthSqr() > 1.0e-5 ? horizDir.normalize() : new Vec3(0.0, 0.0, 1.0);

			double pushDistance = Math.max(0.5, REPULSE_TARGET_DISTANCE - initialDist);
			Vec3 safeFeet = resolveCollisionSafeDestination(level, victim, victim.position(), horizDir, pushDistance);

			victim.hurtServer(level, ds, REPULSE_DAMAGE);
			victim.resetFallDistance();
			victim.setDeltaMovement(horizDir.x * 0.45, 0.18, horizDir.z * 0.45);
			if (victim instanceof ServerPlayer vp) {
				vp.teleportTo(level, safeFeet.x, safeFeet.y, safeFeet.z, Set.<Relative>of(), vp.getYRot(), vp.getXRot(), false);
				vp.connection.send(new ClientboundSetEntityMotionPacket(vp));
			} else {
				victim.setPos(safeFeet.x, safeFeet.y, safeFeet.z);
			}
			HitstunManager.applyParalysis(victim, REPULSE_VICTIM_STUN_TICKS, nowTick);
			HitstunManager.updateParalysisPosition(victim, safeFeet);
		}

		// VFX multi-couches + son + ImpactFrame
		level.playSound(null, center.x, center.y, center.z, ModSounds.RED_EXPLOSION, SoundSource.PLAYERS, 1.65f, 1.05f);
		spawnRing(level, RED_RING_DUST, center, 1.6, 28);
		spawnRing(level, RED_RING_DUST, center, 3.2, 36);
		spawnRing(level, WHITE_FLASH_DUST, center, 4.6, 40);
		level.sendParticles(RED_RING_DUST, center.x, center.y, center.z, 80, 2.2, 0.8, 2.2, 0.35);
		level.sendParticles(RED_CORE_DUST, center.x, center.y, center.z, 36, 1.2, 0.6, 1.2, 0.25);
		level.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 24, 1.4, 0.5, 1.4, 0.28);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 26, 1.5, 0.7, 1.5, 0.35);
		sendImpactFrameNearby(level, center, 18.0, 0.85f, ImpactFramePayload.PHASE_BOOM);
	}

	private static boolean tickBlueGrasp(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		Entity targetEntity = cast.targetUuid != null ? level.getEntity(cast.targetUuid) : null;
		if (!(targetEntity instanceof LivingEntity victim) || !victim.isAlive() || victim.isRemoved()) {
			return true;
		}

		int phase;
		if (t < GRASP_PULL_START_TICK) {
			phase = t < 2 ? 0 : 1;
		} else if (t < GRASP_CATCH_TICK) {
			phase = 2; // Attraction
		} else if (t < GRASP_SLAM_TICK) {
			phase = 3; // Saisie
		} else if (t < GRASP_IMPACT_TICK + GRASP_HITSTOP_TICKS) {
			phase = 4; // Projection au sol + Hitstop
		} else {
			phase = 5; // Récupération
		}

		Vec3 look = caster.getLookAngle();
		Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
		horizLook = horizLook.lengthSqr() > 1.0e-5 ? horizLook.normalize() : new Vec3(0.0, 0.0, 1.0);

		Vec3 handPos = chestPos(caster).add(look.scale(0.85));
		Vec3 victimCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);

		if (t < GRASP_PULL_START_TICK) {
			level.sendParticles(BLUE_CORE_DUST, handPos.x, handPos.y, handPos.z, 4, 0.12, 0.12, 0.12, 0.02);
			emitLineParticles(level, BLUE_RING_DUST, victimCenter, handPos, 10);
		} else if (t >= GRASP_PULL_START_TICK && t < GRASP_CATCH_TICK) {
			// Attraction rapide collision-safe vers la distance de saisie (~1.6 blocs devant le lanceur)
			Vec3 desiredGrapple = resolveCollisionSafeDestination(level, victim, caster.position(), horizLook, 1.55);
			double progress = (t - GRASP_PULL_START_TICK + 1) / (double) (GRASP_CATCH_TICK - GRASP_PULL_START_TICK);
			Vec3 current = victim.position();
			Vec3 stepTarget = new Vec3(
				Mth.lerp(Math.min(1.0, 0.42 + progress * 0.35), current.x, desiredGrapple.x),
				Mth.lerp(Math.min(1.0, 0.42 + progress * 0.35), current.y, desiredGrapple.y + 0.25),
				Mth.lerp(Math.min(1.0, 0.42 + progress * 0.35), current.z, desiredGrapple.z)
			);
			Vec3 safeNext = resolveDirectStep(level, victim, current, stepTarget);
			moveEntityImmediate(level, victim, safeNext);
			HitstunManager.updateParalysisPosition(victim, safeNext);

			emitLineParticles(level, BLUE_RING_DUST, safeNext.add(0.0, victim.getBbHeight() * 0.5, 0.0), handPos, 12);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, safeNext.x, safeNext.y + 0.8, safeNext.z, 4, 0.3, 0.4, 0.3, 0.12);
		} else if (t >= GRASP_CATCH_TICK && t < GRASP_SLAM_TICK) {
			// Saisie & alignement avec l'animation du lanceur
			Vec3 grapplePos = resolveCollisionSafeDestination(level, victim, caster.position(), horizLook, 1.45);
			Vec3 heldPos = grapplePos.add(0.0, 0.35, 0.0);
			if (hasClearance(level, victim, heldPos)) {
				moveEntityImmediate(level, victim, heldPos);
				HitstunManager.updateParalysisPosition(victim, heldPos);
			} else {
				moveEntityImmediate(level, victim, grapplePos);
				HitstunManager.updateParalysisPosition(victim, grapplePos);
			}
			if (t == GRASP_CATCH_TICK) {
				level.playSound(null, grapplePos.x, grapplePos.y + 1.0, grapplePos.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.8f);
			}
		} else if (t >= GRASP_SLAM_TICK && t < GRASP_IMPACT_TICK) {
			// Descente violente au sol
			Vec3 current = victim.position();
			Vec3 ground = findGroundBelow(level, victim, current, 3.2);
			cast.graspSlamGround = ground;
			double k = (t - GRASP_SLAM_TICK + 1) / (double) (GRASP_IMPACT_TICK - GRASP_SLAM_TICK);
			Vec3 slamStep = new Vec3(
				Mth.lerp(k, current.x, ground.x),
				Mth.lerp(k, current.y, ground.y),
				Mth.lerp(k, current.z, ground.z)
			);
			moveEntityImmediate(level, victim, slamStep);
			HitstunManager.updateParalysisPosition(victim, slamStep);
		} else if (t == GRASP_IMPACT_TICK) {
			Vec3 impactPos = cast.graspSlamGround.lengthSqr() > 1.0e-4 ? cast.graspSlamGround : victim.position();
			moveEntityImmediate(level, victim, impactPos);
			DamageSource ds = level.damageSources().indirectMagic(caster, caster);
			victim.hurtServer(level, ds, GRASP_SLAM_DAMAGE);

			long nowTick = level.getGameTime();
			// Hitstop exact de 0,3s (6 ticks) sur LES DEUX entités via timers serveur
			HitstunManager.applyParalysis(caster, GRASP_HITSTOP_TICKS, nowTick);
			HitstunManager.applyParalysis(victim, GRASP_HITSTOP_TICKS, nowTick);
			HitstunManager.updateParalysisPosition(victim, impactPos);

			level.playSound(null, impactPos.x, impactPos.y, impactPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.1f, 1.35f);
			spawnRing(level, BLUE_RING_DUST, impactPos.add(0.0, 0.18, 0.0), 1.6, 24);
			spawnRing(level, WHITE_FLASH_DUST, impactPos.add(0.0, 0.18, 0.0), 2.8, 28);
			BlockState belowState = level.getBlockState(victim.blockPosition().below());
			if (!belowState.isAir()) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, belowState), impactPos.x, impactPos.y + 0.15, impactPos.z, 26, 0.85, 0.15, 0.85, 0.18);
			}
			level.sendParticles(ParticleTypes.CLOUD, impactPos.x, impactPos.y + 0.2, impactPos.z, 16, 0.8, 0.15, 0.8, 0.22);
			sendImpactFrameNearby(level, impactPos, 18.0, 0.9f, ImpactFramePayload.PHASE_FULL);
		}

		float shake = (t == GRASP_IMPACT_TICK) ? 0.72f : 0.0f;
		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_BLUE_GRASP, phase, t, cast.totalTicks, victim.getId(), caster.position(), look, shake);
		}
		return t >= cast.totalTicks;
	}

	private static boolean tickInfinityFlash(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase = t < FLASH_PULL_START_TICK ? 0 : (t <= FLASH_PULL_END_TICK ? 1 : 2);

		if (t == 1) {
			cast.flashDest = resolveCollisionSafeDestination(level, caster, cast.originPos, cast.initialLook, FLASH_MAX_DISTANCE);
			Vec3 originCenter = chestPos(caster);
			spawnRing(level, BLUE_CORE_DUST, originCenter, 0.95, 16);
			level.sendParticles(BLUE_CORE_DUST, originCenter.x, originCenter.y, originCenter.z, 18, 0.35, 0.55, 0.35, 0.05);
			level.sendParticles(WHITE_FLASH_DUST, originCenter.x, originCenter.y, originCenter.z, 12, 0.25, 0.45, 0.25, 0.04);
		} else if (t >= FLASH_PULL_START_TICK && t <= FLASH_PULL_END_TICK) {
			int stepIdx = Math.min(FLASH_PULL_CURVE.length - 1, t - FLASH_PULL_START_TICK);
			Vec3 prevPos = caster.position();
			Vec3 desired = cast.originPos.lerp(cast.flashDest, FLASH_PULL_CURVE[stepIdx]);
			Vec3 safeStep = resolveDirectStep(level, caster, prevPos, desired);

			caster.stopRiding();
			moveEntityImmediate(level, caster, safeStep);

			Vec3 prevCenter = prevPos.add(0.0, caster.getBbHeight() * 0.5, 0.0);
			Vec3 stepCenter = safeStep.add(0.0, caster.getBbHeight() * 0.5, 0.0);
			emitLineParticles(level, BLUE_CORE_DUST, prevCenter, stepCenter, 10);
			emitLineParticles(level, WHITE_FLASH_DUST, prevCenter, stepCenter, 6);

			if (t == FLASH_PULL_START_TICK) {
				cast.lastPhase = 1;
				broadcastAnim(caster, SKILL_INFINITY_FLASH, 1, t, cast.totalTicks, -1, cast.originPos, cast.initialLook, 0.08f);
				return false;
			}
			if (t == FLASH_PULL_END_TICK) {
				level.playSound(null, safeStep.x, safeStep.y + 1.0, safeStep.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 0.85f, 1.55f);
				spawnRing(level, BLUE_CORE_DUST, stepCenter, 1.35, 22);
				spawnRing(level, WHITE_FLASH_DUST, stepCenter, 0.95, 16);
				broadcastAnim(caster, SKILL_INFINITY_FLASH, 1, t, cast.totalTicks, -1, cast.originPos, cast.initialLook, 0.22f);
				cast.lastPhase = 1;
				return false;
			}
		}

		if (phase != cast.lastPhase) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_INFINITY_FLASH, phase, t, cast.totalTicks, -1, cast.originPos, cast.initialLook, 0.0f);
		}
		return t >= cast.totalTicks;
	}

	private static boolean tickRedDetonation(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase = t < 3 ? 0 : (t < DETONATION_LAUNCH_TICK ? 1 : (t < 9 ? 2 : 3));

		if (t < DETONATION_LAUNCH_TICK) {
			Vec3 look = caster.getLookAngle();
			Vec3 hand = chestPos(caster).add(look.scale(0.85));
			level.sendParticles(RED_CORE_DUST, hand.x, hand.y, hand.z, 3, 0.1, 0.1, 0.1, 0.02);
		}

		if (t == DETONATION_LAUNCH_TICK) {
			Vec3 look = caster.getLookAngle();
			Vec3 spawnPos = caster.getEyePosition().add(look.scale(1.05)).subtract(0.0, 0.2, 0.0);
			RedOrbEntity redOrb = new RedOrbEntity(ModEntityTypes.RED_ORB, level);
			redOrb.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
			redOrb.launchDetonation(caster, look);
			level.addFreshEntity(redOrb);
			level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.RED_LAUNCH, SoundSource.PLAYERS, 1.15f, 1.1f);
		}

		float shake = (t == DETONATION_LAUNCH_TICK) ? 0.25f : 0.0f;
		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_RED_DETONATION, phase, t, cast.totalTicks, -1, caster.position(), caster.getLookAngle(), shake);
		}
		return t >= cast.totalTicks;
	}

	private static boolean tickBlueSingularity(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase = t < 4 ? 0 : (t < SINGULARITY_LAUNCH_TICK ? 1 : 2);

		if (t < SINGULARITY_LAUNCH_TICK) {
			Vec3 look = caster.getLookAngle();
			Vec3 hand = chestPos(caster).add(look.scale(1.1));
			level.sendParticles(BLUE_RING_DUST, hand.x, hand.y, hand.z, 6, 0.35, 0.35, 0.35, 0.03);
		}

		if (t == SINGULARITY_LAUNCH_TICK) {
			Vec3 look = caster.getLookAngle();
			Vec3 spawnPos = caster.getEyePosition().add(look.scale(1.4)).subtract(0.0, 0.2, 0.0);
			BlueOrbEntity blueOrb = new BlueOrbEntity(ModEntityTypes.BLUE_ORB, level);
			blueOrb.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
			blueOrb.launchSingularityPulse(caster, look);
			level.addFreshEntity(blueOrb);
			level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 1.3f, 0.85f);
		}

		float shake = (t == SINGULARITY_LAUNCH_TICK) ? 0.3f : 0.0f;
		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_BLUE_SINGULARITY, phase, t, cast.totalTicks, -1, caster.position(), caster.getLookAngle(), shake);
		}
		return t >= cast.totalTicks;
	}

	private static boolean tickCrimsonOrbit(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase = t < 4 ? 0 : (t < ORBIT_RELEASE_TICK ? 1 : 2);

		if (t < ORBIT_RELEASE_TICK) {
			Vec3 above = caster.position().add(0.0, caster.getBbHeight() + 0.9, 0.0);
			level.sendParticles(RED_RING_DUST, above.x, above.y, above.z, 8, 0.45, 0.45, 0.45, 0.04);
		}

		if (t == ORBIT_RELEASE_TICK) {
			RedOrbEntity crimsonOrbit = new RedOrbEntity(ModEntityTypes.RED_ORB, level);
			crimsonOrbit.startCrimsonOrbit(caster);
			level.addFreshEntity(crimsonOrbit);
			caster.sendOverlayMessage(Component.translatable("hud.jjkcraft.crimson_orbit_active"));
		}

		float shake = (t == ORBIT_RELEASE_TICK) ? 0.35f : 0.0f;
		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_CRIMSON_ORBIT, phase, t, cast.totalTicks, -1, caster.position(), caster.getLookAngle(), shake);
		}
		return t >= cast.totalTicks;
	}

	private static boolean tickHollowPurple(ServerPlayer caster, ServerLevel level, ActiveCast cast, int t) {
		int phase;
		if (t <= 6) {
			phase = 0; // Invocation Blue
		} else if (t <= 12) {
			phase = 1; // Invocation Red
		} else if (t <= 20) {
			phase = 2; // Rapprochement
		} else if (t <= 26) {
			phase = 3; // Fusion & création Hollow Purple
		} else if (t < PURPLE_LAUNCH_TICK) {
			phase = 4; // Pause de 1 seconde (20 ticks) entre création de l'orbe et lancement
		} else if (t <= 52) {
			phase = 5; // Lancement
		} else {
			phase = 6; // Contrecoup (40 ticks = 2.0s)
		}

		Vec3 look = caster.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(look.y) < 0.92 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		Vec3 right = look.cross(worldUp).normalize();
		Vec3 center = caster.getEyePosition().add(look.scale(1.85)).subtract(0.0, 0.15, 0.0);

		if (t == 7) {
			level.playSound(null, center.x, center.y, center.z, ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 1.0f, 0.95f);
		} else if (t == 13) {
			level.playSound(null, center.x, center.y, center.z, ModSounds.HOLLOW_PURPLE_CONVERGE, SoundSource.PLAYERS, 1.25f, 1.0f);
		} else if (t == 21) {
			level.playSound(null, center.x, center.y, center.z, ModSounds.HOLLOW_PURPLE_EMERGE, SoundSource.PLAYERS, 1.35f, 1.0f);
			sendImpactFrameNearby(level, center, 28.0, 0.75f, ImpactFramePayload.PHASE_PURPLE_FREEZE);
		} else if (t == 27) {
			level.playSound(null, center.x, center.y, center.z, ModSounds.HOLLOW_PURPLE_READY_LOOP, SoundSource.PLAYERS, 1.15f, 1.0f);
		} else if (t == PURPLE_LAUNCH_TICK - 3) {
			level.playSound(null, center.x, center.y, center.z, ModSounds.HOLLOW_PURPLE_FREEZE, SoundSource.PLAYERS, 1.25f, 1.0f);
		}

		if (t <= 12) {
			Vec3 leftHand = center.subtract(right.scale(1.55));
			level.sendParticles(BLUE_RING_DUST, leftHand.x, leftHand.y, leftHand.z, 8, 0.42, 0.42, 0.42, 0.03);
			if (t >= 7) {
				Vec3 rightHand = center.add(right.scale(1.55));
				level.sendParticles(RED_RING_DUST, rightHand.x, rightHand.y, rightHand.z, 8, 0.42, 0.42, 0.42, 0.03);
			}
		} else if (t <= 26) {
			double sep = Math.max(0.0, 1.55 * (1.0 - (t - 12) / 14.0));
			Vec3 leftOrb = center.subtract(right.scale(sep));
			Vec3 rightOrb = center.add(right.scale(sep));
			level.sendParticles(BLUE_RING_DUST, leftOrb.x, leftOrb.y, leftOrb.z, 7, 0.40, 0.40, 0.40, 0.05);
			level.sendParticles(RED_RING_DUST, rightOrb.x, rightOrb.y, rightOrb.z, 7, 0.40, 0.40, 0.40, 0.05);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 8, 0.55, 0.55, 0.55, 0.14);
		} else if (t < PURPLE_LAUNCH_TICK) {
			level.sendParticles(PURPLE_FUSION_DUST, center.x, center.y, center.z, 10, 0.72, 0.72, 0.72, 0.07);
			level.sendParticles(WHITE_FLASH_DUST, center.x, center.y, center.z, 4, 0.40, 0.40, 0.40, 0.04);
		}

		float shake = 0.0f;
		if (t == 21) {
			shake = 0.4f;
		} else if (t == PURPLE_LAUNCH_TICK) {
			HollowPurpleEntity purple = new HollowPurpleEntity(ModEntityTypes.HOLLOW_PURPLE, level);
			purple.launchDirectPurple(caster, look);
			level.addFreshEntity(purple);

			level.playSound(null, center.x, center.y, center.z, ModSounds.HOLLOW_PURPLE_LAUNCH, SoundSource.PLAYERS, 2.0f, 1.0f);
			sendImpactFrameNearby(level, center, 44.0, 1.0f, ImpactFramePayload.PHASE_PURPLE_BOOM);
			shake = 1.0f;
		} else if (t == 52) {
			// Contrecoup de 2 secondes exactes (40 ticks)
			long nowTick = level.getGameTime();
			HitstunManager.applyParalysis(caster, PURPLE_RECOIL_TICKS, nowTick);
		}

		if (phase != cast.lastPhase || shake > 0.0f) {
			cast.lastPhase = phase;
			broadcastAnim(caster, SKILL_HOLLOW_PURPLE, phase, t, cast.totalTicks, -1, caster.position(), look, shake);
		}
		return t >= cast.totalTicks;
	}

	@Nullable
	private static LivingEntity findGraspTarget(ServerPlayer caster) {
		return findGraspTarget(caster, GRASP_MAX_RANGE);
	}

	@Nullable
	public static LivingEntity findGraspTarget(ServerPlayer caster, double maxRange) {
		ServerLevel level = caster.level();
		Vec3 eye = caster.getEyePosition();
		Vec3 look = caster.getLookAngle().normalize();
		AABB box = new AABB(eye, eye.add(look.scale(maxRange))).inflate(2.5);

		List<LivingEntity> candidates = level.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> e != caster && e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
		);

		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity candidate : candidates) {
			Vec3 targetCenter = candidate.position().add(0.0, candidate.getBbHeight() * 0.5, 0.0);
			Vec3 toTarget = targetCenter.subtract(eye);
			double dist = toTarget.length();
			if (dist > maxRange || dist < 0.1) {
				continue;
			}
			Vec3 dir = toTarget.scale(1.0 / dist);
			double dot = look.dot(dir);
			if (dot < GRASP_MIN_AIM_DOT) {
				continue;
			}

			// Vérifie la ligne de vue sans mur opaque entre le lanceur et la cible
			BlockHitResult wallHit = level.clip(new ClipContext(eye, targetCenter, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
			if (wallHit.getType() == HitResult.Type.BLOCK
				&& wallHit.getLocation().distanceToSqr(eye) < toTarget.lengthSqr() - 0.5) {
				continue;
			}

			// Privilégie fortement l'alignement au centre du réticule, puis la distance
			double angularPenalty = (1.0 - dot) * 45.0;
			double distBonus = candidate.getBoundingBox().inflate(0.35).clip(eye, eye.add(look.scale(maxRange))).isPresent() ? -3.0 : 0.0;
			double score = angularPenalty + dist * 0.35 + distBonus;
			if (score < bestScore) {
				bestScore = score;
				best = candidate;
			}
		}
		return best;
	}

	public static Vec3 resolveCollisionSafeDestination(ServerLevel level, Entity entity, Vec3 startFeet, Vec3 dir, double maxDistance) {
		Vec3 normDir = dir.lengthSqr() > 1.0e-5 ? dir.normalize() : new Vec3(0.0, 0.0, 1.0);
		Vec3 eyeStart = startFeet.add(0.0, entity.getBbHeight() * 0.5, 0.0);
		Vec3 eyeEnd = eyeStart.add(normDir.scale(maxDistance));
		BlockHitResult hit = level.clip(new ClipContext(eyeStart, eyeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));

		double safeDist = maxDistance;
		if (hit.getType() == HitResult.Type.BLOCK) {
			safeDist = Math.max(0.0, eyeStart.distanceTo(hit.getLocation()) - (entity.getBbWidth() * 0.55 + 0.15));
		}

		for (double d = safeDist; d >= 0.0; d -= 0.25) {
			Vec3 candidate = startFeet.add(normDir.scale(d));
			if (hasClearance(level, entity, candidate)) {
				return candidate;
			}
			Vec3 stepUp = candidate.add(0.0, 1.0, 0.0);
			if (hasClearance(level, entity, stepUp)) {
				return stepUp;
			}
		}
		return startFeet;
	}

	private static Vec3 resolveDirectStep(ServerLevel level, Entity entity, Vec3 fromFeet, Vec3 toFeet) {
		Vec3 delta = toFeet.subtract(fromFeet);
		double len = delta.length();
		if (len < 1.0e-4) {
			return fromFeet;
		}
		return resolveCollisionSafeDestination(level, entity, fromFeet, delta.scale(1.0 / len), len);
	}

	private static Vec3 findGroundBelow(ServerLevel level, Entity entity, Vec3 fromFeet, double maxDrop) {
		Vec3 downEnd = fromFeet.subtract(0.0, maxDrop, 0.0);
		BlockHitResult hit = level.clip(new ClipContext(fromFeet.add(0.0, 0.2, 0.0), downEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 ground = new Vec3(fromFeet.x, hit.getLocation().y + 0.02, fromFeet.z);
			if (hasClearance(level, entity, ground)) {
				return ground;
			}
		}
		return hasClearance(level, entity, downEnd) ? downEnd : fromFeet;
	}

	private static boolean hasClearance(ServerLevel level, Entity entity, Vec3 feetPos) {
		double hw = entity.getBbWidth() * 0.45;
		double h = entity.getBbHeight();
		AABB box = new AABB(
			feetPos.x - hw, feetPos.y + 0.02, feetPos.z - hw,
			feetPos.x + hw, feetPos.y + h, feetPos.z + hw
		);
		return feetPos.y >= level.getMinY() + 0.5 && level.noCollision(entity, box);
	}

	private static void moveEntityImmediate(ServerLevel level, Entity entity, Vec3 feetPos) {
		entity.resetFallDistance();
		entity.setDeltaMovement(Vec3.ZERO);
		if (entity instanceof ServerPlayer sp) {
			sp.teleportTo(level, feetPos.x, feetPos.y, feetPos.z, Set.<Relative>of(), sp.getYRot(), sp.getXRot(), false);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
		} else {
			entity.setPos(feetPos.x, feetPos.y, feetPos.z);
		}
	}

	private static Vec3 chestPos(Entity e) {
		return e.position().add(0.0, e.getBbHeight() * 0.58, 0.0);
	}

	private static void spawnRing(ServerLevel level, DustParticleOptions dust, Vec3 center, double radius, int points) {
		for (int i = 0; i < points; i++) {
			double ang = (Math.PI * 2.0 * i) / points;
			double px = center.x + Math.cos(ang) * radius;
			double pz = center.z + Math.sin(ang) * radius;
			level.sendParticles(dust, px, center.y, pz, 1, 0.04, 0.04, 0.04, 0.01);
		}
	}

	private static void emitLineParticles(ServerLevel level, DustParticleOptions dust, Vec3 from, Vec3 to, int steps) {
		for (int i = 0; i <= steps; i++) {
			double k = i / (double) Math.max(1, steps);
			Vec3 p = from.lerp(to, k);
			level.sendParticles(dust, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.01);
		}
	}

	private static void sendImpactFrameNearby(ServerLevel level, Vec3 center, double radius, float intensity, byte phase) {
		for (ServerPlayer p : level.players()) {
			double d = p.position().distanceTo(center);
			if (d <= radius) {
				float scaled = (float) Math.max(0.25, intensity * (1.0 - d / (radius * 1.35)));
				ServerPlayNetworking.send(p, new ImpactFramePayload(scaled, phase));
			}
		}
	}

	private static void broadcastAnim(
		ServerPlayer caster,
		int skillId,
		int phase,
		int ageTicks,
		int totalTicks,
		int targetEntityId,
		Vec3 origin,
		Vec3 dir,
		float shakeStrength
	) {
		GojoSkillAnimPayload payload = new GojoSkillAnimPayload(
			caster.getId(),
			skillId,
			phase,
			ageTicks,
			totalTicks,
			targetEntityId,
			origin.x, origin.y, origin.z,
			dir.x, dir.y, dir.z,
			shakeStrength
		);
		ServerPlayNetworking.send(caster, payload);
		for (ServerPlayer watcher : PlayerLookup.tracking(caster)) {
			if (watcher != caster) {
				ServerPlayNetworking.send(watcher, payload);
			}
		}
	}

	private static void broadcastClear(ServerPlayer caster) {
		broadcastAnim(caster, 0, 0, 0, 0, -1, caster.position(), caster.getLookAngle(), 0.0f);
	}

	public static void stopForPlayer(ServerPlayer player) {
		if (player != null && ACTIVE_CASTS.remove(player.getUUID()) != null) {
			broadcastClear(player);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : List.copyOf(ACTIVE_CASTS.keySet())) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) {
				broadcastClear(p);
			}
		}
		ACTIVE_CASTS.clear();
	}

	public static void clearAll() {
		ACTIVE_CASTS.clear();
	}
}
