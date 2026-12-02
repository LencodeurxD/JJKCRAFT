package com.jjkcraft.spell;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sort 7 — Extension du Territoire : Sphère de l'Espace Infini (Muryōkūsho).
 *
 * 1. HAND_SIGN (0..60 ticks = 3.0s)      : mudra Taishakuten (sans orbe bleue).
 * 2. WARP_TRANSITION (60..160 = 5.0s)    : néant noir absolu avec lignes mauves & rouges en ligne droite.
 * 3. IMPACT (160..170 = 0.5s)            : impact frame + aplatissement complet du relief + sphère étanche.
 * 4. ACTIVE (170..410 = 12.0s)           : ciel bleu foncé, nébuleuses, étoiles, trou noir géant, paralysie à 0 dégât.
 * 5. COLLAPSING (410..440 = 1.5s)        : fissuration blanche et restauration garantie de tous les blocs.
 */
public final class DomainExpansionManager {
	public static final int DOMAIN_RADIUS = 20;
	public static final int HAND_SIGN_END = 60;          // 3.0s (20 TPS)
	public static final int WARP_TRANSITION_END = 160;   // 5.0s de transition hyper-vitesse
	public static final int IMPACT_END = 170;            // 0.5s d'ouverture
	public static final int ACTIVE_END = 410;            // 12.0s de domaine actif
	public static final int COLLAPSE_END = 440;          // 1.5s de dissolution

	private static final Map<UUID, DomainInstance> ACTIVE_DOMAINS = new ConcurrentHashMap<>();
	private static final Map<UUID, StasisTarget> STASIS_TRACKED = new HashMap<>();

	private static final class DomainInstance {
		final UUID ownerId;
		final ServerLevel level;
		final BlockPos centerPos;
		final Vec3 centerVec;
		final UUID entityUuid;
		int ageTicks = 0;
		boolean terrainAndShellBuilt = false;

		final Map<BlockPos, BlockState> savedOriginalBlocks = new LinkedHashMap<>();
		final List<BlockPos> shellOrder = new ArrayList<>();
		final Set<UUID> capturedEntities = new HashSet<>();
		final Map<UUID, Boolean> originalMobNoAi = new HashMap<>();
		final Set<UUID> suspendedProjectiles = new HashSet<>();

		boolean impactInvertSent = false;
		boolean impactEyeSent = false;
		boolean impactBurstSent = false;

		DomainInstance(UUID ownerId, ServerLevel level, BlockPos centerPos, UUID entityUuid) {
			this.ownerId = ownerId;
			this.level = level;
			this.centerPos = centerPos;
			this.centerVec = Vec3.atCenterOf(centerPos);
			this.entityUuid = entityUuid;
		}
	}

	private record StasisTarget(Entity entity, Vec3 lockedPos, float lockedYaw, float lockedPitch) {}

	private DomainExpansionManager() {}

	public static boolean isOwnerInActiveDomain(UUID playerId) {
		DomainInstance instance = ACTIVE_DOMAINS.get(playerId);
		return instance != null && instance.ageTicks >= WARP_TRANSITION_END && instance.ageTicks < ACTIVE_END;
	}

	public static boolean tryActivate(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID ownerId = player.getUUID();
		if (ACTIVE_DOMAINS.containsKey(ownerId)) {
			DomainInstance existing = ACTIVE_DOMAINS.get(ownerId);
			if (existing.ageTicks >= IMPACT_END && existing.ageTicks < ACTIVE_END) {
				existing.ageTicks = ACTIVE_END;
				return true;
			}
			return false;
		}

		ServerLevel level = player.level();
		BlockPos center = player.blockPosition();
		Vec3 centerVec = Vec3.atCenterOf(center);

		for (DomainInstance other : ACTIVE_DOMAINS.values()) {
			if (other.level == level) {
				double minDist = (DOMAIN_RADIUS * 2.0) + 4.0;
				if (other.centerVec.distanceTo(centerVec) < minDist) {
					player.sendOverlayMessage(Component.translatable("hud.jjkcraft.domain_conflict"));
					return false;
				}
			}
		}

		DomainExpansionEntity domainEntity = new DomainExpansionEntity(ModEntityTypes.DOMAIN_EXPANSION, level);
		domainEntity.setPos(centerVec.x, centerVec.y, centerVec.z);
		domainEntity.initDomain(player, DOMAIN_RADIUS, player.getYRot());
		if (!level.addFreshEntity(domainEntity)) {
			return false;
		}

		DomainInstance instance = new DomainInstance(ownerId, level, center, domainEntity.getUUID());
		precomputeShellPositions(instance);
		ACTIVE_DOMAINS.put(ownerId, instance);

		long nowTick = level.getGameTime();
		long[] cooldowns = cooldownMap.computeIfAbsent(ownerId, ignored -> new long[9]);
		cooldowns[CombatSpell.DOMAIN_EXPANSION.slotIndex()] = nowTick + CombatSpell.DOMAIN_EXPANSION.cooldownTicks(true);

		broadcastState(instance, player, true, false, DomainExpansionEntity.PHASE_HAND_SIGN, List.of());
		level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.DOMAIN_HAND_SIGN, SoundSource.PLAYERS, 2.5f, 1.0f);
		return true;
	}

	/** START_SERVER_TICK : fige toutes les entités ennemies avant leur tick physique. */
	public static void beginTick(MinecraftServer server) {
		STASIS_TRACKED.clear();
		if (ACTIVE_DOMAINS.isEmpty()) {
			return;
		}
		for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
			if (instance.ageTicks < WARP_TRANSITION_END || instance.ageTicks >= ACTIVE_END) {
				continue;
			}
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			if (owner == null) {
				continue;
			}
			AABB box = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS);
			List<Entity> nearby = instance.level.getEntities(owner, box, e -> canFreeze(e, owner, instance));
			for (Entity target : nearby) {
				if (target.position().distanceTo(instance.centerVec) > DOMAIN_RADIUS - 1.5) {
					continue;
				}
				if (isTouchingOwner(target, owner)) {
					releaseEntityStasis(instance, target);
					continue;
				}
				instance.capturedEntities.add(target.getUUID());
				if (target instanceof Mob mob && !instance.originalMobNoAi.containsKey(mob.getUUID())) {
					instance.originalMobNoAi.put(mob.getUUID(), mob.isNoAi());
					mob.setNoAi(true);
				}
				if (target instanceof Projectile && !target.isNoGravity()) {
					target.setNoGravity(true);
					instance.suspendedProjectiles.add(target.getUUID());
				}
				STASIS_TRACKED.put(
					target.getUUID(),
					new StasisTarget(target, target.position(), target.getYRot(), target.getXRot())
				);
			}
		}
	}

	/** END_SERVER_TICK : pilote la machine à états, l'aplatissement du relief et la stase. */
	public static void endTick(MinecraftServer server) {
		for (StasisTarget stasis : STASIS_TRACKED.values()) {
			Entity e = stasis.entity();
			if (e.isRemoved() || !e.isAlive()) {
				continue;
			}
			e.resetFallDistance();
			e.setDeltaMovement(Vec3.ZERO);
			if (e instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
				sp.teleportTo(stasis.lockedPos().x, stasis.lockedPos().y, stasis.lockedPos().z);
			} else {
				e.setPos(stasis.lockedPos().x, stasis.lockedPos().y, stasis.lockedPos().z);
				e.setYRot(stasis.lockedYaw());
				e.setXRot(stasis.lockedPitch());
			}
		}
		STASIS_TRACKED.clear();

		if (ACTIVE_DOMAINS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, DomainInstance>> it = ACTIVE_DOMAINS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, DomainInstance> entry = it.next();
			DomainInstance instance = entry.getValue();
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != instance.level) {
				cleanupInstance(instance, null);
				it.remove();
				continue;
			}

			instance.ageTicks++;
			int t = instance.ageTicks;
			DomainExpansionEntity visual = findEntity(instance);

			if (t <= HAND_SIGN_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_HAND_SIGN, t);
			} else if (t <= WARP_TRANSITION_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_WARP_TRANSITION, t - HAND_SIGN_END);
				if (t == HAND_SIGN_END + 1) {
					broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_WARP_TRANSITION, List.of());
					playAtCenter(instance, ModSounds.DOMAIN_WARP, 3.0f);
				}
			} else if (t <= IMPACT_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_IMPACT, t - WARP_TRANSITION_END);
				if (!instance.terrainAndShellBuilt) {
					flattenInteriorAndSealShell(instance);
					instance.terrainAndShellBuilt = true;
				}
				triggerDomainImpactFrames(instance, t - WARP_TRANSITION_END);
				if (t == WARP_TRANSITION_END + 1) {
					broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_IMPACT, collectCapturedIds(instance));
					playAtCenter(instance, ModSounds.DOMAIN_IMPACT, 4.0f);
				}
			} else if (t <= ACTIVE_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_ACTIVE, t - IMPACT_END);
				owner.resetFallDistance();
				// Nappe cosmique : rejouée toutes les 3,5 s (la boucle dure 4 s, les bords se fondent)
				if ((t - IMPACT_END) % 70 == 1) {
					playAtCenter(instance, ModSounds.DOMAIN_AMBIENT, 2.2f);
				}
				if (t % 5 == 0 || t == IMPACT_END + 1) {
					broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_ACTIVE, collectCapturedIds(instance));
				}
			} else if (t <= COLLAPSE_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_COLLAPSING, t - ACTIVE_END);
				if (t == ACTIVE_END + 1) {
					releaseAllStasis(instance);
					broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_COLLAPSING, List.of());
					playAtCenter(instance, ModSounds.DOMAIN_COLLAPSE, 3.0f);
				}
			} else {
				cleanupInstance(instance, owner);
				it.remove();
			}
		}
	}

	/**
	 * Aplatit tout l'intérieur du domaine ET ferme la sphère de manière 100 % étanche :
	 * 1. Efface toute montagne/colline au-dessus de floorY et pose un sol plat en obsidienne sur tout le disque (rayon DOMAIN_RADIUS).
	 * 2. Pose une coque sphérique 6-connexe d'épaisseur 2.0 blocs (r - 1.15 .. r + 0.85) sans aucun trou diagonal.
	 * 3. Sauvegarde l'état d'origine unique via putIfAbsent pour garantir une restauration intégrale.
	 */
	private static void flattenInteriorAndSealShell(DomainInstance instance) {
		int r = DOMAIN_RADIUS;
		int cx = instance.centerPos.getX();
		int floorY = instance.centerPos.getY() - 1;
		int cz = instance.centerPos.getZ();
		int maxY = Math.min(instance.level.getMaxY() - 1, instance.centerPos.getY() + r);

		BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();

		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > r * r) {
					continue;
				}
				// Sol plat étendu jusqu'au bord de la sphère (aucun jour périphérique)
				if (floorY >= instance.level.getMinY()) {
					BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
					BlockState curFloor = instance.level.getBlockState(floorPos);
					if (!isProtectedBlock(curFloor) && !curFloor.equals(obsidian)) {
						instance.savedOriginalBlocks.putIfAbsent(floorPos, curFloor);
						instance.level.setBlock(floorPos, obsidian, 2);
					}
				}
				// Effacement temporaire de tout relief/montagne à l'intérieur de la sphère
				for (int y = floorY + 1; y <= maxY; y++) {
					int dy = y - instance.centerPos.getY();
					double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
					if (dist >= r - 1.15) {
						continue;
					}
					BlockPos p = new BlockPos(cx + dx, y, cz + dz);
					BlockState cur = instance.level.getBlockState(p);
					if (!cur.isAir() && !isProtectedBlock(cur)) {
						instance.savedOriginalBlocks.putIfAbsent(p, cur);
						instance.level.setBlock(p, air, 2);
					}
				}
			}
		}

		// Pose la coque sphérique 100 % fermée autour du dôme
		for (BlockPos pos : instance.shellOrder) {
			BlockState current = instance.level.getBlockState(pos);
			if (isProtectedBlock(current) || current.equals(obsidian)) {
				continue;
			}
			instance.savedOriginalBlocks.putIfAbsent(pos, current);
			instance.level.setBlock(pos, obsidian, 2);
		}
	}

	private static void precomputeShellPositions(DomainInstance instance) {
		int r = DOMAIN_RADIUS;
		int bound = r + 1;
		for (int y = -bound; y <= bound; y++) {
			for (int x = -bound; x <= bound; x++) {
				for (int z = -bound; z <= bound; z++) {
					double dist = Math.sqrt(x * x + y * y + z * z);
					// Épaisseur >= sqrt(3) (2.0 blocs) pour fermer hermétiquement toutes les diagonales
					if (dist >= r - 1.15 && dist <= r + 0.85) {
						BlockPos pos = instance.centerPos.offset(x, y, z);
						if (pos.getY() >= instance.level.getMinY() && pos.getY() < instance.level.getMaxY()) {
							instance.shellOrder.add(pos);
						}
					}
				}
			}
		}
	}

	private static void triggerDomainImpactFrames(DomainInstance instance, int impactTick) {
		if (!instance.impactInvertSent && impactTick >= 1) {
			instance.impactInvertSent = true;
			sendImpactToNearby(instance, ImpactFramePayload.PHASE_DOMAIN_INVERT);
		} else if (!instance.impactEyeSent && impactTick >= 4) {
			instance.impactEyeSent = true;
			sendImpactToNearby(instance, ImpactFramePayload.PHASE_DOMAIN_EYE);
		} else if (!instance.impactBurstSent && impactTick >= 8) {
			instance.impactBurstSent = true;
			sendImpactToNearby(instance, ImpactFramePayload.PHASE_DOMAIN_BURST);
		}
	}

	private static void playAtCenter(DomainInstance instance, net.minecraft.sounds.SoundEvent sound, float volume) {
		instance.level.playSound(null, instance.centerVec.x, instance.centerVec.y, instance.centerVec.z, sound, SoundSource.PLAYERS, volume, 1.0f);
	}

	private static void sendImpactToNearby(DomainInstance instance, byte phase) {
		for (ServerPlayer player : instance.level.players()) {
			if (player.position().distanceTo(instance.centerVec) <= DOMAIN_RADIUS + 24.0) {
				ServerPlayNetworking.send(player, new ImpactFramePayload(1.0f, phase));
			}
		}
	}

	private static boolean isProtectedBlock(BlockState state) {
		return state.is(Blocks.BEDROCK)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL)
			|| state.is(Blocks.END_PORTAL_FRAME)
			|| state.is(Blocks.NETHER_PORTAL)
			|| state.hasBlockEntity();
	}

	private static boolean canFreeze(Entity e, ServerPlayer owner, DomainInstance instance) {
		if (e == owner || !e.isAlive() || e.isSpectator()) {
			return false;
		}
		if (e instanceof DomainExpansionEntity) {
			return false;
		}
		if (e instanceof SpellOrb orb && owner.getUUID().equals(orb.getOwnerUuid())) {
			return false;
		}
		if (e instanceof Projectile proj && proj.getOwner() == owner) {
			return false;
		}
		return e.level() == instance.level;
	}

	private static boolean isTouchingOwner(Entity target, ServerPlayer owner) {
		return target.getBoundingBox().intersects(owner.getBoundingBox().inflate(0.35));
	}

	private static void releaseEntityStasis(DomainInstance instance, Entity target) {
		UUID id = target.getUUID();
		instance.capturedEntities.remove(id);
		Boolean wasNoAi = instance.originalMobNoAi.remove(id);
		if (wasNoAi != null && target instanceof Mob mob && !mob.isRemoved()) {
			mob.setNoAi(wasNoAi);
		}
		if (instance.suspendedProjectiles.remove(id) && !target.isRemoved()) {
			target.setNoGravity(false);
		}
	}

	private static void releaseAllStasis(DomainInstance instance) {
		for (Map.Entry<UUID, Boolean> e : instance.originalMobNoAi.entrySet()) {
			Entity entity = instance.level.getEntity(e.getKey());
			if (entity instanceof Mob mob && !mob.isRemoved()) {
				mob.setNoAi(e.getValue());
			}
		}
		instance.originalMobNoAi.clear();
		for (UUID projId : instance.suspendedProjectiles) {
			Entity proj = instance.level.getEntity(projId);
			if (proj != null && !proj.isRemoved()) {
				proj.setNoGravity(false);
			}
		}
		instance.suspendedProjectiles.clear();
		instance.capturedEntities.clear();
	}

	private static void cleanupInstance(DomainInstance instance, ServerPlayer owner) {
		try {
			releaseAllStasis(instance);
			for (Map.Entry<BlockPos, BlockState> entry : instance.savedOriginalBlocks.entrySet()) {
				instance.level.setBlock(entry.getKey(), entry.getValue(), 3);
			}
			instance.savedOriginalBlocks.clear();

			DomainExpansionEntity visual = findEntity(instance);
			if (visual != null && !visual.isRemoved()) {
				visual.discard();
			}
		} finally {
			if (owner != null) {
				broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_COLLAPSING, List.of());
			}
		}
	}

	private static DomainExpansionEntity findEntity(DomainInstance instance) {
		Entity e = instance.level.getEntity(instance.entityUuid);
		return e instanceof DomainExpansionEntity domain ? domain : null;
	}

	private static List<Integer> collectCapturedIds(DomainInstance instance) {
		List<Integer> ids = new ArrayList<>();
		for (UUID uuid : instance.capturedEntities) {
			Entity e = instance.level.getEntity(uuid);
			if (e != null && e.isAlive()) {
				ids.add(e.getId());
			}
		}
		return ids;
	}

	private static void broadcastState(
		DomainInstance instance,
		ServerPlayer owner,
		boolean handSignActive,
		boolean domainActive,
		int phase,
		List<Integer> capturedIds
	) {
		DomainStatePayload payload = new DomainStatePayload(
			owner.getId(),
			handSignActive,
			domainActive,
			phase,
			capturedIds
		);
		for (ServerPlayer player : instance.level.players()) {
			if (player == owner || player.position().distanceTo(instance.centerVec) <= DOMAIN_RADIUS + 48.0) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		DomainInstance instance = ACTIVE_DOMAINS.remove(player.getUUID());
		if (instance != null) {
			cleanupInstance(instance, player);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			cleanupInstance(instance, owner);
		}
		ACTIVE_DOMAINS.clear();
		STASIS_TRACKED.clear();
	}

	public static void clearAll() {
		ACTIVE_DOMAINS.clear();
		STASIS_TRACKED.clear();
	}
}
