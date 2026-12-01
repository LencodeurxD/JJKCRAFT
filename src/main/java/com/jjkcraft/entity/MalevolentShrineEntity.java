package com.jjkcraft.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class MalevolentShrineEntity extends Entity implements SpellOrb {
	public static final int PHASE_EMERGING = 0;
	public static final int PHASE_ACTIVE = 1;
	public static final int PHASE_COLLAPSING = 2;

	private static final long MAX_WALL_LIFETIME_NS = 41_500_000_000L;

	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_FACING_YAW =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RISE_PROGRESS =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.FLOAT);

	private static final DustParticleOptions CRIMSON_CURSE_DUST = new DustParticleOptions(0xB91C1C, 1.75f);
	private static final DustParticleOptions BLACK_ASH_DUST = new DustParticleOptions(0x0E0E13, 1.65f);

	@Nullable
	private UUID ownerUuid;
	private final long spawnNanos = System.nanoTime();

	public MalevolentShrineEntity(EntityType<? extends MalevolentShrineEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_EMERGING);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_FACING_YAW, 0.0f);
		builder.define(DATA_RISE_PROGRESS, 0.0f);
	}

	public void initShrine(Entity owner, float facingYawDeg) {
		this.ownerUuid = owner.getUUID();
		this.entityData.set(DATA_PHASE, PHASE_EMERGING);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_FACING_YAW, facingYawDeg);
		this.entityData.set(DATA_RISE_PROGRESS, 0.01f);
		this.setYRot(facingYawDeg);
		OrbSafety.track(this);
	}

	public void setPhase(int phase) {
		this.entityData.set(DATA_PHASE, phase);
	}

	public void setRiseProgress(float progress) {
		this.entityData.set(DATA_RISE_PROGRESS, Mth.clamp(progress, 0.0f, 1.0f));
	}

	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public float getFacingYaw() { return this.entityData.get(DATA_FACING_YAW); }
	public float getRiseProgress() { return this.entityData.get(DATA_RISE_PROGRESS); }

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide()) {
			if (System.nanoTime() - this.spawnNanos > MAX_WALL_LIFETIME_NS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, getAgeTicks() + 1);
		} else {
			spawnShrineAuraParticles();
		}
	}

	private void spawnShrineAuraParticles() {
		if (getRiseProgress() <= 0.02f) {
			return;
		}
		RandomSource rng = this.level().getRandom();
		double bx = this.getX();
		double by = this.getY();
		double bz = this.getZ();
		int count = getPhase() == PHASE_EMERGING ? 14 : 6;
		for (int i = 0; i < count; i++) {
			double ang = rng.nextDouble() * Math.PI * 2.0;
			double rad = 2.5 + rng.nextDouble() * 6.5;
			double px = bx + Math.cos(ang) * rad;
			double py = by + rng.nextDouble() * (getPhase() == PHASE_EMERGING ? 4.0 : 12.0);
			double pz = bz + Math.sin(ang) * rad;
			this.level().addParticle(
				rng.nextFloat() < 0.55f ? BLACK_ASH_DUST : CRIMSON_CURSE_DUST,
				px, py, pz,
				(rng.nextDouble() - 0.5) * 0.09,
				0.08 + rng.nextDouble() * 0.16,
				(rng.nextDouble() - 0.5) * 0.09
			);
		}
		if (getPhase() == PHASE_EMERGING && rng.nextFloat() < 0.8f) {
			this.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, bx + (rng.nextDouble() - 0.5) * 9.0, by + 0.5, bz + (rng.nextDouble() - 0.5) * 9.0, 0.0, 0.14, 0.0);
		}
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() { return ownerUuid; }

	@Override
	public boolean isSpellMode() { return true; }

	@Override
	public boolean shouldBeSaved() { return false; }

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) { return false; }

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 90000.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
