package com.jjkcraft.entity;

import com.jjkcraft.parameter.BlackKnifeParameters;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Cone violet d'aspiration + rayon blanc horizontal emis depuis la main du Roaring Knight.
 * Attire doucement les cibles vers l'axe du cone pour fiabiliser les degats en combat.
 */
public class BlackKnifeConeEntity extends Entity implements SpellOrb {
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(BlackKnifeConeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(BlackKnifeConeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(BlackKnifeConeEntity.class, EntityDataSerializers.INT);

	@Nullable
	private UUID ownerUuid;
	private Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);

	public BlackKnifeConeEntity(EntityType<? extends BlackKnifeConeEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_AGE_TICKS, 0);
	}

	public void configure(ServerPlayer owner, Vec3 origin, Vec3 aimDir) {
		this.ownerUuid = owner.getUUID();
		Vec3 dir = aimDir.lengthSqr() > 1.0e-6 ? aimDir.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.aimDir = dir;
		double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(dir.y, Math.max(1.0e-5, horiz)));
		this.setPos(origin.x, origin.y, origin.z);
		this.entityData.set(DATA_YAW, yaw);
		this.entityData.set(DATA_PITCH, pitch);
		this.entityData.set(DATA_AGE_TICKS, 0);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel serverLevel) {
			int age = getAgeTicks() + 1;
			if (age >= BlackKnifeParameters.STAR_EXPLODE_TICK + 8) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age);

			// Aspiration legere dans le cone pendant le flux d'etoiles (16t -> 88t) pour garder les cibles dans la zone
			if (age >= BlackKnifeParameters.STAR_CONE_SNAP_TICK && age <= BlackKnifeParameters.STAR_PAUSE_TICK) {
				applyConePull(serverLevel);
			}
		}
	}

	private void applyConePull(ServerLevel level) {
		Vec3 origin = this.position();
		Vec3 far = origin.add(this.aimDir.scale(BlackKnifeParameters.STAR_CONE_LENGTH));
		AABB box = new AABB(origin, far).inflate(BlackKnifeParameters.STAR_CONE_HALF_WIDTH + 1.5);
		List<LivingEntity> targets = level.getEntitiesOfClass(
			LivingEntity.class, box,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
				&& (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);
		for (LivingEntity target : targets) {
			Vec3 rel = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).subtract(origin);
			double along = rel.dot(this.aimDir);
			if (along < 1.5 || along > BlackKnifeParameters.STAR_CONE_LENGTH + 1.5) {
				continue;
			}
			Vec3 axisPoint = origin.add(this.aimDir.scale(along));
			Vec3 radial = axisPoint.subtract(target.position().add(0.0, target.getBbHeight() * 0.5, 0.0));
			double maxR = 1.6 + (along / BlackKnifeParameters.STAR_CONE_LENGTH) * BlackKnifeParameters.STAR_CONE_HALF_WIDTH;
			if (radial.length() > maxR) {
				continue;
			}
			Vec3 pullToCenter = radial.lengthSqr() > 0.04 ? radial.normalize().scale(0.09) : Vec3.ZERO;
			Vec3 pullTowardKnight = this.aimDir.scale(-0.06);
			Vec3 v = target.getDeltaMovement().scale(0.72).add(pullToCenter).add(pullTowardKnight);
			target.setDeltaMovement(v.x, Math.min(0.15, v.y), v.z);
			if (target instanceof ServerPlayer targetPlayer) {
				targetPlayer.connection.send(new ClientboundSetEntityMotionPacket(targetPlayer));
			}
		}
	}

	public float getBaseYaw() { return this.entityData.get(DATA_YAW); }
	public float getBasePitch() { return this.entityData.get(DATA_PITCH); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }

	@Override public @Nullable UUID getOwnerUuid() { return ownerUuid; }
	@Override public boolean isSpellMode() { return true; }
	@Override public boolean shouldBeSaved() { return false; }

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distSq) { return distSq < 90000.0; }
	@Override protected void readAdditionalSaveData(ValueInput input) {}
	@Override protected void addAdditionalSaveData(ValueOutput output) {}
}
