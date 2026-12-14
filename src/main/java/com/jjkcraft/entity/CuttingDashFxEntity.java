package com.jjkcraft.entity;

import com.jjkcraft.combat.CuttingDashTiming;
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
 * Effet visuel du Cutting Dash de Sukuna (aucun degat : les degats sont geres par CuttingDashManager).
 * Sa position = point de depart du dash. Le vecteur (dx, dy, dz) = du depart a la position actuelle du joueur
 * (mis a jour a chaque tick pendant le dash). Le rendu trace les griffures des deux mains le long de ce trajet,
 * puis, a {@link CuttingDashTiming#SLASH_TICK}, la coupure de la realite (onde de distorsion).
 */
public class CuttingDashFxEntity extends Entity implements SpellOrb {
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(CuttingDashFxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_DX =
		SynchedEntityData.defineId(CuttingDashFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DY =
		SynchedEntityData.defineId(CuttingDashFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_DZ =
		SynchedEntityData.defineId(CuttingDashFxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(CuttingDashFxEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private UUID ownerUuid;

	public CuttingDashFxEntity(EntityType<? extends CuttingDashFxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE, 0);
		builder.define(DATA_DX, 0.0f);
		builder.define(DATA_DY, 0.0f);
		builder.define(DATA_DZ, 0.0f);
		builder.define(DATA_YAW, 0.0f);
	}

	public void configure(ServerPlayer owner, Vec3 start, Vec3 dir) {
		this.ownerUuid = owner.getUUID();
		this.setPos(start.x, start.y, start.z);
		this.entityData.set(DATA_YAW, (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
		this.entityData.set(DATA_AGE, 0);
		OrbSafety.track(this);
	}

	/** Met a jour la fin du trajet (position actuelle du joueur). */
	public void setEnd(Vec3 end) {
		this.entityData.set(DATA_DX, (float) (end.x - this.getX()));
		this.entityData.set(DATA_DY, (float) (end.y - this.getY()));
		this.entityData.set(DATA_DZ, (float) (end.z - this.getZ()));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel) {
			int age = getAgeTicks();
			if (age >= CuttingDashTiming.FX_LIFE_TICKS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE, age + 1);
		}
	}

	public int getAgeTicks() { return this.entityData.get(DATA_AGE); }
	public float getDashYaw() { return this.entityData.get(DATA_YAW); }
	public Vec3 getEndOffset() {
		return new Vec3(this.entityData.get(DATA_DX), this.entityData.get(DATA_DY), this.entityData.get(DATA_DZ));
	}

	@Override
	public @Nullable UUID getOwnerUuid() { return ownerUuid; }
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
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 60000.0; }
	@Override
	protected void readAdditionalSaveData(ValueInput input) {}
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
