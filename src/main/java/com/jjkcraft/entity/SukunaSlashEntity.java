package com.jjkcraft.entity;

import com.jjkcraft.spell.SukunaSlashManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class SukunaSlashEntity extends Entity implements SpellOrb {
	public static final int MODE_CROSS_X = 0;
	public static final int MODE_PROJECTILE = 1;
	public static final double SPEED_BLOCKS_PER_TICK = 5.0; // 100 blocs / seconde (20 TPS)
	public static final int PROJECTILE_LIFE_TICKS = 20;    // 1.0 seconde = 100 blocs
	public static final int CROSS_LIFE_TICKS = 10;         // 0.5 seconde visible en X
	public static final float SLASH_DAMAGE = 5.0f;

	private static final DustParticleOptions SLASH_SOFT_DUST = new DustParticleOptions(0xFFE5E7EB, 1.05f);
	private static final DustParticleOptions SLASH_WHITE_DUST = new DustParticleOptions(0xFFFFFFFF, 0.72f);

	private static final EntityDataAccessor<Integer> DATA_MODE =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_ROLL_ANGLE =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BASE_YAW =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BASE_PITCH =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DELAY_TICKS =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.INT);

	@Nullable
	private UUID ownerUuid;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private final Set<UUID> hitEntities = new HashSet<>();

	public SukunaSlashEntity(EntityType<? extends SukunaSlashEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MODE, MODE_CROSS_X);
		builder.define(DATA_ROLL_ANGLE, 0.0f);
		builder.define(DATA_BASE_YAW, 0.0f);
		builder.define(DATA_BASE_PITCH, 0.0f);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_DELAY_TICKS, 0);
	}

	public void configure(
		ServerPlayer owner,
		int mode,
		Vec3 forward,
		float rollAngle
	) {
		configure(owner, mode, forward, rollAngle, 0);
	}

	public void configure(
		ServerPlayer owner,
		int mode,
		Vec3 forward,
		float rollAngle,
		int delayTicks
	) {
		this.ownerUuid = owner.getUUID();
		this.forwardDir = forward.normalize();
		double horiz = Math.sqrt(forwardDir.x * forwardDir.x + forwardDir.z * forwardDir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-forwardDir.x, forwardDir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(forwardDir.y, Math.max(1.0e-5, horiz)));
		this.entityData.set(DATA_MODE, mode);
		this.entityData.set(DATA_ROLL_ANGLE, rollAngle);
		this.entityData.set(DATA_BASE_YAW, yaw);
		this.entityData.set(DATA_BASE_PITCH, pitch);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_DELAY_TICKS, Math.max(0, delayTicks));
		this.setYRot(yaw);
		this.setXRot(pitch);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		Level level = this.level();
		int age = this.entityData.get(DATA_AGE_TICKS);
		int delay = getDelayTicks();
		int activeAge = age - delay;
		int mode = getSlashMode();
		int maxAge = (mode == MODE_PROJECTILE) ? PROJECTILE_LIFE_TICKS : CROSS_LIFE_TICKS;

		if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
			if (activeAge >= 0 && mode == MODE_PROJECTILE) {
				Vec3 start = this.position();
				Vec3 stepDelta = this.forwardDir.scale(SPEED_BLOCKS_PER_TICK);
				int substeps = 10;
				Vec3 subVec = stepDelta.scale(1.0 / substeps);
				for (int i = 0; i < substeps; i++) {
					Vec3 probe = start.add(subVec.scale(i + 0.5));
					damageIntersectingMobs(serverLevel, probe);
				}
				Vec3 end = start.add(stepDelta);
				this.setPos(end.x, end.y, end.z);
			}
			if (activeAge >= maxAge) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		} else {
			if (activeAge >= 0) {
				emitClientSweepParticles(level, mode, activeAge);
				if (mode == MODE_PROJECTILE && activeAge < maxAge) {
					Vec3 dir = computeForwardFromAngles(getBaseYaw(), getBasePitch());
					this.setPos(
						this.getX() + dir.x * SPEED_BLOCKS_PER_TICK,
						this.getY() + dir.y * SPEED_BLOCKS_PER_TICK,
						this.getZ() + dir.z * SPEED_BLOCKS_PER_TICK
					);
				}
			}
		}
	}

	private void emitClientSweepParticles(Level level, int mode, int activeAge) {
		if (mode == MODE_CROSS_X && activeAge > 4) {
			return;
		}
		Vec3 fwd = computeForwardFromAngles(getBaseYaw(), getBasePitch());
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();

		int count = mode == MODE_PROJECTILE ? 4 : 5;
		float span = mode == MODE_PROJECTILE ? 1.45f : 1.65f;
		for (int i = 0; i < count; i++) {
			float u = (level.getRandom().nextFloat() * 2.0f - 1.0f) * span;
			Vec3 pos = this.position().add(bladeDir.scale(u));
			DustParticleOptions dust = (i % 2 == 0) ? SLASH_SOFT_DUST : SLASH_WHITE_DUST;
			level.addParticle(dust, pos.x, pos.y, pos.z, -fwd.x * 0.08, -fwd.y * 0.08, -fwd.z * 0.08);
		}
	}

	private void damageIntersectingMobs(ServerLevel level, Vec3 center) {
		ServerPlayer owner = this.ownerUuid != null ? level.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();

		float roll = getRollAngle();
		float cosR = Mth.cos(roll);
		float sinR = Mth.sin(roll);
		// Axe de lame tourné selon l'angle de la souris
		Vec3 bladeDir = camRight.scale(cosR).subtract(camUp.scale(sinR)).normalize();
		Vec3 bladeNormal = camRight.scale(sinR).add(camUp.scale(cosR)).normalize();

		double halfLength = 1.45;
		double halfThickness = 0.28;
		double halfDepth = 0.65;

		AABB broad = new AABB(center, center).inflate(2.4);
		List<LivingEntity> candidates = level.getEntitiesOfClass(
			LivingEntity.class, broad,
			e -> e.isAlive() && !e.isSpectator() && (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);

		for (LivingEntity target : candidates) {
			if (hitEntities.contains(target.getUUID())) {
				continue;
			}
			AABB box = target.getBoundingBox();
			Vec3 boxCenter = box.getCenter();
			Vec3 rel = boxCenter.subtract(center);
			double targetRadius = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize())) * 0.5;
			double alongBlade = Math.abs(rel.dot(bladeDir));
			double acrossNormal = Math.abs(rel.dot(bladeNormal));
			double alongFwd = Math.abs(rel.dot(fwd));
			if (alongBlade <= halfLength + targetRadius
					&& acrossNormal <= halfThickness + targetRadius * 0.65
					&& alongFwd <= halfDepth + targetRadius) {
				hitEntities.add(target.getUUID());
				SukunaSlashManager.applySlashDamage(level, owner, target, SLASH_DAMAGE);
			}
		}
	}

	public static Vec3 computeForwardFromAngles(float yawDeg, float pitchDeg) {
		float yawRad = yawDeg * ((float) Math.PI / 180.0f);
		float pitchRad = pitchDeg * ((float) Math.PI / 180.0f);
		float cosPitch = Mth.cos(pitchRad);
		return new Vec3(
			-Mth.sin(yawRad) * cosPitch,
			-Mth.sin(pitchRad),
			Mth.cos(yawRad) * cosPitch
		).normalize();
	}

	public int getSlashMode() { return this.entityData.get(DATA_MODE); }
	public float getRollAngle() { return this.entityData.get(DATA_ROLL_ANGLE); }
	public float getBaseYaw() { return this.entityData.get(DATA_BASE_YAW); }
	public float getBasePitch() { return this.entityData.get(DATA_BASE_PITCH); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public int getDelayTicks() { return this.entityData.get(DATA_DELAY_TICKS); }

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
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 16384.0; }

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
