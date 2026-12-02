package com.jjkcraft.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class SukunaDomainSlashEntity extends Entity implements SpellOrb {
	public static final int LIFE_TICKS = 14;

	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ROLL =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_LENGTH =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_STYLE =
		SynchedEntityData.defineId(SukunaDomainSlashEntity.class, EntityDataSerializers.INT);

	@Nullable
	private UUID ownerUuid;

	public SukunaDomainSlashEntity(EntityType<? extends SukunaDomainSlashEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_ROLL, 0.0f);
		builder.define(DATA_LENGTH, 14.0f);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_STYLE, 0);
	}

	public void configure(UUID ownerUuid, float yawDeg, float pitchDeg, float rollRad, float length) {
		configure(ownerUuid, yawDeg, pitchDeg, rollRad, length, 0);
	}

	public void configure(UUID ownerUuid, float yawDeg, float pitchDeg, float rollRad, float length, int style) {
		this.ownerUuid = ownerUuid;
		this.entityData.set(DATA_YAW, yawDeg);
		this.entityData.set(DATA_PITCH, pitchDeg);
		this.entityData.set(DATA_ROLL, rollRad);
		this.entityData.set(DATA_LENGTH, length);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_STYLE, style);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide()) {
			int age = getAgeTicks();
			if (age >= LIFE_TICKS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		}
	}

	public float getSlashYaw() { return this.entityData.get(DATA_YAW); }
	public float getSlashPitch() { return this.entityData.get(DATA_PITCH); }
	public float getRollAngle() { return this.entityData.get(DATA_ROLL); }
	public float getSlashLength() { return this.entityData.get(DATA_LENGTH); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public int getSlashStyle() { return this.entityData.get(DATA_STYLE); }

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
		return distance < 48400.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
