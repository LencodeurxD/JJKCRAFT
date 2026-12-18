package com.jjkcraft.entity;

import com.jjkcraft.combat.CombatHit;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.spell.BlackKnifeStarManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 * Éclat ailé blanc/noir issu de l'explosion des étoiles rouges (frames 0..3 de knight_star_shard_sheet.png).
 */
public class BlackKnifeShardEntity extends Entity implements SpellOrb {
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(BlackKnifeShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_PITCH =
		SynchedEntityData.defineId(BlackKnifeShardEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(BlackKnifeShardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_SEED =
		SynchedEntityData.defineId(BlackKnifeShardEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions WHITE_TRAIL = new DustParticleOptions(0xFFFFFFFF, 0.70f);

	@Nullable
	private UUID ownerUuid;
	private int castId = 0;
	private Vec3 velocity = Vec3.ZERO;
	private final Set<UUID> hitEntities = new HashSet<>();

	public BlackKnifeShardEntity(EntityType<? extends BlackKnifeShardEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_PITCH, 0.0f);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_SEED, 0);
	}

	public void launch(@Nullable UUID ownerUuid, int castId, Vec3 origin, Vec3 direction, double speed, int seed) {
		this.ownerUuid = ownerUuid;
		this.castId = castId;
		Vec3 dir = direction.lengthSqr() > 1.0e-6 ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.velocity = dir.scale(speed);
		double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(dir.y, Math.max(1.0e-5, horiz)));
		this.setPos(origin.x, origin.y, origin.z);
		this.entityData.set(DATA_YAW, yaw);
		this.entityData.set(DATA_PITCH, pitch);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_SEED, seed);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		Level level = this.level();
		int age = getAgeTicks();
		if (level.isClientSide()) {
			if (age % 2 == 0) {
				level.addParticle(WHITE_TRAIL, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
			}
			return;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}
		if (age >= BlackKnifeParameters.STAR_SHARD_LIFE_TICKS) {
			this.discard();
			return;
		}
		this.entityData.set(DATA_AGE_TICKS, age + 1);

		Vec3 start = this.position();
		Vec3 next = start.add(this.velocity);
		BlockHitResult blockHit = serverLevel.clip(new ClipContext(
			start, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
		));
		Vec3 end = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : next;

		ServerPlayer owner = this.ownerUuid != null ? serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		AABB sweep = new AABB(start, end).inflate(0.95);
		List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(
			LivingEntity.class, sweep,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
				&& (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);
		for (LivingEntity target : candidates) {
			if (hitEntities.contains(target.getUUID())) {
				continue;
			}
			if (target.getBoundingBox().inflate(0.65).clip(start, end).isPresent()) {
				hitEntities.add(target.getUUID());
				float dmg = BlackKnifeStarManager.consumeDamageBudget(this.castId, target.getUUID(), BlackKnifeParameters.STAR_SHARD_DAMAGE);
				if (dmg > 0.0f && owner != null) {
					CombatHit.hit(serverLevel, owner, target, dmg, this.velocity, 0.18, 0.08, 4);
				}
			}
		}

		if (blockHit.getType() == HitResult.Type.BLOCK) {
			this.discard();
			return;
		}
		this.setPos(next.x, next.y, next.z);
	}

	public float getBaseYaw() { return this.entityData.get(DATA_YAW); }
	public float getBasePitch() { return this.entityData.get(DATA_PITCH); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public int getSeed() { return this.entityData.get(DATA_SEED); }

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
