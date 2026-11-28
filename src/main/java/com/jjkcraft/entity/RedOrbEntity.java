package com.jjkcraft.entity;

import com.jjkcraft.network.ImpactFramePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import com.jjkcraft.sound.ModSounds;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class RedOrbEntity extends Entity implements SpellOrb {
	public static final int EXPLOSION_ANIM_TICKS = 16;
	private static final double MAX_AIM_RANGE = 42.0;
	private static final double REPULSION_RADIUS = 7.0;
	private static final double BLOCK_PROPEL_RADIUS = 3.8;
	private static final int MAX_PROPELLED_BLOCKS = 16;
	private static final double IMPACT_FRAME_RADIUS = 22.0;

	private static final EntityDataAccessor<Boolean> DATA_SPELL_MODE =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_EXPLODED =
		SynchedEntityData.defineId(RedOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_EXPLOSION_TICKS =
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
	private int flightTicks = 0;
	private int totalFlightTicks = 12;

	public RedOrbEntity(EntityType<? extends RedOrbEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SPELL_MODE, false);
		builder.define(DATA_EXPLODED, false);
		builder.define(DATA_EXPLOSION_TICKS, 0);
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
		this.entityData.set(DATA_EXPLODED, false);
		this.entityData.set(DATA_EXPLOSION_TICKS, 0);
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

	public boolean isExploded() {
		return this.entityData.get(DATA_EXPLODED);
	}

	public int getExplosionTicks() {
		return this.entityData.get(DATA_EXPLOSION_TICKS);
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

		if (this.isExploded()) {
			int expTicks = this.getExplosionTicks() + 1;
			this.entityData.set(DATA_EXPLOSION_TICKS, expTicks);
			this.setDeltaMovement(Vec3.ZERO);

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
				detonateRepulsion(serverLevel);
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
			detonateRepulsion(serverLevel);
		}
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

	private void detonateRepulsion(ServerLevel serverLevel) {
		clearEmittedLight(serverLevel);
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
		);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 away = targetCenter.subtract(impactCenter);
			double dist = away.length();
			if (dist > REPULSION_RADIUS) {
				continue;
			}

			boolean isOwner = this.ownerUuid != null && this.ownerUuid.equals(target.getUUID());
			Vec3 horiz = new Vec3(away.x, 0.0, away.z);
			if (horiz.lengthSqr() < 1.0e-5) {
				horiz = new Vec3(this.forwardDir.x, 0.0, this.forwardDir.z);
				if (horiz.lengthSqr() < 1.0e-5) {
					horiz = new Vec3(1.0, 0.0, 0.0);
				}
			}
			horiz = horiz.normalize();

			double falloff = Math.max(0.35, 1.0 - (dist / (REPULSION_RADIUS + 0.5)));
			double power = (isOwner ? 1.15 : 2.75) * falloff;
			double lift = (isOwner ? 0.38 : 0.72) * falloff + 0.22;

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

		// 3. Impact Frame plus intense à mesure qu'on est proche de l'explosion
		for (ServerPlayer player : serverLevel.players()) {
			double d = player.position().distanceTo(impactCenter);
			if (d <= IMPACT_FRAME_RADIUS) {
				double norm = Math.max(0.0, 1.0 - (d / IMPACT_FRAME_RADIUS));
				float intensity = (float) (0.30 + 0.70 * Math.pow(norm, 1.25));
				ServerPlayNetworking.send(player, new ImpactFramePayload(intensity));
			}
		}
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
