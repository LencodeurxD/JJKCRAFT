package com.jjkcraft.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class MalevolentShrineEntity extends Entity implements SpellOrb {
	public static final int PHASE_EMERGING = 0;
	public static final int PHASE_ACTIVE = 1;
	public static final int PHASE_COLLAPSING = 2;

	private static final long MAX_WALL_LIFETIME_NS = 41_500_000_000L;

	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_AGE_TICKS =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_FACING_YAW =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_RISE_PROGRESS =
		SynchedEntityData.defineId(MalevolentShrineEntity.class, EntityDataSerializers.FLOAT);

	@Nullable
	private UUID ownerUuid;
	private final long spawnNanos = System.nanoTime();

	/** Côté client uniquement : tick d'âge où l'émergence / l'effondrement ont réellement commencé (animation). */
	private int clientEmergeStart = -1;
	private int clientCollapseStart = -1;

	public MalevolentShrineEntity(EntityType<? extends MalevolentShrineEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_EMERGING);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_FACING_YAW, 0.0f);
		builder.define(DATA_RISE_PROGRESS, 0.0f);
	}

	public void initShrine(Entity owner, float facingYawDeg) {
		this.ownerUuid = owner.getUUID();
		this.entityData.set(DATA_PHASE, PHASE_EMERGING);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_FACING_YAW, facingYawDeg);
		this.entityData.set(DATA_RISE_PROGRESS, 0.01f);
		this.setYRot(facingYawDeg);
		OrbSafety.track(this);
	}

	/** Autel sans lanceur (commande de test) : fakeOwnerId sert seulement a retrouver et nettoyer l'entite. */
	public void initShrineOwnerless(UUID fakeOwnerId, float facingYawDeg) {
		this.ownerUuid = fakeOwnerId;
		this.entityData.set(DATA_PHASE, PHASE_EMERGING);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_FACING_YAW, facingYawDeg);
		this.entityData.set(DATA_RISE_PROGRESS, 0.01f);
		this.setYRot(facingYawDeg);
		OrbSafety.track(this);
	}

	public void setPhase(int phase) {
		this.entityData.set(DATA_PHASE, phase);
	}

	public void setRiseProgress(float progress) {
		this.entityData.set(DATA_RISE_PROGRESS, Mth.clamp(progress, 0.0f, 1.0f));
	}

	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public int getAgeTicks() { return this.entityData.get(DATA_AGE_TICKS); }
	public float getFacingYaw() { return this.entityData.get(DATA_FACING_YAW); }
	public float getRiseProgress() { return this.entityData.get(DATA_RISE_PROGRESS); }

	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide()) {
			if (System.nanoTime() - this.spawnNanos > MAX_WALL_LIFETIME_NS) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, getAgeTicks() + 1);
		} else {
			int age = getAgeTicks();
			int phase = getPhase();
			if (clientEmergeStart < 0) {
				if (phase == PHASE_EMERGING && getRiseProgress() > 0.06f) {
					clientEmergeStart = age;
				} else if (phase != PHASE_EMERGING) {
					// Arrivé en cours de route : le temple est déjà entièrement déployé
					clientEmergeStart = age - 400;
				}
			}
			if (clientCollapseStart < 0 && phase == PHASE_COLLAPSING) {
				clientCollapseStart = age;
			}
		}
	}

	/** Ticks écoulés depuis le début de l'émergence (très grand si déjà déployé ; 0 avant le début). */
	public float getEmergeTicks(float partialTick) {
		if (clientEmergeStart < 0) {
			return 0.0f;
		}
		return Math.max(0.0f, getAgeTicks() - clientEmergeStart + partialTick);
	}

	/** Ticks écoulés depuis le début de l'effondrement, ou -1 s'il n'a pas commencé. */
	public float getCollapseTicks(float partialTick) {
		if (clientCollapseStart < 0) {
			return -1.0f;
		}
		return Math.max(0.0f, getAgeTicks() - clientCollapseStart + partialTick);
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() { return ownerUuid; }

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
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 90000.0;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
