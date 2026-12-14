package com.jjkcraft.spell;

import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.HitstunPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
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
 * Attaque 8 — Unlimited Void (Muryokusho) :
 * - Rayon : 15 blocs
 * - HAND_SIGN (0..16 ticks = 0.8s) + WARP_TRANSITION (17..36 ticks = 1.0s) : lanceur et victimes immobilisés
 * - ACTIVE (37..136 ticks = 5.0s exactes) : le lanceur bouge librement, les victimes restent paralysées
 * - COLLAPSE : restauration propre du terrain et des entités
 */
public final class DomainExpansionManager {
    public static final int DOMAIN_RADIUS = GojoParameters.DOMAIN_RADIUS;
    public static final int HAND_SIGN_END = GojoParameters.DOMAIN_HAND_SIGN_END_TICK;
    public static final int WARP_TRANSITION_END = GojoParameters.DOMAIN_WARP_END_TICK;
    public static final int ACTIVE_END = GojoParameters.DOMAIN_ACTIVE_END_TICK;
    public static final int FORMATION_TICKS = HAND_SIGN_END - 2;

    private static final int SILENT_SET_BLOCK_FLAGS = 2 | 16 | 32;

    private static final double INFINITE_WALK_TRIGGER_RADIUS = GojoParameters.DOMAIN_INFINITE_WALK_TRIGGER_RADIUS;
    private static final double INFINITE_WALK_TARGET_RADIUS = 0.0;
    private static final double VISIBLE_RADIUS = GojoParameters.DOMAIN_VISIBLE_RADIUS;
    private static final double PARK_HEIGHT = GojoParameters.DOMAIN_PARK_HEIGHT;
    private static final int BLINK_TICKS = GojoParameters.DOMAIN_BLINK_TICKS;
    private static final Set<Relative> INFINITE_WRAP_RELATIVES = EnumSet.of(
        Relative.X,
        Relative.Y,
        Relative.Z,
        Relative.Y_ROT,
        Relative.X_ROT,
        Relative.DELTA_X,
        Relative.DELTA_Y,
        Relative.DELTA_Z
    );
    private static final Set<Relative> RETURN_KEEP_ROTATION = EnumSet.of(
        Relative.Y_ROT,
        Relative.X_ROT
    );

    private static final Map<UUID, DomainInstance> ACTIVE_DOMAINS = new ConcurrentHashMap<>();
    private static final Map<UUID, StasisTarget> STASIS_TRACKED = new HashMap<>();

    // Disparition = naissance a l'envers : apres la fin, la bulle d'encre reste ~2 s pour se retirer
    public static final int INK_RECEDE_TICKS = GojoParameters.DOMAIN_VISUAL_RECEDING_TICKS;
    private static final Map<UUID, RecedingVisual> RECEDING_VISUALS = new ConcurrentHashMap<>();

    private static final class RecedingVisual {
        final ServerLevel level;
        int ticksLeft;

        RecedingVisual(ServerLevel level, int ticksLeft) {
            this.level = level;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final class DomainInstance {
        final UUID ownerId;
        final ServerLevel level;
        final BlockPos centerPos;
        final Vec3 centerVec;
        final Vec3 startPos;
        final UUID entityUuid;
        // Domaine lance par la commande de test : aucun joueur proprietaire
        final boolean ownerless;
        int ageTicks = 0;
        int lastWrapTick = -100;
        boolean terrainAndShellBuilt = false;
        boolean itemsSnapshotted = false;
        double clearedThreshold = DOMAIN_RADIUS + 1.0;

        final Map<BlockPos, BlockState> savedOriginalBlocks = new LinkedHashMap<>();
        final List<BlockPos> shellOrder = new ArrayList<>();
        final Set<UUID> capturedEntities = new HashSet<>();
        // Position d'origine de chaque creature figee (pour la remettre a sa place a la fin)
        final Map<UUID, Vec3> originPos = new HashMap<>();
        // Position dans l'espace "infini" (independante des decalages) de chaque creature figee
        final Map<UUID, Vec3> virtualPos = new HashMap<>();
        final Set<UUID> forcedInvulnerable = new HashSet<>();
        final Map<UUID, Integer> blinkRestoreAt = new HashMap<>();
        double shiftX = 0.0;
        double shiftZ = 0.0;
        final Map<UUID, Boolean> originalMobNoAi = new HashMap<>();
        final Set<UUID> suspendedProjectiles = new HashSet<>();
        final Set<UUID> preExistingItemIds = new HashSet<>();

        DomainInstance(UUID ownerId, ServerLevel level, BlockPos centerPos, Vec3 startPos, UUID entityUuid, boolean ownerless) {
            this.ownerless = ownerless;
            this.ownerId = ownerId;
            this.level = level;
            this.centerPos = centerPos;
            this.centerVec = Vec3.atCenterOf(centerPos);
            this.startPos = startPos;
            this.entityUuid = entityUuid;
        }
    }

    private record StasisTarget(Entity entity, Vec3 lockedPos, float lockedYaw, float lockedPitch) {}

    private DomainExpansionManager() {}

    public static boolean isOwnerInActiveDomain(UUID playerId) {
        DomainInstance instance = ACTIVE_DOMAINS.get(playerId);
        return instance != null && instance.ageTicks >= WARP_TRANSITION_END && instance.ageTicks < ACTIVE_END;
    }

    /** Vrai si ce joueur est fige comme victime dans un domaine de Gojo encore en cours. */
    public static boolean isCapturedVictim(UUID playerId) {
        for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
            if (instance.ageTicks < ACTIVE_END && instance.capturedEntities.contains(playerId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Vrai si cette creature se trouve dans l'espace d'un domaine actif (apres la transition) et n'en est pas
     * le lanceur : elle ne peut alors plus attaquer.
     */
    public static boolean isAttackBlockedByDomain(Entity attacker) {
        for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
            if (instance.ageTicks < WARP_TRANSITION_END || instance.ageTicks >= ACTIVE_END) {
                continue;
            }
            if (attacker.level() != instance.level) {
                continue;
            }
            if (!instance.ownerless && instance.ownerId.equals(attacker.getUUID())) {
                continue;
            }
            if (attacker.position().distanceTo(instance.centerVec) <= DOMAIN_RADIUS + 1.0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Commande de test : declenche le Vide Illimite sans lanceur. Le joueur qui se trouve dedans est donc
     * considere comme un ennemi et subit tout l'effet (souvenirs, ecran blanc, paralysie).
     */
    public static boolean activateOwnerless(ServerLevel level, Vec3 at) {
        BlockPos center = BlockPos.containing(at);
        Vec3 centerVec = Vec3.atCenterOf(center);
        for (DomainInstance other : ACTIVE_DOMAINS.values()) {
            if (other.level == level && other.centerVec.distanceTo(centerVec) < (DOMAIN_RADIUS * 2.0) + 4.0) {
                return false;
            }
        }
        DomainExpansionEntity domainEntity = new DomainExpansionEntity(ModEntityTypes.DOMAIN_EXPANSION, level);
        domainEntity.setPos(centerVec.x, centerVec.y, centerVec.z);
        domainEntity.initDomainOwnerless(DOMAIN_RADIUS, 0.0f);
        if (!level.addFreshEntity(domainEntity)) {
            return false;
        }
        UUID fakeOwner = UUID.randomUUID();
        DomainInstance instance = new DomainInstance(fakeOwner, level, center, at, domainEntity.getUUID(), true);
        precomputeShellPositions(instance);
        ACTIVE_DOMAINS.put(fakeOwner, instance);
        broadcastState(instance, null, true, false, DomainExpansionEntity.PHASE_HAND_SIGN, List.of());
        return true;
    }

    /** Arrete tous les domaines lances par la commande de test. Renvoie le nombre de domaines arretes. */
    public static int stopOwnerless() {
        int count = 0;
        Iterator<Map.Entry<UUID, DomainInstance>> it = ACTIVE_DOMAINS.entrySet().iterator();
        while (it.hasNext()) {
            DomainInstance instance = it.next().getValue();
            if (instance.ownerless) {
                cleanupInstance(instance, null);
                it.remove();
                count++;
            }
        }
        return count;
    }

    public static boolean tryActivate(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
        UUID ownerId = player.getUUID();
        if (ACTIVE_DOMAINS.containsKey(ownerId)) {
            DomainInstance existing = ACTIVE_DOMAINS.get(ownerId);
            if (existing.ageTicks >= WARP_TRANSITION_END && existing.ageTicks < ACTIVE_END) {
                existing.ageTicks = ACTIVE_END;
                return true;
            }
            return false;
        }

        ServerLevel level = player.level();
        BlockPos center = player.blockPosition();
        Vec3 centerVec = Vec3.atCenterOf(center);
        Vec3 startPos = player.position();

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

        DomainInstance instance = new DomainInstance(ownerId, level, center, startPos, domainEntity.getUUID(), false);
        precomputeShellPositions(instance);
        ACTIVE_DOMAINS.put(ownerId, instance);

        long nowTick = level.getGameTime();
        long[] cooldowns = cooldownMap.computeIfAbsent(ownerId, ignored -> new long[9]);
        cooldowns[CombatSpell.DOMAIN_EXPANSION.slotIndex()] = nowTick + CombatSpell.DOMAIN_EXPANSION.cooldownTicks(true);

        // Lanceur immobilisé uniquement pendant la préparation et la transition
        HitstunManager.applyParalysis(player, WARP_TRANSITION_END, nowTick);
        GojoSkillManager.broadcastDomainAnim(player, 0, 0, ACTIVE_END);
        broadcastState(instance, player, true, false, DomainExpansionEntity.PHASE_HAND_SIGN, List.of());
        return true;
    }

    public static void beginTick(MinecraftServer server) {
        STASIS_TRACKED.clear();
        if (ACTIVE_DOMAINS.isEmpty()) {
            return;
        }
        for (DomainInstance instance : ACTIVE_DOMAINS.values()) {
            if (!instance.terrainAndShellBuilt || instance.ageTicks >= ACTIVE_END) {
                continue;
            }
            ServerPlayer owner = instance.ownerless ? null : server.getPlayerList().getPlayer(instance.ownerId);
            if (owner == null && !instance.ownerless) {
                continue;
            }
            for (UUID id : instance.capturedEntities) {
                Entity target = instance.level.getEntity(id);
                if (target == null || target.isRemoved() || !target.isAlive()) {
                    continue;
                }
                if (owner != null && isTouchingOwner(target, owner)) {
                    releaseEntityStasis(instance, target);
                    continue;
                }
                if (target instanceof Mob mob && !instance.originalMobNoAi.containsKey(id)) {
                    instance.originalMobNoAi.put(id, mob.isNoAi());
                    mob.setNoAi(true);
                }
                if (target instanceof Projectile && !target.isNoGravity()) {
                    target.setNoGravity(true);
                    instance.suspendedProjectiles.add(id);
                }
                STASIS_TRACKED.put(
                    id,
                    new StasisTarget(target, computeLock(instance, target), target.getYRot(), target.getXRot())
                );
            }
        }
    }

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

        if (!RECEDING_VISUALS.isEmpty()) {
            Iterator<Map.Entry<UUID, RecedingVisual>> receding = RECEDING_VISUALS.entrySet().iterator();
            while (receding.hasNext()) {
                Map.Entry<UUID, RecedingVisual> re = receding.next();
                RecedingVisual rv = re.getValue();
                rv.ticksLeft--;
                if (rv.ticksLeft <= 0) {
                    Entity ev = rv.level.getEntity(re.getKey());
                    if (ev != null && !ev.isRemoved()) {
                        ev.discard();
                    }
                    receding.remove();
                }
            }
        }

        if (ACTIVE_DOMAINS.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, DomainInstance>> it = ACTIVE_DOMAINS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, DomainInstance> entry = it.next();
            DomainInstance instance = entry.getValue();
            ServerPlayer owner = instance.ownerless ? null : server.getPlayerList().getPlayer(instance.ownerId);
            if (!instance.ownerless
                    && (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != instance.level)) {
                cleanupInstance(instance, null);
                it.remove();
                continue;
            }

            instance.ageTicks++;
            int t = instance.ageTicks;
            restoreBlinks(instance, t);
            DomainExpansionEntity visual = findEntity(instance);

            if (t <= HAND_SIGN_END) {
                if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_HAND_SIGN, t);
                formationStep(instance, owner, t);
                if (owner != null && (t == 1 || t == 9)) {
                    GojoSkillManager.broadcastDomainAnim(owner, t < 9 ? 0 : 1, t, ACTIVE_END);
                }
            } else if (t <= WARP_TRANSITION_END) {
                if (!instance.terrainAndShellBuilt) {
                    flattenInteriorAndSealShell(instance);
                    stabilizeEntitiesInsideBubble(instance);
                    captureVictims(instance, owner);
                    instance.terrainAndShellBuilt = true;
                }
                discardDomainGeneratedItems(instance);
                if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_WARP_TRANSITION, t - HAND_SIGN_END);
                if (owner != null) owner.resetFallDistance();
                if (t == HAND_SIGN_END + 1) {
                    GojoSkillManager.broadcastDomainAnim(owner, 2, t, ACTIVE_END);
                    broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_WARP_TRANSITION, collectCapturedIds(instance));
                }
            } else if (t <= ACTIVE_END) {
                if (!instance.terrainAndShellBuilt) {
                    flattenInteriorAndSealShell(instance);
                    stabilizeEntitiesInsideBubble(instance);
                    captureVictims(instance, owner);
                    instance.terrainAndShellBuilt = true;
                }
                if (t == WARP_TRANSITION_END + 1 && owner != null) {
                    // Le lanceur retrouve sa liberté totale pendant que le Domaine reste actif
                    HitstunManager.clear(server, owner.getUUID());
                    ServerPlayNetworking.send(owner, new HitstunPayload(0));
                    GojoSkillManager.broadcastDomainAnim(owner, 3, t, ACTIVE_END);
                }
                discardDomainGeneratedItems(instance);
                wrapOwnerForInfiniteWalk(instance, owner, t);
                if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_ACTIVE, t - WARP_TRANSITION_END);
                if (owner != null) owner.resetFallDistance();
                if (t % 5 == 0 || t == WARP_TRANSITION_END + 1) {
                    broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_ACTIVE, collectCapturedIds(instance));
                }
            } else {
                if (owner != null) {
                    GojoSkillManager.broadcastDomainAnim(owner, 4, t, ACTIVE_END);
                }
                cleanupInstance(instance, owner, true);
                it.remove();
            }
        }
    }

    private static void wrapOwnerForInfiniteWalk(DomainInstance instance, ServerPlayer owner, int tick) {
        if (owner == null || tick - instance.lastWrapTick < 2) {
            return;
        }
        double dx = owner.getX() - instance.centerVec.x;
        double dy = owner.getY() - instance.centerVec.y;
        double dz = owner.getZ() - instance.centerVec.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        double shiftX = 0.0;
        double shiftY = 0.0;
        double shiftZ = 0.0;

        if (horiz > INFINITE_WALK_TRIGGER_RADIUS && horiz > 1.0e-4) {
            double wrapSpan = horiz + INFINITE_WALK_TARGET_RADIUS;
            double scale = -wrapSpan / horiz;
            shiftX = dx * scale;
            shiftZ = dz * scale;
        }
        if (dy > INFINITE_WALK_TRIGGER_RADIUS) {
            shiftY = -INFINITE_WALK_TRIGGER_RADIUS;
        } else if (dy < -1.5) {
            shiftY = -dy;
        }

        if (shiftX != 0.0 || shiftY != 0.0 || shiftZ != 0.0) {
            instance.lastWrapTick = tick;
            owner.resetFallDistance();
            owner.teleportTo(
                instance.level,
                shiftX,
                shiftY,
                shiftZ,
                INFINITE_WRAP_RELATIVES,
                0.0f,
                0.0f,
                false
            );
            if (shiftX != 0.0 || shiftZ != 0.0) {
                instance.shiftX += shiftX;
                instance.shiftZ += shiftZ;
                shiftVictims(instance);
            }
        }
    }

    private static void snapshotPreExistingItems(DomainInstance instance) {
        if (instance.itemsSnapshotted) {
            return;
        }
        instance.itemsSnapshotted = true;
        AABB dropBox = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS + 5.0);
        instance.preExistingItemIds.clear();
        for (ItemEntity item : instance.level.getEntitiesOfClass(ItemEntity.class, dropBox)) {
            instance.preExistingItemIds.add(item.getUUID());
        }
    }

    /**
     * Etape de formation (pendant le signe de main) : les blocs interieurs et le sol disparaissent
     * du bord de la sphere vers le centre, en meme temps que l'encre se forme. A la fin de la formation,
     * la coque invisible est posee et les creatures sont figees.
     */
    private static void formationStep(DomainInstance instance, ServerPlayer owner, int t) {
        if (instance.terrainAndShellBuilt) {
            return;
        }
        snapshotPreExistingItems(instance);

        if (t >= 2 && t <= FORMATION_TICKS) {
            double k = Math.min(1.0, Math.max(0.0, (t - 2) / (double) (FORMATION_TICKS - 2)));
            k = k * k * (3.0 - 2.0 * k);
            double newThreshold = (DOMAIN_RADIUS - 1.15) * (1.0 - k);
            if (newThreshold < instance.clearedThreshold) {
                clearInteriorBand(instance, newThreshold, instance.clearedThreshold);
                instance.clearedThreshold = newThreshold;
            }
        }

        // Personne ne prend de degats de chute pendant que le terrain disparait
        AABB box = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS + 1.5);
        for (Entity e : instance.level.getEntities((Entity) null, box, ent -> ent.isAlive() && !ent.isSpectator())) {
            e.resetFallDistance();
        }
        discardDomainGeneratedItems(instance);

        if (t >= HAND_SIGN_END) {
            flattenInteriorAndSealShell(instance);
            stabilizeEntitiesInsideBubble(instance);
            captureVictims(instance, owner);
            instance.terrainAndShellBuilt = true;
        }
    }

    /** Vide les blocs situes entre deux distances du centre (et convertit le sol correspondant en BARRIER). */
    private static void clearInteriorBand(DomainInstance instance, double newThreshold, double oldThreshold) {
        int r = DOMAIN_RADIUS;
        int cx = instance.centerPos.getX();
        int cy = instance.centerPos.getY();
        int cz = instance.centerPos.getZ();
        int floorY = cy - 1;
        int minY = Math.max(instance.level.getMinY(), cy - r - 1);
        int maxY = Math.min(instance.level.getMaxY() - 1, cy + r + 1);
        double shellStart = r - 1.15;
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double h2 = (double) (dx * dx + dz * dz);
                if (h2 > (double) r * r) {
                    continue;
                }
                double h = Math.sqrt(h2);
                if (h >= oldThreshold) {
                    continue;
                }
                // Sol plat invisible en BARRIER
                if (h >= newThreshold && floorY >= instance.level.getMinY() && floorY < instance.level.getMaxY()) {
                    BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
                    clearFragilePlantAbove(instance, floorPos, air);
                    BlockState curFloor = instance.level.getBlockState(floorPos);
                    if (!isProtectedBlock(curFloor) && !curFloor.equals(barrier)) {
                        instance.savedOriginalBlocks.putIfAbsent(floorPos, curFloor);
                        instance.level.setBlock(floorPos, barrier, SILENT_SET_BLOCK_FLAGS);
                    }
                }
                // Interieur (au-dessus ET sous le sol)
                for (int y = maxY; y >= minY; y--) {
                    if (y == floorY) {
                        continue;
                    }
                    int dy = y - cy;
                    double dist = Math.sqrt(h2 + (double) (dy * dy));
                    if (dist >= shellStart || dist < newThreshold || dist >= oldThreshold) {
                        continue;
                    }
                    BlockPos p = new BlockPos(cx + dx, y, cz + dz);
                    BlockState cur = instance.level.getBlockState(p);
                    if (!cur.isAir() && !isProtectedBlock(cur)) {
                        instance.savedOriginalBlocks.putIfAbsent(p, cur);
                        instance.level.setBlock(p, air, SILENT_SET_BLOCK_FLAGS);
                    }
                }
            }
        }
    }

    private static void flattenInteriorAndSealShell(DomainInstance instance) {
        int r = DOMAIN_RADIUS;
        int cx = instance.centerPos.getX();
        int cy = instance.centerPos.getY();
        int floorY = cy - 1;
        int cz = instance.centerPos.getZ();
        int minY = Math.max(instance.level.getMinY(), cy - r - 1);
        int maxY = Math.min(instance.level.getMaxY() - 1, cy + r + 1);

        snapshotPreExistingItems(instance);

        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // 1. Vider integralement l'interieur de la sphere (au-dessus ET sous le sol invisible)
        // SILENT_SET_BLOCK_FLAGS (50) supprime les mises a jour de forme et les drops de plantes.
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) {
                    continue;
                }
                for (int y = maxY; y >= minY; y--) {
                    if (y == floorY) {
                        continue;
                    }
                    int dy = y - cy;
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist >= r - 1.15) {
                        continue;
                    }
                    BlockPos p = new BlockPos(cx + dx, y, cz + dz);
                    BlockState cur = instance.level.getBlockState(p);
                    if (!cur.isAir() && !isProtectedBlock(cur)) {
                        instance.savedOriginalBlocks.putIfAbsent(p, cur);
                        instance.level.setBlock(p, air, SILENT_SET_BLOCK_FLAGS);
                    }
                }
            }
        }

        // 2. Sol plat invisible en BARRIER (aucun bloc visible sous les pieds, effet espace pur a 360)
        if (floorY >= instance.level.getMinY() && floorY < instance.level.getMaxY()) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) {
                        continue;
                    }
                    BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
                    clearFragilePlantAbove(instance, floorPos, air);
                    BlockState curFloor = instance.level.getBlockState(floorPos);
                    if (!isProtectedBlock(curFloor) && !curFloor.equals(barrier)) {
                        instance.savedOriginalBlocks.putIfAbsent(floorPos, curFloor);
                        instance.level.setBlock(floorPos, barrier, SILENT_SET_BLOCK_FLAGS);
                    }
                }
            }
        }

        // 3. Coque spherique invisible en BARRIER (de haut en bas + suppression des plantes au-dessus de la bordure)
        for (BlockPos pos : instance.shellOrder) {
            clearFragilePlantAbove(instance, pos, air);
            BlockState current = instance.level.getBlockState(pos);
            if (isProtectedBlock(current) || current.equals(barrier)) {
                continue;
            }
            instance.savedOriginalBlocks.putIfAbsent(pos, current);
            instance.level.setBlock(pos, barrier, SILENT_SET_BLOCK_FLAGS);
        }

        // 4. Filet de securite : supprimer tout item de plante/bloc eventuellement droppe pendant la creation
        discardDomainGeneratedItems(instance);
    }

    private static void clearFragilePlantAbove(DomainInstance instance, BlockPos basePos, BlockState air) {
        BlockPos above = basePos.above();
        if (above.getY() >= instance.level.getMaxY()) {
            return;
        }
        BlockState aboveState = instance.level.getBlockState(above);
        if (!aboveState.isAir()
                && !isProtectedBlock(aboveState)
                && aboveState.getCollisionShape(instance.level, above).isEmpty()) {
            instance.savedOriginalBlocks.putIfAbsent(above, aboveState);
            instance.level.setBlock(above, air, SILENT_SET_BLOCK_FLAGS);
        }
    }

    private static void discardDomainGeneratedItems(DomainInstance instance) {
        AABB dropBox = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS + 5.0);
        for (ItemEntity item : instance.level.getEntitiesOfClass(ItemEntity.class, dropBox)) {
            if (!instance.preExistingItemIds.contains(item.getUUID())) {
                item.discard();
            }
        }
    }

    private static void stabilizeEntitiesInsideBubble(DomainInstance instance) {
        double targetY = instance.centerPos.getY();
        double maxInsideHoriz = DOMAIN_RADIUS - 2.2;
        AABB box = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS + 1.5);
        Entity visual = findEntity(instance);
        List<Entity> nearby = instance.level.getEntities(visual, box, e ->
            e.isAlive() && !e.isSpectator() && !(e instanceof DomainExpansionEntity)
        );
        for (Entity e : nearby) {
            double dx = e.getX() - instance.centerVec.x;
            double dz = e.getZ() - instance.centerVec.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double dist3d = e.position().distanceTo(instance.centerVec);
            if (dist3d > DOMAIN_RADIUS + 1.2) {
                continue;
            }
            double nextX = e.getX();
            double nextY = e.getY();
            double nextZ = e.getZ();
            if (horiz <= DOMAIN_RADIUS - 0.5) {
                if (horiz > maxInsideHoriz && horiz > 1.0e-4) {
                    double scale = maxInsideHoriz / horiz;
                    nextX = instance.centerVec.x + dx * scale;
                    nextZ = instance.centerVec.z + dz * scale;
                }
                if (nextY < targetY) {
                    nextY = targetY;
                }
            } else if (horiz > 1.0e-4) {
                double pushOut = (DOMAIN_RADIUS + 1.2) / horiz;
                nextX = instance.centerVec.x + dx * pushOut;
                nextZ = instance.centerVec.z + dz * pushOut;
            }
            if (nextX != e.getX() || nextY != e.getY() || nextZ != e.getZ()) {
                e.resetFallDistance();
                e.setDeltaMovement(e.getDeltaMovement().x, Math.max(0.0, e.getDeltaMovement().y), e.getDeltaMovement().z);
                if (e instanceof ServerPlayer sp) {
                    sp.teleportTo(nextX, nextY, nextZ);
                } else {
                    e.setPos(nextX, nextY, nextZ);
                }
            }
        }
    }

    private static void precomputeShellPositions(DomainInstance instance) {
        int r = DOMAIN_RADIUS;
        int bound = r + 1;
        for (int y = bound; y >= -bound; y--) {
            for (int x = -bound; x <= bound; x++) {
                for (int z = -bound; z <= bound; z++) {
                    double dist = Math.sqrt(x * x + y * y + z * z);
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
        if (owner != null && e instanceof SpellOrb orb && owner.getUUID().equals(orb.getOwnerUuid())) {
            return false;
        }
        if (owner != null && e instanceof Projectile proj && proj.getOwner() == owner) {
            return false;
        }
        return e.level() == instance.level;
    }

    private static boolean isTouchingOwner(Entity target, ServerPlayer owner) {
        return target.getBoundingBox().intersects(owner.getBoundingBox().inflate(0.35));
    }

    private static void releaseEntityStasis(DomainInstance instance, Entity target) {
        UUID id = target.getUUID();
        // La creature reste "capturee" : elle sera refigee (a sa position actuelle) des qu'elle ne touche plus le proprietaire.
        instance.virtualPos.remove(id);
        restoreVulnerable(instance, target);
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
        for (UUID id : List.copyOf(instance.forcedInvulnerable)) {
            Entity entity = instance.level.getEntity(id);
            if (entity != null) {
                restoreVulnerable(instance, entity);
            }
        }
        instance.forcedInvulnerable.clear();
        for (UUID id : instance.blinkRestoreAt.keySet()) {
            Entity entity = instance.level.getEntity(id);
            if (entity != null && !entity.isRemoved()) {
                entity.setInvisible(false);
            }
        }
        instance.blinkRestoreAt.clear();
        // Chaque creature decalee retrouve sa position d'origine (les joueurs n'ont jamais ete deplaces)
        for (UUID id : instance.capturedEntities) {
            Entity entity = instance.level.getEntity(id);
            Vec3 origin = instance.originPos.get(id);
            if (entity == null || entity.isRemoved() || origin == null || entity instanceof ServerPlayer) {
                continue;
            }
            entity.setPos(origin.x, origin.y, origin.z);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
        }
        instance.originPos.clear();
        instance.virtualPos.clear();
        instance.capturedEntities.clear();
    }

    /** Fige les creatures presentes dans le domaine et memorise leur position d'origine. */
    private static void captureVictims(DomainInstance instance, ServerPlayer owner) {
        AABB box = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS);
        List<Entity> nearby = instance.level.getEntities(owner, box, e -> canFreeze(e, owner, instance));
        for (Entity target : nearby) {
            if (target.position().distanceTo(instance.centerVec) > DOMAIN_RADIUS - 1.5) {
                continue;
            }
            instance.capturedEntities.add(target.getUUID());
            instance.originPos.put(target.getUUID(), target.position());
        }
    }

    /**
     * Position imposee a une creature figee : sa position dans l'espace infini decalee de tout ce que le
     * proprietaire a parcouru. Trop loin du joueur, elle est rangee hors de vue (et rendue invulnerable).
     */
    private static Vec3 computeLock(DomainInstance inst, Entity e) {
        if (e instanceof ServerPlayer) {
            return e.position();
        }
        UUID id = e.getUUID();
        Vec3 vp = inst.virtualPos.get(id);
        if (vp == null) {
            vp = new Vec3(e.getX() - inst.shiftX, e.getY(), e.getZ() - inst.shiftZ);
            inst.virtualPos.put(id, vp);
        }
        Vec3 desired = new Vec3(vp.x + inst.shiftX, vp.y, vp.z + inst.shiftZ);
        if (desired.distanceTo(inst.centerVec) <= VISIBLE_RADIUS) {
            restoreVulnerable(inst, e);
            return desired;
        }
        if (!e.isPermanentlyInvulnerable()) {
            e.setPermanentlyInvulnerable(true);
            inst.forcedInvulnerable.add(id);
        }
        double parkY = Math.min(inst.level.getMaxY() - 2, inst.centerVec.y + PARK_HEIGHT);
        return new Vec3(inst.centerVec.x, parkY, inst.centerVec.z);
    }

    private static void restoreVulnerable(DomainInstance inst, Entity e) {
        if (inst.forcedInvulnerable.remove(e.getUUID()) && !e.isRemoved()) {
            e.setPermanentlyInvulnerable(false);
        }
    }

    /** Apres un decalage du proprietaire : deplace tout de suite les creatures figees du meme vecteur. */
    private static void shiftVictims(DomainInstance inst) {
        for (UUID id : inst.capturedEntities) {
            if (!inst.virtualPos.containsKey(id)) {
                continue;
            }
            Entity e = inst.level.getEntity(id);
            if (e == null || e.isRemoved() || !e.isAlive() || e instanceof ServerPlayer) {
                continue;
            }
            Vec3 lock = computeLock(inst, e);
            // Le client lisse les deplacements sur ~3 ticks : on masque la creature le temps du saut
            if (e instanceof LivingEntity && !e.isInvisible()) {
                e.setInvisible(true);
                inst.blinkRestoreAt.put(id, inst.ageTicks + BLINK_TICKS);
            }
            e.setPos(lock.x, lock.y, lock.z);
        }
    }

    private static void restoreBlinks(DomainInstance inst, int tick) {
        if (inst.blinkRestoreAt.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Integer>> it = inst.blinkRestoreAt.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            if (tick >= entry.getValue()) {
                Entity e = inst.level.getEntity(entry.getKey());
                if (e != null && !e.isRemoved()) {
                    e.setInvisible(false);
                }
                it.remove();
            }
        }
    }

    private static void cleanupInstance(DomainInstance instance, ServerPlayer owner) {
        cleanupInstance(instance, owner, false);
    }

    private static void cleanupInstance(DomainInstance instance, ServerPlayer owner, boolean inkRecede) {
        try {
            releaseAllStasis(instance);
            List<Map.Entry<BlockPos, BlockState>> restoreOrder = new ArrayList<>(instance.savedOriginalBlocks.entrySet());
            restoreOrder.sort(Comparator.comparingInt(e -> e.getKey().getY()));
            for (Map.Entry<BlockPos, BlockState> entry : restoreOrder) {
                instance.level.setBlock(entry.getKey(), entry.getValue(), SILENT_SET_BLOCK_FLAGS);
            }
            instance.savedOriginalBlocks.clear();
            discardDomainGeneratedItems(instance);
            instance.preExistingItemIds.clear();

            DomainExpansionEntity visual = findEntity(instance);
            if (visual != null && !visual.isRemoved()) {
                if (inkRecede) {
                    visual.setDomainPhase(DomainExpansionEntity.PHASE_COLLAPSING, 0);
                    RECEDING_VISUALS.put(visual.getUUID(), new RecedingVisual(instance.level, INK_RECEDE_TICKS));
                } else {
                    visual.discard();
                }
            }

            if (owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == instance.level) {
                HitstunManager.clear(owner.level().getServer(), owner.getUUID());
                ServerPlayNetworking.send(owner, new HitstunPayload(0));
                GojoSkillManager.broadcastDomainAnim(owner, 0, 0, 0);
                owner.stopRiding();
                owner.setDeltaMovement(Vec3.ZERO);
                owner.resetFallDistance();
                owner.teleportTo(
                    instance.level,
                    instance.startPos.x,
                    instance.startPos.y,
                    instance.startPos.z,
                    RETURN_KEEP_ROTATION,
                    0.0f,
                    0.0f,
                    false
                );
                owner.connection.send(new ClientboundSetEntityMotionPacket(owner));
            }
        } finally {
            if (owner != null || instance.ownerless) {
                broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_HAND_SIGN, List.of());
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
            owner != null ? owner.getId() : -1,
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
        for (Map.Entry<UUID, RecedingVisual> re : RECEDING_VISUALS.entrySet()) {
            Entity ev = re.getValue().level.getEntity(re.getKey());
            if (ev != null && !ev.isRemoved()) {
                ev.discard();
            }
        }
        RECEDING_VISUALS.clear();
        ACTIVE_DOMAINS.clear();
        STASIS_TRACKED.clear();
    }

    public static void clearAll() {
        RECEDING_VISUALS.clear();
        ACTIVE_DOMAINS.clear();
        STASIS_TRACKED.clear();
    }
}
