package com.jjkcraft.entity;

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
import com.jjkcraft.sound.ModSounds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class BlueOrbEntity extends Entity implements SpellOrb {
	public static final int MAX_SPELL_LIFETIME_TICKS = 200; // 10 secondes
	private static final int WALL_FINISH_GRACE_TICKS = 14;  // ~0.7s si bloqué contre un mur
	private static final double SPEED_PER_TICK = 0.10;      // 2.0 blocs/s -> 20 blocs en 10s
	private static final double PULL_SPEED_PER_TICK = 0.15; // 3.0 blocs/s d'aspiration
	private static final double ENTITY_SUCTION_RADIUS = 6.0;
	private static final double BLOCK_SUCTION_RADIUS = 4.0;
	private static final double DAMAGE_RADIUS = 3.6;
	private static final int MAX_ACTIVE_FALLING_BLOCKS = 12;
	private static final int BLUE_LOOP_INTERVAL_TICKS = 40; // le son continu dure 2 s : on le rejoue toutes les 2 s
	private static final int BLUE_CLOSE_LEAD_TICKS = 23;    // le son de fermeture démarre ~1,15 s avant la fin

	private static final EntityDataAccessor<Boolean> DATA_SPELL_MODE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_SPELL_AGE =
		SynchedEntityData.defineId(BlueOrbEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions BLUE_VORTEX_DUST = new DustParticleOptions(0x38BDF8, 1.2f);

	private BlockPos placedLightPos;
	@Nullable
	private UUID ownerUuid;
	private Vec3 moveDir = new Vec3(0.0, 0.0, 1.0);
	private int spellTicks = 0;
	private int blockedTicks = 0;
	private boolean wallStopped = false;
	private boolean closingSoundPlayed = false;
	// Blocs dont cette orbe a coupé la gravité (pour la leur rendre ensuite)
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

		// Suivi des orbes en vol : retirées proprement si le joueur quitte la partie
		OrbSafety.track(this);

		// 1. Trajectoire rectiligne lente sans gravité (~20 blocs en 10s), s'arrête sur une paroi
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

		// 2. Aspiration des entités et des blocs (~3 blocs/seconde)
		pullNearbyEntities(serverLevel, center);
		pullNearbyBlocks(serverLevel, center);

		// 2b. Fin accélérée si la boule touche un bloc solide sans l'avoir aspiré (ex: mur élevé)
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

		// 3. 2 dégâts/seconde (1.0f toutes les 10 ticks = 0.5s)
		if (this.spellTicks % 10 == 0) {
			damageNearbyEntities(serverLevel, center);
		}

		// 4. Particules vortex et son d'aspiration (sans particules d'enchantement)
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

	private void pullNearbyEntities(ServerLevel serverLevel, Vec3 center) {
		AABB area = new AABB(
			center.x - ENTITY_SUCTION_RADIUS,
			center.y - ENTITY_SUCTION_RADIUS,
			center.z - ENTITY_SUCTION_RADIUS,
			center.x + ENTITY_SUCTION_RADIUS,
			center.y + ENTITY_SUCTION_RADIUS,
			center.z + ENTITY_SUCTION_RADIUS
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
			if (dist > ENTITY_SUCTION_RADIUS || dist < 0.25) {
				continue;
			}

			Vec3 pull = toOrb.normalize().scale(PULL_SPEED_PER_TICK);
			entity.setDeltaMovement(entity.getDeltaMovement().scale(0.65).add(pull));
			if (entity instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			entity.resetFallDistance();
		}
	}

	private void pullNearbyBlocks(ServerLevel serverLevel, Vec3 center) {
		AABB fallingBox = new AABB(
			center.x - 6.5, center.y - 6.5, center.z - 6.5,
			center.x + 6.5, center.y + 6.5, center.z + 6.5
		);

		List<FallingBlockEntity> fallingBlocks = serverLevel.getEntitiesOfClass(FallingBlockEntity.class, fallingBox);

		// Attire les blocs déjà arrachés à ~3 blocs/seconde et les absorbe au centre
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

		// Les blocs sortis de la zone d'aspiration retombent (sinon ils flottent pour toujours)
		releaseStrayBlocks(serverLevel, fallingBox, false);

		// Arrache progressivement quelques blocs exposés autour de la sphère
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

		// Privilégie les blocs exposés à l'air pour garder un rendu naturel
		for (Direction dir : Direction.values()) {
			if (serverLevel.getBlockState(pos.relative(dir)).isAir()) {
				return true;
			}
		}
		return false;
	}

	private void damageNearbyEntities(ServerLevel serverLevel, Vec3 center) {
		AABB damageBox = new AABB(
			center.x - DAMAGE_RADIUS,
			center.y - DAMAGE_RADIUS,
			center.z - DAMAGE_RADIUS,
			center.x + DAMAGE_RADIUS,
			center.y + DAMAGE_RADIUS,
			center.z + DAMAGE_RADIUS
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
			if (victim.position().distanceTo(center) <= DAMAGE_RADIUS + 0.5) {
				victim.hurtServer(serverLevel, damageSource, 1.0f);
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

	/**
	 * Rend la gravité aux blocs que l'orbe a attirés.
	 * releaseAll = true : tous (quand l'orbe disparaît) ; sinon seulement ceux sortis de la zone.
	 */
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

	/**
	 * Une orbe de sort en vol n'est jamais écrite sur le disque : sinon, au rechargement du monde,
	 * elle reviendrait figée en l'air (son état de vol n'est pas sauvegardé).
	 */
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
