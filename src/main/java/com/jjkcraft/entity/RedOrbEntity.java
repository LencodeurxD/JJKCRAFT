package com.jjkcraft.entity;

import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class RedOrbEntity extends Entity implements SpellOrb {
	public static final int FREEZE_HOLD_TICKS = 3;
	public static final int EXPLOSION_ANIM_TICKS = 16;
	public static final int DASH_BURST_TICKS = 8;
	public static final double DASH_HORIZ_SPEED = 2.25;
	public static final double DASH_MIN_LIFT = 0.58;

	// Constantes Sort 4 (clic gauche) : monte à ~10 blocs puis repousse tout sur 20 blocs pendant 5s
	public static final int GIANT_PHASE_RISING = 0;
	public static final int GIANT_PHASE_ACTIVE = 1;
	public static final int GIANT_PHASE_CLOSING = 2;
	public static final int GIANT_RISE_TICKS = 16;
	public static final int GIANT_ACTIVE_TICKS = 100; // 5.0 secondes une fois en place
	public static final int GIANT_CLOSE_TICKS = 10;
	public static final double GIANT_RISE_HEIGHT = 10.0;
	public static final double GIANT_REPULSION_RADIUS = 20.0;
	public static final float GIANT_DAMAGE_PER_HIT = 2.5f; // 2.5f / 10 ticks = 5.0 dégâts/s
	private static final int GIANT_INITIAL_CLEAR_BLOCKS = 140;
	private static final int GIANT_TOTAL_CLEAR_PER_TICK = 110;
	private static final int GIANT_VISUAL_BLOCKS_PER_TICK = 18;
	private static final int GIANT_MAX_FALLING_BLOCKS = 75;

	private static final double MAX_AIM_RANGE = 42.0;
	private static final double REPULSION_RADIUS = 7.0;
	private static final double BLOCK_PROPEL_RADIUS = 3.8;
	private static final int MAX_PROPELLED_BLOCKS = 16;
	private static final double IMPACT_FRAME_RADIUS = 22.0;

	private static final EntityDataAccessor<Boolean> DATA_SPELL_MODE =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_FREEZING =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_FREEZE_TICKS =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_EXPLODED =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_EXPLOSION_TICKS =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_DASH_BURST =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_GIANT_RED =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE_TICKS =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions RED_TRAIL_DUST = new DustParticleOptions(0xFF2848, 1.15f);
	private static final DustParticleOptions RED_SHOCK_DUST = new DustParticleOptions(0xFF1E3C, 1.95f);
	private static final DustParticleOptions RED_CORE_DUST = new DustParticleOptions(0xFF708A, 2.25f);

	private BlockPos placedLightPos;
	@Nullable
	private UUID ownerUuid;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 startPos = Vec3.ZERO;
	private Vec3 controlPos = Vec3.ZERO;
	private Vec3 targetPos = Vec3.ZERO;
	private Vec3 giantStartPos = Vec3.ZERO;
	private Vec3 giantApexPos = Vec3.ZERO;
	private int flightTicks = 0;
	private int totalFlightTicks = 12;
	private int giantPhaseTicks = 0;
	private int giantActiveTotalTicks = 0;
	private final List<BlockPos> giantBlockQueue = new ArrayList<>();
	private final Map<UUID, Vec3> giantPropelledVelocities = new HashMap<>();

	public RedOrbEntity(EntityType<? extends RedOrbEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SPELL_MODE, false);
		builder.define(DATA_FREEZING, false);
		builder.define(DATA_FREEZE_TICKS, 0);
		builder.define(DATA_EXPLODED, false);
		builder.define(DATA_EXPLOSION_TICKS, 0);
		builder.define(DATA_DASH_BURST, false);
		builder.define(DATA_GIANT_RED, false);
		builder.define(DATA_GIANT_PHASE, GIANT_PHASE_RISING);
		builder.define(DATA_GIANT_PHASE_TICKS, 0);
	}

	public void launchInfinieBall(ServerPlayer owner, Vec3 lookDirection, int curveSign) {
		this.ownerUuid = owner.getUUID();
		Vec3 dir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		ServerLevel serverLevel = owner.level();

		// 1. Calcule le point d'atterrissage exact là où le joueur vise (arrondi à 42 blocs max)
		Vec3 rayStart = owner.getEyePosition();
		Vec3 rayEnd = rayStart.add(dir.scale(MAX_AIM_RANGE));
		BlockHitResult aimBlock = serverLevel.clip(
			new ClipContext(rayStart, rayEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)
		);
		Vec3 blockTarget = (aimBlock.getType() == HitResult.Type.BLOCK) ? aimBlock.getLocation() : rayEnd;
		Entity aimedEntity = findAimedLivingEntity(serverLevel, rayStart, blockTarget, owner);

		Vec3 resolvedTarget;
		if (aimedEntity != null) {
			resolvedTarget = aimedEntity.position().add(0.0, aimedEntity.getBbHeight() * 0.5, 0.0);
		} else if (aimBlock.getType() == HitResult.Type.BLOCK) {
			resolvedTarget = aimBlock.getLocation().subtract(dir.scale(0.12));
		} else {
			resolvedTarget = rayEnd;
		}

		this.startPos = this.position();
		this.targetPos = resolvedTarget;
		Vec3 delta = this.targetPos.subtract(this.startPos);
		double dist = delta.length();
		this.forwardDir = dist > 1.0e-4 ? delta.scale(1.0 / dist) : dir;

		// 2. Choisit une courbe quadratique optimale sans obstacle jusqu'au point visé
		this.controlPos = chooseOptimalControlPoint(serverLevel, owner, this.startPos, this.targetPos, curveSign);
		this.totalFlightTicks = Mth.clamp((int) Math.round(dist / 0.95), 4, 34);
		this.flightTicks = 0;

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_FREEZING, false);
		this.entityData.set(DATA_FREEZE_TICKS, 0);
		this.entityData.set(DATA_EXPLODED, false);
		this.entityData.set(DATA_EXPLOSION_TICKS, 0);
		this.entityData.set(DATA_DASH_BURST, false);
	}

	/**
	 * Sort 3 (clic gauche) : évoque une orbe rouge derrière le joueur (côté opposé au regard)
	 * et le propulse dans les airs sur ~20 blocs dans la direction où il regarde.
	 */
	public void launchPropulsionBurst(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		Vec3 dir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		Vec3 playerCenter = owner.position().add(0.0, owner.getBbHeight() * 0.5, 0.0);
		Vec3 orbPos = playerCenter.subtract(dir.scale(1.05));

		this.setPos(orbPos.x, orbPos.y - 0.35, orbPos.z);
		this.forwardDir = dir;
		this.startPos = orbPos;
		this.controlPos = orbPos;
		this.targetPos = orbPos;

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_FREEZING, false);
		this.entityData.set(DATA_FREEZE_TICKS, 0);
		this.entityData.set(DATA_EXPLODED, true);
		this.entityData.set(DATA_EXPLOSION_TICKS, 0);
		this.entityData.set(DATA_DASH_BURST, true);

		// Calibré pour ~20 blocs dans les airs avec la traînée Minecraft (0.91 horiz / -0.08 gravité)
		double vx = dir.x * DASH_HORIZ_SPEED;
		double vz = dir.z * DASH_HORIZ_SPEED;
		double vy = Mth.clamp(dir.y * 2.15 + DASH_MIN_LIFT, DASH_MIN_LIFT, 2.15);
		owner.setDeltaMovement(vx, vy, vz);
		owner.resetFallDistance();
		owner.connection.send(new ClientboundSetEntityMotionPacket(owner));

		if (owner.level() instanceof ServerLevel serverLevel) {
			spawnRedShockRing(serverLevel, orbPos.x, orbPos.y, orbPos.z, 1.05);
			serverLevel.sendParticles(RED_SHOCK_DUST, orbPos.x, orbPos.y, orbPos.z, 26, 0.45, 0.45, 0.45, 0.14);
			serverLevel.sendParticles(RED_CORE_DUST, orbPos.x, orbPos.y, orbPos.z, 14, 0.25, 0.25, 0.25, 0.08);
		}
	}

	/**
	 * Sort 4 (clic gauche) : immense sphère rouge (3.5x3.5) qui monte ~10 blocs dans les airs,
	 * puis repousse absolument tout (blocs + entités) dans un rayon de 20 blocs pendant 5 secondes (5 dmg/s).
	 */
	public void startGiantRepulsion(ServerPlayer owner) {
		this.ownerUuid = owner.getUUID();
		ServerLevel serverLevel = owner.level();
		Vec3 look = owner.getLookAngle();
		Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
		if (horizLook.lengthSqr() < 1.0e-5) {
			horizLook = new Vec3(0.0, 0.0, 1.0);
		} else {
			horizLook = horizLook.normalize();
		}

		Vec3 start = owner.position().add(horizLook.scale(2.2)).add(0.0, 1.6, 0.0);
		Vec3 desiredApex = start.add(0.0, GIANT_RISE_HEIGHT, 0.0);
		BlockHitResult ceilingHit = serverLevel.clip(
			new ClipContext(start, desiredApex.add(0.0, 1.8, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)
		);
		Vec3 apex = desiredApex;
		if (ceilingHit.getType() == HitResult.Type.BLOCK) {
			apex = new Vec3(
				desiredApex.x,
				Math.max(start.y + 1.5, ceilingHit.getLocation().y - 1.85),
				desiredApex.z
			);
		}

		this.giantStartPos = start;
		this.giantApexPos = apex;
		this.giantPhaseTicks = 0;
		this.giantActiveTotalTicks = 0;
		this.giantBlockQueue.clear();
		this.giantPropelledVelocities.clear();
		this.forwardDir = new Vec3(0.0, 1.0, 0.0);

		this.setPos(start.x, start.y, start.z);
		this.setDeltaMovement(Vec3.ZERO);

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_FREEZING, false);
		this.entityData.set(DATA_FREEZE_TICKS, 0);
		this.entityData.set(DATA_EXPLODED, false);
		this.entityData.set(DATA_EXPLOSION_TICKS, 0);
		this.entityData.set(DATA_DASH_BURST, false);
		this.entityData.set(DATA_GIANT_RED, true);
		this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_RISING);
		this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);

		serverLevel.playSound(null, start.x, start.y, start.z, ModSounds.RED_LAUNCH, SoundSource.PLAYERS, 1.6f, 0.62f);
		serverLevel.sendParticles(ParticleTypes.CLOUD, start.x, start.y, start.z, 28, 0.9, 0.5, 0.9, 0.16);
	}

	private static Vec3 chooseOptimalControlPoint(
		ServerLevel serverLevel,
		Entity contextEntity,
		Vec3 start,
		Vec3 target,
		int preferredSign
	) {
		Vec3 mid = start.add(target).scale(0.5);
		Vec3 delta = target.subtract(start);
		double dist = delta.length();
		if (dist < 1.2) {
			return mid;
		}

		Vec3 forward = delta.scale(1.0 / dist);
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		if (right.lengthSqr() < 1.0e-5) {
			right = new Vec3(1.0, 0.0, 0.0);
		} else {
			right = right.normalize();
		}
		Vec3 up = right.cross(forward);
		if (up.y < 0.0) {
			up = up.scale(-1.0);
		}
		up = up.lengthSqr() > 1.0e-5 ? up.normalize() : new Vec3(0.0, 1.0, 0.0);

		double sign = preferredSign >= 0 ? 1.0 : -1.0;
		double latMag = Mth.clamp(dist * 0.28, 0.75, 5.2);
		double liftMag = Mth.clamp(dist * 0.11, 0.25, 2.0);

		Vec3[] candidateOffsets = new Vec3[] {
			right.scale(sign * latMag).add(up.scale(liftMag)),
			right.scale(-sign * latMag).add(up.scale(liftMag)),
			right.scale(sign * latMag * 0.55).add(up.scale(liftMag * 1.9)),
			right.scale(-sign * latMag * 0.55).add(up.scale(liftMag * 1.9)),
			up.scale(latMag * 0.85),
			right.scale(sign * latMag * 0.30),
			right.scale(-sign * latMag * 0.30),
			Vec3.ZERO
		};

		Vec3 bestControl = mid;
		double bestClearFraction = -1.0;

		for (Vec3 offset : candidateOffsets) {
			Vec3 candidate = mid.add(offset);
			double clearFraction = measureBezierClearFraction(serverLevel, contextEntity, start, candidate, target);
			if (clearFraction >= 0.999) {
				return candidate;
			}
			if (clearFraction > bestClearFraction) {
				bestClearFraction = clearFraction;
				bestControl = candidate;
			}
		}

		return bestControl;
	}

	private static double measureBezierClearFraction(
		ServerLevel serverLevel,
		Entity contextEntity,
		Vec3 p0,
		Vec3 p1,
		Vec3 p2
	) {
		final int samples = 12;
		final double uStart = 0.05;
		final double uEnd = 0.94;
		Vec3 prev = evalBezier(p0, p1, p2, uStart);

		for (int i = 1; i <= samples; i++) {
			double u = Mth.lerp(i / (double) samples, uStart, uEnd);
			Vec3 next = evalBezier(p0, p1, p2, u);
			BlockHitResult hit = serverLevel.clip(
				new ClipContext(prev, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, contextEntity)
			);
			if (hit.getType() == HitResult.Type.BLOCK) {
				return (i - 1) / (double) samples;
			}
			prev = next;
		}
		return 1.0;
	}

	private static Vec3 evalBezier(Vec3 p0, Vec3 p1, Vec3 p2, double u) {
		double inv = 1.0 - u;
		return p0.scale(inv * inv)
			.add(p1.scale(2.0 * inv * u))
			.add(p2.scale(u * u));
	}

	@Nullable
	private static Entity findAimedLivingEntity(ServerLevel serverLevel, Vec3 from, Vec3 to, Entity owner) {
		AABB sweepBox = new AABB(from, to).inflate(0.5);
		List<Entity> candidates = serverLevel.getEntities(
			owner,
			sweepBox,
			e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator()
		);

		Entity closest = null;
		double bestDistSq = Double.MAX_VALUE;
		for (Entity candidate : candidates) {
			AABB box = candidate.getBoundingBox().inflate(0.3);
			Optional<Vec3> hit = box.clip(from, to);
			if (hit.isPresent()) {
				double dSq = from.distanceToSqr(hit.get());
				if (dSq < bestDistSq) {
					bestDistSq = dSq;
					closest = candidate;
				}
			}
		}
		return closest;
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	@Override
	public boolean isSpellMode() {
		return this.entityData.get(DATA_SPELL_MODE);
	}

	public boolean isFreezing() {
		return this.entityData.get(DATA_FREEZING);
	}

	public int getFreezeTicks() {
		return this.entityData.get(DATA_FREEZE_TICKS);
	}

	public boolean isExploded() {
		return this.entityData.get(DATA_EXPLODED);
	}

	public int getExplosionTicks() {
		return this.entityData.get(DATA_EXPLOSION_TICKS);
	}

	public boolean isDashBurst() {
		return this.entityData.get(DATA_DASH_BURST);
	}

	public boolean isGiantRed() {
		return this.entityData.get(DATA_GIANT_RED);
	}

	public int getGiantPhase() {
		return this.entityData.get(DATA_GIANT_PHASE);
	}

	public int getGiantPhaseTicks() {
		return this.entityData.get(DATA_GIANT_PHASE_TICKS);
	}

	@Override
	public void tick() {
		super.tick();

		if (!this.isSpellMode()) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.level() instanceof ServerLevel serverLevel) {
				updateEmittedLight(serverLevel);
			}
			return;
		}

		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}

		// Suivi des orbes en vol : retirées proprement si le joueur quitte la partie
		OrbSafety.track(this);

		if (this.isGiantRed()) {
			tickGiantRepulsion(serverLevel);
			return;
		}

		// Phase Ka -> Mini-Freeze : l'orbe se comprime sur place et gèle les entités avant le BOOM
		if (this.isFreezing()) {
			int freezeTicks = this.getFreezeTicks() + 1;
			this.entityData.set(DATA_FREEZE_TICKS, freezeTicks);
			this.setDeltaMovement(Vec3.ZERO);

			Vec3 impactCenter = new Vec3(this.getX(), this.getY() + 0.35, this.getZ());
			suspendEntitiesInHitstop(serverLevel, impactCenter);

			if (freezeTicks >= FREEZE_HOLD_TICKS) {
				this.entityData.set(DATA_FREEZING, false);
				detonateRepulsion(serverLevel);
			}
			return;
		}

		if (this.isExploded()) {
			int expTicks = this.getExplosionTicks() + 1;
			this.entityData.set(DATA_EXPLOSION_TICKS, expTicks);
			this.setDeltaMovement(Vec3.ZERO);

			if (this.isDashBurst()) {
				if (expTicks <= 4) {
					spawnRedShockRing(serverLevel, this.getX(), this.getY() + 0.35, this.getZ(), 0.75 + expTicks * 0.42);
				}
				if (expTicks >= DASH_BURST_TICKS) {
					this.discard();
				}
				return;
			}

			if (expTicks <= 7) {
				double ringRadius = 0.8 + expTicks * 0.68;
				spawnRedShockRing(serverLevel, this.getX(), this.getY() + 0.35, this.getZ(), ringRadius);
				serverLevel.sendParticles(
					RED_SHOCK_DUST,
					this.getX(),
					this.getY() + 0.35,
					this.getZ(),
					10,
					ringRadius * 0.45,
					0.35,
					ringRadius * 0.45,
					0.12
				);
			}

			if (expTicks >= EXPLOSION_ANIM_TICKS) {
				this.discard();
			}
			return;
		}

		// Suit la courbe de Bézier quadratique sans bloc jusqu'au point d'atterrissage visé
		this.flightTicks++;
		double u = Math.min(1.0, this.flightTicks / (double) Math.max(1, this.totalFlightTicks));
		Vec3 oldPos = this.position();
		Vec3 nextPos = evalBezier(this.startPos, this.controlPos, this.targetPos, u);
		Vec3 step = nextPos.subtract(oldPos);

		if (u > 0.25 && u < 0.96) {
			Entity hitEntity = findHitLivingEntity(serverLevel, oldPos, nextPos);
			if (hitEntity != null) {
				Vec3 impactPos = hitEntity.position().add(0.0, hitEntity.getBbHeight() * 0.45, 0.0);
				this.setPos(impactPos.x, impactPos.y, impactPos.z);
				beginKaFreeze(serverLevel);
				return;
			}
		}

		this.setDeltaMovement(step);
		this.setPos(nextPos.x, nextPos.y, nextPos.z);

		serverLevel.sendParticles(
			RED_TRAIL_DUST,
			nextPos.x,
			nextPos.y + 0.35,
			nextPos.z,
			5,
			0.14,
			0.14,
			0.14,
			0.02
		);

		if (this.flightTicks >= this.totalFlightTicks) {
			this.setPos(this.targetPos.x, this.targetPos.y, this.targetPos.z);
			beginKaFreeze(serverLevel);
		}
	}

	private void tickGiantRepulsion(ServerLevel serverLevel) {
		this.giantPhaseTicks++;
		this.entityData.set(DATA_GIANT_PHASE_TICKS, this.giantPhaseTicks);

		int phase = this.getGiantPhase();
		Entity ownerEntity = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		ServerPlayer owner = (ownerEntity instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) ? sp : null;

		if (phase == GIANT_PHASE_RISING) {
			double t = Math.min(1.0, this.giantPhaseTicks / (double) GIANT_RISE_TICKS);
			double inv = 1.0 - t;
			double ease = 1.0 - inv * inv * inv;
			Vec3 nextPos = new Vec3(
				Mth.lerp(ease, this.giantStartPos.x, this.giantApexPos.x),
				Mth.lerp(ease, this.giantStartPos.y, this.giantApexPos.y),
				Mth.lerp(ease, this.giantStartPos.z, this.giantApexPos.z)
			);
			this.setDeltaMovement(nextPos.subtract(this.position()));
			this.setPos(nextPos.x, nextPos.y, nextPos.z);

			serverLevel.sendParticles(RED_SHOCK_DUST, nextPos.x, nextPos.y, nextPos.z, 18, 1.35, 1.35, 1.35, 0.08);
			serverLevel.sendParticles(ParticleTypes.CLOUD, nextPos.x, nextPos.y - 0.8, nextPos.z, 10, 0.85, 0.4, 0.85, 0.14);

			if (this.giantPhaseTicks >= GIANT_RISE_TICKS) {
				this.setPos(this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z);
				this.setDeltaMovement(Vec3.ZERO);
				this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_ACTIVE);
				this.giantPhaseTicks = 0;
				this.giantActiveTotalTicks = 0;
				this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);

				serverLevel.playSound(null, this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z, ModSounds.RED_EXPLOSION, SoundSource.PLAYERS, 2.4f, 0.72f);
				spawnRedShockRing(serverLevel, this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z, 3.2);
				spawnRedShockRing(serverLevel, this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z, 6.4);
				serverLevel.sendParticles(ParticleTypes.CLOUD, this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z, 54, 3.2, 2.2, 3.2, 0.55);
				serverLevel.sendParticles(ParticleTypes.FIREWORK, this.giantApexPos.x, this.giantApexPos.y, this.giantApexPos.z, 36, 2.5, 2.0, 2.5, 0.55);
			}
			return;
		}

		if (phase == GIANT_PHASE_CLOSING) {
			this.setDeltaMovement(Vec3.ZERO);
			maintainPropelledBlocks(serverLevel, this.giantApexPos);
			serverLevel.sendParticles(RED_SHOCK_DUST, this.getX(), this.getY(), this.getZ(), 16, 1.2, 1.2, 1.2, 0.08);
			if (this.giantPhaseTicks >= GIANT_CLOSE_TICKS) {
				this.discard();
			}
			return;
		}

		// Phase ACTIVE (5 secondes = 100 ticks à sa place en hauteur)
		this.setDeltaMovement(Vec3.ZERO);
		this.giantActiveTotalTicks++;
		Vec3 center = this.giantApexPos;

		// 1. Repousse toutes les entités dans un rayon de 20 blocs + 5 dégâts d'écrasement/s
		repelAndCrushEntitiesInGiantRadius(serverLevel, center);

		// 2. Pousse tous les blocs dans un rayon de 20 blocs (sauf zone 3x3 du joueur)
		pushBlocksInGiantRadius(serverLevel, center, owner);

		// 3. Effets de vent massifs pour montrer la puissance
		spawnGiantWindEffects(serverLevel, center, this.giantActiveTotalTicks);

		if (this.giantActiveTotalTicks % 18 == 1) {
			serverLevel.playSound(null, center.x, center.y, center.z, ModSounds.RED_LAUNCH, SoundSource.PLAYERS, 1.65f, 0.54f);
		}

		if (this.giantActiveTotalTicks >= GIANT_ACTIVE_TICKS) {
			this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_CLOSING);
			this.giantPhaseTicks = 0;
			this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
			serverLevel.playSound(null, center.x, center.y, center.z, ModSounds.RED_EXPLOSION, SoundSource.PLAYERS, 1.4f, 0.85f);
		}
	}

	private void repelAndCrushEntitiesInGiantRadius(ServerLevel serverLevel, Vec3 center) {
		AABB area = new AABB(
			center.x - GIANT_REPULSION_RADIUS, center.y - GIANT_REPULSION_RADIUS, center.z - GIANT_REPULSION_RADIUS,
			center.x + GIANT_REPULSION_RADIUS, center.y + GIANT_REPULSION_RADIUS, center.z + GIANT_REPULSION_RADIUS
		);

		List<Entity> targets = serverLevel.getEntities(
			this,
			area,
			e -> e != this
				&& !(e instanceof RedOrbEntity)
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof FallingBlockEntity)
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		Entity attacker = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		DamageSource crushSource = serverLevel.damageSources().indirectMagic(this, attacker);
		boolean applyDamageTick = (this.giantActiveTotalTicks % 10 == 1);

		for (Entity target : targets) {
			Vec3 tCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 away = tCenter.subtract(center);
			double horizDist = Math.hypot(away.x, away.z);
			if (horizDist > GIANT_REPULSION_RADIUS || Math.abs(away.y) > GIANT_REPULSION_RADIUS) {
				continue;
			}

			Vec3 dir = away.lengthSqr() > 1.0e-4 ? away.normalize() : new Vec3(1.0, -0.25, 0.0).normalize();
			double falloff = Math.max(0.45, 1.0 - (horizDist / (GIANT_REPULSION_RADIUS + 2.0)));
			double pushPower = 1.55 * falloff;
			double verticalPush = dir.y * pushPower - 0.16; // Pression vers l'extérieur et écrasement au sol

			target.setDeltaMovement(
				target.getDeltaMovement().scale(0.30).add(dir.x * pushPower, verticalPush, dir.z * pushPower)
			);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}

			if (applyDamageTick && target instanceof LivingEntity living && living.isAlive()) {
				living.hurtServer(serverLevel, crushSource, GIANT_DAMAGE_PER_HIT);
			}
		}
	}

	private void pushBlocksInGiantRadius(ServerLevel serverLevel, Vec3 center, @Nullable ServerPlayer owner) {
		maintainPropelledBlocks(serverLevel, center);

		if (this.giantBlockQueue.isEmpty()) {
			rebuildGiantBlockQueue(serverLevel, center, owner);
		}
		if (this.giantBlockQueue.isEmpty()) {
			return;
		}

		AABB activeBox = new AABB(
			center.x - (GIANT_REPULSION_RADIUS + 2.0),
			center.y - 16.0,
			center.z - (GIANT_REPULSION_RADIUS + 2.0),
			center.x + (GIANT_REPULSION_RADIUS + 2.0),
			center.y + 10.0,
			center.z + (GIANT_REPULSION_RADIUS + 2.0)
		);
		List<FallingBlockEntity> existing = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, activeBox);
		int visualSlotsLeft = Math.max(0, GIANT_MAX_FALLING_BLOCKS - existing.size());
		int clearBudget = this.giantActiveTotalTicks == 1 ? GIANT_INITIAL_CLEAR_BLOCKS : GIANT_TOTAL_CLEAR_PER_TICK;
		int visualBudget = Math.min(GIANT_VISUAL_BLOCKS_PER_TICK, visualSlotsLeft);

		RandomSource rng = serverLevel.getRandom();
		int totalCleared = 0;
		int visualSpawned = 0;

		while (!this.giantBlockQueue.isEmpty() && totalCleared < clearBudget) {
			BlockPos bp = this.giantBlockQueue.remove(this.giantBlockQueue.size() - 1);
			if (owner != null && BlueOrbEntity.isInsideCasterSafeBox(owner, bp)) {
				continue;
			}
			BlockState state = serverLevel.getBlockState(bp);
			if (!isGiantPropelableBlock(serverLevel, bp, state)) {
				continue;
			}

			Vec3 away = Vec3.atCenterOf(bp).subtract(center);
			double horizDist = Math.hypot(away.x, away.z);
			Vec3 horiz;
			if (horizDist < 0.85) {
				double angle = rng.nextDouble() * Math.PI * 2.0;
				horiz = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			} else {
				horiz = new Vec3(
					away.x + (rng.nextDouble() - 0.5) * 0.45,
					0.0,
					away.z + (rng.nextDouble() - 0.5) * 0.45
				).normalize();
			}

			// Environ 1 bloc sur 4 devient un vrai bloc 3D propulsé (max 75 en vol pour éviter la surcharge) ;
			// les autres sont soufflés en débris/vent pour que la vague traverse toute la zone sans ralentir.
			boolean spawnVisualEntity = visualSpawned < visualBudget && (totalCleared % 4 == 0);
			if (spawnVisualEntity) {
				boolean airAbove = serverLevel.getBlockState(bp.relative(Direction.UP)).isAir();
				FallingBlockEntity fb = FallingBlockEntity.fall(serverLevel, bp, state);
				fb.dropItem = false;
				fb.setNoGravity(false);
				fb.noPhysics = true;
				double spawnY = airAbove ? bp.getY() + 0.85 : bp.getY() + 0.35;
				fb.setPos(bp.getX() + 0.5, spawnY, bp.getZ() + 0.5);

				double radialBoost = 0.92 + 0.34 * Math.min(1.0, horizDist / GIANT_REPULSION_RADIUS);
				double power = (1.60 + rng.nextDouble() * 1.10) * radialBoost;
				// Angle bas et tendu vers l'extérieur (encore plus bas pour les couches élevées)
				boolean highLayer = bp.getY() >= center.y - 5.0;
				double lift = highLayer
					? (0.06 + rng.nextDouble() * 0.22)
					: (0.30 + rng.nextDouble() * 0.34);

				Vec3 launchVel = new Vec3(horiz.x * power, lift, horiz.z * power);
				fb.setDeltaMovement(launchVel);
				this.giantPropelledVelocities.put(fb.getUUID(), launchVel);
				visualSpawned++;
			} else {
				serverLevel.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				if ((totalCleared & 3) == 0) {
					serverLevel.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, state),
						bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
						2, 0.25, 0.25, 0.25, 0.16
					);
					serverLevel.sendParticles(
						ParticleTypes.CLOUD,
						bp.getX() + 0.5, bp.getY() + 0.6, bp.getZ() + 0.5,
						0, horiz.x * 1.45, 0.22, horiz.z * 1.45, 1.0
					);
				}
			}
			totalCleared++;
		}
	}

	private void maintainPropelledBlocks(ServerLevel serverLevel, Vec3 center) {
		if (this.giantPropelledVelocities.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Vec3>> it = this.giantPropelledVelocities.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Vec3> entry = it.next();
			Entity entity = serverLevel.getEntity(entry.getKey());
			if (!(entity instanceof FallingBlockEntity fb) || !fb.isAlive() || fb.isRemoved()) {
				it.remove();
				continue;
			}
			if (fb.tickCount <= 10) {
				fb.noPhysics = true;
				// Au tick 1 (après que le client ait reçu AddEntity), on force la synchronisation de la vélocité diagonale
				if (fb.tickCount <= 2) {
					Vec3 launchVel = entry.getValue();
					fb.setDeltaMovement(launchVel);
					ClientboundSetEntityMotionPacket motionPacket = new ClientboundSetEntityMotionPacket(fb);
					for (ServerPlayer player : serverLevel.players()) {
						if (player.position().distanceToSqr(center) <= 4096.0) {
							player.connection.send(motionPacket);
						}
					}
				}
				continue;
			}
			fb.noPhysics = false;
			double horizDist = Math.hypot(fb.getX() - center.x, fb.getZ() - center.z);
			if (horizDist >= GIANT_REPULSION_RADIUS - 1.5) {
				it.remove();
			} else if (fb.onGround() || fb.getDeltaMovement().lengthSqr() < 0.08 || fb.tickCount > 26) {
				serverLevel.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, fb.getBlockState()),
					fb.getX(), fb.getY() + 0.35, fb.getZ(),
					4, 0.25, 0.25, 0.25, 0.14
				);
				fb.discard();
				it.remove();
			}
		}
	}

	private void releasePropelledBlocks(ServerLevel serverLevel) {
		if (this.giantPropelledVelocities.isEmpty()) {
			return;
		}
		for (UUID id : this.giantPropelledVelocities.keySet()) {
			Entity entity = serverLevel.getEntity(id);
			if (entity instanceof FallingBlockEntity fb && !fb.isRemoved()) {
				fb.noPhysics = false;
			}
		}
		this.giantPropelledVelocities.clear();
	}

	private void rebuildGiantBlockQueue(ServerLevel serverLevel, Vec3 center, @Nullable ServerPlayer owner) {
		this.giantBlockQueue.clear();
		BlockPos centerPos = BlockPos.containing(center);
		int rCeil = (int) Math.ceil(GIANT_REPULSION_RADIUS);
		double rSqMax = GIANT_REPULSION_RADIUS * GIANT_REPULSION_RADIUS;
		int minDy = -15;
		int maxDy = 7;

		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dz = -rCeil; dz <= rCeil; dz++) {
				if (dx * dx + dz * dz > rSqMax) {
					continue;
				}
				for (int dy = maxDy; dy >= minDy; dy--) {
					BlockPos bp = centerPos.offset(dx, dy, dz);
					if (owner != null && BlueOrbEntity.isInsideCasterSafeBox(owner, bp)) {
						continue;
					}
					BlockState state = serverLevel.getBlockState(bp);
					if (isGiantPropelableBlock(serverLevel, bp, state)) {
						this.giantBlockQueue.add(bp);
					}
				}
			}
		}

		// Trie pour dépiler du centre vers l'extérieur (onde radiale)
		this.giantBlockQueue.sort(Comparator.comparingDouble((BlockPos bp) -> {
			double dx = (bp.getX() + 0.5) - center.x;
			double dz = (bp.getZ() + 0.5) - center.z;
			return -(dx * dx + dz * dz - bp.getY() * 0.45);
		}));
	}

	private void spawnGiantWindEffects(ServerLevel serverLevel, Vec3 center, int activeTicks) {
		RandomSource rng = serverLevel.getRandom();

		// Rafales de vent radiales massives visibles sur 20 blocs
		for (int i = 0; i < 32; i++) {
			double angle = rng.nextDouble() * Math.PI * 2.0;
			double elev = (rng.nextDouble() - 0.58) * 1.15;
			double vx = Math.cos(angle) * (1.45 + rng.nextDouble() * 1.15);
			double vy = elev * 0.65;
			double vz = Math.sin(angle) * (1.45 + rng.nextDouble() * 1.15);
			serverLevel.sendParticles(
				ParticleTypes.CLOUD,
				center.x + Math.cos(angle) * 2.4,
				center.y + elev * 2.2,
				center.z + Math.sin(angle) * 2.4,
				0,
				vx, vy, vz,
				1.0
			);
		}

		// Éclats et poussière cramoisie haute vitesse
		serverLevel.sendParticles(RED_SHOCK_DUST, center.x, center.y, center.z, 34, 4.6, 3.2, 4.6, 0.34);
		serverLevel.sendParticles(RED_CORE_DUST, center.x, center.y, center.z, 18, 2.6, 2.4, 2.6, 0.22);

		// Anneaux d'onde de choc émis régulièrement jusqu'au bord de la zone de 20 blocs
		if (activeTicks % 3 == 0) {
			double ringRadius = 3.5 + ((activeTicks * 1.65) % 16.5);
			spawnRedShockRing(serverLevel, center.x, center.y, center.z, ringRadius);
			serverLevel.sendParticles(ParticleTypes.FIREWORK, center.x, center.y, center.z, 12, 3.2, 2.4, 3.2, 0.56);
		}
	}

	private static boolean isGiantPropelableBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT)
			|| state.is(Blocks.BEDROCK)
			|| state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(serverLevel, pos);
		if (hardness < 0.0f || hardness > 45.0f) {
			return false;
		}
		for (Direction dir : Direction.values()) {
			if (serverLevel.getBlockState(pos.relative(dir)).isAir()) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private Entity findHitLivingEntity(ServerLevel serverLevel, Vec3 from, Vec3 to) {
		AABB sweepBox = new AABB(from, to).inflate(0.55);
		List<Entity> candidates = serverLevel.getEntities(
			this,
			sweepBox,
			e -> e instanceof LivingEntity
				&& e.isAlive()
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		Entity closest = null;
		double bestDistSq = Double.MAX_VALUE;
		for (Entity candidate : candidates) {
			AABB box = candidate.getBoundingBox().inflate(0.35);
			Optional<Vec3> hit = box.clip(from, to);
			if (hit.isPresent()) {
				double dSq = from.distanceToSqr(hit.get());
				if (dSq < bestDistSq) {
					bestDistSq = dSq;
					closest = candidate;
				}
			}
		}
		return closest;
	}

	/**
	 * Temps 1 ("KA!") + Mini-freeze avant l'explosion :
	 * comprime l'orbe, suspend les entités proches et envoie la phase KA au client.
	 */
	private void beginKaFreeze(ServerLevel serverLevel) {
		clearEmittedLight(serverLevel);
		this.entityData.set(DATA_FREEZING, true);
		this.entityData.set(DATA_FREEZE_TICKS, 0);
		this.setDeltaMovement(Vec3.ZERO);

		double cx = this.getX();
		double cy = this.getY() + 0.35;
		double cz = this.getZ();
		Vec3 impactCenter = new Vec3(cx, cy, cz);

		suspendEntitiesInHitstop(serverLevel, impactCenter);

		serverLevel.sendParticles(RED_CORE_DUST, cx, cy, cz, 14, 0.25, 0.25, 0.25, 0.02);

		sendImpactFrameToNearby(serverLevel, impactCenter, ImpactFramePayload.PHASE_KA);
	}

	private void suspendEntitiesInHitstop(ServerLevel serverLevel, Vec3 impactCenter) {
		AABB area = new AABB(
			impactCenter.x - REPULSION_RADIUS,
			impactCenter.y - REPULSION_RADIUS,
			impactCenter.z - REPULSION_RADIUS,
			impactCenter.x + REPULSION_RADIUS,
			impactCenter.y + REPULSION_RADIUS,
			impactCenter.z + REPULSION_RADIUS
		);
		List<Entity> targets = serverLevel.getEntities(
			this,
			area,
			e -> e != this
				&& !(e instanceof RedOrbEntity)
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof FallingBlockEntity)
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);
		for (Entity target : targets) {
			target.setDeltaMovement(Vec3.ZERO);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
		}
	}

	private void sendImpactFrameToNearby(ServerLevel serverLevel, Vec3 impactCenter, byte phase) {
		for (ServerPlayer player : serverLevel.players()) {
			double d = player.position().distanceTo(impactCenter);
			if (d <= IMPACT_FRAME_RADIUS) {
				double norm = Math.max(0.0, 1.0 - (d / IMPACT_FRAME_RADIUS));
				float intensity = (float) (0.30 + 0.70 * Math.pow(norm, 1.25));
				ServerPlayNetworking.send(player, new ImpactFramePayload(intensity, phase));
			}
		}
	}

	/**
	 * Temps 2 ("BOOM!") : libération de la répulsion, blocs projetés, onde de choc et Impact Frame final.
	 */
	private void detonateRepulsion(ServerLevel serverLevel) {
		clearEmittedLight(serverLevel);
		this.entityData.set(DATA_FREEZING, false);
		this.entityData.set(DATA_EXPLODED, true);
		this.entityData.set(DATA_EXPLOSION_TICKS, 0);
		this.setDeltaMovement(Vec3.ZERO);

		double cx = this.getX();
		double cy = this.getY() + 0.35;
		double cz = this.getZ();
		Vec3 impactCenter = new Vec3(cx, cy, cz);

		// 1. Propulse les blocs exposés autour de l'impact avec gravité activée
		launchNearbyBlocksWithGravity(serverLevel, impactCenter);

		// 2. Répulsion instantanée intense des entités (sans feu)
		AABB area = new AABB(
			cx - REPULSION_RADIUS,
			cy - REPULSION_RADIUS,
			cz - REPULSION_RADIUS,
			cx + REPULSION_RADIUS,
			cy + REPULSION_RADIUS,
			cz + REPULSION_RADIUS
		);

		List<Entity> targets = serverLevel.getEntities(
			this,
			area,
			e -> e != this
				&& !(e instanceof RedOrbEntity)
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof FallingBlockEntity)
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 away = targetCenter.subtract(impactCenter);
			double dist = away.length();
			if (dist > REPULSION_RADIUS) {
				continue;
			}

			Vec3 horiz = new Vec3(away.x, 0.0, away.z);
			if (horiz.lengthSqr() < 1.0e-5) {
				horiz = new Vec3(this.forwardDir.x, 0.0, this.forwardDir.z);
				if (horiz.lengthSqr() < 1.0e-5) {
					horiz = new Vec3(1.0, 0.0, 0.0);
				}
			}
			horiz = horiz.normalize();

			double falloff = Math.max(0.35, 1.0 - (dist / (REPULSION_RADIUS + 0.5)));
			double power = 2.75 * falloff;
			double lift = 0.72 * falloff + 0.22;

			target.setDeltaMovement(horiz.x * power, lift, horiz.z * power);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		serverLevel.playSound(null, cx, cy, cz, ModSounds.RED_EXPLOSION, SoundSource.PLAYERS, 2.0f, 1.0f);

		spawnRedShockRing(serverLevel, cx, cy, cz, 1.25);
		serverLevel.sendParticles(RED_SHOCK_DUST, cx, cy, cz, 48, 1.6, 1.3, 1.6, 0.16);
		serverLevel.sendParticles(RED_CORE_DUST, cx, cy, cz, 24, 0.75, 0.75, 0.75, 0.10);
		serverLevel.sendParticles(ParticleTypes.CLOUD, cx, cy, cz, 22, 0.9, 0.7, 0.9, 0.34);
		serverLevel.sendParticles(ParticleTypes.FIREWORK, cx, cy, cz, 20, 0.6, 0.6, 0.6, 0.42);

		// 3. Déclenche la phase BOOM de l'Impact Frame après le mini-freeze
		sendImpactFrameToNearby(serverLevel, impactCenter, ImpactFramePayload.PHASE_BOOM);
	}

	private void spawnRedShockRing(ServerLevel serverLevel, double cx, double cy, double cz, double radius) {
		Vec3 axis = this.forwardDir.lengthSqr() > 1.0e-5 ? this.forwardDir.normalize() : new Vec3(0.0, 0.0, 1.0);
		Vec3 ref = Math.abs(axis.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
		Vec3 u = axis.cross(ref).normalize();
		Vec3 v = axis.cross(u).normalize();

		final int points = 24;
		for (int i = 0; i < points; i++) {
			double angle = (i / (double) points) * Math.PI * 2.0;
			double cos = Math.cos(angle);
			double sin = Math.sin(angle);

			// Anneau perpendiculaire à la trajectoire (style onde de choc rouge)
			Vec3 p = u.scale(cos * radius).add(v.scale(sin * radius));
			DustParticleOptions dust = (i % 2 == 0) ? RED_SHOCK_DUST : RED_CORE_DUST;
			serverLevel.sendParticles(dust, cx + p.x, cy + p.y, cz + p.z, 1, 0.05, 0.05, 0.05, 0.01);

			// Anneau horizontal au niveau de l'impact
			serverLevel.sendParticles(RED_SHOCK_DUST, cx + cos * radius, cy, cz + sin * radius, 1, 0.05, 0.05, 0.05, 0.01);
		}
	}

	private void launchNearbyBlocksWithGravity(ServerLevel serverLevel, Vec3 impactCenter) {
		BlockPos centerPos = BlockPos.containing(impactCenter);
		int rCeil = (int) Math.ceil(BLOCK_PROPEL_RADIUS);
		double rSqMax = BLOCK_PROPEL_RADIUS * BLOCK_PROPEL_RADIUS;
		List<BlockPos> candidates = new ArrayList<>();

		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dy = -rCeil; dy <= rCeil; dy++) {
				for (int dz = -rCeil; dz <= rCeil; dz++) {
					if (dx * dx + dy * dy + dz * dz > rSqMax) {
						continue;
					}
					BlockPos bp = centerPos.offset(dx, dy, dz);
					BlockState state = serverLevel.getBlockState(bp);
					if (isPropelableBlock(serverLevel, bp, state)) {
						candidates.add(bp);
					}
				}
			}
		}

		RandomSource rng = serverLevel.getRandom();
		for (int i = candidates.size() - 1; i > 0; i--) {
			int j = rng.nextInt(i + 1);
			BlockPos tmp = candidates.get(i);
			candidates.set(i, candidates.get(j));
			candidates.set(j, tmp);
		}

		int limit = Math.min(MAX_PROPELLED_BLOCKS, candidates.size());
		for (int i = 0; i < limit; i++) {
			BlockPos bp = candidates.get(i);
			BlockState state = serverLevel.getBlockState(bp);
			if (!isPropelableBlock(serverLevel, bp, state)) {
				continue;
			}

			FallingBlockEntity fb = FallingBlockEntity.fall(serverLevel, bp, state);
			fb.dropItem = false;
			fb.setNoGravity(false);

			Vec3 away = Vec3.atCenterOf(bp).subtract(impactCenter);
			Vec3 horiz = new Vec3(
				away.x + (rng.nextDouble() - 0.5) * 0.45,
				0.0,
				away.z + (rng.nextDouble() - 0.5) * 0.45
			);
			if (horiz.lengthSqr() < 1.0e-5) {
				double angle = rng.nextDouble() * Math.PI * 2.0;
				horiz = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			} else {
				horiz = horiz.normalize();
			}

			double power = 0.72 + rng.nextDouble() * 0.85;
			double lift = 0.55 + rng.nextDouble() * 0.65;
			fb.setDeltaMovement(horiz.x * power, lift, horiz.z * power);
		}
	}

	private static boolean isPropelableBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT)
			|| state.is(Blocks.BEDROCK)
			|| state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(serverLevel, pos);
		if (hardness < 0.0f || hardness > 8.0f) {
			return false;
		}
		for (Direction dir : Direction.values()) {
			if (serverLevel.getBlockState(pos.relative(dir)).isAir()) {
				return true;
			}
		}
		return false;
	}

	private void updateEmittedLight(ServerLevel serverLevel) {
		BlockPos target = BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ());
		if (this.placedLightPos != null && !this.placedLightPos.equals(target)) {
			clearEmittedLight(serverLevel);
		}
		if (this.placedLightPos == null && serverLevel.getBlockState(target).isAir()) {
			serverLevel.setBlock(target, Blocks.LIGHT.defaultBlockState(), 3);
			this.placedLightPos = target;
		}
	}

	private void clearEmittedLight(ServerLevel serverLevel) {
		if (this.placedLightPos != null) {
			if (serverLevel.getBlockState(this.placedLightPos).is(Blocks.LIGHT)) {
				serverLevel.setBlock(this.placedLightPos, Blocks.AIR.defaultBlockState(), 3);
			}
			this.placedLightPos = null;
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		if (this.level() instanceof ServerLevel serverLevel) {
			clearEmittedLight(serverLevel);
			releasePropelledBlocks(serverLevel);
		}
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput valueInput) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput valueOutput) {
	}

	/**
	 * Une orbe de sort en vol n'est jamais écrite sur le disque : sinon, au rechargement du monde,
	 * elle reviendrait figée en l'air (son état de vol n'est pas sauvegardé).
	 */
	@Override
	public boolean shouldBeSaved() {
		return !this.isSpellMode() && super.shouldBeSaved();
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSqr) {
		return distanceSqr < 16384.0;
	}
}
