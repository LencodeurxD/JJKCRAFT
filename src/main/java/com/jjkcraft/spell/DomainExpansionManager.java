package com.jjkcraft.spell;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.ImpactFramePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sort 7 — Extension du Territoire : Sphère de l'Espace Infini (Muryōkūsho).
 *
 * 100 % visuel et silencieux :
 * 1. HAND_SIGN (0..18)  : mudra Taishakuten à deux doigts croisés.
 * 2. EXPANDING (18..42) : montée concentrique par vagues de la coque voxel noire.
 * 3. IMPACT (42..54)    : Impact Frames N&B / Œil du Vide / Éclat chromatique.
 * 4. ACTIVE (54..254)   : paralysie totale des ennemis (mouvement + IA + gravité) sauf contact avec le lanceur.
 * 5. COLLAPSING (254..280) : fissuration blanche puis restauration garantie des blocs.
 */
public final class DomainExpansionManager {

	public static final int DOMAIN_RADIUS = 20;
	public static final int HAND_SIGN_END = 18;
	public static final int EXPAND_END = 42;
	public static final int IMPACT_END = 54;
	public static final int ACTIVE_END = 254;
	public static final int COLLAPSE_END = 280;

	private static final Map<UUID, DomainInstance> ACTIVE_DOMAINS = new ConcurrentHashMap<>();
	private static final Map<UUID, StasisTarget> STASIS_TRACKED = new HashMap<>();

	private static final class DomainInstance {
		final UUID ownerId;
		final ServerLevel level;
		final BlockPos centerPos;
		final Vec3 centerVec;
		final UUID entityUuid;
		int ageTicks = 0;
		int lastExpandBand = -DOMAIN_RADIUS - 1;
		final Map<BlockPos, BlockState> savedShellBlocks = new HashMap<>();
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
		return instance != null && instance.ageTicks >= IMPACT_END && instance.ageTicks < ACTIVE_END;
	}

	public static boolean tryActivate(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID ownerId = player.getUUID();
		if (ACTIVE_DOMAINS.containsKey(ownerId)) {
			// Permet au lanceur d'annuler prématurément son domaine en phase ACTIVE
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

		// Empêche deux domaines de se chevaucher sur la même zone de blocs
		for (DomainInstance other : ACTIVE_DOMAINS.values()) {
			if (other.level == level) {
				double minDist = (DOMAIN_RADIUS * 2.0) + 2.0;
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
		return true;
	}

	/** START_SERVER_TICK : enregistre les positions figées avant le tick physique des entités. */
	public static void beginTick(MinecraftServer server) {
		STASIS_TRACKED.clear();
		if (ACTIVE_DOMAINS.isEmpty()) {
			return;
		}

		for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
			if (instance.ageTicks < EXPAND_END || instance.ageTicks >= ACTIVE_END) {
				continue;
			}
			ServerPlayer owner = server.getPlayerList().getPlayer(instance.ownerId);
			if (owner == null) {
				continue;
			}

			AABB box = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS);
			List<Entity> nearby = instance.level.getEntities(owner, box, e -> canFreeze(e, owner, instance));
			for (Entity target : nearby) {
				if (target.position().distanceTo(instance.centerVec) > DOMAIN_RADIUS - 1.2) {
					continue;
				}
				// Exemption canonique : toucher Gojo protège de la surcharge d'information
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

	/** END_SERVER_TICK : applique la machine à états, les vagues de blocs et le gel. */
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
			} else if (t <= EXPAND_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_EXPANDING, t - HAND_SIGN_END);
				float progress = (t - HAND_SIGN_END) / (float) (EXPAND_END - HAND_SIGN_END);
				buildShellUpToProgress(instance, progress);
				if (t == HAND_SIGN_END + 1) {
					broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_EXPANDING, List.of());
				}
			} else if (t <= IMPACT_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_IMPACT, t - EXPAND_END);
				buildShellUpToProgress(instance, 1.0f);
				triggerDomainImpactFrames(instance, t - EXPAND_END);
			} else if (t <= ACTIVE_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_ACTIVE, t - IMPACT_END);
				applyActiveDomainEffects(instance, owner, t - IMPACT_END);
				if (t % 5 == 0 || t == IMPACT_END + 1) {
					List<Integer> capturedIds = collectCapturedIds(instance);
					broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_ACTIVE, capturedIds);
				}
			} else if (t <= COLLAPSE_END) {
				if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_COLLAPSING, t - ACTIVE_END);
				if (t == ACTIVE_END + 1) {
					releaseAllStasis(instance);
					broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_COLLAPSING, List.of());
				}
			} else {
				cleanupInstance(instance, owner);
				it.remove();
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
		} else if (!instance.impactBurstSent && impactTick >= 9) {
			instance.impactBurstSent = true;
			sendImpactToNearby(instance, ImpactFramePayload.PHASE_DOMAIN_BURST);
		}
	}

	private static void sendImpactToNearby(DomainInstance instance, byte phase) {
		for (ServerPlayer player : instance.level.players()) {
			if (player.position().distanceTo(instance.centerVec) <= DOMAIN_RADIUS + 24.0) {
				ServerPlayNetworking.send(player, new ImpactFramePayload(1.0f, phase));
			}
		}
	}

	private static void applyActiveDomainEffects(DomainInstance instance, ServerPlayer owner, int activeTick) {
		owner.resetFallDistance();
		if (activeTick % 20 == 0) {
			DamageSource voidDamage = instance.level.damageSources().magic();
			for (UUID targetId : List.copyOf(instance.capturedEntities)) {
				Entity e = instance.level.getEntity(targetId);
				if (e instanceof LivingEntity living && living.isAlive() && !isTouchingOwner(living, owner)) {
					living.hurtServer(instance.level, voidDamage, 2.0f);
				}
			}
		}
	}

	private static void precomputeShellPositions(DomainInstance instance) {
		int r = DOMAIN_RADIUS;
		for (int y = -r; y <= r; y++) {
			for (int x = -r; x <= r; x++) {
				for (int z = -r; z <= r; z++) {
					double dist = Math.sqrt(x * x + y * y + z * z);
					if (dist >= r - 0.85 && dist <= r + 0.45) {
						BlockPos pos = instance.centerPos.offset(x, y, z);
						if (pos.getY() >= instance.level.getMinY() && pos.getY() < instance.level.getMaxY()) {
							instance.shellOrder.add(pos);
						}
					}
				}
			}
		}
	}

	private static void buildShellUpToProgress(DomainInstance instance, float progress) {
		int targetY = Math.round(-DOMAIN_RADIUS + progress * (DOMAIN_RADIUS * 2.0f));
		if (targetY <= instance.lastExpandBand) {
			return;
		}
		instance.lastExpandBand = targetY;

		BlockState shellState = Blocks.OBSIDIAN.defaultBlockState();
		for (BlockPos pos : instance.shellOrder) {
			int relY = pos.getY() - instance.centerPos.getY();
			if (relY > targetY || instance.savedShellBlocks.containsKey(pos)) {
				continue;
			}
			BlockState current = instance.level.getBlockState(pos);
			if (isProtectedBlock(current)) {
				continue;
			}
			instance.savedShellBlocks.put(pos, current);
			instance.level.setBlock(pos, shellState, 3);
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
			for (Map.Entry<BlockPos, BlockState> entry : instance.savedShellBlocks.entrySet()) {
				instance.level.setBlock(entry.getKey(), entry.getValue(), 3);
			}
			instance.savedShellBlocks.clear();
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
