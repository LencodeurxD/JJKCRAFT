package com.jjkcraft.entity;

import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.SukunaSlashManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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

public class SukunaSlashEntity extends Entity implements SpellOrb {
	public static final int MODE_CROSS_X = 0;
	public static final int MODE_PROJECTILE = 1;
	public static final int MODE_WORLD_CUTTING = 2;
	public static final int MODE_CLEAVE = 3;
	public static final int MODE_M1_X = 4;
	public static final int MODE_REALITY_SLASH = 5;
	public static final int MODE_BLACK_KNIFE_M1 = 6;

	public static final double SPEED_BLOCKS_PER_TICK = SukunaParameters.SLASH_PROJECTILE_SPEED;
	public static final int PROJECTILE_LIFE_TICKS = SukunaParameters.SLASH_PROJECTILE_LIFE_TICKS;
	public static final double FULL_CUT_DISTANCE = SukunaParameters.DISMANTLE_CUT_DISTANCE;
	public static final int MAX_BLOCKS_BEFORE_STOP = SukunaParameters.DISMANTLE_MAX_BLOCKS;
	public static final int CROSS_LIFE_TICKS = SukunaParameters.CROSS_LIFE_TICKS;
	public static final int CLEAVE_LIFE_TICKS = SukunaParameters.CLEAVE_LIFE_TICKS;
	public static final float SLASH_DAMAGE = SukunaParameters.SLASH_DAMAGE;

	// World Cutting Slash : 200 m de portée, énorme lame verticale (~14 blocs de haut), coupe tout y compris Bedrock
	public static final int WORLD_SLASH_LIFE_TICKS = SukunaParameters.WORLD_SLASH_LIFE_TICKS;
	public static final double WORLD_SLASH_HALF_SPAN = SukunaParameters.WORLD_SLASH_HALF_SPAN;
	public static final int WORLD_SLASH_MAX_SLICED_ENTITIES = SukunaParameters.WORLD_SLASH_MAX_SLICED_ENTITIES;
	public static final float WORLD_SLASH_MIN_DAMAGE = SukunaParameters.WORLD_SLASH_MIN_DAMAGE;
	public static final float REALITY_SLASH_DAMAGE = SukunaParameters.REALITY_SLASH_DAMAGE;

	private static final int[] BLADE_SAMPLE_ORDER = {4, 3, 5, 2, 6, 1, 7, 0, 8};

	private static final DustParticleOptions SLASH_SOFT_DUST = new DustParticleOptions(0xFFE5E7EB, 1.05f);
	private static final DustParticleOptions SLASH_WHITE_DUST = new DustParticleOptions(0xFFFFFFFF, 0.72f);
	private static final DustParticleOptions CLEAVE_CRIMSON_DUST = new DustParticleOptions(0xFFE11D48, 0.90f);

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
	private static final EntityDataAccessor<Float> DATA_SCALE =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.FLOAT);
	/** Projectile "qui se referme" (Slash Projectile) : coupure purement visuelle, aucun bloc n'est detruit. */
	private static final EntityDataAccessor<Boolean> DATA_CLOSING =
		SynchedEntityData.defineId(SukunaSlashEntity.class, EntityDataSerializers.BOOLEAN);

	@Nullable
	private UUID ownerUuid;
	private Vec3 forwardDir = new Vec3(0.0, 0.0, 1.0);
	private double distanceTraveled = 0.0;
	private int solidBlocksCutCount = 0;
	private int worldSlicedEntitiesCount = 0;
	private boolean playedBedrockCutSound = false;
	private final Set<UUID> hitEntities = new HashSet<>();
	private final Set<BlockPos> touchedBlockPositions = new HashSet<>();
	private final Set<UUID> cutSlicedBlocks = new HashSet<>();

	public void setClosing(boolean closing) {
		this.entityData.set(DATA_CLOSING, closing);
	}

	public boolean isClosing() {
		return this.entityData.get(DATA_CLOSING);
	}

	public SukunaSlashEntity(EntityType<? extends SukunaSlashEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_MODE, MODE_CROSS_X);
		builder.define(DATA_CLOSING, false);
		builder.define(DATA_ROLL_ANGLE, 0.0f);
		builder.define(DATA_BASE_YAW, 0.0f);
		builder.define(DATA_BASE_PITCH, 0.0f);
		builder.define(DATA_AGE_TICKS, 0);
		builder.define(DATA_DELAY_TICKS, 0);
		builder.define(DATA_SCALE, 1.0f);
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
		configure(owner, mode, forward, rollAngle, delayTicks, 1.0f);
	}

	public void configure(
		ServerPlayer owner,
		int mode,
		Vec3 forward,
		float rollAngle,
		int delayTicks,
		float slashScale
	) {
		this.ownerUuid = owner.getUUID();
		this.forwardDir = forward.normalize();
		this.distanceTraveled = 0.0;
		this.solidBlocksCutCount = 0;
		this.worldSlicedEntitiesCount = 0;
		this.playedBedrockCutSound = false;
		double horiz = Math.sqrt(forwardDir.x * forwardDir.x + forwardDir.z * forwardDir.z);
		float yaw = (float) Math.toDegrees(Math.atan2(-forwardDir.x, forwardDir.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(forwardDir.y, Math.max(1.0e-5, horiz)));
		this.entityData.set(DATA_MODE, mode);
		this.entityData.set(DATA_ROLL_ANGLE, rollAngle);
		this.entityData.set(DATA_BASE_YAW, yaw);
		this.entityData.set(DATA_BASE_PITCH, pitch);
		this.entityData.set(DATA_AGE_TICKS, 0);
		this.entityData.set(DATA_DELAY_TICKS, Math.max(0, delayTicks));
		this.entityData.set(DATA_SCALE, Mth.clamp(slashScale, 0.5f, 3.0f));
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
		int maxAge = switch (mode) {
			case MODE_PROJECTILE -> PROJECTILE_LIFE_TICKS;
			case MODE_WORLD_CUTTING -> WORLD_SLASH_LIFE_TICKS;
			case MODE_REALITY_SLASH -> WORLD_SLASH_LIFE_TICKS;
			case MODE_CLEAVE -> CLEAVE_LIFE_TICKS;
			default -> CROSS_LIFE_TICKS;
		};

		if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
			if (activeAge >= 0) {
				if (mode == MODE_CROSS_X) {
					if (activeAge == 0) {
						cutBlocksAlongBlade(serverLevel, this.position());
					}
				} else if (mode == MODE_CLEAVE) {
					if (activeAge == 0 && delay == 2 && Math.abs(getRollAngle()) < 0.1f) {
						Vec3 c = this.position();
						serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.90f, 1.72f);
					}
				} else if (mode == MODE_PROJECTILE) {
					Vec3 start = this.position();
					if (activeAge == 0) {
						Vec3 closeBack = start.subtract(this.forwardDir.scale(0.9));
						damageIntersectingMobs(serverLevel, closeBack, false);
						if (isClosing() ? closingGashAlongBlade(serverLevel, closeBack) : cutBlocksAlongBlade(serverLevel, closeBack)) {
							this.discard();
							return;
						}
						damageIntersectingMobs(serverLevel, start, false);
						if (isClosing() ? closingGashAlongBlade(serverLevel, start) : cutBlocksAlongBlade(serverLevel, start)) {
							this.discard();
							return;
						}
					}

					Vec3 stepDelta = this.forwardDir.scale(SPEED_BLOCKS_PER_TICK);
					int substeps = 20;
					Vec3 subVec = stepDelta.scale(1.0 / substeps);
					double subDist = SPEED_BLOCKS_PER_TICK / substeps;

					for (int i = 0; i < substeps; i++) {
						Vec3 probe = start.add(subVec.scale(i + 0.5));
						double distAtProbe = this.distanceTraveled + subDist * (i + 0.5);
						damageIntersectingMobs(serverLevel, probe, false);

						if (isClosing()) {
							if (closingGashAlongBlade(serverLevel, probe)) {
								this.discard();
								return;
							}
							continue;
						}
						if (distAtProbe <= FULL_CUT_DISTANCE) {
							if (cutBlocksAlongBlade(serverLevel, probe)) {
								this.discard();
								return;
							}
						} else {
							if (gashBlocksAlongBlade(serverLevel, probe)) {
								this.discard();
								return;
							}
						}
					}

					this.distanceTraveled += SPEED_BLOCKS_PER_TICK;
					Vec3 end = start.add(stepDelta);
					this.setPos(end.x, end.y, end.z);
				} else if (mode == MODE_WORLD_CUTTING) {
					Vec3 start = this.position();
					if (activeAge == 0) {
						Vec3 closeBack = start.subtract(this.forwardDir.scale(1.0));
						damageIntersectingMobs(serverLevel, closeBack, true);
						worldCutBlocksAlongBlade(serverLevel, closeBack);
						damageIntersectingMobs(serverLevel, start, true);
						worldCutBlocksAlongBlade(serverLevel, start);
					} else if (activeAge == 1) {
						serverLevel.playSound(null, start.x, start.y, start.z, ModSounds.DOMAIN_IMPACT, SoundSource.PLAYERS, 1.45f, 0.72f);
						ImpactFramePayload boom = new ImpactFramePayload(0.88f, ImpactFramePayload.PHASE_BOOM);
						for (ServerPlayer watcher : serverLevel.players()) {
							if (watcher.position().distanceToSqr(start) <= 2304.0) {
								ServerPlayNetworking.send(watcher, boom);
							}
						}
					}

					Vec3 stepDelta = this.forwardDir.scale(SPEED_BLOCKS_PER_TICK);
					int substeps = 14;
					Vec3 subVec = stepDelta.scale(1.0 / substeps);

					for (int i = 0; i < substeps; i++) {
						Vec3 probe = start.add(subVec.scale(i + 0.5));
						damageIntersectingMobs(serverLevel, probe, true);
						worldCutBlocksAlongBlade(serverLevel, probe);
					}

					if (activeAge == 6 || activeAge == 13) {
						Vec3 mid = start.add(stepDelta.scale(0.5));
						serverLevel.playSound(null, mid.x, mid.y, mid.z, ModSounds.HOLLOW_PURPLE_TRAVEL, SoundSource.PLAYERS, 0.90f, 1.45f);
					}

					this.distanceTraveled += SPEED_BLOCKS_PER_TICK;
					Vec3 end = start.add(stepDelta);
					this.setPos(end.x, end.y, end.z);
				} else if (mode == MODE_REALITY_SLASH) {
					Vec3 start = this.position();
					if (activeAge == 0) {
						serverLevel.playSound(null, start.x, start.y, start.z, ModSounds.DOMAIN_IMPACT, SoundSource.PLAYERS, 1.35f, 0.82f);
					}
					if (activeAge == 1) {
						ImpactFramePayload boom = new ImpactFramePayload(0.78f, ImpactFramePayload.PHASE_BOOM);
						for (ServerPlayer watcher : serverLevel.players()) {
							if (watcher.position().distanceToSqr(start) <= 2304.0) {
								ServerPlayNetworking.send(watcher, boom);
							}
						}
					}

					Vec3 stepDelta = this.forwardDir.scale(SPEED_BLOCKS_PER_TICK);
					int substeps = 14;
					Vec3 subVec = stepDelta.scale(1.0 / substeps);
					for (int i = 0; i < substeps; i++) {
						Vec3 probe = start.add(subVec.scale(i + 0.5));
						damageIntersectingMobs(serverLevel, probe, false, true);
					}

					if (activeAge == 6 || activeAge == 13) {
						Vec3 mid = start.add(stepDelta.scale(0.5));
						serverLevel.playSound(null, mid.x, mid.y, mid.z, ModSounds.HOLLOW_PURPLE_TRAVEL, SoundSource.PLAYERS, 0.90f, 1.35f);
					}

					this.distanceTraveled += SPEED_BLOCKS_PER_TICK;
					Vec3 end = start.add(stepDelta);
					this.setPos(end.x, end.y, end.z);
				}
			}
			if (activeAge >= maxAge) {
				this.discard();
				return;
			}
			this.entityData.set(DATA_AGE_TICKS, age + 1);
		} else {
			if (activeAge >= 0) {
				if (mode != MODE_REALITY_SLASH) {
					emitClientSweepParticles(level, mode, activeAge);
				}
				if ((mode == MODE_PROJECTILE || mode == MODE_WORLD_CUTTING || mode == MODE_REALITY_SLASH) && activeAge < maxAge) {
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

	private void worldCutBlocksAlongBlade(ServerLevel level, Vec3 center) {
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();
		Vec3 bladeNormal = camRight.scale(Mth.sin(roll)).add(camUp.scale(Mth.cos(roll))).normalize();

		int verticalSamples = 29;
		double[] normalOffsets = { -0.45, 0.0, 0.45 };

		for (int s = 0; s < verticalSamples; s++) {
			double u = (-1.0 + 2.0 * (s / (double) (verticalSamples - 1))) * WORLD_SLASH_HALF_SPAN;
			Vec3 verticalPoint = center.add(bladeDir.scale(u));

			for (double w : normalOffsets) {
				Vec3 sample = verticalPoint.add(bladeNormal.scale(w));
				BlockPos bp = BlockPos.containing(sample);
				if (!level.hasChunk(bp.getX() >> 4, bp.getZ() >> 4) || bp.getY() < level.getMinY() || bp.getY() >= level.getMaxY()) {
					continue;
				}
				if (!touchedBlockPositions.add(bp)) {
					continue;
				}

				BlockState state = level.getBlockState(bp);
				if (state.isAir()) {
					continue;
				}

				// World Cutting Slash coupe TOUT : Bedrock, Obsidienne, Barrières, End Portal Frame, Entités-blocs...
				boolean unbreakableBlock = state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, bp) < 0.0f;
				boolean canSpawnSlicedVisual = !state.hasBlockEntity()
					&& state.getFluidState().isEmpty()
					&& Block.isShapeFullBlock(state.getShape(level, bp));

				level.setBlock(bp, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				this.solidBlocksCutCount++;

				if (unbreakableBlock && !this.playedBedrockCutSound) {
					this.playedBedrockCutSound = true;
					Vec3 bc = Vec3.atCenterOf(bp);
					level.playSound(null, bc.x, bc.y, bc.z, ModSounds.DOMAIN_COLLAPSE, SoundSource.PLAYERS, 0.95f, 1.45f);
				}

				if (canSpawnSlicedVisual
					&& this.worldSlicedEntitiesCount < WORLD_SLASH_MAX_SLICED_ENTITIES
					&& (this.solidBlocksCutCount % 14 == 1)) {
					Vec3 blockCenter = Vec3.atCenterOf(bp);
					float planeD = (float) center.subtract(blockCenter).dot(bladeNormal);
					SlicedBlockEntity sliced = new SlicedBlockEntity(ModEntityTypes.SLICED_BLOCK, level);
					sliced.setPos(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
					sliced.configure(bp, state, this.ownerUuid, bladeNormal, planeD);
					level.addFreshEntity(sliced);
					this.worldSlicedEntitiesCount++;
				} else if (this.solidBlocksCutCount % 5 == 0) {
					Vec3 blockCenter = Vec3.atCenterOf(bp);
					level.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, state),
						blockCenter.x, blockCenter.y, blockCenter.z,
						2, 0.18, 0.18, 0.18, 0.08
					);
				}
			}
		}
	}

	private boolean cutBlocksAlongBlade(ServerLevel level, Vec3 center) {
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();
		Vec3 bladeNormal = camRight.scale(Mth.sin(roll)).add(camUp.scale(Mth.cos(roll))).normalize();

		int samples = 9;
		double halfSpan = 1.35;
		for (int idx = 0; idx < samples; idx++) {
			int s = BLADE_SAMPLE_ORDER[idx];
			double u = (-1.0 + 2.0 * (s / (double) (samples - 1))) * halfSpan;
			Vec3 sample = center.add(bladeDir.scale(u));
			BlockPos bp = BlockPos.containing(sample);

			AABB cellBox = new AABB(bp.getX(), bp.getY(), bp.getZ(), bp.getX() + 1.0, bp.getY() + 1.0, bp.getZ() + 1.0).deflate(0.05);
			List<SlicedBlockEntity> existingSliced = level.getEntitiesOfClass(SlicedBlockEntity.class, cellBox);
			for (SlicedBlockEntity sliced : existingSliced) {
				if (cutSlicedBlocks.add(sliced.getUUID())) {
					Vec3 blockCenter = Vec3.atCenterOf(sliced.getTargetBlockPos());
					float planeD = (float) center.subtract(blockCenter).dot(bladeNormal);
					if (sliced.addCutPlane(bladeNormal, planeD)) {
						BlockState orig = sliced.getOriginalState();
						if (!orig.isAir()) {
							level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, orig), sample.x, sample.y, sample.z, 4, 0.14, 0.14, 0.14, 0.08);
						}
					}
				}
			}

			if (!touchedBlockPositions.add(bp)) {
				continue;
			}
			BlockState state = level.getBlockState(bp);
			if (!isCuttableBlock(level, bp, state)) {
				continue;
			}

			if (shouldVanishWithoutSlice(level, bp, state)) {
				Vec3 vanishCenter = Vec3.atCenterOf(bp);
				level.removeBlock(bp, false);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), vanishCenter.x, vanishCenter.y, vanishCenter.z, 4, 0.16, 0.16, 0.16, 0.05);
				continue;
			}

			if (this.solidBlocksCutCount >= MAX_BLOCKS_BEFORE_STOP) {
				applySurfaceGash(level, bp, sample, center, fwd, bladeNormal);
				level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.8f);
				return true;
			}

			List<GashedBlockEntity> gashes = level.getEntitiesOfClass(GashedBlockEntity.class, cellBox);
			for (GashedBlockEntity g : gashes) {
				g.discard();
			}

			level.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
			Vec3 blockCenter = Vec3.atCenterOf(bp);
			float planeD = (float) center.subtract(blockCenter).dot(bladeNormal);

			SlicedBlockEntity sliced = new SlicedBlockEntity(ModEntityTypes.SLICED_BLOCK, level);
			sliced.setPos(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
			sliced.configure(bp, state, this.ownerUuid, bladeNormal, planeD);
			cutSlicedBlocks.add(sliced.getUUID());
			level.addFreshEntity(sliced);
			this.solidBlocksCutCount++;

			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), blockCenter.x, blockCenter.y, blockCenter.z, 6, 0.22, 0.22, 0.22, 0.09);
		}
		return false;
	}

	/**
	 * Slash Projectile : entaille visuellement les blocs sur le passage de la lame, sans en detruire aucun.
	 * Les entailles se referment toutes seules. Retourne true si le centre de la lame est dans un bloc solide
	 * (le projectile s'arrete alors contre le mur : rien n'est traverse).
	 */
	private boolean closingGashAlongBlade(ServerLevel level, Vec3 center) {
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();
		Vec3 bladeNormal = camRight.scale(Mth.sin(roll)).add(camUp.scale(Mth.cos(roll))).normalize();

		int samples = 9;
		double halfSpan = 1.35;
		for (int idx = 0; idx < samples; idx++) {
			int s = BLADE_SAMPLE_ORDER[idx];
			double u = (-1.0 + 2.0 * (s / (double) (samples - 1))) * halfSpan;
			Vec3 sample = center.add(bladeDir.scale(u));
			BlockPos bp = BlockPos.containing(sample);
			if (!level.hasChunk(bp.getX() >> 4, bp.getZ() >> 4) || bp.getY() < level.getMinY() || bp.getY() >= level.getMaxY()) {
				continue;
			}
			if (!touchedBlockPositions.add(bp)) {
				continue;
			}
			BlockState state = level.getBlockState(bp);
			if (!isCuttableBlock(level, bp, state) || shouldVanishWithoutSlice(level, bp, state)) {
				continue;
			}
			applyClosingGash(level, bp, sample, center, fwd, bladeNormal);
		}

		BlockPos centerPos = BlockPos.containing(center);
		if (!level.hasChunk(centerPos.getX() >> 4, centerPos.getZ() >> 4)) {
			return true;
		}
		return !level.getBlockState(centerPos).getCollisionShape(level, centerPos).isEmpty();
	}

	private static void applyClosingGash(
		ServerLevel level,
		BlockPos bp,
		Vec3 sample,
		Vec3 center,
		Vec3 fwd,
		Vec3 bladeNormal
	) {
		Vec3 blockCenter = Vec3.atCenterOf(bp);
		float planeD = (float) center.subtract(blockCenter).dot(bladeNormal);
		int[] hitFace = computeHitFace(sample, fwd, bp);

		AABB cellBox = new AABB(bp.getX(), bp.getY(), bp.getZ(), bp.getX() + 1.0, bp.getY() + 1.0, bp.getZ() + 1.0).deflate(0.05);
		List<GashedBlockEntity> existing = level.getEntitiesOfClass(GashedBlockEntity.class, cellBox);
		if (!existing.isEmpty()) {
			existing.get(0).addGashPlane(bladeNormal, planeD, hitFace[0], hitFace[1]);
			existing.get(0).setClosing(true);
		} else {
			GashedBlockEntity gashed = new GashedBlockEntity(ModEntityTypes.GASHED_BLOCK, level);
			gashed.setPos(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
			gashed.configure(bp, bladeNormal, planeD, hitFace[0], hitFace[1]);
			gashed.setClosing(true);
			level.addFreshEntity(gashed);
		}
		level.sendParticles(SLASH_WHITE_DUST, sample.x, sample.y, sample.z, 3, 0.14, 0.14, 0.14, 0.03);
	}

	private boolean gashBlocksAlongBlade(ServerLevel level, Vec3 center) {
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();
		Vec3 bladeNormal = camRight.scale(Mth.sin(roll)).add(camUp.scale(Mth.cos(roll))).normalize();

		boolean hitAny = false;
		int samples = 9;
		double halfSpan = 1.35;
		for (int idx = 0; idx < samples; idx++) {
			int s = BLADE_SAMPLE_ORDER[idx];
			double u = (-1.0 + 2.0 * (s / (double) (samples - 1))) * halfSpan;
			Vec3 sample = center.add(bladeDir.scale(u));
			BlockPos bp = BlockPos.containing(sample);
			if (!touchedBlockPositions.add(bp)) {
				continue;
			}
			BlockState state = level.getBlockState(bp);
			if (!isCuttableBlock(level, bp, state)) {
				continue;
			}
			if (shouldVanishWithoutSlice(level, bp, state)) {
				Vec3 vanishCenter = Vec3.atCenterOf(bp);
				level.removeBlock(bp, false);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), vanishCenter.x, vanishCenter.y, vanishCenter.z, 3, 0.14, 0.14, 0.14, 0.04);
				continue;
			}
			applySurfaceGash(level, bp, sample, center, fwd, bladeNormal);
			hitAny = true;
		}
		if (hitAny) {
			level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.6f, 1.85f);
		}
		return hitAny;
	}

	private static void applySurfaceGash(
		ServerLevel level,
		BlockPos bp,
		Vec3 sample,
		Vec3 center,
		Vec3 fwd,
		Vec3 bladeNormal
	) {
		Vec3 blockCenter = Vec3.atCenterOf(bp);
		float planeD = (float) center.subtract(blockCenter).dot(bladeNormal);
		int[] hitFace = computeHitFace(sample, fwd, bp);

		AABB cellBox = new AABB(bp.getX(), bp.getY(), bp.getZ(), bp.getX() + 1.0, bp.getY() + 1.0, bp.getZ() + 1.0).deflate(0.05);
		List<GashedBlockEntity> existing = level.getEntitiesOfClass(GashedBlockEntity.class, cellBox);
		if (!existing.isEmpty()) {
			existing.get(0).addGashPlane(bladeNormal, planeD, hitFace[0], hitFace[1]);
		} else {
			GashedBlockEntity gashed = new GashedBlockEntity(ModEntityTypes.GASHED_BLOCK, level);
			gashed.setPos(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
			gashed.configure(bp, bladeNormal, planeD, hitFace[0], hitFace[1]);
			level.addFreshEntity(gashed);
		}
		level.sendParticles(SLASH_WHITE_DUST, sample.x, sample.y, sample.z, 6, 0.16, 0.16, 0.16, 0.04);
	}

	private static int[] computeHitFace(Vec3 sample, Vec3 fwd, BlockPos bp) {
		Vec3 origin = sample.subtract(fwd.scale(1.5));
		double bestT = Double.NEGATIVE_INFINITY;
		int bestAxis = -1;
		int bestSign = -1;

		double[] minB = {bp.getX(), bp.getY(), bp.getZ()};
		double[] maxB = {bp.getX() + 1.0, bp.getY() + 1.0, bp.getZ() + 1.0};
		double[] origArr = {origin.x, origin.y, origin.z};
		double[] dirArr = {fwd.x, fwd.y, fwd.z};

		for (int axis = 0; axis < 3; axis++) {
			double dir = dirArr[axis];
			if (Math.abs(dir) < 1.0e-5) {
				continue;
			}
			double bound = dir > 0.0 ? minB[axis] : maxB[axis];
			double t = (bound - origArr[axis]) / dir;
			if (t > bestT) {
				bestT = t;
				bestAxis = axis;
				bestSign = dir > 0.0 ? -1 : 1;
			}
		}

		if (bestAxis == -1) {
			double ax = Math.abs(fwd.x);
			double ay = Math.abs(fwd.y);
			double az = Math.abs(fwd.z);
			if (ax >= ay && ax >= az) {
				bestAxis = 0;
				bestSign = fwd.x >= 0.0 ? -1 : 1;
			} else if (ay >= az) {
				bestAxis = 1;
				bestSign = fwd.y >= 0.0 ? -1 : 1;
			} else {
				bestAxis = 2;
				bestSign = fwd.z >= 0.0 ? -1 : 1;
			}
		}
		return new int[]{bestAxis, bestSign};
	}

	private static boolean shouldVanishWithoutSlice(ServerLevel level, BlockPos pos, BlockState state) {
		return state.getCollisionShape(level, pos).isEmpty()
			|| !Block.isShapeFullBlock(state.getShape(level, pos));
	}

	private static boolean isCuttableBlock(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT) || state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0f) {
			return false;
		}
		return !state.getShape(level, pos).isEmpty();
	}

	private void emitClientSweepParticles(Level level, int mode, int activeAge) {
		if ((mode == MODE_CROSS_X || mode == MODE_CLEAVE || mode == MODE_BLACK_KNIFE_M1) && activeAge > 4) {
			return;
		}
		Vec3 fwd = computeForwardFromAngles(getBaseYaw(), getBasePitch());
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		Vec3 bladeDir = camRight.scale(Mth.cos(roll)).subtract(camUp.scale(Mth.sin(roll))).normalize();

		int count = switch (mode) {
			case MODE_WORLD_CUTTING -> 6;
			case MODE_PROJECTILE -> 5;
			case MODE_CLEAVE -> 3;
			default -> 4;
		};
		float span = switch (mode) {
			case MODE_WORLD_CUTTING -> 7.6f;
			case MODE_CLEAVE -> 1.45f * getSlashScale();
			case MODE_CROSS_X -> 1.65f;
			default -> 1.45f;
		};
		for (int i = 0; i < count; i++) {
			float u = (level.getRandom().nextFloat() * 2.0f - 1.0f) * span;
			Vec3 pos = this.position().add(bladeDir.scale(u));
			DustParticleOptions dust = (mode == MODE_BLACK_KNIFE_M1)
				? SLASH_WHITE_DUST
				: ((mode == MODE_CLEAVE && i % 2 == 0)
					? CLEAVE_CRIMSON_DUST
					: ((i % 2 == 0) ? SLASH_SOFT_DUST : SLASH_WHITE_DUST));
			level.addParticle(dust, pos.x, pos.y, pos.z, -fwd.x * 0.08, -fwd.y * 0.08, -fwd.z * 0.08);
		}
	}

	private void damageIntersectingMobs(ServerLevel level, Vec3 center, boolean worldCut) {
		damageIntersectingMobs(level, center, worldCut, false);
	}

	private void damageIntersectingMobs(ServerLevel level, Vec3 center, boolean worldCut, boolean realitySlash) {
		ServerPlayer owner = this.ownerUuid != null ? level.getServer().getPlayerList().getPlayer(this.ownerUuid) : null;
		Vec3 fwd = this.forwardDir;
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();
		float roll = getRollAngle();
		float cosR = Mth.cos(roll);
		float sinR = Mth.sin(roll);
		Vec3 bladeDir = camRight.scale(cosR).subtract(camUp.scale(sinR)).normalize();
		Vec3 bladeNormal = camRight.scale(sinR).add(camUp.scale(cosR)).normalize();

		boolean megaSlash = worldCut || realitySlash;
		double halfLength = megaSlash ? 7.5 : 1.45;
		double halfThickness = megaSlash ? 1.35 : 0.28;
		double halfDepth = megaSlash ? 1.10 : 0.65;
		double broadInflate = megaSlash ? 8.5 : 2.4;

		AABB broad = new AABB(center, center).inflate(broadInflate);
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
				if (worldCut) {
					float dmg = Math.max(WORLD_SLASH_MIN_DAMAGE, target.getMaxHealth() * SukunaParameters.WORLD_SLASH_MAX_HEALTH_FRACTION);
					SukunaSlashManager.applyWorldCuttingDamage(level, owner, target, dmg);
				} else if (realitySlash) {
					SukunaSlashManager.applySlashDamage(level, owner, target, REALITY_SLASH_DAMAGE);
				} else {
					SukunaSlashManager.applySlashDamage(level, owner, target, SLASH_DAMAGE);
				}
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
	public float getSlashScale() { return this.entityData.get(DATA_SCALE); }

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
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 90000.0; }
	@Override
	protected void readAdditionalSaveData(ValueInput input) {}
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
