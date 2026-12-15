package com.jjkcraft.spell;

import com.jjkcraft.entity.MalevolentShrineEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SukunaDomainSlashEntity;
import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MalevolentShrineManager {
	public static final int DOMAIN_RADIUS = SukunaParameters.DOMAIN_RADIUS;
	public static final int CAST_TICKS = SukunaParameters.DOMAIN_CAST_TICKS;
	public static final int OUTRO_TICKS = SukunaParameters.DOMAIN_OUTRO_TICKS;
	public static final int TOTAL_TICKS = CAST_TICKS + SukunaParameters.DOMAIN_RISE_TICKS
		+ SukunaParameters.DOMAIN_ACTIVE_TICKS + OUTRO_TICKS;

	public static final int PHASE_SUKUNA_HAND_SIGN = SukunaParameters.DOMAIN_HAND_SIGN_PHASE;
	public static final int PHASE_SUKUNA_IMPACT = SukunaParameters.DOMAIN_IMPACT_PHASE;
	public static final int PHASE_SUKUNA_COLLAPSING = SukunaParameters.DOMAIN_COLLAPSING_PHASE;

	// Horloge temps réel, indépendante du TPS, comme l'invocation du domaine de Gojo.
	private static final long PRE_SPAWN_NS = 100_000_000L;
	private static final long CAST_DURATION_NS = CAST_TICKS * 50_000_000L;
	/** Durée du cast en secondes (lue côté client par DomainClientState). */
	public static final double CAST_DURATION_SEC = CAST_DURATION_NS / 1_000_000_000.0;
	private static final long RISE_DURATION_NS = SukunaParameters.DOMAIN_RISE_TICKS * 50_000_000L;
	public static final long ACTIVE_DURATION_NS = SukunaParameters.DOMAIN_ACTIVE_TICKS * 50_000_000L;
	private static final long ACTIVE_START_NS = CAST_DURATION_NS + RISE_DURATION_NS;
	private static final long OUTRO_START_NS = ACTIVE_START_NS + ACTIVE_DURATION_NS;
	private static final long TOTAL_DURATION_NS = OUTRO_START_NS + OUTRO_TICKS * 50_000_000L;
	private static final long DAMAGE_INTERVAL_NS = 1_000_000_000L;

	private static final int TILE_SIZE = 8;
	private static final int PROGRESSIVE_TILES_PER_TICK = 160;
	private static final int PROGRESSIVE_EDITS_PER_TICK = 950;
	private static final int FINAL_SWEEP_EDITS_PER_TICK = 9500;
	private static final int NEAR_PLAYER_VISUAL_QUOTA = 32;
	private static final int MAX_CLIENT_CUT_VISUALS_PER_TICK = 48;
	private static final double CLIENT_CUT_VISUAL_RANGE_SQ = 80.0 * 80.0;

	// Tuiles 8x8 couvrant 100% du disque (rayon 200), mélangées uniformément sur toute la zone
	// pour découper toute l'arène simultanément pendant toute la durée du domaine.
	private static final int[] SHUFFLED_TILES;

	static {
		int minTile = Math.floorDiv(-DOMAIN_RADIUS, TILE_SIZE);
		int maxTile = Math.floorDiv(DOMAIN_RADIUS, TILE_SIZE);
		int maxTiles = (maxTile - minTile + 1) * (maxTile - minTile + 1);
		int[] raw = new int[maxTiles];
		int count = 0;
		int rSq = DOMAIN_RADIUS * DOMAIN_RADIUS;
		for (int tx = minTile; tx <= maxTile; tx++) {
			for (int tz = minTile; tz <= maxTile; tz++) {
				int x0 = tx * TILE_SIZE;
				int z0 = tz * TILE_SIZE;
				boolean anyInside = false;
				for (int ox = 0; ox < TILE_SIZE && !anyInside; ox++) {
					int dx = x0 + ox;
					for (int oz = 0; oz < TILE_SIZE; oz++) {
						int dz = z0 + oz;
						if (dx * dx + dz * dz <= rSq) {
							anyInside = true;
							break;
						}
					}
				}
				if (anyInside) {
					raw[count++] = ((tx + 64) & 0xFF) | (((tz + 64) & 0xFF) << 8);
				}
			}
		}
		SHUFFLED_TILES = new int[count];
		System.arraycopy(raw, 0, SHUFFLED_TILES, 0, count);
		Random deterministic = new Random(0x51C3_D0AA_1001L);
		for (int i = count - 1; i > 0; i--) {
			int j = deterministic.nextInt(i + 1);
			int tmp = SHUFFLED_TILES[i];
			SHUFFLED_TILES[i] = SHUFFLED_TILES[j];
			SHUFFLED_TILES[j] = tmp;
		}
	}

	private static final Map<UUID, ShrineInstance> ACTIVE_DOMAINS = new ConcurrentHashMap<>();

	private static final class ShrineInstance {
		final UUID ownerId;
		// Domaine lance par la commande de test : aucun joueur proprietaire
		boolean ownerless = false;
		final ServerLevel level;
		final Vec3 casterOrigin;
		final float facingYaw;
		final BlockPos shrineBasePos;
		final long startNanos;
		UUID shrineEntityId;
		boolean preSpawned = false;
		boolean impactStarted = false;
		boolean domainActiveStarted = false;
		boolean collapsingStarted = false;
		int progressiveCursor = 0;
		int finalSweepCursor = 0;
		long lastDamageNs = ACTIVE_START_NS - DAMAGE_INTERVAL_NS;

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

	/**
	 * Commande de test : declenche l'Autel Demoniaque sans lanceur. Le joueur dans la zone est donc une victime
	 * (il subit aussi les degats du domaine : passe en creatif pour juste regarder).
	 */
	public static boolean activateOwnerless(ServerLevel level, Vec3 at, float yaw) {
		float yawRad = yaw * ((float) Math.PI / 180.0f);
		Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
		Vec3 behindPos = at.subtract(forward.scale(11.0));
		BlockPos shrinePos = BlockPos.containing(behindPos.x, at.y, behindPos.z);
		for (ShrineInstance other : ACTIVE_DOMAINS.values()) {
			if (other.level == level && other.ownerless) {
				return false;
			}
		}
		UUID fakeOwner = UUID.randomUUID();
		ShrineInstance instance = new ShrineInstance(fakeOwner, level, at, yaw, shrinePos, System.nanoTime());
		instance.ownerless = true;
		ACTIVE_DOMAINS.put(fakeOwner, instance);
		broadcastState(instance, null, true, false, PHASE_SUKUNA_HAND_SIGN);
		level.playSound(null, at.x, at.y, at.z, ModSounds.DOMAIN_HAND_SIGN, SoundSource.PLAYERS, 1.0f, 1.0f);
		return true;
	}

	/** Arrete les domaines de Sukuna lances par la commande de test. Renvoie le nombre arrete. */
	public static int stopOwnerless() {
		int count = 0;
		Iterator<Map.Entry<UUID, ShrineInstance>> it = ACTIVE_DOMAINS.entrySet().iterator();
		while (it.hasNext()) {
			ShrineInstance instance = it.next().getValue();
			if (instance.ownerless) {
				cleanup(instance, null);
				it.remove();
				count++;
			}
		}
		return count;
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
		long[] cooldowns = cooldownMap.computeIfAbsent(ownerId, ignored -> new long[11]);
		cooldowns[CombatSpell.SUKUNA_DOMAIN.slotIndex()] = nowTick + CombatSpell.SUKUNA_DOMAIN.cooldownTicks(true);

		broadcastState(instance, player, true, false, PHASE_SUKUNA_HAND_SIGN);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.DOMAIN_HAND_SIGN, SoundSource.PLAYERS, 1.0f, 1.0f);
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
			ServerPlayer owner = instance.ownerless ? null : server.getPlayerList().getPlayer(instance.ownerId);
			if (!instance.ownerless && (owner == null || owner.level() != instance.level || !owner.isAlive())) {
				cleanup(instance, owner);
				it.remove();
				continue;
			}

			long elapsedNs = nowNanos - instance.startNanos;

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
					instance.level.playSound(null, instance.shrineBasePos, ModSounds.DOMAIN_COLLAPSE, SoundSource.PLAYERS, 1.0f, 0.9f);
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
					instance.level.playSound(null, instance.shrineBasePos, ModSounds.DOMAIN_WARP, SoundSource.PLAYERS, 1.0f, 1.0f);
					if (!instance.preSpawned) {
						instance.preSpawned = true;
						spawnShrineEntity(instance, owner);
					}
				}

				MalevolentShrineEntity shrine = findShrine(instance);
				if (shrine != null) {
					float rise = Mth.clamp((elapsedNs - CAST_DURATION_NS) / (float) RISE_DURATION_NS, 0.0f, 1.0f);
					float eased = 1.0f - (float) Math.pow(1.0f - rise, 3.0);
					shrine.setRiseProgress(Math.max(0.05f, eased));
					shrine.setPhase(rise < 1.0f ? MalevolentShrineEntity.PHASE_EMERGING : MalevolentShrineEntity.PHASE_ACTIVE);
				}

				if (elapsedNs >= ACTIVE_START_NS && !instance.domainActiveStarted) {
					instance.domainActiveStarted = true;
					broadcastState(instance, owner, false, true, PHASE_SUKUNA_IMPACT);
					instance.level.playSound(null, instance.shrineBasePos, ModSounds.DOMAIN_IMPACT, SoundSource.PLAYERS, 1.25f, 0.85f);
				}

				if (instance.domainActiveStarted) {
					spawnAirSlashes(instance);
				}

				if (instance.domainActiveStarted && elapsedNs - instance.lastDamageNs >= DAMAGE_INTERVAL_NS) {
					instance.lastDamageNs += DAMAGE_INTERVAL_NS;
					if (elapsedNs - instance.lastDamageNs >= DAMAGE_INTERVAL_NS) {
						instance.lastDamageNs = elapsedNs;
					}
					applyDomainDamage(instance);
				}
			}
		}
	}

	private static void spawnShrineEntity(ShrineInstance instance, ServerPlayer owner) {
		MalevolentShrineEntity shrine = new MalevolentShrineEntity(ModEntityTypes.MALEVOLENT_SHRINE, instance.level);
		shrine.setPos(instance.shrineBasePos.getX() + 0.5, instance.shrineBasePos.getY(), instance.shrineBasePos.getZ() + 0.5);
		if (owner != null) {
			shrine.initShrine(owner, instance.facingYaw);
		} else {
			shrine.initShrineOwnerless(instance.ownerId, instance.facingYaw);
		}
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

	/**
	 * Fait apparaître de véritables entités SukunaDomainSlashEntity partout dans les airs
	 * (autour des joueurs + dans le ciel à 360°) pour couper l'air même loin ou dos au Sanctuaire.
	 */
	private static void spawnAirSlashes(ShrineInstance instance) {
		ServerLevel level = instance.level;
		RandomSource rng = level.getRandom();
		BlockPos center = instance.shrineBasePos;
		int cx = center.getX();
		int baseY = center.getY();
		int cz = center.getZ();
		List<ServerPlayer> viewers = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.position().distanceToSqr(cx + 0.5, baseY, cz + 0.5) <= (DOMAIN_RADIUS + 80.0) * (DOMAIN_RADIUS + 80.0)) {
				viewers.add(p);
			}
		}
		if (viewers.isEmpty()) {
			return;
		}

		// Proches : 3 par tick (inchangé). Lointains : beaucoup plus, pour que le domaine paraisse immense.
		int nearCount = 3;
		int farCount = 8;
		int totalPerTick = nearCount + farCount;
		for (int i = 0; i < totalPerTick; i++) {
			double sx, sy, sz;
			float length;
			if (i < nearCount) {
				ServerPlayer viewer = viewers.get(i % viewers.size());
				double ang = rng.nextDouble() * (Math.PI * 2.0);
				double rad = 4.0 + Math.sqrt(rng.nextDouble()) * 44.0;
				sx = viewer.getX() + Math.cos(ang) * rad;
				sz = viewer.getZ() + Math.sin(ang) * rad;
				double dx = sx - cx;
				double dz = sz - cz;
				double dSq = dx * dx + dz * dz;
				if (dSq > (DOMAIN_RADIUS - 4.0) * (DOMAIN_RADIUS - 4.0)) {
					double inv = (DOMAIN_RADIUS - 4.0) / Math.sqrt(dSq);
					sx = cx + dx * inv;
					sz = cz + dz * inv;
				}
				sy = viewer.getY() - 8.0 + rng.nextDouble() * 40.0;
				// Très longs : on voit une droite entière de réalité se faire trancher
				length = 55.0f + rng.nextFloat() * 70.0f;
			} else {
				// Lointains : 55 à 135 blocs autour du joueur (le jeu n'envoie pas plus loin que ~144 blocs)
				ServerPlayer viewer = viewers.get(i % viewers.size());
				double ang = rng.nextDouble() * (Math.PI * 2.0);
				double rad = 55.0 + Math.sqrt(rng.nextDouble()) * 80.0;
				sx = viewer.getX() + Math.cos(ang) * rad;
				sz = viewer.getZ() + Math.sin(ang) * rad;
				double dx = sx - cx;
				double dz = sz - cz;
				double dSq = dx * dx + dz * dz;
				if (dSq > (DOMAIN_RADIUS - 4.0) * (DOMAIN_RADIUS - 4.0)) {
					double inv = (DOMAIN_RADIUS - 4.0) / Math.sqrt(dSq);
					sx = cx + dx * inv;
					sz = cz + dz * inv;
				}
				sy = viewer.getY() - 10.0 + rng.nextDouble() * 80.0;
				length = 130.0f + rng.nextFloat() * 110.0f;
			}
			float yawDeg = rng.nextFloat() * 360.0f;
			float pitchDeg = (rng.nextFloat() - 0.5f) * 165.0f;
			float rollRad = rng.nextFloat() * (float) (Math.PI * 2.0);
			int styleRoll = rng.nextInt(100);
			int style = styleRoll < 45 ? 0 : (styleRoll < 70 ? 1 : (styleRoll < 85 ? 2 : 3));
			SukunaDomainSlashEntity slash = new SukunaDomainSlashEntity(ModEntityTypes.SUKUNA_DOMAIN_SLASH, level);
			slash.setPos(sx, sy, sz);
			slash.configure(instance.ownerId, yawDeg, pitchDeg, rollRad, length, style);
			level.addFreshEntity(slash);
		}
	}

	/**
	 * Découpe simultanément TOUTE l'arène de 200 blocs du début à la fin du domaine :
	 * - Phase 1 (0..82% du temps, ~29s) : grignotage progressif simultané sur l'ensemble des tuiles 8x8 mélangées,
	 *   en animant un maximum de blocs proches des joueurs pour un rendu fluide et spectaculaire.
	 * - Phase 2 (82..100% du temps, ~6.4s) : balayage final exhaustif garantissant que 100% des cibles
	 *   (tout >= baseY, et tout le non-naturel < baseY) soient détruites à la fin du domaine.
	 */
	private static void sliceWholeZonePaced(ShrineInstance instance, double progress) {
		ServerLevel level = instance.level;
		RandomSource rng = level.getRandom();
		BlockPos center = instance.shrineBasePos;
		int cx = center.getX();
		int baseY = center.getY();
		int cz = center.getZ();
		int minWorldY = level.getMinY();
		int maxWorldY = level.getMaxY() - 1;
		int minBelowY = Math.max(minWorldY, baseY - DOMAIN_RADIUS);
		int rSq = DOMAIN_RADIUS * DOMAIN_RADIUS;

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();

		List<ServerPlayer> nearbyPlayers = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.position().distanceToSqr(cx + 0.5, baseY, cz + 0.5) <= (DOMAIN_RADIUS + 96.0) * (DOMAIN_RADIUS + 96.0)) {
				nearbyPlayers.add(p);
			}
		}

		List<Integer> cutOffsets = new ArrayList<>(MAX_CLIENT_CUT_VISUALS_PER_TICK);
		List<Integer> cutStateIds = new ArrayList<>(MAX_CLIENT_CUT_VISUALS_PER_TICK);
		int blockEdits = 0;

		// Passe 1 : Garantir des coupes visibles en continu juste autour des joueurs (évite que les collines lointaines consomment tout le budget)
		if (!nearbyPlayers.isEmpty()) {
			int pCount = nearbyPlayers.size();
			int attempts = 96;
			for (int a = 0; a < attempts && cutOffsets.size() < NEAR_PLAYER_VISUAL_QUOTA; a++) {
				ServerPlayer viewer = nearbyPlayers.get(a % pCount);
				double ang = rng.nextDouble() * (Math.PI * 2.0);
				double rad = 3.0 + Math.sqrt(rng.nextDouble()) * 44.0;
				int bx = Mth.floor(viewer.getX() + Math.cos(ang) * rad);
				int bz = Mth.floor(viewer.getZ() + Math.sin(ang) * rad);
				int dx = bx - cx;
				int dz = bz - cz;
				if (dx * dx + dz * dz > rSq || (Math.abs(dx) <= 6 && Math.abs(dz) <= 6)) {
					continue;
				}
				if (!level.hasChunk(bx >> 4, bz >> 4)) {
					continue;
				}
				LevelChunk chunk = level.getChunk(bx >> 4, bz >> 4);
				int topY = Math.min(maxWorldY, level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1);
				if (topY < minBelowY) {
					continue;
				}
				int colVisuals = 0;
				if (topY >= baseY) {
					for (int y = topY; y >= baseY && colVisuals < 4 && cutOffsets.size() < NEAR_PLAYER_VISUAL_QUOTA; y--) {
						mut.set(bx, y, bz);
						BlockState state = chunk.getBlockState(mut);
						if (!isSliceable(level, mut, state)) {
							continue;
						}
						level.setBlock(mut, air, 2);
						blockEdits++;
						int dy = y - baseY;
						if (dy >= -256 && dy <= 511) {
							cutOffsets.add(DomainBlockCutPayload.packOffset(dx, dy, dz));
							cutStateIds.add(DomainBlockCutPayload.encodeState(state));
							colVisuals++;
						}
					}
				}
				int belowStart = Math.min(topY, baseY - 1);
				if (colVisuals == 0 && belowStart >= minBelowY) {
					LevelChunkSection[] sections = chunk.getSections();
					int topSec = level.getSectionIndex(belowStart);
					int botSec = level.getSectionIndex(minBelowY);
					for (int sIdx = topSec; sIdx >= botSec && colVisuals < 3 && cutOffsets.size() < NEAR_PLAYER_VISUAL_QUOTA; sIdx--) {
						if (sIdx < 0 || sIdx >= sections.length) continue;
						LevelChunkSection section = sections[sIdx];
						if (section == null || section.hasOnlyAir() || !section.maybeHas(MalevolentShrineManager::isBelowSliceCandidate)) {
							continue;
						}
						int secMinY = minWorldY + (sIdx << 4);
						int yHi = Math.min(belowStart, secMinY + 15);
						int yLo = Math.max(minBelowY, secMinY);
						for (int y = yHi; y >= yLo; y--) {
							mut.set(bx, y, bz);
							BlockState state = chunk.getBlockState(mut);
							if (isNaturalTerrain(state) || !isSliceable(level, mut, state)) {
								continue;
							}
							level.setBlock(mut, air, 2);
							blockEdits++;
							int dy = y - baseY;
							if (dy >= -256 && dy <= 511) {
								cutOffsets.add(DomainBlockCutPayload.packOffset(dx, dy, dz));
								cutStateIds.add(DomainBlockCutPayload.encodeState(state));
								colVisuals++;
							}
						}
					}
				}
			}
		}

		// Passe 2 : Découpe simultanée sur toute la zone (200 blocs) rythmée sur la durée totale du domaine
		boolean finalSweep = progress >= 0.82;
		int totalTiles = SHUFFLED_TILES.length;
		int maxEdits = finalSweep ? FINAL_SWEEP_EDITS_PER_TICK : PROGRESSIVE_EDITS_PER_TICK;
		int perColBudget = finalSweep ? Integer.MAX_VALUE : 2;
		int perTileMaxCols = finalSweep ? 64 : 16;

		int targetFinalCursor = totalTiles;
		if (finalSweep) {
			double finalFrac = Mth.clamp((progress - 0.82) / 0.16, 0.0, 1.0);
			targetFinalCursor = (int) Math.ceil(finalFrac * totalTiles);
		}

		int tileVisits = 0;

		while (blockEdits < maxEdits) {
			int packedTile;
			if (finalSweep) {
				if (instance.finalSweepCursor >= targetFinalCursor || instance.finalSweepCursor >= totalTiles) {
					break;
				}
				packedTile = SHUFFLED_TILES[instance.finalSweepCursor];
			} else {
				if (tileVisits >= PROGRESSIVE_TILES_PER_TICK) {
					break;
				}
				if (instance.progressiveCursor >= totalTiles) {
					instance.progressiveCursor = 0;
				}
				packedTile = SHUFFLED_TILES[instance.progressiveCursor++];
				tileVisits++;
			}

			int tx = (packedTile & 0xFF) - 64;
			int tz = ((packedTile >>> 8) & 0xFF) - 64;
			int startDx = tx * TILE_SIZE;
			int startDz = tz * TILE_SIZE;

			LevelChunk cachedChunk = null;
			int cachedChunkX = Integer.MIN_VALUE;
			int cachedChunkZ = Integer.MIN_VALUE;

			int colsTouchedInTile = 0;
			int startColOffset = finalSweep ? 0 : rng.nextInt(64);
			boolean hitEditLimitInTile = false;

			for (int cIdx = 0; cIdx < 64; cIdx++) {
				if (blockEdits >= maxEdits) {
					hitEditLimitInTile = true;
					break;
				}
				if (!finalSweep && colsTouchedInTile >= perTileMaxCols) {
					break;
				}

				int cell = (startColOffset + cIdx) & 63;
				int ox = cell & 7;
				int oz = (cell >>> 3) & 7;
				int dx = startDx + ox;
				int dz = startDz + oz;
				if (dx * dx + dz * dz > rSq) {
					continue;
				}
				if (Math.abs(dx) <= 6 && Math.abs(dz) <= 6) {
					continue;
				}

				int bx = cx + dx;
				int bz = cz + dz;
				int chunkX = bx >> 4;
				int chunkZ = bz >> 4;
				if (chunkX != cachedChunkX || chunkZ != cachedChunkZ) {
					if (!level.hasChunk(chunkX, chunkZ)) {
						cachedChunk = null;
						cachedChunkX = chunkX;
						cachedChunkZ = chunkZ;
						continue;
					}
					cachedChunk = level.getChunk(chunkX, chunkZ);
					cachedChunkX = chunkX;
					cachedChunkZ = chunkZ;
				} else if (cachedChunk == null) {
					continue;
				}

				int topY = Math.min(maxWorldY, level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1);
				if (topY < minBelowY) {
					continue;
				}

				int colCuts = 0;
				boolean queuedVisualInCol = false;

				// 1) Au-dessus et égal à baseY : TOUT est détruit
				if (topY >= baseY) {
					for (int y = topY; y >= baseY && colCuts < perColBudget && blockEdits < maxEdits; y--) {
						mut.set(bx, y, bz);
						BlockState state = cachedChunk.getBlockState(mut);
						if (!isSliceable(level, mut, state)) {
							continue;
						}
						level.setBlock(mut, air, 2);
						blockEdits++;
						colCuts++;
						if (!queuedVisualInCol && cutOffsets.size() < MAX_CLIENT_CUT_VISUALS_PER_TICK
							&& isNearAnyPlayer(nearbyPlayers, bx + 0.5, y + 0.5, bz + 0.5)) {
							int dy = y - baseY;
							if (dy >= -256 && dy <= 511) {
								cutOffsets.add(DomainBlockCutPayload.packOffset(dx, dy, dz));
								cutStateIds.add(DomainBlockCutPayload.encodeState(state));
								queuedVisualInCol = true;
							}
						}
					}
				}

				// 2) En dessous de baseY : uniquement les blocs NON naturels (bois, planches, feuillage, structures...)
				int belowStart = Math.min(topY, baseY - 1);
				if (belowStart >= minBelowY && colCuts < perColBudget && blockEdits < maxEdits) {
					LevelChunkSection[] sections = cachedChunk.getSections();
					int topSec = level.getSectionIndex(belowStart);
					int botSec = level.getSectionIndex(minBelowY);
					for (int sIdx = topSec; sIdx >= botSec && colCuts < perColBudget && blockEdits < maxEdits; sIdx--) {
						if (sIdx < 0 || sIdx >= sections.length) {
							continue;
						}
						LevelChunkSection section = sections[sIdx];
						if (section == null || section.hasOnlyAir() || !section.maybeHas(MalevolentShrineManager::isBelowSliceCandidate)) {
							continue;
						}
						int secMinY = minWorldY + (sIdx << 4);
						int yHi = Math.min(belowStart, secMinY + 15);
						int yLo = Math.max(minBelowY, secMinY);
						for (int y = yHi; y >= yLo && colCuts < perColBudget && blockEdits < maxEdits; y--) {
							mut.set(bx, y, bz);
							BlockState state = cachedChunk.getBlockState(mut);
							if (isNaturalTerrain(state) || !isSliceable(level, mut, state)) {
								continue;
							}
							level.setBlock(mut, air, 2);
							blockEdits++;
							colCuts++;
							if (!queuedVisualInCol && cutOffsets.size() < MAX_CLIENT_CUT_VISUALS_PER_TICK
								&& isNearAnyPlayer(nearbyPlayers, bx + 0.5, y + 0.5, bz + 0.5)) {
								int dy = y - baseY;
								if (dy >= -256 && dy <= 511) {
									cutOffsets.add(DomainBlockCutPayload.packOffset(dx, dy, dz));
									cutStateIds.add(DomainBlockCutPayload.encodeState(state));
									queuedVisualInCol = true;
								}
							}
						}
					}
				}

				if (colCuts > 0) {
					colsTouchedInTile++;
				}
			}

			if (finalSweep && !hitEditLimitInTile) {
				instance.finalSweepCursor++;
			}
		}

		if (!cutOffsets.isEmpty() && !nearbyPlayers.isEmpty()) {
			DomainBlockCutPayload cutPayload = new DomainBlockCutPayload(cx, baseY, cz, cutOffsets, cutStateIds);
			for (ServerPlayer p : nearbyPlayers) {
				ServerPlayNetworking.send(p, cutPayload);
			}
		}
	}

	private static boolean isNearAnyPlayer(List<ServerPlayer> players, double x, double y, double z) {
		for (int i = 0; i < players.size(); i++) {
			if (players.get(i).distanceToSqr(x, y, z) <= CLIENT_CUT_VISUAL_RANGE_SQ) {
				return true;
			}
		}
		return false;
	}

	private static void applyDomainDamage(ShrineInstance instance) {
		ServerLevel level = instance.level;
		BlockPos center = instance.shrineBasePos;
		int minY = Math.max(level.getMinY(), center.getY() - DOMAIN_RADIUS);
		AABB box = new AABB(
			center.getX() - DOMAIN_RADIUS, minY, center.getZ() - DOMAIN_RADIUS,
			center.getX() + DOMAIN_RADIUS, level.getMaxY(), center.getZ() + DOMAIN_RADIUS
		);
		List<LivingEntity> victims = level.getEntitiesOfClass(
			LivingEntity.class, box,
			e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(instance.ownerId)
		);
		double rSq = (double) DOMAIN_RADIUS * DOMAIN_RADIUS;
		for (LivingEntity target : victims) {
			double dx = target.getX() - center.getX();
			double dz = target.getZ() - center.getZ();
			if (dx * dx + dz * dz > rSq) {
				continue;
			}
			if (target.getY() < center.getY() - DOMAIN_RADIUS) {
				continue;
			}
			float damage = target.getMaxHealth() * SukunaParameters.DOMAIN_DAMAGE_MAX_HEALTH_FRACTION;
			float expectedHealth = Math.max(0.0f, target.getHealth() - damage);
			((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
			target.hurtServer(level, level.damageSources().magic(), damage);
			if (target.getHealth() > expectedHealth) {
				target.setHealth(expectedHealth);
			}
		}
	}

	private static boolean isBelowSliceCandidate(BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.BEDROCK) || state.is(Blocks.BARRIER) || state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		return !isNaturalTerrain(state);
	}

	/**
	 * Terrain naturel préservé en dessous de baseY (terre, herbe, roche, pierre, sable, gravier, minerais...).
	 * Tout le reste (bois, bûches, planches, feuilles, maisons, pavés, briques, verre, etc.) est tranché.
	 */
	public static boolean isNaturalTerrain(BlockState state) {
		if (state.is(BlockTags.DIRT) && !state.is(Blocks.MUDDY_MANGROVE_ROOTS)) {
			return true;
		}
		if (state.is(BlockTags.BASE_STONE_OVERWORLD)
			|| state.is(BlockTags.BASE_STONE_NETHER)
			|| state.is(BlockTags.SAND)
			|| state.is(BlockTags.TERRACOTTA)
			|| state.is(BlockTags.IRON_ORES)
			|| state.is(BlockTags.COPPER_ORES)
			|| state.is(BlockTags.GOLD_ORES)) {
			return true;
		}
		return state.is(Blocks.GRAVEL)
			|| state.is(Blocks.SUSPICIOUS_GRAVEL)
			|| state.is(Blocks.CLAY)
			|| state.is(Blocks.DIRT_PATH)
			|| state.is(Blocks.PACKED_MUD)
			|| state.is(Blocks.SANDSTONE)
			|| state.is(Blocks.RED_SANDSTONE)
			|| state.is(Blocks.SMOOTH_BASALT)
			|| state.is(Blocks.CALCITE)
			|| state.is(Blocks.DRIPSTONE_BLOCK)
			|| state.is(Blocks.POINTED_DRIPSTONE)
			|| state.is(Blocks.SNOW)
			|| state.is(Blocks.SNOW_BLOCK)
			|| state.is(Blocks.POWDER_SNOW)
			|| state.is(Blocks.ICE)
			|| state.is(Blocks.PACKED_ICE)
			|| state.is(Blocks.BLUE_ICE)
			|| state.is(Blocks.END_STONE)
			|| state.is(Blocks.SOUL_SAND)
			|| state.is(Blocks.SOUL_SOIL)
			|| state.is(Blocks.CRIMSON_NYLIUM)
			|| state.is(Blocks.WARPED_NYLIUM)
			|| state.is(Blocks.MAGMA_BLOCK)
			|| state.is(Blocks.COAL_ORE)
			|| state.is(Blocks.DEEPSLATE_COAL_ORE)
			|| state.is(Blocks.REDSTONE_ORE)
			|| state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
			|| state.is(Blocks.EMERALD_ORE)
			|| state.is(Blocks.DEEPSLATE_EMERALD_ORE)
			|| state.is(Blocks.LAPIS_ORE)
			|| state.is(Blocks.DEEPSLATE_LAPIS_ORE)
			|| state.is(Blocks.DIAMOND_ORE)
			|| state.is(Blocks.DEEPSLATE_DIAMOND_ORE)
			|| state.is(Blocks.NETHER_QUARTZ_ORE)
			|| state.is(Blocks.NETHER_GOLD_ORE)
			|| state.is(Blocks.ANCIENT_DEBRIS)
			|| state.is(Blocks.INFESTED_STONE)
			|| state.is(Blocks.INFESTED_DEEPSLATE)
			|| state.is(Blocks.SCULK)
			|| state.is(Blocks.MOSS_CARPET);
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
		AABB slashBox = new AABB(instance.shrineBasePos).inflate(DOMAIN_RADIUS + 24.0);
		for (SukunaDomainSlashEntity leftSlash : instance.level.getEntitiesOfClass(SukunaDomainSlashEntity.class, slashBox)) {
			if (instance.ownerId.equals(leftSlash.getOwnerUuid())) {
				leftSlash.discard();
			}
		}
		if (owner != null || instance.ownerless) {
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
		DomainStatePayload payload = new DomainStatePayload(owner != null ? owner.getId() : -1, handSignActive, domainActive, phase, List.of());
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
		DomainStatePayload payload = new DomainStatePayload(owner != null ? owner.getId() : -1, handSignActive, domainActive, phase, List.of());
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
