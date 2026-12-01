package com.jjkcraft.spell;

import com.jjkcraft.entity.MalevolentShrineEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SlicedBlockEntity;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MalevolentShrineManager {
	public static final int DOMAIN_RADIUS = 200;
	public static final int CAST_TICKS = 42;
	public static final int OUTRO_TICKS = 42;
	public static final int TOTAL_TICKS = 799;

	public static final int PHASE_SUKUNA_HAND_SIGN = 10;
	public static final int PHASE_SUKUNA_IMPACT = 13;
	public static final int PHASE_SUKUNA_COLLAPSING = 14;

	// Horloge temps réel alignée exactement sur SukunaDomain.ogg (39.93s) même en cas de variation TPS
	private static final long PRE_SPAWN_NS = 1_650_000_000L;
	private static final long CAST_DURATION_NS = 2_100_000_000L;
	private static final long RISE_DURATION_NS = 420_000_000L; // Éruption explosive en 0.42s dès 2.10s
	private static final long OUTRO_START_NS = 37_830_000_000L;
	private static final long TOTAL_DURATION_NS = 39_930_000_000L;
	private static final long DAMAGE_INTERVAL_NS = 1_000_000_000L;

	private static final int MAX_BLOCK_EDITS_PER_TICK = 6500;
	private static final int MAX_ACTIVE_SLICED_ENTITIES = 30;
	private static final int SLICED_SPAWNS_PER_TICK = 3;

	// Toutes les colonnes (dx, dz) dans un rayon de 200 blocs triées par distance croissante
	private static final int[] COLUMN_OFFSETS;

	static {
		int rSq = DOMAIN_RADIUS * DOMAIN_RADIUS;
		long[] packed = new long[(DOMAIN_RADIUS * 2 + 1) * (DOMAIN_RADIUS * 2 + 1)];
		int count = 0;
		for (int dx = -DOMAIN_RADIUS; dx <= DOMAIN_RADIUS; dx++) {
			for (int dz = -DOMAIN_RADIUS; dz <= DOMAIN_RADIUS; dz++) {
				int distSq = dx * dx + dz * dz;
				if (distSq > rSq) {
					continue;
				}
				int coord = ((dx + 256) & 0x3FF) | (((dz + 256) & 0x3FF) << 10);
				packed[count++] = (((long) distSq) << 20) | (coord & 0xFFFFFL);
			}
		}
		Arrays.sort(packed, 0, count);
		COLUMN_OFFSETS = new int[count];
		for (int i = 0; i < count; i++) {
			COLUMN_OFFSETS[i] = (int) (packed[i] & 0xFFFFFL);
		}
	}

	private static final Map<UUID, ShrineInstance> ACTIVE_DOMAINS = new ConcurrentHashMap<>();

	private static final class ShrineInstance {
		final UUID ownerId;
		final ServerLevel level;
		final Vec3 casterOrigin;
		final float facingYaw;
		final BlockPos shrineBasePos;
		final long startNanos;
		UUID shrineEntityId;
		boolean preSpawned = false;
		boolean impactStarted = false;
		boolean collapsingStarted = false;
		int sweepCursor = 0;
		int verifyCursor = 0;
		long lastDamageNs = CAST_DURATION_NS - DAMAGE_INTERVAL_NS;
		int tickCount = 0;

		ShrineInstance(UUID ownerId, ServerLevel level, Vec3 casterOrigin, float facingYaw, BlockPos shrineBasePos, long startNanos) {
			this.ownerId = ownerId;
			this.level = level;
			this.casterOrigin = casterOrigin;
			this.facingYaw = facingYaw;
			this.shrineBasePos = shrineBasePos;
			this.startNanos = startNanos;
		}
	}

	private MalevolentShrineManager() {}

	public static boolean isOwnerInActiveDomain(UUID playerId) {
		return ACTIVE_DOMAINS.containsKey(playerId);
	}

	public static boolean tryActivate(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID ownerId = player.getUUID();
		if (ACTIVE_DOMAINS.containsKey(ownerId)) {
			stopForPlayer(player);
			return true;
		}

		ServerLevel level = player.level();
		float yawRad = player.getYRot() * ((float) Math.PI / 180.0f);
		Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
		Vec3 behindPos = player.position().subtract(forward.scale(11.0));
		BlockPos shrinePos = BlockPos.containing(behindPos.x, player.getY(), behindPos.z);

		ShrineInstance instance = new ShrineInstance(ownerId, level, player.position(), player.getYRot(), shrinePos, System.nanoTime());
		ACTIVE_DOMAINS.put(ownerId, instance);

		long nowTick = level.getGameTime();
		long[] cooldowns = cooldownMap.computeIfAbsent(ownerId, ignored -> new long[9]);
		cooldowns[CombatSpell.SUKUNA_DOMAIN.slotIndex()] = nowTick + CombatSpell.SUKUNA_DOMAIN.cooldownTicks(true);

		broadcastState(instance, player, true, false, PHASE_SUKUNA_HAND_SIGN);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SUKUNA_DOMAIN, SoundSource.RECORDS, 4.0f, 1.0f);
		return true;
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE_DOMAINS.isEmpty()) {
			return;
		}

		long nowNanos = System.nanoTime();
		Iterator<Map.Entry<UUID, ShrineInstance>> it = ACTIVE_DOMAINS.entrySet().iterator();
		while (it.hasNext()) {
			ShrineInstance instance = it.next().getValue();
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			if (owner == null || owner.level() != instance.level || !owner.isAlive()) {
				cleanup(instance, owner);
				it.remove();
				continue;
			}

			long elapsedNs = nowNanos - instance.startNanos;
			instance.tickCount++;

			if (!instance.preSpawned && elapsedNs >= PRE_SPAWN_NS) {
				instance.preSpawned = true;
				spawnShrineEntity(instance, owner);
			}

			if (elapsedNs >= TOTAL_DURATION_NS) {
				cleanup(instance, owner);
				it.remove();
				continue;
			}

			if (elapsedNs >= OUTRO_START_NS) {
				if (!instance.collapsingStarted) {
					instance.collapsingStarted = true;
					broadcastState(instance, owner, false, false, PHASE_SUKUNA_COLLAPSING);
				}
				MalevolentShrineEntity shrine = findShrine(instance);
				if (shrine != null) {
					float k = Mth.clamp((elapsedNs - OUTRO_START_NS) / (float) (TOTAL_DURATION_NS - OUTRO_START_NS), 0.0f, 1.0f);
					shrine.setPhase(MalevolentShrineEntity.PHASE_COLLAPSING);
					shrine.setRiseProgress(1.0f - k * k);
				}
				continue;
			}

			if (elapsedNs >= CAST_DURATION_NS) {
				if (!instance.impactStarted) {
					instance.impactStarted = true;
					if (!instance.preSpawned) {
						instance.preSpawned = true;
						spawnShrineEntity(instance, owner);
					}
					carveShrineFootprint(instance);
					broadcastState(instance, owner, false, true, PHASE_SUKUNA_IMPACT);
				}

				MalevolentShrineEntity shrine = findShrine(instance);
				if (shrine != null) {
					float rise = Mth.clamp((elapsedNs - CAST_DURATION_NS) / (float) RISE_DURATION_NS, 0.0f, 1.0f);
					float eased = 1.0f - (float) Math.pow(1.0f - rise, 3.0);
					shrine.setRiseProgress(Math.max(0.05f, eased));
					shrine.setPhase(rise < 1.0f ? MalevolentShrineEntity.PHASE_EMERGING : MalevolentShrineEntity.PHASE_ACTIVE);
				}

				double activeProgress = Mth.clamp(
					(elapsedNs - CAST_DURATION_NS) / (double) (OUTRO_START_NS - CAST_DURATION_NS),
					0.0, 1.0
				);
				sliceDomainSweep(instance, owner, activeProgress);

				if (elapsedNs - instance.lastDamageNs >= DAMAGE_INTERVAL_NS) {
					instance.lastDamageNs += DAMAGE_INTERVAL_NS;
					if (elapsedNs - instance.lastDamageNs >= DAMAGE_INTERVAL_NS) {
						instance.lastDamageNs = elapsedNs;
					}
					applyTenPercentPerSecondDamage(instance, owner);
				}
			}
		}
	}

	private static void spawnShrineEntity(ShrineInstance instance, ServerPlayer owner) {
		carveShrineFootprint(instance);
		MalevolentShrineEntity shrine = new MalevolentShrineEntity(ModEntityTypes.MALEVOLENT_SHRINE, instance.level);
		shrine.setPos(instance.shrineBasePos.getX() + 0.5, instance.shrineBasePos.getY(), instance.shrineBasePos.getZ() + 0.5);
		shrine.initShrine(owner, instance.facingYaw);
		instance.level.addFreshEntity(shrine);
		instance.shrineEntityId = shrine.getUUID();
	}

	private static void carveShrineFootprint(ShrineInstance instance) {
		BlockPos base = instance.shrineBasePos;
		BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				for (int dy = 0; dy <= 17; dy++) {
					mut.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
					BlockState st = instance.level.getBlockState(mut);
					if (isSliceable(instance.level, mut, st)) {
						instance.level.setBlock(mut, air, 2);
					}
				}
			}
		}
	}

	private static void sliceDomainSweep(ShrineInstance instance, ServerPlayer owner, double activeProgress) {
		ServerLevel level = instance.level;
		RandomSource rng = level.getRandom();
		BlockPos center = instance.shrineBasePos;
		int baseY = center.getY();
		int maxWorldY = level.getMaxY() - 1;
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();

		// 1. Recoupe rapide des fragments visibles près des joueurs (sans surcharger les TPS/FPS)
		AABB nearbyBox = new AABB(
			owner.getX() - 68.0, baseY - 2.0, owner.getZ() - 68.0,
			owner.getX() + 68.0, level.getMaxY(), owner.getZ() + 68.0
		);
		List<SlicedBlockEntity> activeSliced = level.getEntitiesOfClass(SlicedBlockEntity.class, nearbyBox, SlicedBlockEntity::isDomainStyle);
		int activeCount = activeSliced.size();
		if (instance.tickCount % 3 == 0) {
			int recuts = 0;
			for (SlicedBlockEntity sliced : activeSliced) {
				if (recuts >= 10) break;
				Vec3 n = new Vec3(rng.nextDouble() - 0.5, rng.nextDouble() - 0.5, rng.nextDouble() - 0.5);
				float d = (rng.nextFloat() - 0.5f) * 0.42f;
				if (!sliced.addCutPlane(n, d)) {
					BlockState orig = sliced.getOriginalState();
					if (!orig.isAir()) {
						level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, orig), sliced.getX(), sliced.getY() + 0.4, sliced.getZ(), 7, 0.35, 0.35, 0.35, 0.12);
					}
					level.sendParticles(ParticleTypes.SMOKE, sliced.getX(), sliced.getY() + 0.4, sliced.getZ(), 3, 0.25, 0.25, 0.25, 0.03);
					sliced.discard();
					activeCount--;
				}
				recuts++;
			}
		}

		// 2. Onde de destruction déterministe balayant 100% du disque de rayon 200 blocs (Y >= baseY)
		int totalCols = COLUMN_OFFSETS.length;
		int targetIdx = Math.min(totalCols, (int) Math.ceil(totalCols * Math.min(1.0, activeProgress * 1.06)));
		int blockEdits = 0;
		int showcaseBudget = Math.max(0, Math.min(SLICED_SPAWNS_PER_TICK, MAX_ACTIVE_SLICED_ENTITIES - activeCount));

		while (instance.sweepCursor < targetIdx && blockEdits < MAX_BLOCK_EDITS_PER_TICK) {
			int packed = COLUMN_OFFSETS[instance.sweepCursor++];
			int dx = (packed & 0x3FF) - 256;
			int dz = ((packed >>> 10) & 0x3FF) - 256;
			int bx = center.getX() + dx;
			int bz = center.getZ() + dz;

			if (Math.abs(bx - center.getX()) <= 6 && Math.abs(bz - center.getZ()) <= 6) {
				continue;
			}
			if (!level.hasChunk(bx >> 4, bz >> 4)) {
				continue;
			}

			int topY = Math.min(maxWorldY, level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1);
			if (topY < baseY) {
				continue;
			}

			boolean spawnedShowcaseHere = false;
			for (int y = topY; y >= baseY; y--) {
				mut.set(bx, y, bz);
				BlockState state = level.getBlockState(mut);
				if (!isSliceable(level, mut, state)) {
					continue;
				}
				level.setBlock(mut, air, 2);
				blockEdits++;

				if (!spawnedShowcaseHere && showcaseBudget > 0) {
					double dPlayerSq = owner.distanceToSqr(bx + 0.5, y + 0.5, bz + 0.5);
					if (dPlayerSq <= 62.0 * 62.0 && dPlayerSq >= 9.0) {
						spawnedShowcaseHere = true;
						showcaseBudget--;
						spawnDomainSlicedBlock(level, owner, mut.immutable(), state, center, rng);
					}
				} else if (rng.nextInt(42) == 0 && owner.distanceToSqr(bx + 0.5, y + 0.5, bz + 0.5) <= 70.0 * 70.0) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), bx + 0.5, y + 0.5, bz + 0.5, 3, 0.25, 0.25, 0.25, 0.09);
				}
			}
		}

		// 3. Passage de vérification continu (nettoie tout bloc restant ou chunk fraîchement chargé)
		int verifyChecks = 0;
		int maxVerifyLimit = Math.max(1, instance.sweepCursor);
		while (verifyChecks < 360 && blockEdits < MAX_BLOCK_EDITS_PER_TICK && maxVerifyLimit > 0) {
			verifyChecks++;
			if (instance.verifyCursor >= maxVerifyLimit) {
				instance.verifyCursor = 0;
			}
			int packed = COLUMN_OFFSETS[instance.verifyCursor++];
			int dx = (packed & 0x3FF) - 256;
			int dz = ((packed >>> 10) & 0x3FF) - 256;
			int bx = center.getX() + dx;
			int bz = center.getZ() + dz;
			if (Math.abs(bx - center.getX()) <= 6 && Math.abs(bz - center.getZ()) <= 6) continue;
			if (!level.hasChunk(bx >> 4, bz >> 4)) continue;

			int topY = Math.min(maxWorldY, level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1);
			if (topY < baseY) continue;

			for (int y = topY; y >= baseY; y--) {
				mut.set(bx, y, bz);
				BlockState state = level.getBlockState(mut);
				if (!isSliceable(level, mut, state)) continue;
				level.setBlock(mut, air, 2);
				blockEdits++;
				if (showcaseBudget > 0 && owner.distanceToSqr(bx + 0.5, y + 0.5, bz + 0.5) <= 58.0 * 58.0) {
					showcaseBudget--;
					spawnDomainSlicedBlock(level, owner, mut.immutable(), state, center, rng);
				}
			}
		}
	}

	private static void spawnDomainSlicedBlock(
		ServerLevel level,
		ServerPlayer owner,
		BlockPos bp,
		BlockState state,
		BlockPos center,
		RandomSource rng
	) {
		SlicedBlockEntity sliced = new SlicedBlockEntity(ModEntityTypes.SLICED_BLOCK, level);
		sliced.setPos(bp.getX() + 0.5, bp.getY() + 0.05, bp.getZ() + 0.5);
		Vec3 cutNormal = new Vec3(rng.nextDouble() - 0.5, (rng.nextDouble() - 0.25) * 0.8, rng.nextDouble() - 0.5).normalize();
		double awayX = bp.getX() - center.getX();
		double awayZ = bp.getZ() - center.getZ();
		double len = Math.max(1.0, Math.sqrt(awayX * awayX + awayZ * awayZ));
		Vec3 drift = new Vec3(
			(awayX / len) * (0.06 + rng.nextDouble() * 0.08) + (rng.nextDouble() - 0.5) * 0.06,
			0.14 + rng.nextDouble() * 0.14,
			(awayZ / len) * (0.06 + rng.nextDouble() * 0.08) + (rng.nextDouble() - 0.5) * 0.06
		);
		sliced.configureDomainSlice(bp, state, owner.getUUID(), cutNormal, (rng.nextFloat() - 0.5f) * 0.35f, drift);
		level.addFreshEntity(sliced);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 5, 0.28, 0.28, 0.28, 0.11);
	}

	private static void applyTenPercentPerSecondDamage(ShrineInstance instance, ServerPlayer owner) {
		ServerLevel level = instance.level;
		BlockPos center = instance.shrineBasePos;
		AABB box = new AABB(
			center.getX() - DOMAIN_RADIUS, center.getY() - 1.0, center.getZ() - DOMAIN_RADIUS,
			center.getX() + DOMAIN_RADIUS, level.getMaxY(), center.getZ() + DOMAIN_RADIUS
		);

		List<LivingEntity> victims = level.getEntitiesOfClass(
			LivingEntity.class, box,
			e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(instance.ownerId)
		);

		for (LivingEntity target : victims) {
			double dx = target.getX() - center.getX();
			double dz = target.getZ() - center.getZ();
			if (dx * dx + dz * dz > (double) DOMAIN_RADIUS * DOMAIN_RADIUS) {
				continue;
			}
			if (target.getY() < center.getY() - 0.5) {
				continue;
			}
			float dmg = Math.max(0.5f, target.getMaxHealth() * 0.10f);
			SukunaSlashManager.applySlashDamage(level, owner, target, dmg);
		}
	}

	private static boolean isSliceable(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		return state.getDestroySpeed(level, pos) >= 0.0f;
	}

	private static MalevolentShrineEntity findShrine(ShrineInstance instance) {
		if (instance.shrineEntityId == null) return null;
		Entity e = instance.level.getEntity(instance.shrineEntityId);
		return e instanceof MalevolentShrineEntity shrine ? shrine : null;
	}

	private static void cleanup(ShrineInstance instance, ServerPlayer owner) {
		MalevolentShrineEntity shrine = findShrine(instance);
		if (shrine != null && !shrine.isRemoved()) {
			shrine.discard();
		}
		AABB shrineBox = new AABB(instance.shrineBasePos).inflate(48.0);
		for (MalevolentShrineEntity leftShrine : instance.level.getEntitiesOfClass(MalevolentShrineEntity.class, shrineBox)) {
			if (instance.ownerId.equals(leftShrine.getOwnerUuid())) {
				leftShrine.discard();
			}
		}
		AABB sliceBox = new AABB(instance.shrineBasePos).inflate(DOMAIN_RADIUS + 16.0);
		for (SlicedBlockEntity sb : instance.level.getEntitiesOfClass(SlicedBlockEntity.class, sliceBox, SlicedBlockEntity::isDomainStyle)) {
			if (instance.ownerId.equals(sb.getOwnerUuid())) {
				sb.discard();
			}
		}
		if (owner != null) {
			broadcastStateToAll(instance, owner, false, false, PHASE_SUKUNA_COLLAPSING);
		}
	}

	private static void broadcastState(
		ShrineInstance instance,
		ServerPlayer owner,
		boolean handSignActive,
		boolean domainActive,
		int phase
	) {
		DomainStatePayload payload = new DomainStatePayload(owner.getId(), handSignActive, domainActive, phase, List.of());
		for (ServerPlayer p : instance.level.players()) {
			if (p == owner || p.position().distanceTo(instance.casterOrigin) <= DOMAIN_RADIUS + 64.0) {
				ServerPlayNetworking.send(p, payload);
			}
		}
	}

	private static void broadcastStateToAll(
		ShrineInstance instance,
		ServerPlayer owner,
		boolean handSignActive,
		boolean domainActive,
		int phase
	) {
		DomainStatePayload payload = new DomainStatePayload(owner.getId(), handSignActive, domainActive, phase, List.of());
		for (ServerPlayer p : instance.level.players()) {
			ServerPlayNetworking.send(p, payload);
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		ShrineInstance instance = ACTIVE_DOMAINS.remove(player.getUUID());
		if (instance != null) {
			cleanup(instance, player);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (ShrineInstance instance : ACTIVE_DOMAINS.values()) {
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			cleanup(instance, owner);
		}
		ACTIVE_DOMAINS.clear();
	}

	public static void clearAll() {
		ACTIVE_DOMAINS.clear();
	}
}
