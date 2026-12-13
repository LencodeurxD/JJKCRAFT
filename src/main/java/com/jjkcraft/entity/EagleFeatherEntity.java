package com.jjkcraft.entity;

import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Projectile Plume Écarlate [Z] :
 * - Très rapide (2.6 blocs/tick = 52 blocs/s).
 * - Perce toutes les entités sur la trajectoire (4 dégâts une fois par cible).
 * - Ne s'arrête qu'au contact d'un bloc solide (puis reste brièvement plantée avant de disparaître).
 */
public class EagleFeatherEntity extends Entity implements SpellOrb {
	public static final double SPEED_BLOCKS_PER_TICK = 2.6;
	public static final float FEATHER_DAMAGE = 4.0f;
	public static final int MAX_FLIGHT_TICKS = 60;
	public static final int STUCK_LIFE_TICKS = 10;

	private static final EntityDataAccessor<Float> DATA_BASE_YAW =
		SynchedEntityData.defineId(EagleFeatherEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_BASE_PITCH =
		SynchedEntityData.defineId(EagleFeatherEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_ROLL =
		SynchedEntityData.defineId(EagleFeatherEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> DATA_STUCK =
		SynchedEntityData.defineId(EagleFeatherEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(EagleFeatherEntity.class, EntityDataSerializers.INT);

	@Nullable
	private UUID ownerUuid;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private int flightTicks = 0;
	private int stuckTicks = 0;
	private final Set<UUID> hitEntities = new HashSet<>();

	public EagleFeatherEntity(EntityType<? extends EagleFeatherEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_BASE_YAW, 0.0f);
		builder.define(DATA_BASE_PITCH, 0.0f);
		builder.define(DATA_ROLL, 0.0f);
		builder.define(DATA_STUCK, false);
		builder.define(DATA_AGE_TICKS, 0);
	}

	public void launch(ServerPlayer owner, Vec3 spawnPos, Vec3 direction, float rollRad) {
		this.ownerUuid = owner.getUUID();
		this.forwardDir = direction.lengthSqr() > 1.0e-6 ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
		double horiz = Math.sqrt(this.forwardDir.x * this.forwardDir.x + this.forwardDir.z * this.forwardDir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-this.forwardDir.x, this.forwardDir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(this.forwardDir.y, Math.max(1.0e-5, horiz)));

		this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		this.setYRot(yaw);
		this.setXRot(pitch);
		this.entityData.set(DATA_BASE_YAW, yaw);
		this.entityData.set(DATA_BASE_PITCH, pitch);
		this.entityData.set(DATA_ROLL, rollRad);
		this.entityData.set(DATA_STUCK, false);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.flightTicks = 0;
		this.stuckTicks = 0;
		OrbSafety.track(this);

		// Vérifie immédiatement l'espace entre l'œil et le point d'apparition pour les cibles à bout portant
		if (owner.level() instanceof ServerLevel serverLevel) {
			Vec3 eye = owner.getEyePosition();
			sweepPierceEntities(serverLevel, eye, spawnPos);
		}
	}

	@Override
	public void tick() {
		super.tick();
		Level level = this.level();
		int age = getAgeTicks();

		if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
			this.entityData.set(DATA_AGE_TICKS, age + 1);
			if (isStuck()) {
				this.stuckTicks++;
				if (this.stuckTicks >= STUCK_LIFE_TICKS) {
					this.discard();
				}
				return;
			}

			Vec3 start = this.position();
			Vec3 next = start.add(this.forwardDir.scale(SPEED_BLOCKS_PER_TICK));
			BlockHitResult blockHit = serverLevel.clip(new ClipContext(
				start, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
			));
			Vec3 segEnd = (blockHit.getType() == HitResult.Type.BLOCK) ? blockHit.getLocation() : next;

			// Perce toutes les entités sans jamais arrêter la plume
			sweepPierceEntities(serverLevel, start, segEnd);

			if (blockHit.getType() == HitResult.Type.BLOCK) {
				Vec3 stopPos = blockHit.getLocation().subtract(this.forwardDir.scale(0.06));
				this.setPos(stopPos.x, stopPos.y, stopPos.z);
				this.entityData.set(DATA_STUCK, true);
				this.stuckTicks = 0;
				serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, stopPos.x, stopPos.y, stopPos.z, 6, 0.12, 0.12, 0.12, 0.10);
				serverLevel.playSound(null, stopPos.x, stopPos.y, stopPos.z, ModSounds.EAGLE_FEATHER_STICK, SoundSource.PLAYERS, 0.7f, 0.95f + serverLevel.getRandom().nextFloat() * 0.1f);
				return;
			}

			this.setPos(next.x, next.y, next.z);
			this.flightTicks++;
			if (this.flightTicks >= MAX_FLIGHT_TICKS) {
				this.discard();
			}
		} else {
			if (!isStuck()) {
				Vec3 dir = SukunaSlashEntity.computeForwardFromAngles(getBaseYaw(), getBasePitch());
				Vec3 p = this.position();
				for (int i = 0; i < 2; i++) {
					Vec3 trailPos = p.add(dir.scale(SPEED_BLOCKS_PER_TICK * (i / 2.0)));
					level.addParticle(
						ParticleTypes.ELECTRIC_SPARK,
						trailPos.x, trailPos.y, trailPos.z,
						-dir.x * 0.05, -dir.y * 0.05, -dir.z * 0.05
					);
				}
				this.setPos(
					p.x + dir.x * SPEED_BLOCKS_PER_TICK,
					p.y + dir.y * SPEED_BLOCKS_PER_TICK,
					p.z + dir.z * SPEED_BLOCKS_PER_TICK
				);
			}
		}
	}

	private void sweepPierceEntities(ServerLevel serverLevel, Vec3 start, Vec3 end) {
		AABB box = new AABB(start, end).inflate(0.45);
		List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(
			LivingEntity.class,
			box,
			e -> e.isAlive() && !e.isSpectator() && (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);
		if (candidates.isEmpty()) {
			return;
		}
		ServerPlayer owner = this.ownerUuid != null ? serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		DamageSource source = owner != null
			? serverLevel.damageSources().playerAttack(owner)
			: serverLevel.damageSources().magic();

		for (LivingEntity target : candidates) {
			if (hitEntities.contains(target.getUUID())) {
				continue;
			}
			AABB hitBox = target.getBoundingBox().inflate(0.36);
			if (hitBox.contains(start) || hitBox.contains(end) || hitBox.clip(start, end).isPresent()) {
				hitEntities.add(target.getUUID());
				((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
				target.hurtServer(serverLevel, source, FEATHER_DAMAGE);
				Vec3 hitPos = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				if (owner != null) {
					EagleVfxEntity.spawnHit(serverLevel, owner, hitPos);
				}
				serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z, ModSounds.EAGLE_FEATHER_HIT, SoundSource.PLAYERS, 0.8f, 0.92f + serverLevel.getRandom().nextFloat() * 0.16f);
			}
		}
	}

	public float getBaseYaw() { return this.entityData.get(DATA_BASE_YAW); }
	public float getBasePitch() { return this.entityData.get(DATA_BASE_PITCH); }
	public float getRoll() { return this.entityData.get(DATA_ROLL); }
	public boolean isStuck() { return this.entityData.get(DATA_STUCK); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }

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
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 40000.0; }
	@Override
	protected void readAdditionalSaveData(ValueInput input) {}
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
