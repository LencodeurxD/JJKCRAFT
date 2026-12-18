package com.jjkcraft.entity;

import com.jjkcraft.combat.CombatHit;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.spell.BlackKnifeStarManager;
import net.minecraft.core.particles.DustParticleOptions;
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

/**
 * Etoile a 6 branches du Roaring Knight :
 * - file tout droit le long d'un rayon du cone en traversant et depassant la zone cible ;
 * - au snap (t=88), seules les etoiles encore dans le cone [3.5..21.5] sont attirees en arriere ;
 * - elles passent en rouge #EE1C24 avec 4 faisceaux en X puis explosent en cascade en 8 eclats.
 */
public class BlackKnifeStarEntity extends Entity implements SpellOrb {
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(BlackKnifeStarEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_CAST_AGE =
		SynchedEntityData.defineId(BlackKnifeStarEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_INDEX =
		SynchedEntityData.defineId(BlackKnifeStarEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_CAUGHT =
		SynchedEntityData.defineId(BlackKnifeStarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_EXPLODE_TICK =
		SynchedEntityData.defineId(BlackKnifeStarEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions RED_SPARK = new DustParticleOptions(0xFFEE1C24, 1.15f);

	@Nullable
	private UUID ownerUuid;
	private int castId = 0;
	private Vec3 castOrigin = Vec3.ZERO;
	private Vec3 rayVelocity = Vec3.ZERO;
	private Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 snapPos = Vec3.ZERO;
	private int spawnCastTick = 0;
	private boolean pullEvaluated = false;
	private boolean exploded = false;
	private final Set<UUID> grazedTargets = new HashSet<>();

	public BlackKnifeStarEntity(EntityType<? extends BlackKnifeStarEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_CAST_AGE, 0);
		builder.define(DATA_INDEX, 0);
		builder.define(DATA_CAUGHT, false);
		builder.define(DATA_EXPLODE_TICK, BlackKnifeParameters.STAR_EXPLODE_TICK);
	}

	public void configure(
		ServerPlayer owner,
		int castId,
		int starIndex,
		int currentCastTick,
		Vec3 castOrigin,
		Vec3 startPos,
		Vec3 rayVelocity,
		Vec3 aimDir
	) {
		this.ownerUuid = owner.getUUID();
		this.castId = castId;
		this.spawnCastTick = currentCastTick;
		this.castOrigin = castOrigin;
		this.rayVelocity = rayVelocity;
		this.aimDir = aimDir.lengthSqr() > 1.0e-6 ? aimDir.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.snapPos = startPos;
		this.pullEvaluated = false;
		this.exploded = false;
		this.setPos(startPos.x, startPos.y, startPos.z);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_CAST_AGE, currentCastTick);
		this.entityData.set(DATA_INDEX, starIndex);
		this.entityData.set(DATA_CAUGHT, false);
		this.entityData.set(DATA_EXPLODE_TICK, BlackKnifeParameters.STAR_EXPLODE_TICK);
		OrbSafety.track(this);
	}

	@Override
	public void tick() {
		super.tick();
		Level level = this.level();
		if (level.isClientSide()) {
			int castAge = getCastAge();
			if (isCaught()
				&& castAge >= BlackKnifeParameters.STAR_RED_FLASH_TICK
				&& castAge < getExplodeTick()
				&& (castAge % 3 == 0)) {
				level.addParticle(RED_SPARK, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
			}
			return;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		int age = getAgeTicks() + 1;
		int castAge = this.spawnCastTick + age;
		this.entityData.set(DATA_AGE_TICKS, age);
		this.entityData.set(DATA_CAST_AGE, castAge);

		// Au tick du snap (t=88), on verifie si cette etoile est encore dans la zone du cone
		if (!this.pullEvaluated && castAge >= BlackKnifeParameters.STAR_PAUSE_TICK) {
			this.pullEvaluated = true;
			double forwardDist = this.position().subtract(this.castOrigin).dot(this.aimDir);
			if (forwardDist >= BlackKnifeParameters.STAR_CAPTURE_MIN_DIST
				&& forwardDist <= BlackKnifeParameters.STAR_CAPTURE_MAX_DIST) {
				this.snapPos = this.position();
				this.entityData.set(DATA_CAUGHT, true);
				int cascadeOffset = (int) Math.round(
					Mth.clamp((forwardDist - BlackKnifeParameters.STAR_CAPTURE_MIN_DIST)
						/ (BlackKnifeParameters.STAR_CAPTURE_MAX_DIST - BlackKnifeParameters.STAR_CAPTURE_MIN_DIST), 0.0, 1.0) * 5.0
				);
				this.entityData.set(DATA_EXPLODE_TICK, BlackKnifeParameters.STAR_EXPLODE_TICK + cascadeOffset);
			}
		}

		if (!isCaught()) {
			// Etoile libre : traverse la zone et accelere hors de l'ecran apres le snap
			Vec3 prev = this.position();
			double driftScale = castAge > BlackKnifeParameters.STAR_PAUSE_TICK ? 1.45 : 1.0;
			Vec3 next = prev.add(this.rayVelocity.scale(driftScale));
			this.setPos(next.x, next.y, next.z);
			applyFlybyGraze(serverLevel, prev, next);
			double dist = next.subtract(this.castOrigin).dot(this.aimDir);
			if (dist > BlackKnifeParameters.STAR_DESPAWN_DIST || castAge > BlackKnifeParameters.STAR_RED_FLASH_TICK + 2) {
				this.discard();
			}
			return;
		}

		int explodeTick = getExplodeTick();
		if (castAge >= explodeTick + 4) {
			this.discard();
			return;
		}

		// Etoile attrapee : freine et est attiree en arriere vers le Knight
		float pullT = Mth.clamp((castAge - BlackKnifeParameters.STAR_PAUSE_TICK) / 15.0f, 0.0f, 1.0f);
		float pullEase = 1.0f - (1.0f - pullT) * (1.0f - pullT) * (1.0f - pullT);
		double pullDist = 2.4 * pullEase;
		Vec3 pos = this.snapPos.subtract(this.aimDir.scale(pullDist));
		this.setPos(pos.x, pos.y, pos.z);

		if (!this.exploded && castAge >= explodeTick) {
			this.exploded = true;
			detonate(serverLevel, pos);
		}
	}

	private void applyFlybyGraze(ServerLevel level, Vec3 start, Vec3 end) {
		ServerPlayer owner = this.ownerUuid != null ? level.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		if (owner == null) {
			return;
		}
		AABB sweep = new AABB(start, end).inflate(0.95);
		List<LivingEntity> candidates = level.getEntitiesOfClass(
			LivingEntity.class, sweep,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
				&& (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);
		for (LivingEntity target : candidates) {
			if (grazedTargets.contains(target.getUUID())) {
				continue;
			}
			if (target.getBoundingBox().inflate(0.65).clip(start, end).isPresent()) {
				grazedTargets.add(target.getUUID());
				float dmg = BlackKnifeStarManager.consumeDamageBudget(
					this.castId, target.getUUID(), (float) BlackKnifeParameters.STAR_GRAZE_DAMAGE);
				if (dmg > 0.0f) {
					CombatHit.hit(level, owner, target, dmg, this.rayVelocity, 0.16, 0.06, 5);
				}
			}
		}
	}

	private void detonate(ServerLevel level, Vec3 center) {
		ServerPlayer owner = this.ownerUuid != null ? level.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 10, 0.35, 0.35, 0.35, 0.30);

		double r = BlackKnifeParameters.STAR_BURST_RADIUS;
		AABB box = new AABB(center, center).inflate(r);
		List<LivingEntity> targets = level.getEntitiesOfClass(
			LivingEntity.class, box,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb)
				&& (this.ownerUuid == null || !e.getUUID().equals(this.ownerUuid))
		);
		for (LivingEntity target : targets) {
			if (target.position().distanceToSqr(center) > r * r + 2.0) {
				continue;
			}
			float dmg = BlackKnifeStarManager.consumeDamageBudget(
				this.castId, target.getUUID(), BlackKnifeParameters.STAR_BURST_DAMAGE);
			if (dmg > 0.0f && owner != null) {
				Vec3 push = target.position().subtract(center);
				CombatHit.hit(level, owner, target, dmg, push, 0.40, 0.18, BlackKnifeParameters.STAR_HITSTUN_TICKS);
			}
		}

		int shards = BlackKnifeParameters.STAR_SHARDS_PER_STAR;
		Vec3 up = Math.abs(this.aimDir.y) > 0.95 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = this.aimDir.cross(up).normalize();
		Vec3 camUp = right.cross(this.aimDir).normalize();
		int idx = getStarIndex();
		for (int s = 0; s < shards; s++) {
			double angle = (s / (double) shards) * Math.PI * 2.0 + (idx * 0.41);
			double depthBias = ((s % 2 == 0) ? 0.38 : -0.22);
			Vec3 dir = right.scale(Math.cos(angle))
				.add(camUp.scale(Math.sin(angle)))
				.add(this.aimDir.scale(depthBias))
				.normalize();
			BlackKnifeShardEntity shard = new BlackKnifeShardEntity(ModEntityTypes.BLACK_KNIFE_SHARD, level);
			shard.launch(this.ownerUuid, this.castId, center, dir, BlackKnifeParameters.STAR_SHARD_SPEED, idx * 31 + s);
			level.addFreshEntity(shard);
		}
	}

	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public int getCastAge() { return this.entityData.get(DATA_CAST_AGE); }
	public int getStarIndex() { return this.entityData.get(DATA_INDEX); }
	public boolean isCaught() { return this.entityData.get(DATA_CAUGHT); }
	public int getExplodeTick() { return this.entityData.get(DATA_EXPLODE_TICK); }
	public int getSpawnCastTick() { return this.spawnCastTick; }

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
