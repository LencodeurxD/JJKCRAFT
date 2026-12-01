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

/**
 * Représente les membres sectionnés (tête, torse, bras, jambes) d'un mob tué par Sukuna.
 * Chaque membre tombe au sol, reste visible 3 secondes (60 ticks) sans animation rouge, puis s'évapore.
 */
public class SeveredCorpseEntity extends Entity {
	public static final int LIFETIME_TICKS = 60; // 3.0 secondes à 20 TPS

	private static final EntityDataAccessor<String> DATA_MOB_TYPE =
		SynchedEntityData.defineId(SeveredCorpseEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> DATA_BODY_YAW =
		SynchedEntityData.defineId(SeveredCorpseEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ENTITY_WIDTH =
		SynchedEntityData.defineId(SeveredCorpseEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ENTITY_HEIGHT =
		SynchedEntityData.defineId(SeveredCorpseEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(SeveredCorpseEntity.class, EntityDataSerializers.INT);

	public SeveredCorpseEntity(EntityType<? extends SeveredCorpseEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MOB_TYPE, "minecraft:zombie");
		builder.define(DATA_BODY_YAW, 0.0f);
		builder.define(DATA_ENTITY_WIDTH, 0.6f);
		builder.define(DATA_ENTITY_HEIGHT, 1.95f);
		builder.define(DATA_AGE_TICKS, 0);
	}

	public void configure(String mobTypeId, float bodyYaw, float width, float height) {
		this.entityData.set(DATA_MOB_TYPE, mobTypeId);
		this.entityData.set(DATA_BODY_YAW, bodyYaw);
		this.entityData.set(DATA_ENTITY_WIDTH, width);
		this.entityData.set(DATA_ENTITY_HEIGHT, height);
		this.entityData.set(DATA_AGE_TICKS, 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide()) {
			int age = this.entityData.get(DATA_AGE_TICKS);
			if (age >= LIFETIME_TICKS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		}
	}

	public String getMobTypeId() { return this.entityData.get(DATA_MOB_TYPE); }
	public float getBodyYaw() { return this.entityData.get(DATA_BODY_YAW); }
	public float getCorpseWidth() { return this.entityData.get(DATA_ENTITY_WIDTH); }
	public float getCorpseHeight() { return this.entityData.get(DATA_ENTITY_HEIGHT); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) { return false; }
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 8192.0; }
	@Override
	protected void readAdditionalSaveData(ValueInput input) {}
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
