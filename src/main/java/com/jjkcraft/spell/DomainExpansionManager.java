package com.jjkcraft.spell;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.DomainStatePayload;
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
 * Sort 7 - Extension du Territoire : Sphere de l'Espace Infini (Muryokusho).
 * Sequence epuree :
 * 1. HAND_SIGN (0..60 ticks = 3.0s)
 * 2. WARP_TRANSITION (60..160 ticks = 5.0s) : bulle invisible (BARRIER) deja creee + marche infinie + faisceaux 3D
 * 3. ACTIVE (160..400 ticks = 12.0s) : espace 360 infini sans limite ni drops, puis retour a startPos a la fin
 */
public final class DomainExpansionManager {
    public static final int DOMAIN_RADIUS = 20;
    public static final int HAND_SIGN_END = 60;
    public static final int WARP_TRANSITION_END = 160;
    public static final int ACTIVE_END = 400;

    // UPDATE_CLIENTS (2) | UPDATE_KNOWN_SHAPE (16) | UPDATE_SUPPRESS_DROPS (32) = 50
    // Empeche les plantes/fleurs/herbes hautes de casser et de dropper des items au sol.
    private static final int SILENT_SET_BLOCK_FLAGS = 2 | 16 | 32;

    private static final double INFINITE_WALK_TRIGGER_RADIUS = 11.0;
    private static final double INFINITE_WALK_TARGET_RADIUS = 9.0;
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

    private static final class DomainInstance {
        final UUID ownerId;
        final ServerLevel level;
        final BlockPos centerPos;
        final Vec3 centerVec;
        final Vec3 startPos;
        final UUID entityUuid;
        int ageTicks = 0;
        int lastWrapTick = -100;
        boolean terrainAndShellBuilt = false;

        final Map<BlockPos, BlockState> savedOriginalBlocks = new LinkedHashMap<>();
        final List<BlockPos> shellOrder = new ArrayList<>();
        final Set<UUID> capturedEntities = new HashSet<>();
        final Map<UUID, Boolean> originalMobNoAi = new HashMap<>();
        final Set<UUID> suspendedProjectiles = new HashSet<>();
        final Set<UUID> preExistingItemIds = new HashSet<>();

        DomainInstance(UUID ownerId, ServerLevel level, BlockPos centerPos, Vec3 startPos, UUID entityUuid) {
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

        DomainInstance instance = new DomainInstance(ownerId, level, center, startPos, domainEntity.getUUID());
        precomputeShellPositions(instance);
        ACTIVE_DOMAINS.put(ownerId, instance);

        long nowTick = level.getGameTime();
        long[] cooldowns = cooldownMap.computeIfAbsent(ownerId, ignored -> new long[9]);
        cooldowns[CombatSpell.DOMAIN_EXPANSION.slotIndex()] = nowTick + CombatSpell.DOMAIN_EXPANSION.cooldownTicks(true);

        broadcastState(instance, player, true, false, DomainExpansionEntity.PHASE_HAND_SIGN, List.of());
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.DOMAIN_HAND_SIGN, SoundSource.PLAYERS, 2.5f, 1.0f);
        return true;
    }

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
                // La bulle invisible (BARRIER) et l'espace interieur vide sont deja crees des le debut de la transition
                if (!instance.terrainAndShellBuilt) {
                    flattenInteriorAndSealShell(instance);
                    stabilizeEntitiesInsideBubble(instance);
                    instance.terrainAndShellBuilt = true;
                }
                discardDomainGeneratedItems(instance);
                wrapOwnerForInfiniteWalk(instance, owner, t);
                if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_WARP_TRANSITION, t - HAND_SIGN_END);
                owner.resetFallDistance();
                if (t == HAND_SIGN_END + 1) {
                    broadcastState(instance, owner, false, false, DomainExpansionEntity.PHASE_WARP_TRANSITION, List.of());
                    playAtCenter(instance, ModSounds.DOMAIN_WARP, 3.0f);
                }
            } else if (t <= ACTIVE_END) {
                // Transition directe WARP -> ACTIVE (aucun Impact Frame ni flash blanc)
                if (!instance.terrainAndShellBuilt) {
                    flattenInteriorAndSealShell(instance);
                    stabilizeEntitiesInsideBubble(instance);
                    instance.terrainAndShellBuilt = true;
                }
                discardDomainGeneratedItems(instance);
                wrapOwnerForInfiniteWalk(instance, owner, t);
                if (visual != null) visual.setDomainPhase(DomainExpansionEntity.PHASE_ACTIVE, t - WARP_TRANSITION_END);
                owner.resetFallDistance();
                if ((t - WARP_TRANSITION_END) % 70 == 1) {
                    playAtCenter(instance, ModSounds.DOMAIN_AMBIENT, 2.2f);
                }
                if (t % 5 == 0 || t == WARP_TRANSITION_END + 1) {
                    broadcastState(instance, owner, false, true, DomainExpansionEntity.PHASE_ACTIVE, collectCapturedIds(instance));
                }
            } else {
                // Fermeture immediate sans phase de Fracture + retour a la position de depart
                cleanupInstance(instance, owner);
                it.remove();
            }
        }
    }

    private static void wrapOwnerForInfiniteWalk(DomainInstance instance, ServerPlayer owner, int tick) {
        if (tick - instance.lastWrapTick < 2) {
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

        AABB dropBox = new AABB(instance.centerVec, instance.centerVec).inflate(DOMAIN_RADIUS + 5.0);
        instance.preExistingItemIds.clear();
        for (ItemEntity item : instance.level.getEntitiesOfClass(ItemEntity.class, dropBox)) {
            instance.preExistingItemIds.add(item.getUUID());
        }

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

    private static void playAtCenter(DomainInstance instance, net.minecraft.sounds.SoundEvent sound, float volume) {
        instance.level.playSound(null, instance.centerVec.x, instance.centerVec.y, instance.centerVec.z, sound, SoundSource.PLAYERS, volume, 1.0f);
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
                visual.discard();
            }

            if (owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == instance.level) {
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
            if (owner != null) {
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
