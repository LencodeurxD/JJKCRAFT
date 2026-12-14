package com.jjkcraft.entity;

import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class HollowPurpleEntity extends Entity implements SpellOrb {
	public static final int PHASE_IDLE = 0;
	public static final int PHASE_HOLD_RED = 1;
	public static final int PHASE_HOLD_BLUE = 2;
	public static final int PHASE_CONVERGING = 3;
	public static final int PHASE_EMERGING = 4;
	public static final int PHASE_READY_HOLD = 5;
	public static final int PHASE_IMPACT_FREEZE = 6;
	public static final int PHASE_TRAVELING = 7;

	public static final float COMPONENT_SCALE = 1.20f;
	public static final float PURPLE_FINAL_SCALE = 2.40f;

	public static final int CONVERGE_TICKS = 25;
	public static final int EMERGE_TICKS = 28;
	public static final int FREEZE_TICKS = 10;
	public static final double MAX_TRAVEL_BLOCKS = 100.0;
	public static final double TRAVEL_SPEED_PER_TICK = 2.2;
	public static final int TUNNEL_HALF_EXTENT = 3;
	public static final double TUNNEL_RADIUS = 3.65;
	private static final int SILENT_ERASE_FLAGS = 2 | 16 | 32;

	// Configuration Attaque 7 — Hollow Purple lancement direct (touche 7)
	public static final double DIRECT_SPEED_PER_TICK = 4.2; // traversée extrêmement rapide
	public static final double DIRECT_IMPACT_RADIUS = 8.0;  // rayon d'impact 8 blocs
	public static final float DIRECT_DAMAGE = GojoParameters.HOLLOW_PURPLE_DAMAGE;        // lourds dégâts uniques par cible
	public static final int DIRECT_VICTIM_STUN_TICKS = 20;  // paralysie 1.0 seconde

	private static final EntityDataAccessor<Integer> DATA_PHASE =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PHASE_TICKS =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DATA_PURPLE_FORMATION =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
		SynchedEntityData.defineId(HollowPurpleEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(0xC026D3, 1.5f);
	private static final DustParticleOptions VOID_DUST = new DustParticleOptions(0xE9D5FF, 1.2f);
	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFF1E42, 1.2f);
	private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(0x38BDF8, 1.2f);

	@Nullable
	private UUID ownerUuid;
	private Vec3 anchorOrigin = Vec3.ZERO;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 rightAxis = new Vec3(1.0, 0.0, 0.0);
	private Vec3 upAxis = new Vec3(0.0, 1.0, 0.0);
	private double distanceTraveled = 0.0;
	private double directMaxRange = MAX_TRAVEL_BLOCKS;
	private boolean directMode = false;
	private int phaseTicks = 0;

	private final Set<UUID> directHitEntities = new HashSet<>();

	private int clientPhaseTicks = 0;
	private int clientVisualTicks = 0;
	private int lastClientPhase = PHASE_IDLE;

	public HollowPurpleEntity(EntityType<? extends HollowPurpleEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_PHASE, PHASE_IDLE);
		builder.define(DATA_PHASE_TICKS, 0);
		builder.define(DATA_PURPLE_FORMATION, 0.0f);
		builder.define(DATA_OWNER_ID, -1);
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() { return this.ownerUuid; }

	@Override
	public boolean isSpellMode() { return true; }

	public int getPhase() { return this.entityData.get(DATA_PHASE); }
	public int getPhaseTicks() { return this.entityData.get(DATA_PHASE_TICKS); }
	public float getPurpleFormation() { return this.entityData.get(DATA_PURPLE_FORMATION); }
	public int getOwnerEntityId() { return this.entityData.get(DATA_OWNER_ID); }
	public int getClientPhaseTicks() { return this.clientPhaseTicks; }
	public int getClientVisualTicks() { return this.clientVisualTicks; }
	public boolean isFusing() { int p = getPhase(); return p == PHASE_CONVERGING || p == PHASE_EMERGING; }
	public boolean isReadyHold() { return getPhase() == PHASE_READY_HOLD; }
	public boolean isFired() { return getPhase() >= PHASE_IMPACT_FREEZE; }

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (this.level().isClientSide() && DATA_PHASE.equals(key)) {
			int p = getPhase();
			if (p != this.lastClientPhase) {
				this.lastClientPhase = p;
				this.clientPhaseTicks = 0;
			}
		}
	}

	/**
	 * Lancement direct de Hollow Purple (Attaque 7) après la séquence complète de fusion :
	 * traverse les entités dans un rayon de 8 blocs jusqu'à la limite de distance chargée du serveur,
	 * sans forcer le chargement de chunks, avec dégâts uniques par cible et paralysie de 1 seconde.
	 */
	public void launchDirectPurple(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		this.directMode = true;
		this.directHitEntities.clear();
		this.distanceTraveled = 0.0;
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		this.entityData.set(DATA_PURPLE_FORMATION, 1.0f);
		OrbSafety.track(this);

		Vec3 look = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : owner.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(look.y) < 0.92 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		this.forwardDir = look;
		this.rightAxis = look.cross(worldUp).normalize();
		this.upAxis = this.rightAxis.cross(look).normalize();
		this.anchorOrigin = owner.getEyePosition().add(look.scale(2.1)).subtract(0.0, 0.15, 0.0);
		this.setPos(this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z);

		int viewDistChunks = owner.level().getServer() != null ? owner.level().getServer().getPlayerList().getViewDistance() : 8;
		this.directMaxRange = Mth.clamp(viewDistChunks * 14.0, 64.0, 160.0);

		enterPhase(PHASE_TRAVELING);
		ServerLevel serverLevel = owner.level();
		serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, 1, 0.0, 0.0, 0.0, 0.0);
		emitRing(serverLevel, ParticleTypes.END_ROD, this.anchorOrigin, this.rightAxis, this.upAxis, 0.8, 36, 0.0, 0.65);
		emitRing(serverLevel, ParticleTypes.WITCH, this.anchorOrigin, this.rightAxis, this.upAxis, 0.8, 32, 0.1, 0.95);
	}

	public void initCaster(ServerPlayer owner, boolean leftHeld, boolean rightHeld) {
		this.ownerUuid = owner.getUUID();
		this.directMode = false;
		this.entityData.set(DATA_OWNER_ID, owner.getId());
		OrbSafety.track(this);
		updateBasisFromPlayer(owner);
		this.setPos(this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z);
		if (leftHeld && rightHeld) enterPhase(PHASE_CONVERGING);
		else if (leftHeld) enterPhase(PHASE_HOLD_RED);
		else if (rightHeld) enterPhase(PHASE_HOLD_BLUE);
	}

	public void updateHoldInputs(boolean leftHeld, boolean rightHeld) {
		if (isFusing() || isReadyHold() || isFired()) return;
		if (leftHeld && rightHeld) enterPhase(PHASE_CONVERGING);
		else if (leftHeld) enterPhase(PHASE_HOLD_RED);
		else if (rightHeld) enterPhase(PHASE_HOLD_BLUE);
	}

	public void releaseToFire() {
		if (getPhase() != PHASE_READY_HOLD) return;
		enterPhase(PHASE_IMPACT_FREEZE);
		if (this.level() instanceof ServerLevel serverLevel) {
			sendPurpleImpactFrame(serverLevel, this.anchorOrigin, ImpactFramePayload.PHASE_PURPLE_FREEZE);
			serverLevel.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, ModSounds.HOLLOW_PURPLE_FREEZE, SoundSource.PLAYERS, 1.3f, 1.0f);
		}
	}

	private void enterPhase(int phase) {
		this.phaseTicks = 0;
		this.entityData.set(DATA_PHASE, phase);
		this.entityData.set(DATA_PHASE_TICKS, 0);
		if (this.level() instanceof ServerLevel serverLevel) {
			if (phase == PHASE_CONVERGING) playAtAnchor(serverLevel, ModSounds.HOLLOW_PURPLE_CONVERGE, 1.1f, 1.0f);
			else if (phase == PHASE_EMERGING) playAtAnchor(serverLevel, ModSounds.HOLLOW_PURPLE_EMERGE, 1.25f, 1.0f);
		}
	}

	private void playAtAnchor(ServerLevel level, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void updateBasisFromPlayer(ServerPlayer owner) {
		Vec3 look = owner.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(look.y) < 0.92 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		Vec3 right = look.cross(worldUp).normalize();
		Vec3 up = right.cross(look).normalize();
		this.forwardDir = look;
		this.rightAxis = right;
		this.upAxis = up;
		this.anchorOrigin = owner.getEyePosition().add(look.scale(2.5)).subtract(0.0, 0.15, 0.0);
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			int p = getPhase();
			if (p != this.lastClientPhase) {
				this.lastClientPhase = p;
				this.clientPhaseTicks = 0;
			}
			this.clientPhaseTicks++;
			if (p != PHASE_IMPACT_FREEZE) {
				this.clientVisualTicks++;
			}
			return;
		}

		ServerLevel serverLevel = (ServerLevel) this.level();
		ServerPlayer owner = this.ownerUuid != null ? serverLevel.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;

		int phase = getPhase();
		this.phaseTicks++;
		this.entityData.set(DATA_PHASE_TICKS, this.phaseTicks);

		if (!this.directMode && phase < PHASE_IMPACT_FREEZE && owner != null) {
			updateBasisFromPlayer(owner);
			this.setPos(this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z);
		}

		switch (phase) {
			case PHASE_HOLD_RED -> {
				Vec3 leftPos = this.anchorOrigin.subtract(this.rightAxis.scale(1.55));
				serverLevel.sendParticles(RED_DUST, leftPos.x, leftPos.y, leftPos.z, 2, 0.25, 0.25, 0.25, 0.02);
			}
			case PHASE_HOLD_BLUE -> {
				Vec3 rightPos = this.anchorOrigin.add(this.rightAxis.scale(1.55));
				serverLevel.sendParticles(BLUE_DUST, rightPos.x, rightPos.y, rightPos.z, 2, 0.25, 0.25, 0.25, 0.02);
			}
			case PHASE_CONVERGING -> {
				float p = Mth.clamp(this.phaseTicks / (float) CONVERGE_TICKS, 0.0f, 1.0f);
				double sep = 1.55 * (1.0 - p);
				Vec3 leftPos = this.anchorOrigin.subtract(this.rightAxis.scale(sep));
				Vec3 rightPos = this.anchorOrigin.add(this.rightAxis.scale(sep));
				serverLevel.sendParticles(RED_DUST, leftPos.x, leftPos.y, leftPos.z, 2, 0.25, 0.25, 0.25, 0.04);
				serverLevel.sendParticles(BLUE_DUST, rightPos.x, rightPos.y, rightPos.z, 2, 0.25, 0.25, 0.25, 0.04);
				if (this.phaseTicks >= CONVERGE_TICKS) enterPhase(PHASE_EMERGING);
			}
			case PHASE_EMERGING -> {
				float p = Mth.clamp(this.phaseTicks / (float) EMERGE_TICKS, 0.0f, 1.0f);
				float ease = 1.0f - (float) Math.pow(1.0f - p, 4);
				this.entityData.set(DATA_PURPLE_FORMATION, ease);
				if (this.phaseTicks >= EMERGE_TICKS) {
					this.entityData.set(DATA_PURPLE_FORMATION, 1.0f);
					enterPhase(PHASE_READY_HOLD);
				}
			}
			case PHASE_READY_HOLD -> this.entityData.set(DATA_PURPLE_FORMATION, 1.0f);
			case PHASE_IMPACT_FREEZE -> {
				freezeNearbyEntities(serverLevel, this.anchorOrigin, 18.0);
				if (this.phaseTicks >= FREEZE_TICKS) {
					this.distanceTraveled = 0.0;
					enterPhase(PHASE_TRAVELING);
					sendPurpleImpactFrame(serverLevel, this.anchorOrigin, ImpactFramePayload.PHASE_PURPLE_BOOM);
					serverLevel.playSound(null, this.anchorOrigin.x, this.anchorOrigin.y, this.anchorOrigin.z, ModSounds.HOLLOW_PURPLE_LAUNCH, SoundSource.PLAYERS, 2.0f, 1.0f);
				}
			}
			case PHASE_TRAVELING -> tickTraveling(serverLevel);
		}
	}

	private void tickTraveling(ServerLevel serverLevel) {
		double speed = this.directMode ? DIRECT_SPEED_PER_TICK : TRAVEL_SPEED_PER_TICK;
		double maxRange = this.directMode ? this.directMaxRange : MAX_TRAVEL_BLOCKS;

		double prevDist = this.distanceTraveled;
		double nextDist = Math.min(maxRange, prevDist + speed);
		Vec3 prevPos = this.anchorOrigin.add(this.forwardDir.scale(prevDist));
		Vec3 nextPos = this.anchorOrigin.add(this.forwardDir.scale(nextDist));

		// Vérifier sans JAMAIS forcer le chargement de chunks éloignés
		int chunkX = Mth.floor(nextPos.x) >> 4;
		int chunkZ = Mth.floor(nextPos.z) >> 4;
		if (!serverLevel.hasChunk(chunkX, chunkZ) || nextPos.y < serverLevel.getMinY() || nextPos.y >= serverLevel.getMaxY()) {
			finishPurpleTrajectory(serverLevel, prevPos);
			return;
		}

		this.distanceTraveled = nextDist;
		this.setPos(nextPos.x, nextPos.y, nextPos.z);

		if (!this.directMode) {
			carve7x7TunnelSegment(serverLevel, prevDist, this.distanceTraveled);
		}
		applyDualPushPullWind(serverLevel, nextPos, 9.5, true);

		if (this.directMode) {
			damageDirectSegment(serverLevel, prevPos, nextPos);
		} else {
			damageEntitiesIn7x7(serverLevel, nextPos);
		}

		serverLevel.sendParticles(PURPLE_DUST, nextPos.x, nextPos.y, nextPos.z, 10, 1.5, 1.5, 1.5, 0.14);
		serverLevel.sendParticles(VOID_DUST, nextPos.x, nextPos.y, nextPos.z, 6, 1.1, 1.1, 1.1, 0.1);
		serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, nextPos.x, nextPos.y, nextPos.z, 6, 1.2, 1.2, 1.2, 0.22);

		emitRing(serverLevel, ParticleTypes.WITCH, nextPos, this.rightAxis, this.upAxis, 3.4, 18, this.distanceTraveled * 0.5, 0.16);
		emitRing(serverLevel, ParticleTypes.END_ROD, nextPos, this.rightAxis, this.upAxis, 1.2, 10, this.distanceTraveled * 0.8, 0.35);

		if (this.phaseTicks % 4 == 1) {
			serverLevel.playSound(null, nextPos.x, nextPos.y, nextPos.z, ModSounds.HOLLOW_PURPLE_TRAVEL, SoundSource.PLAYERS, 1.8f, 1.0f);
		}

		if (this.distanceTraveled >= maxRange) {
			finishPurpleTrajectory(serverLevel, nextPos);
		}
	}

	private void damageDirectSegment(ServerLevel level, Vec3 segStart, Vec3 segEnd) {
		AABB box = new AABB(segStart, segEnd).inflate(DIRECT_IMPACT_RADIUS + 1.0);
		Entity owner = this.ownerUuid != null ? level.getEntity(this.ownerUuid) : null;
		DamageSource ds = level.damageSources().indirectMagic(this, owner);
		long nowTick = level.getGameTime();

		Vec3 seg = segEnd.subtract(segStart);
		double segLenSqr = seg.lengthSqr();

		List<LivingEntity> candidates = level.getEntitiesOfClass(
			LivingEntity.class, box,
			e -> e.isAlive() && !e.isSpectator() && !(e instanceof SpellOrb) && !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		for (LivingEntity victim : candidates) {
			if (this.directHitEntities.contains(victim.getUUID())) {
				continue;
			}
			Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			double t = 0.0;
			if (segLenSqr > 1.0e-7) {
				t = Mth.clamp(vCenter.subtract(segStart).dot(seg) / segLenSqr, 0.0, 1.0);
			}
			Vec3 closest = segStart.add(seg.scale(t));
			if (vCenter.distanceTo(closest) <= DIRECT_IMPACT_RADIUS + victim.getBbWidth() * 0.4) {
				this.directHitEntities.add(victim.getUUID());
				victim.hurtServer(level, ds, DIRECT_DAMAGE);
				HitstunManager.applyParalysis(victim, DIRECT_VICTIM_STUN_TICKS, nowTick);
				level.sendParticles(ParticleTypes.EXPLOSION, vCenter.x, vCenter.y, vCenter.z, 1, 0.0, 0.0, 0.0, 0.0);
				level.sendParticles(PURPLE_DUST, vCenter.x, vCenter.y, vCenter.z, 16, 0.65, 0.85, 0.65, 0.14);
			}
		}
	}

	private void finishPurpleTrajectory(ServerLevel serverLevel, Vec3 pos) {
		emitRing(serverLevel, ParticleTypes.END_ROD, pos, this.rightAxis, this.upAxis, 1.0, 44, 0.0, 0.75);
		emitRing(serverLevel, ParticleTypes.WITCH, pos, this.rightAxis, this.upAxis, 1.0, 32, 0.0, 0.48);
		emitRing(serverLevel, ParticleTypes.WITCH, pos, this.forwardDir, this.upAxis, 1.0, 32, 0.0, 0.48);
		serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y, pos.z, 1, 0.0, 0.0, 0.0, 0.0);
		serverLevel.playSound(null, pos.x, pos.y, pos.z, ModSounds.HOLLOW_PURPLE_END, SoundSource.PLAYERS, 1.7f, 1.0f);
		this.discard();
	}

	private static void emitRing(ServerLevel level, ParticleOptions particle, Vec3 center, Vec3 a, Vec3 b,
								double radius, int points, double angleOffset, double outwardSpeed) {
		for (int i = 0; i < points; i++) {
			double ang = angleOffset + (Math.PI * 2.0 * i) / points;
			Vec3 dir = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
			double px = center.x + dir.x * radius;
			double py = center.y + dir.y * radius;
			double pz = center.z + dir.z * radius;
			if (outwardSpeed != 0.0) {
				level.sendParticles(particle, px, py, pz, 0, dir.x, dir.y, dir.z, outwardSpeed);
			} else {
				level.sendParticles(particle, px, py, pz, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
	}

	private void carve7x7TunnelSegment(ServerLevel level, double prevDist, double nextDist) {
		Vec3 segStart = this.anchorOrigin.add(this.forwardDir.scale(prevDist));
		Vec3 segEnd = this.anchorOrigin.add(this.forwardDir.scale(nextDist));
		double segDx = segEnd.x - segStart.x;
		double segDy = segEnd.y - segStart.y;
		double segDz = segEnd.z - segStart.z;
		double segLenSqr = segDx * segDx + segDy * segDy + segDz * segDz;
		double radiusSqr = TUNNEL_RADIUS * TUNNEL_RADIUS;

		int minX = Mth.floor(Math.min(segStart.x, segEnd.x) - TUNNEL_RADIUS - 0.5);
		int maxX = Mth.floor(Math.max(segStart.x, segEnd.x) + TUNNEL_RADIUS + 0.5);
		int minY = Math.max(level.getMinY(), Mth.floor(Math.min(segStart.y, segEnd.y) - TUNNEL_RADIUS - 0.5));
		int maxY = Math.min(level.getMaxY() - 1, Mth.floor(Math.max(segStart.y, segEnd.y) + TUNNEL_RADIUS + 0.5));
		int minZ = Mth.floor(Math.min(segStart.z, segEnd.z) - TUNNEL_RADIUS - 0.5);
		int maxZ = Mth.floor(Math.max(segStart.z, segEnd.z) + TUNNEL_RADIUS + 0.5);

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
		RandomSource rng = level.getRandom();

		for (int bx = minX; bx <= maxX; bx++) {
			for (int bz = minZ; bz <= maxZ; bz++) {
				if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
				double cx = bx + 0.5;
				double cz = bz + 0.5;
				for (int by = minY; by <= maxY; by++) {
					double cy = by + 0.5;
					double t = segLenSqr > 1.0e-9
						? Mth.clamp(((cx - segStart.x) * segDx + (cy - segStart.y) * segDy + (cz - segStart.z) * segDz) / segLenSqr, 0.0, 1.0)
						: 0.0;
					double px = segStart.x + segDx * t;
					double py = segStart.y + segDy * t;
					double pz = segStart.z + segDz * t;
					if ((cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz) > radiusSqr) continue;

					bp.set(bx, by, bz);
					BlockState state = level.getBlockState(bp);
					if (state.isAir() && state.getFluidState().isEmpty()) continue;
					if (isInvincibleBlock(level, bp, state)) continue;
					if (state.hasBlockEntity()) level.removeBlockEntity(bp);
					level.setBlock(bp, air, SILENT_ERASE_FLAGS);
					if (state.getFluidState().isEmpty() && rng.nextFloat() < 0.06f) {
						level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), cx, cy, cz, 2, 0.25, 0.25, 0.25, 0.12);
					}
				}
			}
		}
	}

	private static boolean isInvincibleBlock(ServerLevel level, BlockPos pos, BlockState state) {
		return state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.COMMAND_BLOCK)
			|| state.is(Blocks.CHAIN_COMMAND_BLOCK) || state.is(Blocks.REPEATING_COMMAND_BLOCK)
			|| state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.JIGSAW) || state.is(Blocks.END_PORTAL)
			|| state.is(Blocks.END_PORTAL_FRAME) || state.is(Blocks.END_GATEWAY) || state.is(Blocks.NETHER_PORTAL)
			|| state.is(Blocks.LIGHT) || state.getDestroySpeed(level, pos) < 0.0f;
	}

	private void applyDualPushPullWind(ServerLevel level, Vec3 center, double radius, boolean violent) {
		AABB box = new AABB(center, center).inflate(radius);
		List<Entity> targets = level.getEntities(this, box, e -> !(e instanceof HollowPurpleEntity) && !e.isSpectator() && !(ownerUuid != null && ownerUuid.equals(e.getUUID())));
		for (Entity e : targets) {
			Vec3 toCenter = center.subtract(e.position());
			double dist = toCenter.length();
			if (dist < 0.2 || dist > radius) continue;
			Vec3 dir = toCenter.scale(1.0 / dist);
			double strength = (dist > 3.8 ? 0.36 : -0.82) * (violent ? 1.45 : 0.72);
			e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(dir.scale(strength)));
		}
	}

	private void freezeNearbyEntities(ServerLevel level, Vec3 center, double radius) {
		AABB box = new AABB(center, center).inflate(radius);
		for (Entity e : level.getEntities(this, box, ent -> !(ent instanceof HollowPurpleEntity) && !(ownerUuid != null && ownerUuid.equals(ent.getUUID())))) {
			e.setDeltaMovement(Vec3.ZERO);
			e.setPos(e.xo, e.yo, e.zo);
		}
	}

	private void damageEntitiesIn7x7(ServerLevel level, Vec3 center) {
		AABB box = new AABB(center, center).inflate(4.2);
		Entity owner = ownerUuid != null ? level.getEntity(ownerUuid) : null;
		DamageSource ds = level.damageSources().indirectMagic(this, owner);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(ownerUuid != null && ownerUuid.equals(e.getUUID())))) {
			victim.hurtServer(level, ds, DIRECT_DAMAGE);
		}
	}

	private void sendPurpleImpactFrame(ServerLevel level, Vec3 center, byte phase) {
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceTo(center) <= 48.0) {
				ServerPlayNetworking.send(player, new ImpactFramePayload(1.0f, phase));
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		super.remove(reason);
	}

	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
	@Override protected void readAdditionalSaveData(ValueInput input) {}
	@Override protected void addAdditionalSaveData(ValueOutput output) {}
	@Override public boolean shouldBeSaved() { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double distSqr) { return distSqr < 32768.0; }
}
