package com.jjkcraft.entity;

import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import com.jjkcraft.parameter.SukunaParameters;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

import java.util.List;
import java.util.UUID;

/** Flèche de feu de Fuga et son pilier d'impact. Les blocs ne sont jamais modifiés. */
public class FugaArrowEntity extends Entity {
	private static final EntityDataAccessor<Boolean> DATA_EXPLODING =
		SynchedEntityData.defineId(FugaArrowEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_AGE =
		SynchedEntityData.defineId(FugaArrowEntity.class, EntityDataSerializers.INT);
	private static final DustParticleOptions EMBER_DUST = new DustParticleOptions(0xFFFF741B, 1.35f);
	private static final DustParticleOptions CORE_DUST = new DustParticleOptions(0xFFFFC14A, 1.05f);

	@Nullable private UUID ownerUuid;
	private Vec3 direction = new Vec3(0, 0, 1);
	private int flightTicks;

	public FugaArrowEntity(EntityType<? extends FugaArrowEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_EXPLODING, false);
		builder.define(DATA_AGE, 0);
	}

	public void launch(ServerPlayer owner, Vec3 origin, Vec3 aim) {
		ownerUuid = owner.getUUID();
		direction = aim.lengthSqr() > 1.0e-6 ? aim.normalize() : new Vec3(0, 0, 1);
		setPos(origin.x, origin.y, origin.z);
		setDeltaMovement(direction.scale(SukunaParameters.FUGA_ARROW_SPEED));
		setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
		setXRot((float) -Math.toDegrees(Math.atan2(direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z))));
	}

	@Override
	public void tick() {
		super.tick();
		int age = entityData.get(DATA_AGE);
		if (level().isClientSide()) {
			emitClientVfx(age);
			return;
		}
		if (isExploding()) {
			if (age + 1 >= SukunaParameters.FUGA_PILLAR_LIFETIME_TICKS) discard();
			else entityData.set(DATA_AGE, age + 1);
			return;
		}
		if (!(level() instanceof ServerLevel serverLevel)) return;
		if (flightTicks++ >= SukunaParameters.FUGA_ARROW_LIFETIME_TICKS) {
			discard();
			return;
		}
		Vec3 start = position();
		Vec3 end = start.add(direction.scale(SukunaParameters.FUGA_ARROW_SPEED));
		BlockHitResult blockHit = serverLevel.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 stop = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : end;
		LivingEntity hitTarget = findTarget(serverLevel, start, stop);
		if (hitTarget != null) {
			beginExplosion(serverLevel, hitTarget.position().add(0, hitTarget.getBbHeight() * 0.45, 0));
		} else if (blockHit.getType() == HitResult.Type.BLOCK) {
			beginExplosion(serverLevel, blockHit.getLocation());
		} else {
			setPos(end.x, end.y, end.z);
		}
	}

	@Nullable
	private LivingEntity findTarget(ServerLevel level, Vec3 start, Vec3 end) {
		AABB sweep = new AABB(start, end).inflate(0.45);
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, sweep,
			entity -> entity.isAlive() && !entity.isSpectator() && (ownerUuid == null || !ownerUuid.equals(entity.getUUID())));
		LivingEntity closest = null;
		double closestDistance = Double.MAX_VALUE;
		for (LivingEntity target : targets) {
			var clip = target.getBoundingBox().inflate(0.22).clip(start, end);
			if (clip.isPresent()) {
				double distance = start.distanceToSqr(clip.get());
				if (distance < closestDistance) {
					closest = target;
					closestDistance = distance;
				}
			}
		}
		return closest;
	}

	private void beginExplosion(ServerLevel level, Vec3 impact) {
		setPos(impact.x, impact.y, impact.z);
		entityData.set(DATA_EXPLODING, true);
		entityData.set(DATA_AGE, 0);
		ServerPlayer owner = ownerUuid == null ? null : level.getServer().getPlayerList().getPlayer(ownerUuid);
		DamageSource source = owner == null ? level.damageSources().magic() : level.damageSources().playerAttack(owner);
		double radius = SukunaParameters.FUGA_PILLAR_RADIUS;
		double height = SukunaParameters.FUGA_PILLAR_HEIGHT;
		AABB damageBox = new AABB(impact.x - radius, impact.y - 1.0, impact.z - radius,
			impact.x + radius, impact.y + height, impact.z + radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, damageBox,
			entity -> entity.isAlive() && !entity.isSpectator() && (ownerUuid == null || !ownerUuid.equals(entity.getUUID())))) {
			// Le pilier se resserre vers le haut, comme une colonne de feu qui jaillit du sol.
			double relY = target.getY() - impact.y;
			double allowedRadius = radius * (1.0 - 0.52 * Math.max(0.0, relY / height));
			if (relY <= height && target.position().distanceToSqr(new Vec3(impact.x, target.getY(), impact.z)) <= allowedRadius * allowedRadius) {
				((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
				target.hurtServer(level, source, SukunaParameters.FUGA_DAMAGE);
			}
		}
		level.playSound(null, impact.x, impact.y, impact.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, 0.68f);
		level.playSound(null, impact.x, impact.y, impact.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.55f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y + 1.5, impact.z, 1, 0, 0, 0, 0);
	}

	private void emitClientVfx(int age) {
		Vec3 p = position();
		if (!isExploding()) {
			Vec3 dir = directionFromRotation();
			for (int i = 0; i < 5; i++) {
				double back = i * 0.19;
				double x = p.x - dir.x * back, y = p.y - dir.y * back, z = p.z - dir.z * back;
				level().addParticle(ParticleTypes.FLAME,
					x, y, z, -dir.x * 0.025, -dir.y * 0.025, -dir.z * 0.025);
				level().addParticle(i % 2 == 0 ? CORE_DUST : EMBER_DUST,
					x, y, z, -dir.x * 0.04, 0.015, -dir.z * 0.04);
			}
			level().addParticle(CORE_DUST, p.x, p.y, p.z, 0, 0, 0);
			return;
		}

		float expansion = Math.min(1.0f, age / 4.0f);
		float spread = 0.35f + expansion * (float) SukunaParameters.FUGA_PILLAR_RADIUS;
		float height = (float) SukunaParameters.FUGA_PILLAR_HEIGHT;

		// Deux spirales opposées donnent une colonne continue, au lieu de flammes dispersées.
		for (int i = 0; i < 28; i++) {
			double t = i / 28.0;
			double y = p.y + 0.25 + t * (height - 0.5);
			double angle = t * Math.PI * 4.0 + age * 0.24 + (i % 2) * Math.PI;
			double radius = spread * (0.32 + 0.68 * t);
			double x = p.x + Math.cos(angle) * radius;
			double z = p.z + Math.sin(angle) * radius;
			level().addParticle(ParticleTypes.FLAME,
				x, y, z, Math.cos(angle) * 0.025, 0.10 + level().getRandom().nextDouble() * 0.08,
				Math.sin(angle) * 0.025);
			if (i % 3 == 0) level().addParticle(EMBER_DUST, x, y, z,
				Math.cos(angle) * 0.045, 0.035, Math.sin(angle) * 0.045);
		}

		// L'anneau s'écarte du point d'impact pendant les premières secondes.
		if (age < 10 && age % 2 == 0) {
			double ring = 0.55 + expansion * (SukunaParameters.FUGA_PILLAR_RADIUS + 0.65);
			for (int i = 0; i < 20; i++) {
				double angle = i * Math.PI * 2.0 / 20.0 + age * 0.035;
				double x = p.x + Math.cos(angle) * ring;
				double z = p.z + Math.sin(angle) * ring;
				level().addParticle(i % 4 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
					x, p.y + 0.12, z, Math.cos(angle) * 0.08, 0.055, Math.sin(angle) * 0.08);
			}
		}

		// Des braises montent au-dessus du pilier et s'éteignent avec lui.
		if (age % 2 == 0) {
			for (int i = 0; i < 6; i++) {
				double angle = i * Math.PI / 3.0 + age * 0.31;
				double radius = spread * (0.35 + level().getRandom().nextDouble() * 0.7);
				level().addParticle(i % 2 == 0 ? EMBER_DUST : ParticleTypes.CAMPFIRE_COSY_SMOKE,
					p.x + Math.cos(angle) * radius, p.y + height * (0.72 + level().getRandom().nextDouble() * 0.25),
					p.z + Math.sin(angle) * radius, Math.cos(angle) * 0.035,
					0.10 + level().getRandom().nextDouble() * 0.08, Math.sin(angle) * 0.035);
			}
		}

		if (age < 3) {
			for (int i = 0; i < 16; i++) {
				double angle = i * Math.PI * 2.0 / 16.0;
				level().addParticle(ParticleTypes.FLAME,
					p.x, p.y + 0.35, p.z, Math.cos(angle) * (0.22 + age * 0.08),
					0.08 + level().getRandom().nextDouble() * 0.15,
					Math.sin(angle) * (0.22 + age * 0.08));
			}
		}
	}

	private Vec3 directionFromRotation() {
		float yaw = (float) Math.toRadians(getYRot());
		float pitch = (float) Math.toRadians(getXRot());
		return new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
	}

	public boolean isExploding() { return entityData.get(DATA_EXPLODING); }
	public int getAgeTicks() { return entityData.get(DATA_AGE); }
	public float getYawDegrees() { return getYRot(); }
	public float getPitchDegrees() { return getXRot(); }
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 90000.0; }
	@Override protected void readAdditionalSaveData(ValueInput input) {}
	@Override protected void addAdditionalSaveData(ValueOutput output) {}
}
