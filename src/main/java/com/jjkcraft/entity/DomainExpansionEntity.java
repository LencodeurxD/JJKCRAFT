package com.jjkcraft.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class DomainExpansionEntity extends Entity implements SpellOrb {
	public static final int PHASE_HAND_SIGN = 0;
	public static final int PHASE_WARP_TRANSITION = 1;
	public static final int PHASE_EXPANDING = PHASE_WARP_TRANSITION;
	public static final int PHASE_IMPACT = 2;
	public static final int PHASE_ACTIVE = 3;
	public static final int PHASE_COLLAPSING = 4;

	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(DomainExpansionEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
		SynchedEntityData.defineId(DomainExpansionEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_RADIUS =
		SynchedEntityData.defineId(DomainExpansionEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> DATA_YAW =
		SynchedEntityData.defineId(DomainExpansionEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(DomainExpansionEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions CYAN_PIXEL_DUST = new DustParticleOptions(0x38BDF8, 1.15f);
	private static final DustParticleOptions WHITE_PIXEL_DUST = new DustParticleOptions(0xFFFFFF, 0.95f);
	private static final DustParticleOptions PURPLE_WARP_DUST = new DustParticleOptions(0xC026D3, 1.35f);
	private static final DustParticleOptions RED_WARP_DUST = new DustParticleOptions(0xF43F5E, 1.35f);
	private static final DustParticleOptions DEEP_BLUE_DUST = new DustParticleOptions(0x1D4ED8, 1.25f);

	@Nullable
	private UUID ownerUuid;
	private int clientVisualTicks = 0;
	private int clientPhaseTicks = 0;
	private int lastClientPhase = PHASE_HAND_SIGN;

	public DomainExpansionEntity(EntityType<? extends DomainExpansionEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_HAND_SIGN);
		builder.define(DATA_PHASE_TICKS, 0);
		builder.define(DATA_RADIUS, 20.0f);
		builder.define(DATA_YAW, 0.0f);
		builder.define(DATA_OWNER_ID, -1);
	}

	public void initDomain(Entity owner, float radius, float facingYawDeg) {
		this.ownerUuid = owner.getUUID();
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		this.entityData.set(DATA_RADIUS, radius);
		this.entityData.set(DATA_YAW, facingYawDeg);
		this.entityData.set(DATA_PHASE, PHASE_HAND_SIGN);
		this.entityData.set(DATA_PHASE_TICKS, 0);
		OrbSafety.track(this);
	}

	public void setDomainPhase(int phase, int phaseTicks) {
		this.entityData.set(DATA_PHASE, phase);
		this.entityData.set(DATA_PHASE_TICKS, phaseTicks);
	}

	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public int getPhaseTicks() { return this.entityData.get(DATA_PHASE_TICKS); }
	public float getDomainRadius() { return this.entityData.get(DATA_RADIUS); }
	public float getFacingYaw() { return this.entityData.get(DATA_YAW); }
	public int getOwnerEntityId() { return this.entityData.get(DATA_OWNER_ID); }
	public int getClientVisualTicks() { return this.clientVisualTicks; }
	public int getClientPhaseTicks() { return this.clientPhaseTicks; }

	@Override
	@Nullable
	public UUID getOwnerUuid() { return this.ownerUuid; }

	@Override
	public boolean isSpellMode() { return true; }

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			int phase = getPhase();
			if (phase != this.lastClientPhase) {
				this.lastClientPhase = phase;
				this.clientPhaseTicks = 0;
				if (phase == PHASE_IMPACT) {
					spawnImpactBurst();
				}
			} else if (phase != PHASE_IMPACT) {
				this.clientPhaseTicks++;
			}
			if (phase != PHASE_IMPACT) {
				this.clientVisualTicks++;
			}
			spawnClientAmbientPixels(phase);
		}
	}

	private void spawnClientAmbientPixels(int phase) {
		RandomSource rng = this.level().getRandom();
		Vec3 center = this.position();
		float r = getDomainRadius();

		if (phase == PHASE_HAND_SIGN) {
			Entity owner = getOwnerEntityId() >= 0 ? this.level().getEntity(getOwnerEntityId()) : null;
			Vec3 target = owner != null ? owner.getEyePosition() : center.add(0.0, 1.4, 0.0);
			for (int i = 0; i < 4; i++) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				double dist = 1.6 + rng.nextDouble() * 2.2;
				double px = target.x + Math.cos(ang) * dist;
				double py = target.y + (rng.nextDouble() - 0.5) * 1.4;
				double pz = target.z + Math.sin(ang) * dist;
				Vec3 vel = target.subtract(px, py, pz).scale(0.14);
				this.level().addParticle(
					rng.nextBoolean() ? CYAN_PIXEL_DUST : WHITE_PIXEL_DUST,
					px, py, pz, vel.x, vel.y, vel.z
				);
			}
		} else if (phase == PHASE_WARP_TRANSITION) {
			float yawRad = getFacingYaw() * ((float) Math.PI / 180.0f);
			Vec3 flowDir = new Vec3(-Mth.sin(yawRad), 0.12, Mth.cos(yawRad)).normalize().scale(1.45);
			for (int i = 0; i < 20; i++) {
				double ang = rng.nextDouble() * Math.PI * 2.0;
				double dist = 2.0 + rng.nextDouble() * (r * 0.78);
				double px = center.x + Math.cos(ang) * dist - flowDir.x * 6.0;
				double py = center.y + (rng.nextDouble() - 0.25) * r * 0.7;
				double pz = center.z + Math.sin(ang) * dist - flowDir.z * 6.0;
				DustParticleOptions dust = switch (rng.nextInt(5)) {
					case 0, 1 -> PURPLE_WARP_DUST;
					case 2, 3 -> RED_WARP_DUST;
					default -> WHITE_PIXEL_DUST;
				};
				this.level().addParticle(dust, px, py, pz, flowDir.x, flowDir.y, flowDir.z);
			}
		} else if (phase == PHASE_ACTIVE) {
			// Étincelles blanches qui flottent lentement dans le vide (comme des étoiles qui dérivent)
			if (this.tickCount % 2 == 0) {
				for (int i = 0; i < 2; i++) {
					double lon = rng.nextDouble() * Math.PI * 2.0;
					double lat = (rng.nextDouble() - 0.4) * Math.PI * 0.8;
					double dist = r * (0.2 + rng.nextDouble() * 0.65);
					this.level().addParticle(
						ParticleTypes.END_ROD,
						center.x + Math.cos(lat) * Math.cos(lon) * dist,
						center.y + Math.sin(lat) * dist,
						center.z + Math.cos(lat) * Math.sin(lon) * dist,
						(rng.nextDouble() - 0.5) * 0.01, 0.01 + rng.nextDouble() * 0.01, (rng.nextDouble() - 0.5) * 0.01
					);
				}
			}
			for (int i = 0; i < 8; i++) {
				double lon = rng.nextDouble() * Math.PI * 2.0;
				double lat = (rng.nextDouble() - 0.35) * Math.PI * 0.85;
				double dist = r * (0.28 + rng.nextDouble() * 0.58);
				double px = center.x + Math.cos(lat) * Math.cos(lon) * dist;
				double py = center.y + Math.sin(lat) * dist;
				double pz = center.z + Math.cos(lat) * Math.sin(lon) * dist;
				DustParticleOptions dust = switch (rng.nextInt(4)) {
					case 0 -> WHITE_PIXEL_DUST;
					case 1 -> CYAN_PIXEL_DUST;
					case 2 -> DEEP_BLUE_DUST;
					default -> PURPLE_WARP_DUST;
				};
				this.level().addParticle(dust, px, py, pz, 0.0, 0.015, 0.0);
			}
		} else if (phase == PHASE_COLLAPSING) {
			for (int i = 0; i < 14; i++) {
				double lon = rng.nextDouble() * Math.PI * 2.0;
				double lat = (rng.nextDouble() - 0.5) * Math.PI;
				double px = center.x + Mth.cos((float) lat) * Mth.cos((float) lon) * r;
				double py = center.y + Mth.sin((float) lat) * r;
				double pz = center.z + Mth.cos((float) lat) * Mth.sin((float) lon) * r;
				Vec3 outward = new Vec3(px - center.x, py - center.y, pz - center.z).normalize().scale(0.24);
				this.level().addParticle(
					rng.nextFloat() < 0.7f ? WHITE_PIXEL_DUST : CYAN_PIXEL_DUST,
					px, py, pz, outward.x, outward.y, outward.z
				);
			}
		}
	}

	/** Explosion de lumière au moment où le Territoire se déploie : sphère de particules + onde au sol. */
	private void spawnImpactBurst() {
		RandomSource rng = this.level().getRandom();
		Vec3 c = this.position();
		for (int i = 0; i < 220; i++) {
			double dx = rng.nextGaussian();
			double dy = rng.nextGaussian();
			double dz = rng.nextGaussian();
			double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (len < 1.0E-4) {
				continue;
			}
			dx /= len;
			dy /= len;
			dz /= len;
			double speed = 0.6 + rng.nextDouble() * 0.9;
			switch (rng.nextInt(3)) {
				case 0 -> this.level().addParticle(ParticleTypes.END_ROD, c.x + dx * 1.5, c.y + dy * 1.5, c.z + dz * 1.5, dx * speed, dy * speed, dz * speed);
				case 1 -> this.level().addParticle(CYAN_PIXEL_DUST, c.x + dx * 1.5, c.y + dy * 1.5, c.z + dz * 1.5, dx * speed, dy * speed, dz * speed);
				default -> this.level().addParticle(WHITE_PIXEL_DUST, c.x + dx * 1.5, c.y + dy * 1.5, c.z + dz * 1.5, dx * speed, dy * speed, dz * speed);
			}
		}
		for (int i = 0; i < 90; i++) {
			double ang = (i / 90.0) * Math.PI * 2.0;
			double cx = Math.cos(ang);
			double cz = Math.sin(ang);
			this.level().addParticle(ParticleTypes.END_ROD, c.x + cx * 1.2, c.y - 0.4, c.z + cz * 1.2, cx * 1.7, 0.0, cz * 1.7);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}

	@Override
	public boolean shouldBeSaved() { return false; }

	@Override
	public boolean shouldRenderAtSqrDistance(double distSqr) { return distSqr < 65536.0; }
}
