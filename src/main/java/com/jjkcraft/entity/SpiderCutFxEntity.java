package com.jjkcraft.entity;

import com.jjkcraft.ability.SpiderCutAbility;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Effet visuel 3D de Spider Cut (toile d'araignée au sol puis guillotines verticales).
 * Compteur client local fluide pour éviter tout saccadement réseau SynchedEntityData.
 */
public class SpiderCutFxEntity extends Entity implements SpellOrb {
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(SpiderCutFxEntity.class, EntityDataSerializers.INT);

	@Nullable
	private UUID ownerUuid;
	private int clientTickAge = 0;

	public SpiderCutFxEntity(EntityType<? extends SpiderCutFxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
	}

	public void configure(ServerPlayer owner, Vec3 origin) {
		this.ownerUuid = owner.getUUID();
		this.setPos(origin.x, origin.y, origin.z);
		this.entityData.set(DATA_AGE, 0);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			clientTickAge++;
			return;
		}
		if (this.level() instanceof ServerLevel) {
			int age = getAgeTicks();
			if (age >= SpiderCutAbility.TOTAL_TICKS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE, age + 1);
		}
	}

	public int getAgeTicks() {
		return this.entityData.get(DATA_AGE);
	}

	public float getSmoothAgeTicks(float partialTick) {
		return Math.max(clientTickAge, getAgeTicks()) + partialTick;
	}

	@Override
	public @Nullable UUID getOwnerUuid() {
		return ownerUuid;
	}

	@Override
	public boolean isSpellMode() {
		return true;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 60000.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}