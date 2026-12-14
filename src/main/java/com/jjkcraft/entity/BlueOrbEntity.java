package com.jjkcraft.entity;

import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.sound.ModSounds;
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
import net.minecraft.world.entity.Relative;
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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BlueOrbEntity extends Entity implements SpellOrb {
	public static final int MAX_SPELL_LIFETIME_TICKS = 200;
	public static final int TELEPORT_DELAY_TICKS = 10;
	public static final double TELEPORT_MAX_RANGE = 50.0;

	// Configuration Attaque 5 — Blue: Singularity (touche 5)
	public static final double SINGULARITY_SUCTION_RADIUS = 7.0;
	public static final double SINGULARITY_TRAVEL_DISTANCE = 8.0;
	public static final int SINGULARITY_DURATION_TICKS = 20; // 1.0 seconde => 0.4 bloc/tick
	public static final double SINGULARITY_SPEED_PER_TICK = SINGULARITY_TRAVEL_DISTANCE / SINGULARITY_DURATION_TICKS;
	public static final float SINGULARITY_DAMAGE = GojoParameters.SINGULARITY_DAMAGE; // dégâts appliqués UNE SEULE FOIS par entité
	public static final int SINGULARITY_IMPLODE_TICKS = 4;

	public static final int GIANT_OPEN_TICKS = 10;
	public static final int GIANT_MAX_HOLD_TICKS = 100;
	public static final int GIANT_CLOSE_TICKS = 10;
	public static final double GIANT_CURSOR_DISTANCE = 4.6;
	public static final double GIANT_SUCTION_RADIUS = 8.5;
	public static final float GIANT_DAMAGE_PER_HIT = GojoParameters.ORB_GIANT_DAMAGE_PER_HIT;
	private static final int GIANT_VISUAL_BLOCKS_PER_TICK = 30;
	private static final int GIANT_TOTAL_BLOCKS_PER_TICK = 210;
	private static final int GIANT_MAX_FALLING_BLOCKS = 55;

	private static final int WALL_FINISH_GRACE_TICKS = 14;
	private static final double SPEED_PER_TICK = 0.10;
	private static final double PULL_SPEED_PER_TICK = 0.15;
	private static final double ENTITY_SUCTION_RADIUS = 6.0;
	private static final double BLOCK_SUCTION_RADIUS = 4.0;
	private static final double DAMAGE_RADIUS = 3.6;
	private static final int MAX_ACTIVE_FALLING_BLOCKS = 12;
	private static final int BLUE_LOOP_INTERVAL_TICKS = 40;
	private static final int BLUE_CLOSE_LEAD_TICKS = 23;

	public static final int GIANT_PHASE_OPENING = 0;
	public static final int GIANT_PHASE_ACTIVE = 1;
	public static final int GIANT_PHASE_CLOSING = 2;

	private static final EntityDataAccessor<Boolean> DATA_SPELL_MODE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_SPELL_AGE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_TELEPORT_MARKER =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_GIANT_MODE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE_TICKS =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_SINGULARITY_PULSE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SINGULARITY_IMPLODING =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_SINGULARITY_IMPLODE_TICKS =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions BLUE_VORTEX_DUST = new DustParticleOptions(0x38BDF8, 1.35f);
	private static final DustParticleOptions BLUE_MINI_DUST = new DustParticleOptions(0x7DD3FC, 0.9f);
	private static final DustParticleOptions BLUE_GIANT_DUST = new DustParticleOptions(0x0EA5E9, 2.25f);
	private static final DustParticleOptions WHITE_FLASH_DUST = new DustParticleOptions(0xFFFFFF, 1.6f);

	private BlockPos placedLightPos;
	@Nullable
	private UUID ownerUuid;
	private Vec3 moveDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 teleportDest = Vec3.ZERO;
	private int spellTicks = 0;
	private int giantPhaseTicks = 0;
	private int singularityImplodeTicks = 0;
	private int blockedTicks = 0;
	private boolean wallStopped = false;
	private boolean closingSoundPlayed = false;
	private final Set<UUID> pulledBlockIds = new HashSet<>();
	private final Set<UUID> singularityDamagedOnce = new HashSet<>();

	public BlueOrbEntity(EntityType<? extends BlueOrbEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SPELL_MODE, false);
		builder.define(DATA_SPELL_AGE, 0);
		builder.define(DATA_TELEPORT_MARKER, false);
		builder.define(DATA_GIANT_MODE, false);
		builder.define(DATA_GIANT_PHASE, GIANT_PHASE_OPENING);
		builder.define(DATA_GIANT_PHASE_TICKS, 0);
		builder.define(DATA_SINGULARITY_PULSE, false);
		builder.define(DATA_SINGULARITY_IMPLODING, false);
		builder.define(DATA_SINGULARITY_IMPLODE_TICKS, 0);
	}

	/**
	 * Attaque 5 — Blue: Singularity :
	 * Sphère bleue géante qui parcourt 8 blocs en 1 seconde (20 ticks), aspire les entités dans un rayon
	 * de 7 blocs sans traverser les murs, applique ses dégâts UNE SEULE FOIS par entité puis implose.
	 */
	public void launchSingularityPulse(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		this.moveDir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.spellTicks = 0;
		this.singularityImplodeTicks = 0;
		this.wallStopped = false;
		this.singularityDamagedOnce.clear();

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, false);
		this.entityData.set(DATA_GIANT_MODE, false);
		this.entityData.set(DATA_SINGULARITY_PULSE, true);
		this.entityData.set(DATA_SINGULARITY_IMPLODING, false);
		this.entityData.set(DATA_SINGULARITY_IMPLODE_TICKS, 0);
	}

	public void launchSlowBlue(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		this.moveDir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.spellTicks = 0;
		this.blockedTicks = 0;
		this.wallStopped = false;
		this.closingSoundPlayed = false;
		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, false);
		this.entityData.set(DATA_GIANT_MODE, false);
		this.entityData.set(DATA_SINGULARITY_PULSE, false);
	}

	public void launchTeleportMarker(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		Vec3 dir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		ServerLevel serverLevel = owner.level();

		Vec3 dest = resolveTeleportDestination(serverLevel, owner, dir);
		this.teleportDest = dest;
		this.moveDir = dir;
		this.spellTicks = 0;
		this.blockedTicks = 0;
		this.wallStopped = true;
		this.closingSoundPlayed = false;

		this.setPos(dest.x, dest.y + 0.35, dest.z);
		this.setDeltaMovement(Vec3.ZERO);
		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, true);
		this.entityData.set(DATA_GIANT_MODE, false);
		this.entityData.set(DATA_SINGULARITY_PULSE, false);
	}

	public void startGiantSingularity(ServerPlayer owner) {
		this.ownerUuid = owner.getUUID();
		this.spellTicks = 0;
		this.giantPhaseTicks = 0;
		this.closingSoundPlayed = false;

		Vec3 anchor = computeCursorAnchor(owner.level(), owner);
		this.setPos(anchor.x, anchor.y, anchor.z);
		this.setDeltaMovement(Vec3.ZERO);

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, false);
		this.entityData.set(DATA_GIANT_MODE, true);
		this.entityData.set(DATA_SINGULARITY_PULSE, false);
		this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_OPENING);
		this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
	}

	public void beginGiantPortalClose() {
		if (!this.isGiantMode() || this.isGiantClosing()) {
			return;
		}
		this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_CLOSING);
		this.giantPhaseTicks = 0;
		this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
		if (this.level() instanceof ServerLevel serverLevel && !this.closingSoundPlayed) {
			this.closingSoundPlayed = true;
			Vec3 c = this.position();
			serverLevel.playSound(null, c.x, c.y, c.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 1.35f, 0.78f);
		}
	}

	private static Vec3 computeCursorAnchor(ServerLevel level, ServerPlayer owner) {
		Vec3 eye = owner.getEyePosition();
		Vec3 look = owner.getLookAngle().normalize();
		Vec3 desired = eye.add(look.scale(GIANT_CURSOR_DISTANCE));
		BlockHitResult hit = level.clip(new ClipContext(eye, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
		if (hit.getType() == HitResult.Type.BLOCK) {
			double d = eye.distanceTo(hit.getLocation());
			return eye.add(look.scale(Math.max(2.2, d - 1.1)));
		}
		return desired;
	}

	private static Vec3 resolveTeleportDestination(ServerLevel serverLevel, ServerPlayer owner, Vec3 dir) {
		Vec3 rayStart = owner.getEyePosition();
		Vec3 rayEnd = rayStart.add(dir.scale(TELEPORT_MAX_RANGE));
		BlockHitResult hit = serverLevel.clip(new ClipContext(rayStart, rayEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
		Vec3 candidate;
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 hitLoc = hit.getLocation();
			Direction face = hit.getDirection();
			double nx = face == Direction.EAST ? 1.0 : (face == Direction.WEST ? -1.0 : 0.0);
			double nz = face == Direction.SOUTH ? 1.0 : (face == Direction.NORTH ? -1.0 : 0.0);
			if (face == Direction.UP) candidate = new Vec3(hitLoc.x, hitLoc.y + 0.02, hitLoc.z);
			else if (face == Direction.DOWN) candidate = new Vec3(hitLoc.x, hitLoc.y - (owner.getBbHeight() + 0.12), hitLoc.z);
			else candidate = new Vec3(hitLoc.x + nx * 0.52, hitLoc.y - 0.15, hitLoc.z + nz * 0.52);
		} else {
			candidate = rayEnd.subtract(0.0, owner.getBbHeight() * 0.5, 0.0);
		}
		return candidate;
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() { return this.ownerUuid; }

	@Override
	public boolean isSpellMode() { return this.entityData.get(DATA_SPELL_MODE); }

	public int getSpellAgeTicks() { return this.entityData.get(DATA_SPELL_AGE); }
	public boolean isTeleportMarker() { return this.entityData.get(DATA_TELEPORT_MARKER); }
	public boolean isGiantMode() { return this.entityData.get(DATA_GIANT_MODE); }
	public int getGiantPhase() { return this.entityData.get(DATA_GIANT_PHASE); }
	public int getGiantPhaseTicks() { return this.entityData.get(DATA_GIANT_PHASE_TICKS); }
	public boolean isGiantClosing() { return this.isGiantMode() && this.getGiantPhase() == GIANT_PHASE_CLOSING; }
	public boolean isSingularityPulse() { return this.entityData.get(DATA_SINGULARITY_PULSE); }
	public boolean isSingularityImploding() { return this.entityData.get(DATA_SINGULARITY_IMPLODING); }
	public int getSingularityImplodeTicks() { return this.entityData.get(DATA_SINGULARITY_IMPLODE_TICKS); }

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

		OrbSafety.track(this);

		if (this.isSingularityPulse()) {
			tickSingularityPulse(serverLevel);
			return;
		}

		if (this.isGiantMode()) {
			tickGiantSingularity(serverLevel);
			return;
		}

		if (this.isTeleportMarker()) {
			this.setDeltaMovement(Vec3.ZERO);
			this.spellTicks++;
			this.entityData.set(DATA_SPELL_AGE, this.spellTicks);
			if (this.spellTicks >= TELEPORT_DELAY_TICKS) {
				Entity ownerEntity = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
				if (ownerEntity instanceof ServerPlayer owner && owner.isAlive() && !owner.isSpectator()) {
					owner.stopRiding();
					owner.setDeltaMovement(Vec3.ZERO);
					owner.teleportTo(serverLevel, this.teleportDest.x, this.teleportDest.y, this.teleportDest.z, Set.<Relative>of(), owner.getYRot(), owner.getXRot(), false);
					owner.resetFallDistance();
					owner.connection.send(new ClientboundSetEntityMotionPacket(owner));
				}
				this.discard();
			}
			return;
		}

		if (!this.wallStopped) {
			Vec3 step = this.moveDir.scale(SPEED_PER_TICK);
			Vec3 nextPos = this.position().add(step);
			this.setDeltaMovement(step);
			this.setPos(nextPos.x, nextPos.y, nextPos.z);
		} else {
			this.setDeltaMovement(Vec3.ZERO);
		}

		this.spellTicks++;
		this.entityData.set(DATA_SPELL_AGE, this.spellTicks);
		Vec3 center = this.position().add(0.0, 0.45, 0.0);

		pullNearbyEntities(serverLevel, center, ENTITY_SUCTION_RADIUS, PULL_SPEED_PER_TICK, false);
		pullNearbyBlocks(serverLevel, center);

		if (this.spellTicks % 10 == 0) {
			damageNearbyEntities(serverLevel, center, DAMAGE_RADIUS + 0.5, 1.0f);
		}
		serverLevel.sendParticles(BLUE_VORTEX_DUST, center.x, center.y, center.z, 6, 0.78, 0.78, 0.78, 0.02);

		if (this.spellTicks >= MAX_SPELL_LIFETIME_TICKS) {
			this.discard();
		}
	}

	private void tickSingularityPulse(ServerLevel serverLevel) {
		if (this.isSingularityImploding()) {
			this.singularityImplodeTicks++;
			this.entityData.set(DATA_SINGULARITY_IMPLODE_TICKS, this.singularityImplodeTicks);
			this.setDeltaMovement(Vec3.ZERO);
			Vec3 c = this.position();
			serverLevel.sendParticles(WHITE_FLASH_DUST, c.x, c.y, c.z, 10, 0.35, 0.35, 0.35, 0.04);
			serverLevel.sendParticles(BLUE_GIANT_DUST, c.x, c.y, c.z, 16, 0.75, 0.75, 0.75, 0.08);
			if (this.singularityImplodeTicks >= SINGULARITY_IMPLODE_TICKS) {
				serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
				serverLevel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 24, 0.25, 0.25, 0.25, 0.24);
				serverLevel.sendParticles(WHITE_FLASH_DUST, c.x, c.y, c.z, 20, 0.45, 0.45, 0.45, 0.14);
				this.discard();
			}
			return;
		}

		this.spellTicks++;
		this.entityData.set(DATA_SPELL_AGE, this.spellTicks);

		if (!this.wallStopped) {
			Vec3 oldPos = this.position();
			Vec3 step = this.moveDir.scale(SINGULARITY_SPEED_PER_TICK);
			Vec3 nextPos = oldPos.add(step);
			BlockHitResult wallHit = serverLevel.clip(new ClipContext(oldPos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
			if (wallHit.getType() == HitResult.Type.BLOCK) {
				Vec3 stopAt = wallHit.getLocation().subtract(this.moveDir.scale(0.55));
				this.setPos(stopAt.x, stopAt.y, stopAt.z);
				this.setDeltaMovement(Vec3.ZERO);
				this.wallStopped = true;
			} else {
				this.setDeltaMovement(step);
				this.setPos(nextPos.x, nextPos.y, nextPos.z);
			}
		}

		Vec3 center = this.position();
		pullNearbyEntities(serverLevel, center, SINGULARITY_SUCTION_RADIUS, 0.58, true);

		// Dégâts appliqués UNE SEULE FOIS par entité valide
		Entity attacker = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		DamageSource ds = serverLevel.damageSources().indirectMagic(this, attacker);
		AABB hitBox = new AABB(center, center).inflate(SINGULARITY_SUCTION_RADIUS);
		List<LivingEntity> victims = serverLevel.getEntitiesOfClass(
			LivingEntity.class, hitBox,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb) && !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);
		for (LivingEntity victim : victims) {
			Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			if (vCenter.distanceTo(center) <= SINGULARITY_SUCTION_RADIUS && this.singularityDamagedOnce.add(victim.getUUID())) {
				victim.hurtServer(serverLevel, ds, SINGULARITY_DAMAGE);
				serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, vCenter.x, vCenter.y, vCenter.z, 8, 0.3, 0.4, 0.3, 0.08);
			}
		}

		// VFX aspiration gravitationnelle
		serverLevel.sendParticles(BLUE_GIANT_DUST, center.x, center.y, center.z, 16, 1.35, 1.35, 1.35, 0.04);
		serverLevel.sendParticles(WHITE_FLASH_DUST, center.x, center.y, center.z, 5, 0.4, 0.4, 0.4, 0.02);
		RandomSource rng = serverLevel.getRandom();
		for (int i = 0; i < 6; i++) {
			Vec3 randDir = new Vec3(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian());
			if (randDir.lengthSqr() < 1.0e-4) continue;
			randDir = randDir.normalize();
			double r = SINGULARITY_SUCTION_RADIUS * (0.55 + rng.nextDouble() * 0.4);
			serverLevel.sendParticles(BLUE_VORTEX_DUST, center.x + randDir.x * r, center.y + randDir.y * r, center.z + randDir.z * r, 0, -randDir.x, -randDir.y, -randDir.z, 0.48);
		}

		if (this.spellTicks >= SINGULARITY_DURATION_TICKS) {
			this.entityData.set(DATA_SINGULARITY_IMPLODING, true);
			this.singularityImplodeTicks = 0;
			this.entityData.set(DATA_SINGULARITY_IMPLODE_TICKS, 0);
			serverLevel.playSound(null, center.x, center.y, center.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 1.35f, 1.15f);
		}
	}

	private void tickGiantSingularity(ServerLevel serverLevel) {
		this.spellTicks++;
		this.giantPhaseTicks++;
		this.entityData.set(DATA_SPELL_AGE, this.spellTicks);
		this.entityData.set(DATA_GIANT_PHASE_TICKS, this.giantPhaseTicks);

		Entity ownerEntity = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		ServerPlayer owner = (ownerEntity instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) ? sp : null;
		int phase = this.getGiantPhase();

		if (phase == GIANT_PHASE_CLOSING) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.giantPhaseTicks >= GIANT_CLOSE_TICKS) this.discard();
			return;
		}
		if (owner == null) {
			beginGiantPortalClose();
			return;
		}
		Vec3 desired = computeCursorAnchor(serverLevel, owner);
		Vec3 current = this.position();
		Vec3 next = new Vec3(Mth.lerp(0.45, current.x, desired.x), Mth.lerp(0.45, current.y, desired.y), Mth.lerp(0.45, current.z, desired.z));
		this.setDeltaMovement(next.subtract(current));
		this.setPos(next.x, next.y, next.z);

		if (phase == GIANT_PHASE_OPENING) {
			if (this.giantPhaseTicks >= GIANT_OPEN_TICKS) {
				this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_ACTIVE);
				this.giantPhaseTicks = 0;
			}
			return;
		}
		pullNearbyEntities(serverLevel, next, GIANT_SUCTION_RADIUS + 2.0, 0.72, false);
		pullAllBlocksInGiantSingularity(serverLevel, next, owner);
		if (this.spellTicks % 10 == 0) {
			damageNearbyEntities(serverLevel, next, GIANT_SUCTION_RADIUS, GIANT_DAMAGE_PER_HIT);
		}
		if (this.spellTicks >= GIANT_MAX_HOLD_TICKS) {
			beginGiantPortalClose();
		}
	}

	private void pullNearbyEntities(ServerLevel serverLevel, Vec3 center, double radius, double pullStrength, boolean checkWallClip) {
		AABB area = new AABB(center, center).inflate(radius);
		List<Entity> entities = serverLevel.getEntities(
			this, area,
			e -> e != this && !(e instanceof SpellOrb) && !(e instanceof FallingBlockEntity)
				&& !e.isSpectator() && !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		for (Entity entity : entities) {
			Vec3 targetCenter = entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
			Vec3 toOrb = center.subtract(targetCenter);
			double dist = toOrb.length();
			if (dist > radius) continue;

			if (checkWallClip && dist > 0.65) {
				Vec3 probeEnd = targetCenter.add(toOrb.normalize().scale(Math.min(dist, pullStrength + 0.65)));
				BlockHitResult wallHit = serverLevel.clip(new ClipContext(targetCenter, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
				if (wallHit.getType() == HitResult.Type.BLOCK) {
					// Ne jamais attirer l'entité à travers un mur
					entity.setDeltaMovement(Vec3.ZERO);
					if (entity instanceof ServerPlayer sp) sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
					continue;
				}
			}

			if (dist < 0.75) {
				entity.setDeltaMovement(entity.getDeltaMovement().scale(0.35));
			} else {
				Vec3 pull = toOrb.normalize().scale(pullStrength);
				entity.setDeltaMovement(entity.getDeltaMovement().scale(0.50).add(pull));
			}
			if (entity instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			entity.resetFallDistance();
		}
	}

	private void pullAllBlocksInGiantSingularity(ServerLevel serverLevel, Vec3 center, ServerPlayer owner) {
		AABB fallingBox = new AABB(center, center).inflate(GIANT_SUCTION_RADIUS + 3.0);
		List<FallingBlockEntity> fallingBlocks = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, fallingBox);
		int activeFallingCount = fallingBlocks.size();
		for (FallingBlockEntity fb : fallingBlocks) {
			fb.dropItem = false;
			fb.setNoGravity(true);
			this.pulledBlockIds.add(fb.getUUID());
			Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
			if (toOrb.length() < 1.85 || fb.tickCount > 18) {
				fb.discard();
				activeFallingCount = Math.max(0, activeFallingCount - 1);
			} else {
				fb.setDeltaMovement(toOrb.normalize().scale(0.86));
			}
		}
		releaseStrayBlocks(serverLevel, fallingBox, false);

		BlockPos centerPos = BlockPos.containing(center);
		int rCeil = (int) Math.ceil(GIANT_SUCTION_RADIUS);
		double rSqMax = GIANT_SUCTION_RADIUS * GIANT_SUCTION_RADIUS;
		List<BlockPos> candidates = new ArrayList<>();
		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dy = -rCeil; dy <= rCeil; dy++) {
				for (int dz = -rCeil; dz <= rCeil; dz++) {
					if (dx * dx + dy * dy + dz * dz > rSqMax) continue;
					BlockPos bp = centerPos.offset(dx, dy, dz);
					if (isInsideCasterSafeBox(owner, bp)) continue;
					BlockState state = serverLevel.getBlockState(bp);
					if (isGiantSuckableBlock(serverLevel, bp, state)) candidates.add(bp);
				}
			}
		}
		if (candidates.isEmpty()) return;
		candidates.sort(Comparator.comparingDouble(bp -> bp.distToCenterSqr(center.x, center.y, center.z)));
		int visualSlotsLeft = Math.max(0, GIANT_MAX_FALLING_BLOCKS - activeFallingCount);
		int visualSpawned = 0;
		int totalCleared = 0;
		for (BlockPos bp : candidates) {
			if (totalCleared >= GIANT_TOTAL_BLOCKS_PER_TICK) break;
			BlockState state = serverLevel.getBlockState(bp);
			if (!isGiantSuckableBlock(serverLevel, bp, state)) continue;
			if (visualSpawned < GIANT_VISUAL_BLOCKS_PER_TICK && visualSlotsLeft > 0) {
				FallingBlockEntity fb = FallingBlockEntity.fall(serverLevel, bp, state);
				fb.dropItem = false;
				fb.setNoGravity(true);
				this.pulledBlockIds.add(fb.getUUID());
				Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
				if (toOrb.lengthSqr() > 1.0e-5) fb.setDeltaMovement(toOrb.normalize().scale(0.86));
				visualSpawned++;
				visualSlotsLeft--;
			} else {
				serverLevel.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			}
			totalCleared++;
		}
	}

	public static boolean isInsideCasterSafeBox(ServerPlayer owner, BlockPos pos) {
		BlockPos p = owner.blockPosition();
		return Math.abs(pos.getX() - p.getX()) <= 1
			&& Math.abs(pos.getZ() - p.getZ()) <= 1
			&& pos.getY() >= p.getY() - 5
			&& pos.getY() <= p.getY() + 2;
	}

	private static boolean isGiantSuckableBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
		if (state.is(Blocks.LIGHT) || state.is(Blocks.BEDROCK) || state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.BARRIER) || state.is(Blocks.END_PORTAL_FRAME)) return false;
		float hardness = state.getDestroySpeed(serverLevel, pos);
		return hardness >= 0.0f && hardness <= 45.0f;
	}

	private void pullNearbyBlocks(ServerLevel serverLevel, Vec3 center) {
		AABB fallingBox = new AABB(center, center).inflate(6.5);
		List<FallingBlockEntity> fallingBlocks = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, fallingBox);
		for (FallingBlockEntity fb : fallingBlocks) {
			fb.dropItem = false;
			fb.setNoGravity(true);
			this.pulledBlockIds.add(fb.getUUID());
			Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
			if (toOrb.length() < 0.9 || fb.tickCount > 45) fb.discard();
			else fb.setDeltaMovement(toOrb.normalize().scale(PULL_SPEED_PER_TICK));
		}
		releaseStrayBlocks(serverLevel, fallingBox, false);
	}

	private void damageNearbyEntities(ServerLevel serverLevel, Vec3 center, double radius, float amount) {
		AABB damageBox = new AABB(center, center).inflate(radius);
		Entity attacker = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		DamageSource damageSource = serverLevel.damageSources().indirectMagic(this, attacker);
		List<LivingEntity> victims = serverLevel.getEntitiesOfClass(
			LivingEntity.class, damageBox,
			e -> e.isAlive() && !e.isSpectator() && !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);
		for (LivingEntity victim : victims) {
			Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			if (vCenter.distanceTo(center) <= radius) victim.hurtServer(serverLevel, damageSource, amount);
		}
	}

	private void updateEmittedLight(ServerLevel serverLevel) {
		BlockPos target = BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ());
		if (this.placedLightPos != null && !this.placedLightPos.equals(target)) clearEmittedLight(serverLevel);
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

	private void releaseStrayBlocks(ServerLevel serverLevel, @Nullable AABB zone, boolean releaseAll) {
		if (this.pulledBlockIds.isEmpty()) return;
		Iterator<UUID> it = this.pulledBlockIds.iterator();
		while (it.hasNext()) {
			Entity entity = serverLevel.getEntity(it.next());
			if (!(entity instanceof FallingBlockEntity fb) || fb.isRemoved()) {
				it.remove();
				continue;
			}
			if (releaseAll || zone == null || !zone.contains(fb.position())) {
				fb.setNoGravity(false);
				it.remove();
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		if (this.level() instanceof ServerLevel serverLevel) {
			clearEmittedLight(serverLevel);
			releaseStrayBlocks(serverLevel, null, true);
		}
		super.remove(reason);
	}

	@Override public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) { return false; }
	@Override protected void readAdditionalSaveData(ValueInput valueInput) {}
	@Override protected void addAdditionalSaveData(ValueOutput valueOutput) {}
	@Override public boolean shouldBeSaved() { return !this.isSpellMode() && super.shouldBeSaved(); }
	@Override public boolean isPickable() { return false; }
	@Override public boolean isAttackable() { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distanceSqr) { return distanceSqr < 16384.0; }
}
