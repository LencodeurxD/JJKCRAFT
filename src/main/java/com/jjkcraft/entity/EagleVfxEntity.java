package com.jjkcraft.entity;

import com.jjkcraft.spell.EagleMovementHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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
 * Entité VFX dédiée aux attaques du pouvoir Eagle :
 * - MODE_VORTEX_X : anneaux de traînées rapides 4x4 (2s) pendant que le joueur est masqué.
 * - MODE_CLAW_SLASH : double arc de serres écarlates au départ de C.
 * - MODE_SLAM_SHOCK : onde de choc rouge à l'écrasement final de C.
 * - MODE_PIERCE_CONE : cône supersonique et anneaux de sillage sur les 20 blocs de V.
 * - MODE_CLAW_ASCENT : hélice de vent ascendante de C.
 * - MODE_HIT_SLASH : flash d'impact (rayons, anneau, étincelles) sur une cible touchée.
 */
public class EagleVfxEntity extends Entity implements SpellOrb {
	public static final int MODE_VORTEX_X = 0;
	public static final int MODE_CLAW_SLASH = 1;
	public static final int MODE_SLAM_SHOCK = 2;
	public static final int MODE_PIERCE_CONE = 3;
	public static final int MODE_CLAW_ASCENT = 4;
	public static final int MODE_HIT_SLASH = 5;

	public static final int VORTEX_LIFE_TICKS = EagleMovementHelper.VORTEX_DURATION_TICKS;
	public static final int CLAW_LIFE_TICKS = 12;
	public static final int SLAM_LIFE_TICKS = 18;
	public static final int PIERCE_LIFE_TICKS = 16;
	public static final int ASCENT_LIFE_TICKS = EagleMovementHelper.CLAW_ASCENT_TICKS + 6;
	public static final int HIT_LIFE_TICKS = 9;

	private static final EntityDataAccessor<Integer> DATA_MODE =
		SynchedEntityData.defineId(EagleVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(EagleVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(EagleVfxEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(EagleVfxEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(EagleVfxEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private UUID ownerUuid;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);

	public EagleVfxEntity(EntityType<? extends EagleVfxEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MODE, MODE_VORTEX_X);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_SCALE, 1.0f);
	}

	public void configure(ServerPlayer owner, int mode, Vec3 pos, Vec3 dir, float scale) {
		this.ownerUuid = owner.getUUID();
		this.forwardDir = dir.lengthSqr() > 1.0e-6 ? dir.normalize() : new Vec3(0.0, 0.0, 1.0);
		double horiz = Math.sqrt(this.forwardDir.x * this.forwardDir.x + this.forwardDir.z * this.forwardDir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-this.forwardDir.x, this.forwardDir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(this.forwardDir.y, Math.max(1.0e-5, horiz)));

		this.setPos(pos.x, pos.y, pos.z);
		this.entityData.set(DATA_MODE, mode);
		this.entityData.set(DATA_YAW, yaw);
		this.entityData.set(DATA_PITCH, pitch);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_SCALE, scale);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		Level level = this.level();
		int mode = getVfxMode();
		int age = getAgeTicks();
		int maxAge = switch (mode) {
			case MODE_VORTEX_X -> VORTEX_LIFE_TICKS;
			case MODE_SLAM_SHOCK -> SLAM_LIFE_TICKS;
			case MODE_PIERCE_CONE -> PIERCE_LIFE_TICKS;
			case MODE_CLAW_ASCENT -> ASCENT_LIFE_TICKS;
			case MODE_HIT_SLASH -> HIT_LIFE_TICKS;
			default -> CLAW_LIFE_TICKS;
		};

		if (!level.isClientSide() && level instanceof ServerLevel) {
			if (age >= maxAge) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		} else {
			emitClientParticles(level, mode, age);
		}
	}

	private void emitClientParticles(Level level, int mode, int age) {
		// L'essentiel du rendu est fait par EagleVfxEntityRenderer (textures dégradées, additif).
		// On ne garde ici que quelques étincelles très lumineuses pour l'éclat en monde.
		Vec3 p = this.position();
		if (mode == MODE_VORTEX_X) {
			float baseAngle = age * EagleMovementHelper.VORTEX_ANGULAR_SPEED;
			for (int k = 0; k < 2; k++) {
				float ang = baseAngle + k * 3.1416f;
				double r = EagleMovementHelper.VORTEX_RADIUS * (0.9 + level.getRandom().nextDouble() * 0.3);
				level.addParticle(
					ParticleTypes.ELECTRIC_SPARK,
					p.x + Mth.cos(ang) * r, p.y + 0.3 + level.getRandom().nextDouble() * 2.4, p.z + Mth.sin(ang) * r,
					-Mth.sin(ang) * 0.18, 0.05, Mth.cos(ang) * 0.18
				);
			}
			if (age == 29) {
				for (int i = 0; i < 20; i++) {
					float ang = (float) (i * Math.PI * 2.0 / 20.0);
					level.addParticle(
						ParticleTypes.END_ROD,
						p.x + Mth.cos(ang) * 0.8, p.y + 0.6, p.z + Mth.sin(ang) * 0.8,
						Mth.cos(ang) * 0.42, 0.10, Mth.sin(ang) * 0.42
					);
				}
			}
		} else if (mode == MODE_SLAM_SHOCK && age < 3) {
			for (int i = 0; i < 14; i++) {
				float ang = (float) (i * Math.PI * 2.0 / 14.0);
				level.addParticle(
					ParticleTypes.END_ROD,
					p.x, p.y + 0.3, p.z,
					Mth.cos(ang) * 0.5, 0.18 + level.getRandom().nextDouble() * 0.12, Mth.sin(ang) * 0.5
				);
			}
		} else if (mode == MODE_PIERCE_CONE && age < 11) {
			Vec3 dir = SukunaSlashEntity.computeForwardFromAngles(getBaseYaw(), getBasePitch());
			Vec3 head = p.add(dir.scale(age * EagleMovementHelper.PIERCE_STEP_PER_TICK));
			for (int i = 0; i < 3; i++) {
				level.addParticle(
					ParticleTypes.ELECTRIC_SPARK,
					head.x + (level.getRandom().nextDouble() - 0.5) * 1.4,
					head.y + (level.getRandom().nextDouble() - 0.5) * 1.4,
					head.z + (level.getRandom().nextDouble() - 0.5) * 1.4,
					-dir.x * 0.3, -dir.y * 0.3, -dir.z * 0.3
				);
			}
		}
	}

	/** Flash d'impact sur une cible touchée (rayons, anneau, étincelles). */
	public static void spawnHit(ServerLevel level, ServerPlayer owner, Vec3 pos) {
		EagleVfxEntity hit = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, level);
		Vec3 seed = new Vec3(
			level.getRandom().nextDouble() - 0.5,
			level.getRandom().nextDouble() - 0.5,
			level.getRandom().nextDouble() - 0.5
		);
		hit.configure(owner, MODE_HIT_SLASH, pos, seed, 1.0f);
		level.addFreshEntity(hit);
	}

	public int getVfxMode() { return this.entityData.get(DATA_MODE); }
	public float getBaseYaw() { return this.entityData.get(DATA_YAW); }
	public float getBasePitch() { return this.entityData.get(DATA_PITCH); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public float getVfxScale() { return this.entityData.get(DATA_SCALE); }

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
