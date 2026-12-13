package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.EagleFeatherEntity;
import com.jjkcraft.entity.EagleVfxEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestionnaire serveur des 4 attaques d'Eagle :
 * - Z : Plume Écarlate rapide (perce les entités, 4 dmg, stop au bloc, coût Feather, 0 cooldown).
 * - X : Vortex Écarlate 4x4 pendant 2s (orbite ultra-rapide, traînées uniquement, 4 dmg/s).
 * - C : Serres Célestes (ruée 5 blocs + capture + ascension + écrasement 7 dmg).
 * - V : Piqué Foudroyant (20 blocs en 0.5s, 10 dmg sur tout le trajet).
 * Toutes les attaques préservent le vol [F] et empêchent le clipping dans les blocs.
 */
public final class EagleAttackManager {
	private static final class ActiveAction {
		int actionMode;
		int phase;
		int tick = 0;
		boolean wasFlying;
		Vec3 anchor;
		Vec3 direction;
		Vec3 prevPos;
		final Set<UUID> hitOrGrabbed = new LinkedHashSet<>();
	}

	private static final Map<UUID, ActiveAction> ACTIONS = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> SHOT_PARITY = new ConcurrentHashMap<>();

	private EagleAttackManager() {
	}

	public static boolean hasActiveAction(ServerPlayer player) {
		return player != null && ACTIONS.containsKey(player.getUUID());
	}

	/**
	 * [Z] Plume Écarlate : pas de cooldown, consomme la jauge Feather.
	 */
	public static void castFeatherShot(ServerPlayer player) {
		if (player == null || player.isSpectator() || PlayerCharacterManager.getCharacter(player) != JjkCharacter.EAGLE) {
			return;
		}
		if (!EagleFlightManager.consumeFeatherForShot(player, EagleMovementHelper.FEATHER_SHOT_COST)) {
			return;
		}

		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(look.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = look.cross(worldUp).normalize();

		int sign = SHOT_PARITY.merge(player.getUUID(), 1, (prev, unused) -> -prev);
		Vec3 eye = player.getEyePosition();
		Vec3 desiredSpawn = eye.add(look.scale(0.85)).add(right.scale(sign * 0.24)).subtract(0.0, 0.14, 0.0);

		BlockHitResult preWall = level.clip(new ClipContext(
			eye, desiredSpawn, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
		));
		Vec3 spawnPos = preWall.getType() == HitResult.Type.BLOCK
			? preWall.getLocation().subtract(look.scale(0.08))
			: desiredSpawn;

		EagleFeatherEntity feather = new EagleFeatherEntity(ModEntityTypes.EAGLE_FEATHER, level);
		feather.launch(player, spawnPos, look, sign * 0.35f);
		level.addFreshEntity(feather);

		level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.EAGLE_FEATHER_SHOT, SoundSource.PLAYERS, 0.85f, 0.94f + level.getRandom().nextFloat() * 0.14f);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, spawnPos.x, spawnPos.y, spawnPos.z, 3, 0.06, 0.06, 0.06, 0.08);
	}

	/**
	 * [X] Vortex Écarlate : orbite ultra-rapide dans 4x4 blocs (2s), traînées uniquement, 4 dmg/s.
	 */
	public static boolean castVortex(ServerPlayer player) {
		if (player == null || player.isSpectator() || hasActiveAction(player)) {
			return false;
		}
		ServerLevel level = player.level();
		boolean wasFlying = EagleFlightManager.suspendFlightForAction(player);

		Vec3 startPos = player.position();
		double liftY = player.onGround() ? EagleMovementHelper.computeSafeAscentY(level, player, 0.40) : 0.0;
		Vec3 center = startPos.add(0.0, liftY, 0.0);

		ActiveAction act = new ActiveAction();
		act.actionMode = EagleActionPayload.ACTION_VORTEX_X;
		act.phase = 0;
		act.tick = 0;
		act.wasFlying = wasFlying;
		act.anchor = center;
		act.direction = player.getLookAngle().normalize();
		act.prevPos = startPos;
		ACTIONS.put(player.getUUID(), act);

		player.setNoGravity(true);
		player.resetFallDistance();

		EagleVfxEntity vfx = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
		vfx.configure(player, EagleVfxEntity.MODE_VORTEX_X, center, act.direction, 1.0f);
		level.addFreshEntity(vfx);

		level.playSound(null, center.x, center.y, center.z, ModSounds.EAGLE_STORM_START, SoundSource.PLAYERS, 1.25f, 1.0f);
		level.playSound(null, center.x, center.y, center.z, ModSounds.EAGLE_STORM_WHIRL, SoundSource.PLAYERS, 0.75f, 1.0f);
		broadcastAction(player, EagleActionPayload.create(
			player.getId(),
			EagleActionPayload.ACTION_VORTEX_X,
			0,
			EagleMovementHelper.VORTEX_DURATION_TICKS,
			center,
			act.direction
		));
		return true;
	}

	/**
	 * [C] Serres Célestes : ruée 5 blocs + saisie des cibles + ascension + écrasement (7 dmg).
	 */
	public static boolean castClawSlam(ServerPlayer player) {
		if (player == null || player.isSpectator() || hasActiveAction(player)) {
			return false;
		}
		ServerLevel level = player.level();
		boolean wasFlying = EagleFlightManager.suspendFlightForAction(player);

		Vec3 look = player.getLookAngle();
		Vec3 fwdXZ = new Vec3(look.x, 0.0, look.z);
		if (fwdXZ.lengthSqr() < 1.0e-5) {
			float yawRad = (float) Math.toRadians(player.getYRot());
			fwdXZ = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		} else {
			fwdXZ = fwdXZ.normalize();
		}

		Vec3 pos = player.position();
		ActiveAction act = new ActiveAction();
		act.actionMode = EagleActionPayload.ACTION_CLAW_C;
		act.phase = EagleActionPayload.CLAW_PHASE_LUNGE;
		act.tick = 0;
		act.wasFlying = wasFlying;
		act.anchor = pos;
		act.direction = fwdXZ;
		act.prevPos = pos;
		ACTIONS.put(player.getUUID(), act);

		player.setNoGravity(true);
		player.resetFallDistance();

		EagleVfxEntity clawVfx = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
		clawVfx.configure(player, EagleVfxEntity.MODE_CLAW_SLASH, pos.add(0.0, 0.9, 0.0).add(fwdXZ.scale(1.2)), fwdXZ, 1.0f);
		level.addFreshEntity(clawVfx);

		level.playSound(null, pos.x, pos.y, pos.z, ModSounds.EAGLE_CLAW_LUNGE, SoundSource.PLAYERS, 1.1f, 1.0f);
		broadcastAction(player, EagleActionPayload.create(
			player.getId(),
			EagleActionPayload.ACTION_CLAW_C,
			EagleActionPayload.CLAW_PHASE_LUNGE,
			EagleMovementHelper.CLAW_LUNGE_TICKS,
			pos,
			fwdXZ
		));
		return true;
	}

	/**
	 * [V] Piqué Foudroyant : 20 blocs en 0.5 seconde, 10 dégâts sur tous les mobs rencontrés.
	 */
	public static boolean castSupersonicDash(ServerPlayer player) {
		if (player == null || player.isSpectator() || hasActiveAction(player)) {
			return false;
		}
		ServerLevel level = player.level();
		boolean wasFlying = EagleFlightManager.suspendFlightForAction(player);

		Vec3 dir = player.getLookAngle();
		dir = dir.lengthSqr() > 1.0e-6 ? dir.normalize() : new Vec3(0.0, 0.0, 1.0);
		Vec3 pos = player.position();

		ActiveAction act = new ActiveAction();
		act.actionMode = EagleActionPayload.ACTION_PIERCE_V;
		act.phase = 0;
		act.tick = 0;
		act.wasFlying = wasFlying;
		act.anchor = pos;
		act.direction = dir;
		act.prevPos = pos;
		ACTIONS.put(player.getUUID(), act);

		player.setNoGravity(true);
		player.resetFallDistance();

		EagleVfxEntity coneVfx = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
		coneVfx.configure(player, EagleVfxEntity.MODE_PIERCE_CONE, pos.add(0.0, 0.9, 0.0), dir, 1.0f);
		level.addFreshEntity(coneVfx);

		level.playSound(null, pos.x, pos.y, pos.z, ModSounds.EAGLE_DIVE_LAUNCH, SoundSource.PLAYERS, 1.3f, 1.0f);
		sendImpactFrameNearby(level, pos, 20.0, 0.72f, ImpactFramePayload.PHASE_BOOM);

		broadcastAction(player, EagleActionPayload.create(
			player.getId(),
			EagleActionPayload.ACTION_PIERCE_V,
			0,
			EagleMovementHelper.PIERCE_DURATION_TICKS,
			pos,
			dir
		));
		return true;
	}

	public static void tick(MinecraftServer server) {
		if (ACTIONS.isEmpty()) {
			return;
		}
		for (UUID id : List.copyOf(ACTIONS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null || !player.isAlive() || player.isSpectator()
					|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.EAGLE) {
				if (player != null) {
					stopForPlayer(player);
				} else {
					ACTIONS.remove(id);
				}
				continue;
			}
			ActiveAction act = ACTIONS.get(id);
			if (act == null) {
				continue;
			}

			switch (act.actionMode) {
				case EagleActionPayload.ACTION_VORTEX_X -> tickVortex(player, act);
				case EagleActionPayload.ACTION_CLAW_C -> tickClawSlam(player, act);
				case EagleActionPayload.ACTION_PIERCE_V -> tickSupersonicDash(player, act);
				default -> finishAction(player, act, 0);
			}
		}
	}

	private static void tickVortex(ServerPlayer player, ActiveAction act) {
		ServerLevel level = player.level();
		player.resetFallDistance();

		// Dégâts : 4.0 dégâts/seconde -> 2.0 dégâts toutes les 0.5 secondes (ticks 9, 19, 29, 39)
		if ((act.tick + 1) % 10 == 0) {
			AABB zone = new AABB(act.anchor, act.anchor).inflate(2.25, 2.35, 2.25);
			List<LivingEntity> victims = level.getEntitiesOfClass(
				LivingEntity.class,
				zone,
				e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(player.getUUID())
			);
			DamageSource source = level.damageSources().playerAttack(player);
			for (LivingEntity target : victims) {
				((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
				target.hurtServer(level, source, EagleMovementHelper.VORTEX_DAMAGE_PER_SEC * 0.5f);
				Vec3 hp = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
				EagleVfxEntity.spawnHit(level, player, hp);
				level.playSound(null, hp.x, hp.y, hp.z, ModSounds.EAGLE_STORM_TICK, SoundSource.PLAYERS, 0.7f, 0.92f + level.getRandom().nextFloat() * 0.16f);
			}
			if (act.tick == 29) {
				level.playSound(null, act.anchor.x, act.anchor.y, act.anchor.z, ModSounds.EAGLE_STORM_BURST, SoundSource.PLAYERS, 1.4f, 1.0f);
				sendImpactFrameNearby(level, act.anchor, 16.0, 0.50f, ImpactFramePayload.PHASE_BOOM);
			}
		}

		act.tick++;
		if (act.tick >= EagleMovementHelper.VORTEX_DURATION_TICKS) {
			// Replace proprement le joueur au centre sûr du vortex pour éviter tout mur/décalage
			player.setDeltaMovement(Vec3.ZERO);
			player.teleportTo(
				level,
				act.anchor.x,
				act.anchor.y,
				act.anchor.z,
				Set.<Relative>of(),
				player.getYRot(),
				player.getXRot(),
				false
			);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
			finishAction(player, act, 15);
		}
	}

	private static void tickClawSlam(ServerPlayer player, ActiveAction act) {
		ServerLevel level = player.level();
		player.resetFallDistance();
		Vec3 curPos = player.position();

		if (act.phase == EagleActionPayload.CLAW_PHASE_LUNGE) {
			// Phase 1 : ruée 5 blocs + capture de toutes les entités sur le trajet
			AABB grabSweep = new AABB(act.prevPos, curPos).inflate(1.65, 1.45, 1.65);
			List<LivingEntity> found = level.getEntitiesOfClass(
				LivingEntity.class,
				grabSweep,
				e -> e.isAlive()
					&& !e.isSpectator()
					&& !e.getUUID().equals(player.getUUID())
					&& !DomainExpansionManager.isCapturedVictim(e.getUUID())
			);
			for (LivingEntity victim : found) {
				if (act.hitOrGrabbed.size() < 8) {
					act.hitOrGrabbed.add(victim.getUUID());
				}
			}
			carryGrabbedVictims(level, player, curPos, act.direction, act.hitOrGrabbed);
			act.prevPos = curPos;
			act.tick++;

			if (act.tick >= EagleMovementHelper.CLAW_LUNGE_TICKS) {
				act.phase = EagleActionPayload.CLAW_PHASE_ASCENT;
				act.tick = 0;
				EagleVfxEntity ascentVfx = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
				ascentVfx.configure(player, EagleVfxEntity.MODE_CLAW_ASCENT, curPos, act.direction, 1.0f);
				level.addFreshEntity(ascentVfx);
				level.playSound(null, curPos.x, curPos.y, curPos.z, ModSounds.EAGLE_CLAW_ASCEND, SoundSource.PLAYERS, 1.0f, 1.0f);
				broadcastAction(player, EagleActionPayload.create(
					player.getId(),
					EagleActionPayload.ACTION_CLAW_C,
					EagleActionPayload.CLAW_PHASE_ASCENT,
					EagleMovementHelper.CLAW_ASCENT_TICKS,
					curPos,
					act.direction
				));
			}
			return;
		}

		if (act.phase == EagleActionPayload.CLAW_PHASE_ASCENT) {
			// Phase 2 : montée dans les airs avec les victimes capturées
			carryGrabbedVictims(level, player, curPos, act.direction, act.hitOrGrabbed);
			act.prevPos = curPos;
			act.tick++;

			boolean hitCeiling = EagleMovementHelper.computeSafeAscentY(level, player, EagleMovementHelper.CLAW_ASCENT_STEP_Y) < 0.20;
			if (act.tick >= EagleMovementHelper.CLAW_ASCENT_TICKS || hitCeiling) {
				act.phase = EagleActionPayload.CLAW_PHASE_SLAM;
				act.tick = 0;
				broadcastAction(player, EagleActionPayload.create(
					player.getId(),
					EagleActionPayload.ACTION_CLAW_C,
					EagleActionPayload.CLAW_PHASE_SLAM,
					EagleMovementHelper.CLAW_MAX_SLAM_TICKS,
					curPos,
					act.direction
				));
			}
			return;
		}

		// Phase 3 : écrasement au sol (ou plongeon max en altitude)
		carryGrabbedVictims(level, player, curPos, act.direction, act.hitOrGrabbed);
		act.prevPos = curPos;
		act.tick++;

		BlockHitResult groundCheck = level.clip(new ClipContext(
			curPos.add(0.0, 0.35, 0.0),
			curPos.add(0.0, -1.40, 0.0),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			player
		));
		boolean reachedFloor = player.onGround() || groundCheck.getType() == HitResult.Type.BLOCK;
		if (reachedFloor || act.tick >= EagleMovementHelper.CLAW_MAX_SLAM_TICKS) {
			Vec3 impactPos = groundCheck.getType() == HitResult.Type.BLOCK
				? new Vec3(curPos.x, groundCheck.getLocation().y + 0.12, curPos.z)
				: curPos;

			player.setDeltaMovement(0.0, act.wasFlying ? 0.36 : 0.08, 0.0);
			player.teleportTo(
				level,
				impactPos.x,
				impactPos.y,
				impactPos.z,
				Set.<Relative>of(),
				player.getYRot(),
				player.getXRot(),
				false
			);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));

			DamageSource source = level.damageSources().playerAttack(player);
			Set<UUID> damaged = new HashSet<>();
			int idx = 0;
			for (UUID vid : act.hitOrGrabbed) {
				Entity ent = level.getEntity(vid);
				if (!(ent instanceof LivingEntity victim) || !victim.isAlive()) {
					continue;
				}
				float ang = (float) (idx * Math.PI * 2.0 / Math.max(1, act.hitOrGrabbed.size()));
				idx++;
				Vec3 dropOffset = new Vec3(Mth.cos(ang) * 0.9, 0.12, Mth.sin(ang) * 0.9);
				Vec3 safeDrop = EagleMovementHelper.computeSafeCarryPos(level, player, impactPos.add(dropOffset));
				victim.teleportTo(safeDrop.x, safeDrop.y, safeDrop.z);
				victim.resetFallDistance();
				((EntityInvulnerabilityAccessor) victim).jjkcraft$setInvulnerableTime(0);
				victim.hurtServer(level, source, EagleMovementHelper.CLAW_SLAM_DAMAGE);
				victim.setDeltaMovement(Mth.cos(ang) * 0.55, 0.42, Mth.sin(ang) * 0.55);
				EagleVfxEntity.spawnHit(level, player, victim.position().add(0.0, victim.getBbHeight() * 0.55, 0.0));
				damaged.add(vid);
			}

			// Onde de choc autour de l'impact
			AABB shockBox = new AABB(impactPos, impactPos).inflate(2.8, 2.0, 2.8);
			for (LivingEntity nearby : level.getEntitiesOfClass(
				LivingEntity.class,
				shockBox,
				e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(player.getUUID())
			)) {
				if (!damaged.contains(nearby.getUUID())) {
					((EntityInvulnerabilityAccessor) nearby).jjkcraft$setInvulnerableTime(0);
					nearby.hurtServer(level, source, EagleMovementHelper.CLAW_SLAM_DAMAGE);
					Vec3 push = nearby.position().subtract(impactPos);
					Vec3 dir = new Vec3(push.x, 0.0, push.z);
					dir = dir.lengthSqr() > 1.0e-5 ? dir.normalize() : act.direction;
					nearby.setDeltaMovement(dir.x * 0.55, 0.38, dir.z * 0.55);
					EagleVfxEntity.spawnHit(level, player, nearby.position().add(0.0, nearby.getBbHeight() * 0.55, 0.0));
				}
			}

			EagleVfxEntity shockVfx = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
			shockVfx.configure(player, EagleVfxEntity.MODE_SLAM_SHOCK, impactPos, act.direction, 1.0f);
			level.addFreshEntity(shockVfx);
			level.playSound(null, impactPos.x, impactPos.y, impactPos.z, ModSounds.EAGLE_CLAW_SLAM, SoundSource.PLAYERS, 1.5f, 1.0f);
			sendImpactFrameNearby(level, impactPos, 22.0, 0.86f, ImpactFramePayload.PHASE_BOOM);

			finishAction(player, act, 22);
		}
	}

	private static void carryGrabbedVictims(
		ServerLevel level,
		ServerPlayer caster,
		Vec3 casterPos,
		Vec3 fwdXZ,
		Set<UUID> grabbedIds
	) {
		if (grabbedIds.isEmpty()) {
			return;
		}
		Vec3 right = new Vec3(-fwdXZ.z, 0.0, fwdXZ.x);
		int i = 0;
		for (UUID vid : grabbedIds) {
			Entity ent = level.getEntity(vid);
			if (!(ent instanceof LivingEntity victim) || !victim.isAlive()) {
				continue;
			}
			float spread = (i - (grabbedIds.size() - 1) * 0.5f) * 0.55f;
			i++;
			Vec3 desired = casterPos
				.add(fwdXZ.scale(1.25))
				.add(right.scale(spread))
				.add(0.0, -0.15, 0.0);
			Vec3 safe = EagleMovementHelper.computeSafeCarryPos(level, caster, desired);
			victim.teleportTo(safe.x, safe.y, safe.z);
			victim.setDeltaMovement(Vec3.ZERO);
			victim.resetFallDistance();
		}
	}

	private static void tickSupersonicDash(ServerPlayer player, ActiveAction act) {
		ServerLevel level = player.level();
		player.resetFallDistance();

		Vec3 curPos = player.position();
		Vec3 segStart = act.prevPos;
		Vec3 segEnd = curPos;
		if (segEnd.distanceToSqr(segStart) < 0.05) {
			segEnd = curPos.add(EagleMovementHelper.computeClippedStep(level, player, act.direction, EagleMovementHelper.PIERCE_STEP_PER_TICK));
		}

		// Dégâts (10.0) sur tous les mobs croisés le long du couloir de 20 blocs
		AABB sweepBox = new AABB(segStart, segEnd).inflate(1.65, 1.35, 1.65);
		List<LivingEntity> targets = level.getEntitiesOfClass(
			LivingEntity.class,
			sweepBox,
			e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(player.getUUID())
		);
		if (!targets.isEmpty()) {
			DamageSource source = level.damageSources().playerAttack(player);
			for (LivingEntity target : targets) {
				if (act.hitOrGrabbed.add(target.getUUID())) {
					((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
					target.hurtServer(level, source, EagleMovementHelper.PIERCE_DAMAGE);
					target.setDeltaMovement(act.direction.x * 0.45, 0.35, act.direction.z * 0.45);
					Vec3 hp = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
					EagleVfxEntity.spawnHit(level, player, hp);
					level.playSound(null, hp.x, hp.y, hp.z, ModSounds.EAGLE_DIVE_HIT, SoundSource.PLAYERS, 1.0f, 0.95f + level.getRandom().nextFloat() * 0.12f);
				}
			}
		}

		act.prevPos = curPos;
		act.tick++;

		if (act.tick >= EagleMovementHelper.PIERCE_DURATION_TICKS) {
			Vec3 settleVel = act.direction.scale(0.18);
			player.setDeltaMovement(settleVel);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
			level.playSound(null, curPos.x, curPos.y, curPos.z, ModSounds.EAGLE_DIVE_END, SoundSource.PLAYERS, 0.9f, 1.0f);
			finishAction(player, act, 24);
		}
	}

	private static void finishAction(ServerPlayer player, ActiveAction act, int fallGraceTicks) {
		ACTIONS.remove(player.getUUID());
		player.setNoGravity(false);
		player.resetFallDistance();
		broadcastAction(player, EagleActionPayload.clear(player.getId()));
		EagleFlightManager.resumeFlightAfterAction(player, act.wasFlying, fallGraceTicks);
	}

	public static void stopForPlayer(ServerPlayer player) {
		if (player == null) {
			return;
		}
		ActiveAction act = ACTIONS.remove(player.getUUID());
		if (act != null) {
			player.setNoGravity(false);
			player.resetFallDistance();
			broadcastAction(player, EagleActionPayload.clear(player.getId()));
			EagleFlightManager.resumeFlightAfterAction(player, false, 10);
		}
	}

	public static void forgetPlayer(UUID playerId) {
		ACTIONS.remove(playerId);
		SHOT_PARITY.remove(playerId);
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : List.copyOf(ACTIONS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		ACTIONS.clear();
		SHOT_PARITY.clear();
	}

	public static void clearAll() {
		ACTIONS.clear();
		SHOT_PARITY.clear();
	}

	private static void sendImpactFrameNearby(ServerLevel level, Vec3 center, double radius, float intensity, byte phase) {
		double maxDistSq = radius * radius;
		ImpactFramePayload payload = new ImpactFramePayload(intensity, phase);
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(center) <= maxDistSq) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	private static void broadcastAction(ServerPlayer subject, EagleActionPayload payload) {
		MinecraftServer server = subject.level().getServer();
		if (server == null) {
			return;
		}
		for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(recipient, payload);
		}
	}
}
