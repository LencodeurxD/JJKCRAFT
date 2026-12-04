package com.jjkcraft.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

    private static final DustParticleOptions CYAN_ENERGY_DUST = new DustParticleOptions(0x38BDF8, 1.0f);
    private static final DustParticleOptions WHITE_ENERGY_DUST = new DustParticleOptions(0xFFFFFF, 0.85f);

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

    /** Domaine sans lanceur (commande de test) : personne n'est proprietaire, tout le monde est une victime. */
    public void initDomainOwnerless(float radius, float facingYawDeg) {
        this.ownerUuid = null;
        this.entityData.set(DATA_OWNER_ID, -1);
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
    public int getClientPhaseTicks() {
        // Quand le serveur change de phase, getPhase() renvoie tout de suite la nouvelle valeur alors que tick()
        // n'a pas encore remis le compteur a zero : sans ce garde-fou, 1 a 3 images sont dessinees avec la
        // progression de l'ancienne phase (lignes qui apparaissent puis disparaissent, flash du monde, etc.).
        return getPhase() != this.lastClientPhase ? 0 : this.clientPhaseTicks;
    }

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
            } else {
                this.clientPhaseTicks++;
            }
            this.clientVisualTicks++;
            spawnMinimalCues(phase);
        }
    }

    private void spawnMinimalCues(int phase) {
        if (phase != PHASE_HAND_SIGN) {
            return;
        }
        RandomSource rng = this.level().getRandom();
        Vec3 center = this.position();
        Entity owner = getOwnerEntityId() >= 0 ? this.level().getEntity(getOwnerEntityId()) : null;
        Vec3 target = owner != null ? owner.getEyePosition() : center.add(0.0, 1.4, 0.0);
        for (int i = 0; i < 3; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            double dist = 1.6 + rng.nextDouble() * 2.0;
            double px = target.x + Math.cos(ang) * dist;
            double py = target.y + (rng.nextDouble() - 0.5) * 1.2;
            double pz = target.z + Math.sin(ang) * dist;
            Vec3 vel = target.subtract(px, py, pz).scale(0.14);
            this.level().addParticle(
                rng.nextBoolean() ? CYAN_ENERGY_DUST : WHITE_ENERGY_DUST,
                px, py, pz, vel.x, vel.y, vel.z
            );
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
