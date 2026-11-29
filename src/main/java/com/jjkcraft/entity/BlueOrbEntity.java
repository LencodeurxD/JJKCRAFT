package com.jjkcraft.entity;

import com.jjkcraft.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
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
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BlueOrbEntity extends Entity implements SpellOrb {
	public static final int MAX_SPELL_LIFETIME_TICKS = 200; // 10 secondes (Sort 2)
	public static final int TELEPORT_DELAY_TICKS = 10;       // 0.5 secondes (Sort 3 clic droit)
	public static final double TELEPORT_MAX_RANGE = 50.0;    // Portée max 50 blocs

	// Constantes Sort 4 (clic droit maintenu max 5 secondes)
	public static final int GIANT_OPEN_TICKS = 10;           // 0.5s animation d'ouverture
	public static final int GIANT_MAX_HOLD_TICKS = 100;      // 5.0s durée maximale
	public static final int GIANT_CLOSE_TICKS = 10;          // 0.5s fermeture portail
	public static final double GIANT_CURSOR_DISTANCE = 4.6;  // Proche du joueur, guidée par le curseur
	public static final double GIANT_SUCTION_RADIUS = 8.5;   // Énorme cratère autour du joueur
	public static final float GIANT_DAMAGE_PER_HIT = 2.5f;   // 2.5f / 10 ticks = 5.0 dégâts/s
	private static final int GIANT_VISUAL_BLOCKS_PER_TICK = 30;
	private static final int GIANT_TOTAL_BLOCKS_PER_TICK = 210;
	private static final int GIANT_MAX_FALLING_BLOCKS = 55;

	private static final int WALL_FINISH_GRACE_TICKS = 14;
	private static final double SPEED_PER_TICK = 0.10;
	private static final double PULL_SPEED_PER_TICK = 0.15;
	private static final double ENTITY_SUCTION_RADIUS = 6.0;
	private static final double BLOCK_SUCTION_RADIUS = 4.0;
	private static final double DAMAGE_RADIUS = 3.6;
	private static final int MAX_ACTIVE_FALLING_BLOCKS = 12;
	private static final int BLUE_LOOP_INTERVAL_TICKS = 40;
	private static final int BLUE_CLOSE_LEAD_TICKS = 23;

	public static final int GIANT_PHASE_OPENING = 0;
	public static final int GIANT_PHASE_ACTIVE = 1;
	public static final int GIANT_PHASE_CLOSING = 2;

	private static final EntityDataAccessor<Boolean> DATA_SPELL_MODE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_SPELL_AGE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_TELEPORT_MARKER =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_GIANT_MODE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_GIANT_PHASE_TICKS =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions BLUE_VORTEX_DUST = new DustParticleOptions(0x38BDF8, 1.2f);
	private static final DustParticleOptions BLUE_MINI_DUST = new DustParticleOptions(0x7DD3FC, 0.85f);
	private static final DustParticleOptions BLUE_GIANT_DUST = new DustParticleOptions(0x38BDF8, 2.2f);

	private BlockPos placedLightPos;
	@Nullable
	private UUID ownerUuid;
	private Vec3 moveDir = new Vec3(0.0, 0.0, 1.0);
	private Vec3 teleportDest = Vec3.ZERO;
	private int spellTicks = 0;
	private int giantPhaseTicks = 0;
	private int blockedTicks = 0;
	private boolean wallStopped = false;
	private boolean closingSoundPlayed = false;
	private final Set<UUID> pulledBlockIds = new HashSet<>();

	public BlueOrbEntity(EntityType<? extends BlueOrbEntity> entityType, Level level) {
		super(entityType, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DATA_SPELL_MODE, false);
		builder.define(DATA_SPELL_AGE, 0);
		builder.define(DATA_TELEPORT_MARKER, false);
		builder.define(DATA_GIANT_MODE, false);
		builder.define(DATA_GIANT_PHASE, GIANT_PHASE_OPENING);
		builder.define(DATA_GIANT_PHASE_TICKS, 0);
	}

	public void launchSlowBlue(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		this.moveDir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		this.spellTicks = 0;
		this.blockedTicks = 0;
		this.wallStopped = false;
		this.closingSoundPlayed = false;
		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, false);
		this.entityData.set(DATA_GIANT_MODE, false);
	}

	/**
	 * Sort 3 (clic droit) : mini orbe bleue jusqu'à 50 blocs -> TP précise après 0,5 s (10 ticks).
	 */
	public void launchTeleportMarker(ServerPlayer owner, Vec3 lookDirection) {
		this.ownerUuid = owner.getUUID();
		Vec3 dir = lookDirection.lengthSqr() > 1.0e-5 ? lookDirection.normalize() : new Vec3(0.0, 0.0, 1.0);
		ServerLevel serverLevel = owner.level();

		Vec3 dest = resolveTeleportDestination(serverLevel, owner, dir);
		this.teleportDest = dest;
		this.moveDir = dir;
		this.spellTicks = 0;
		this.blockedTicks = 0;
		this.wallStopped = true;
		this.closingSoundPlayed = false;

		this.setPos(dest.x, dest.y + 0.35, dest.z);
		this.setDeltaMovement(Vec3.ZERO);
		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, true);
		this.entityData.set(DATA_GIANT_MODE, false);

		serverLevel.sendParticles(BLUE_MINI_DUST, dest.x, dest.y + 0.55, dest.z, 12, 0.22, 0.22, 0.22, 0.03);
	}

	/**
	 * Sort 4 (clic droit maintenu 5s) : immense orbe bleue (3.5x3.5) gardée près du joueur et pilotée par son curseur.
	 */
	public void startGiantSingularity(ServerPlayer owner) {
		this.ownerUuid = owner.getUUID();
		this.spellTicks = 0;
		this.giantPhaseTicks = 0;
		this.closingSoundPlayed = false;

		Vec3 anchor = computeCursorAnchor(owner.level(), owner);
		this.setPos(anchor.x, anchor.y, anchor.z);
		this.setDeltaMovement(Vec3.ZERO);

		this.entityData.set(DATA_SPELL_MODE, true);
		this.entityData.set(DATA_SPELL_AGE, 0);
		this.entityData.set(DATA_TELEPORT_MARKER, false);
		this.entityData.set(DATA_GIANT_MODE, true);
		this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_OPENING);
		this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
	}

	public void beginGiantPortalClose() {
		if (!this.isGiantMode() || this.isGiantClosing()) {
			return;
		}
		this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_CLOSING);
		this.giantPhaseTicks = 0;
		this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
		if (this.level() instanceof ServerLevel serverLevel && !this.closingSoundPlayed) {
			this.closingSoundPlayed = true;
			Vec3 c = this.position();
			serverLevel.playSound(null, c.x, c.y, c.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 1.35f, 0.78f);
			serverLevel.sendParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 24, 1.1, 1.1, 1.1, 0.14);
		}
	}

	private static Vec3 computeCursorAnchor(ServerLevel level, ServerPlayer owner) {
		Vec3 eye = owner.getEyePosition();
		Vec3 look = owner.getLookAngle().normalize();
		Vec3 desired = eye.add(look.scale(GIANT_CURSOR_DISTANCE));
		BlockHitResult hit = level.clip(
			new ClipContext(eye, desired, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)
		);
		if (hit.getType() == HitResult.Type.BLOCK) {
			double d = eye.distanceTo(hit.getLocation());
			return eye.add(look.scale(Math.max(2.2, d - 1.1)));
		}
		return desired;
	}

	private static Vec3 resolveTeleportDestination(ServerLevel serverLevel, ServerPlayer owner, Vec3 dir) {
		Vec3 rayStart = owner.getEyePosition();
		Vec3 rayEnd = rayStart.add(dir.scale(TELEPORT_MAX_RANGE));
		BlockHitResult hit = serverLevel.clip(
			new ClipContext(rayStart, rayEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)
		);

		Vec3 candidate;
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 hitLoc = hit.getLocation();
			Direction face = hit.getDirection();
			double nx = switch (face) {
				case EAST -> 1.0;
				case WEST -> -1.0;
				default -> 0.0;
			};
			double nz = switch (face) {
				case SOUTH -> 1.0;
				case NORTH -> -1.0;
				default -> 0.0;
			};

			if (face == Direction.UP) {
				candidate = new Vec3(hitLoc.x, hitLoc.y + 0.02, hitLoc.z);
			} else if (face == Direction.DOWN) {
				candidate = new Vec3(hitLoc.x, hitLoc.y - (owner.getBbHeight() + 0.12), hitLoc.z);
			} else {
				candidate = new Vec3(hitLoc.x + nx * 0.52, hitLoc.y - 0.15, hitLoc.z + nz * 0.52);
			}
		} else {
			candidate = rayEnd.subtract(0.0, owner.getBbHeight() * 0.5, 0.0);
		}

		double minY = serverLevel.getMinY() + 1.0;
		if (candidate.y < minY) {
			candidate = new Vec3(candidate.x, minY, candidate.z);
		}

		if (!hasClearance(serverLevel, owner, candidate)) {
			Vec3 steppedUp = candidate.add(0.0, 1.0, 0.0);
			if (hasClearance(serverLevel, owner, steppedUp)) {
				return steppedUp;
			}
			Vec3 steppedBack = candidate.subtract(dir.scale(0.55));
			if (hasClearance(serverLevel, owner, steppedBack)) {
				return steppedBack;
			}
		}

		return candidate;
	}

	private static boolean hasClearance(ServerLevel level, ServerPlayer owner, Vec3 feetPos) {
		double hw = owner.getBbWidth() * 0.48;
		double h = owner.getBbHeight();
		AABB box = new AABB(
			feetPos.x - hw, feetPos.y, feetPos.z - hw,
			feetPos.x + hw, feetPos.y + h, feetPos.z + hw
		);
		return level.noCollision(owner, box);
	}

	@Override
	@Nullable
	public UUID getOwnerUuid() {
		return this.ownerUuid;
	}

	@Override
	public boolean isSpellMode() {
		return this.entityData.get(DATA_SPELL_MODE);
	}

	public int getSpellAgeTicks() {
		return this.entityData.get(DATA_SPELL_AGE);
	}

	public boolean isTeleportMarker() {
		return this.entityData.get(DATA_TELEPORT_MARKER);
	}

	public boolean isGiantMode() {
		return this.entityData.get(DATA_GIANT_MODE);
	}

	public int getGiantPhase() {
		return this.entityData.get(DATA_GIANT_PHASE);
	}

	public int getGiantPhaseTicks() {
		return this.entityData.get(DATA_GIANT_PHASE_TICKS);
	}

	public boolean isGiantClosing() {
		return this.isGiantMode() && this.getGiantPhase() == GIANT_PHASE_CLOSING;
	}

	@Override
	public void tick() {
		super.tick();

		if (!this.isSpellMode()) {
			this.setDeltaMovement(Vec3.ZERO);
			if (this.level() instanceof ServerLevel serverLevel) {
				updateEmittedLight(serverLevel);
			}
			return;
		}

		if (!(this.level() instanceof ServerLevel serverLevel)) {
			return;
		}

		OrbSafety.track(this);

		// Mode Sort 4 (clic droit maintenu) : immense orbe bleue 3.5x3.5 pilotée par le curseur
		if (this.isGiantMode()) {
			tickGiantSingularity(serverLevel);
			return;
		}

		// Mode Sort 3 (clic droit) : mini orbe bleue fixe -> téléportation précise à 0,5 s (10 ticks)
		if (this.isTeleportMarker()) {
			this.setDeltaMovement(Vec3.ZERO);
			this.spellTicks++;
			this.entityData.set(DATA_SPELL_AGE, this.spellTicks);

			double cx = this.getX();
			double cy = this.getY() + 0.25;
			double cz = this.getZ();
			serverLevel.sendParticles(BLUE_MINI_DUST, cx, cy, cz, 4, 0.18, 0.18, 0.18, 0.02);

			if (this.spellTicks >= TELEPORT_DELAY_TICKS) {
				Entity ownerEntity = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
				if (ownerEntity instanceof ServerPlayer owner && owner.isAlive() && !owner.isSpectator()) {
					Vec3 originCenter = owner.position().add(0.0, owner.getBbHeight() * 0.5, 0.0);
					serverLevel.sendParticles(BLUE_MINI_DUST, originCenter.x, originCenter.y, originCenter.z, 14, 0.35, 0.55, 0.35, 0.06);

					owner.stopRiding();
					owner.setDeltaMovement(Vec3.ZERO);
					owner.teleportTo(
						serverLevel,
						this.teleportDest.x,
						this.teleportDest.y,
						this.teleportDest.z,
						Set.<Relative>of(),
						owner.getYRot(),
						owner.getXRot(),
						false
					);
					owner.resetFallDistance();
					owner.connection.send(new ClientboundSetEntityMotionPacket(owner));

					serverLevel.playSound(null, this.teleportDest.x, this.teleportDest.y, this.teleportDest.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 0.85f, 1.35f);
					serverLevel.sendParticles(BLUE_VORTEX_DUST, this.teleportDest.x, this.teleportDest.y + 0.9, this.teleportDest.z, 20, 0.4, 0.55, 0.4, 0.08);
				}
				this.discard();
			}
			return;
		}

		// Mode Sort 2 : trajectoire rectiligne lente
		if (!this.wallStopped) {
			Vec3 step = this.moveDir.scale(SPEED_PER_TICK);
			Vec3 nextPos = this.position().add(step);
			this.setDeltaMovement(step);
			this.setPos(nextPos.x, nextPos.y, nextPos.z);
		} else {
			this.setDeltaMovement(Vec3.ZERO);
		}

		this.spellTicks++;
		this.entityData.set(DATA_SPELL_AGE, this.spellTicks);

		Vec3 center = this.position().add(0.0, 0.45, 0.0);

		pullNearbyEntities(serverLevel, center, ENTITY_SUCTION_RADIUS, PULL_SPEED_PER_TICK);
		pullNearbyBlocks(serverLevel, center);

		if (!this.wallStopped) {
			Vec3 probeStart = center.subtract(this.moveDir.scale(0.35));
			Vec3 probeEnd = center.add(this.moveDir.scale(0.55));
			BlockHitResult wallHit = serverLevel.clip(
				new ClipContext(probeStart, probeEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)
			);
			if (wallHit.getType() == HitResult.Type.BLOCK) {
				this.blockedTicks++;
				if (this.blockedTicks >= 3) {
					this.wallStopped = true;
					Vec3 surfacePos = wallHit.getLocation().subtract(this.moveDir.scale(0.35)).subtract(0.0, 0.45, 0.0);
					this.setPos(surfacePos.x, surfacePos.y, surfacePos.z);
					this.setDeltaMovement(Vec3.ZERO);
					this.spellTicks = Math.max(this.spellTicks, MAX_SPELL_LIFETIME_TICKS - WALL_FINISH_GRACE_TICKS);
					this.entityData.set(DATA_SPELL_AGE, this.spellTicks);
					serverLevel.sendParticles(BLUE_VORTEX_DUST, surfacePos.x, surfacePos.y + 0.45, surfacePos.z, 18, 0.85, 0.85, 0.85, 0.08);
				}
			} else {
				this.blockedTicks = 0;
			}
		}

		if (this.spellTicks % 10 == 0) {
			damageNearbyEntities(serverLevel, center, DAMAGE_RADIUS + 0.5, 1.0f);
		}

		serverLevel.sendParticles(BLUE_VORTEX_DUST, center.x, center.y, center.z, 6, 0.78, 0.78, 0.78, 0.02);

		if (!this.closingSoundPlayed && this.spellTicks >= MAX_SPELL_LIFETIME_TICKS - BLUE_CLOSE_LEAD_TICKS) {
			this.closingSoundPlayed = true;
			serverLevel.playSound(null, center.x, center.y, center.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 1.0f, 1.0f);
		} else if (!this.closingSoundPlayed && this.spellTicks % BLUE_LOOP_INTERVAL_TICKS == 1) {
			serverLevel.playSound(null, center.x, center.y, center.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 0.9f, 1.0f);
		}

		if (this.spellTicks >= MAX_SPELL_LIFETIME_TICKS) {
			serverLevel.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 12, 0.4, 0.4, 0.4, 0.12);
			this.discard();
		}
	}

	private void tickGiantSingularity(ServerLevel serverLevel) {
		this.spellTicks++;
		this.giantPhaseTicks++;
		this.entityData.set(DATA_SPELL_AGE, this.spellTicks);
		this.entityData.set(DATA_GIANT_PHASE_TICKS, this.giantPhaseTicks);

		Entity ownerEntity = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		ServerPlayer owner = (ownerEntity instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) ? sp : null;

		int phase = this.getGiantPhase();

		if (phase == GIANT_PHASE_CLOSING) {
			this.setDeltaMovement(Vec3.ZERO);
			Vec3 c = this.position();
			serverLevel.sendParticles(BLUE_GIANT_DUST, c.x, c.y, c.z, 14, 0.95, 0.95, 0.95, 0.04);
			if (this.giantPhaseTicks >= GIANT_CLOSE_TICKS) {
				this.discard();
			}
			return;
		}

		if (owner == null) {
			beginGiantPortalClose();
			return;
		}

		// Pilotage fluide par le curseur du joueur (ne peut pas être lancée)
		Vec3 desired = computeCursorAnchor(serverLevel, owner);
		Vec3 current = this.position();
		Vec3 next = new Vec3(
			Mth.lerp(0.45, current.x, desired.x),
			Mth.lerp(0.45, current.y, desired.y),
			Mth.lerp(0.45, current.z, desired.z)
		);
		this.setDeltaMovement(next.subtract(current));
		this.setPos(next.x, next.y, next.z);

		if (phase == GIANT_PHASE_OPENING) {
			serverLevel.sendParticles(BLUE_GIANT_DUST, next.x, next.y, next.z, 10, 1.1, 1.1, 1.1, 0.03);
			if (this.giantPhaseTicks >= GIANT_OPEN_TICKS) {
				this.entityData.set(DATA_GIANT_PHASE, GIANT_PHASE_ACTIVE);
				this.giantPhaseTicks = 0;
				this.entityData.set(DATA_GIANT_PHASE_TICKS, 0);
			}
			return;
		}

		// Phase Continuité : aspire TOUT (entités + blocs) sur un énorme rayon, sauf la zone 3x3 du joueur
		pullNearbyEntities(serverLevel, next, GIANT_SUCTION_RADIUS + 2.0, 0.72);
		pullAllBlocksInGiantSingularity(serverLevel, next, owner);

		// 5 dégâts par seconde (2.5f toutes les 10 ticks = 0.5 s)
		if (this.spellTicks % 10 == 0) {
			damageNearbyEntities(serverLevel, next, GIANT_SUCTION_RADIUS, GIANT_DAMAGE_PER_HIT);
		}

		serverLevel.sendParticles(BLUE_GIANT_DUST, next.x, next.y, next.z, 22, 1.75, 1.75, 1.75, 0.05);
		if (this.spellTicks % BLUE_LOOP_INTERVAL_TICKS == 1) {
			serverLevel.playSound(null, next.x, next.y, next.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 1.25f, 0.78f);
		}

		// Auto-fermeture après 5 secondes (100 ticks)
		if (this.spellTicks >= GIANT_MAX_HOLD_TICKS) {
			beginGiantPortalClose();
		}
	}

	private void pullNearbyEntities(ServerLevel serverLevel, Vec3 center, double radius, double pullStrength) {
		AABB area = new AABB(
			center.x - radius, center.y - radius, center.z - radius,
			center.x + radius, center.y + radius, center.z + radius
		);

		List<Entity> entities = serverLevel.getEntities(
			this,
			area,
			e -> e != this
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof RedOrbEntity)
				&& !(e instanceof FallingBlockEntity)
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		for (Entity entity : entities) {
			Vec3 targetCenter = entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
			Vec3 toOrb = center.subtract(targetCenter);
			double dist = toOrb.length();
			if (dist > radius) {
				continue;
			}
			if (dist < 0.45) {
				entity.setDeltaMovement(entity.getDeltaMovement().scale(0.35));
			} else {
				Vec3 pull = toOrb.normalize().scale(pullStrength);
				entity.setDeltaMovement(entity.getDeltaMovement().scale(0.55).add(pull));
			}
			if (entity instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			entity.resetFallDistance();
		}
	}

	private void pullAllBlocksInGiantSingularity(ServerLevel serverLevel, Vec3 center, ServerPlayer owner) {
		AABB fallingBox = new AABB(
			center.x - (GIANT_SUCTION_RADIUS + 3.0),
			center.y - (GIANT_SUCTION_RADIUS + 3.0),
			center.z - (GIANT_SUCTION_RADIUS + 3.0),
			center.x + (GIANT_SUCTION_RADIUS + 3.0),
			center.y + (GIANT_SUCTION_RADIUS + 3.0),
			center.z + (GIANT_SUCTION_RADIUS + 3.0)
		);

		List<FallingBlockEntity> fallingBlocks = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, fallingBox);
		int activeFallingCount = fallingBlocks.size();
		for (FallingBlockEntity fb : fallingBlocks) {
			fb.dropItem = false;
			fb.setNoGravity(true);
			this.pulledBlockIds.add(fb.getUUID());

			Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
			double dist = toOrb.length();
			if (dist < 1.85 || fb.tickCount > 18) {
				serverLevel.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, fb.getBlockState()),
					fb.getX(), fb.getY() + 0.4, fb.getZ(),
					3, 0.25, 0.25, 0.25, 0.06
				);
				fb.discard();
				activeFallingCount = Math.max(0, activeFallingCount - 1);
			} else {
				fb.setDeltaMovement(toOrb.normalize().scale(0.86));
			}
		}

		releaseStrayBlocks(serverLevel, fallingBox, false);

		BlockPos centerPos = BlockPos.containing(center);
		int rCeil = (int) Math.ceil(GIANT_SUCTION_RADIUS);
		double rSqMax = GIANT_SUCTION_RADIUS * GIANT_SUCTION_RADIUS;
		List<BlockPos> candidates = new ArrayList<>();

		for (int dx = -rCeil; dx <= rCeil; dx++) {
			for (int dy = -rCeil; dy <= rCeil; dy++) {
				for (int dz = -rCeil; dz <= rCeil; dz++) {
					if (dx * dx + dy * dy + dz * dz > rSqMax) {
						continue;
					}
					BlockPos bp = centerPos.offset(dx, dy, dz);
					if (isInsideCasterSafeBox(owner, bp)) {
						continue;
					}
					BlockState state = serverLevel.getBlockState(bp);
					if (isGiantSuckableBlock(serverLevel, bp, state)) {
						candidates.add(bp);
					}
				}
			}
		}

		if (candidates.isEmpty()) {
			return;
		}

		// Priorise les blocs les plus proches de l'orbe et exposés à l'air pour un trou net et massif
		candidates.sort(Comparator.comparingDouble(bp -> bp.distToCenterSqr(center.x, center.y, center.z)));

		int visualSlotsLeft = Math.max(0, GIANT_MAX_FALLING_BLOCKS - activeFallingCount);
		int visualSpawned = 0;
		int totalCleared = 0;

		for (BlockPos bp : candidates) {
			if (totalCleared >= GIANT_TOTAL_BLOCKS_PER_TICK) {
				break;
			}
			BlockState state = serverLevel.getBlockState(bp);
			if (!isGiantSuckableBlock(serverLevel, bp, state)) {
				continue;
			}

			if (visualSpawned < GIANT_VISUAL_BLOCKS_PER_TICK && visualSlotsLeft > 0) {
				FallingBlockEntity fb = FallingBlockEntity.fall(serverLevel, bp, state);
				fb.dropItem = false;
				fb.setNoGravity(true);
				this.pulledBlockIds.add(fb.getUUID());
				Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
				if (toOrb.lengthSqr() > 1.0e-5) {
					fb.setDeltaMovement(toOrb.normalize().scale(0.86));
				}
				visualSpawned++;
				visualSlotsLeft--;
			} else {
				// Aspiration directe massive pour creuser un véritable cratère sans plafonner
				serverLevel.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
				if ((totalCleared & 3) == 0) {
					serverLevel.sendParticles(
						new BlockParticleOption(ParticleTypes.BLOCK, state),
						bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5,
						2, 0.25, 0.25, 0.25, 0.08
					);
				}
			}
			totalCleared++;
		}
	}

	/**
	 * Zone de sécurité 3x3 autour et sous les pieds du joueur : ne jamais aspirer son pilier d'appui.
	 */
	public static boolean isInsideCasterSafeBox(ServerPlayer owner, BlockPos pos) {
		BlockPos p = owner.blockPosition();
		return Math.abs(pos.getX() - p.getX()) <= 1
			&& Math.abs(pos.getZ() - p.getZ()) <= 1
			&& pos.getY() >= p.getY() - 5
			&& pos.getY() <= p.getY() + 2;
	}

	private static boolean isGiantSuckableBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT)
			|| state.is(Blocks.BEDROCK)
			|| state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(serverLevel, pos);
		return hardness >= 0.0f && hardness <= 45.0f;
	}

	private void pullNearbyBlocks(ServerLevel serverLevel, Vec3 center) {
		AABB fallingBox = new AABB(
			center.x - 6.5, center.y - 6.5, center.z - 6.5,
			center.x + 6.5, center.y + 6.5, center.z + 6.5
		);

		List<FallingBlockEntity> fallingBlocks = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, fallingBox);

		for (FallingBlockEntity fb : fallingBlocks) {
			fb.dropItem = false;
			fb.setNoGravity(true);
			this.pulledBlockIds.add(fb.getUUID());

			Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
			double dist = toOrb.length();
			if (dist < 0.9 || fb.tickCount > 45) {
				serverLevel.sendParticles(
					new BlockParticleOption(ParticleTypes.BLOCK, fb.getBlockState()),
					fb.getX(), fb.getY() + 0.4, fb.getZ(),
					6, 0.2, 0.2, 0.2, 0.05
				);
				fb.discard();
			} else {
				fb.setDeltaMovement(toOrb.normalize().scale(PULL_SPEED_PER_TICK));
			}
		}

		releaseStrayBlocks(serverLevel, fallingBox, false);

		if (this.spellTicks % 3 != 0 || this.spellTicks > MAX_SPELL_LIFETIME_TICKS - 15) {
			return;
		}
		if (fallingBlocks.size() >= MAX_ACTIVE_FALLING_BLOCKS) {
			return;
		}

		RandomSource random = serverLevel.getRandom();
		int spawned = 0;
		int maxPerPulse = 2;

		for (int attempt = 0; attempt < 18 && spawned < maxPerPulse; attempt++) {
			double dx = (random.nextDouble() * 2.0 - 1.0) * BLOCK_SUCTION_RADIUS;
			double dy = (random.nextDouble() * 2.0 - 1.0) * BLOCK_SUCTION_RADIUS;
			double dz = (random.nextDouble() * 2.0 - 1.0) * BLOCK_SUCTION_RADIUS;
			if (dx * dx + dy * dy + dz * dz > BLOCK_SUCTION_RADIUS * BLOCK_SUCTION_RADIUS) {
				continue;
			}

			BlockPos bp = BlockPos.containing(center.x + dx, center.y + dy, center.z + dz);
			BlockState state = serverLevel.getBlockState(bp);
			if (!isSuckableBlock(serverLevel, bp, state)) {
				continue;
			}

			FallingBlockEntity fb = FallingBlockEntity.fall(serverLevel, bp, state);
			fb.dropItem = false;
			fb.setNoGravity(true);
			this.pulledBlockIds.add(fb.getUUID());

			Vec3 toOrb = center.subtract(fb.position().add(0.0, 0.45, 0.0));
			if (toOrb.lengthSqr() > 1.0e-5) {
				fb.setDeltaMovement(toOrb.normalize().scale(PULL_SPEED_PER_TICK));
			}
			spawned++;
		}
	}

	private static boolean isSuckableBlock(ServerLevel serverLevel, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT)
			|| state.is(Blocks.BEDROCK)
			|| state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(serverLevel, pos);
		if (hardness < 0.0f || hardness > 10.0f) {
			return false;
		}

		for (Direction dir : Direction.values()) {
			if (serverLevel.getBlockState(pos.relative(dir)).isAir()) {
				return true;
			}
		}
		return false;
	}

	private void damageNearbyEntities(ServerLevel serverLevel, Vec3 center, double radius, float amount) {
		AABB damageBox = new AABB(
			center.x - radius, center.y - radius, center.z - radius,
			center.x + radius, center.y + radius, center.z + radius
		);

		Entity attacker = this.ownerUuid != null ? serverLevel.getEntity(this.ownerUuid) : null;
		DamageSource damageSource = serverLevel.damageSources().indirectMagic(this, attacker);

		List<LivingEntity> victims = serverLevel.getEntitiesOfClass(
			LivingEntity.class,
			damageBox,
			e -> e.isAlive()
				&& !e.isSpectator()
				&& !(this.ownerUuid != null && this.ownerUuid.equals(e.getUUID()))
		);

		for (LivingEntity victim : victims) {
			Vec3 vCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
			if (vCenter.distanceTo(center) <= radius) {
				victim.hurtServer(serverLevel, damageSource, amount);
			}
		}
	}

	private void updateEmittedLight(ServerLevel serverLevel) {
		BlockPos target = BlockPos.containing(this.getX(), this.getY() + 0.5, this.getZ());
		if (this.placedLightPos != null && !this.placedLightPos.equals(target)) {
			clearEmittedLight(serverLevel);
		}
		if (this.placedLightPos == null && serverLevel.getBlockState(target).isAir()) {
			serverLevel.setBlock(target, Blocks.LIGHT.defaultBlockState(), 3);
			this.placedLightPos = target;
		}
	}

	private void clearEmittedLight(ServerLevel serverLevel) {
		if (this.placedLightPos != null) {
			if (serverLevel.getBlockState(this.placedLightPos).is(Blocks.LIGHT)) {
				serverLevel.setBlock(this.placedLightPos, Blocks.AIR.defaultBlockState(), 3);
			}
			this.placedLightPos = null;
		}
	}

	private void releaseStrayBlocks(ServerLevel serverLevel, @Nullable AABB zone, boolean releaseAll) {
		if (this.pulledBlockIds.isEmpty()) {
			return;
		}
		Iterator<UUID> it = this.pulledBlockIds.iterator();
		while (it.hasNext()) {
			Entity entity = serverLevel.getEntity(it.next());
			if (!(entity instanceof FallingBlockEntity fb) || fb.isRemoved()) {
				it.remove();
				continue;
			}
			if (releaseAll || zone == null || !zone.contains(fb.position())) {
				fb.setNoGravity(false);
				it.remove();
			}
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		OrbSafety.untrack(this);
		if (this.level() instanceof ServerLevel serverLevel) {
			clearEmittedLight(serverLevel);
			releaseStrayBlocks(serverLevel, null, true);
		}
		super.remove(reason);
	}

	@Override
	public boolean hurtServer(ServerLevel serverLevel, DamageSource damageSource, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput valueInput) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput valueOutput) {
	}

	@Override
	public boolean shouldBeSaved() {
		return !this.isSpellMode() && super.shouldBeSaved();
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distanceSqr) {
		return distanceSqr < 16384.0;
	}
}
