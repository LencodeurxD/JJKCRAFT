package com.jjkcraft.client.combat;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.spell.MalevolentShrineManager;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DomainClientState {
    public static final RenderStateDataKey<Boolean> OUTSIDE_VOID_DOMAIN_KEY =
        RenderStateDataKey.create(() -> "jjkcraft:outside_void_domain");

    private static boolean localDomainActive = false;
    private static boolean localHandSignActive = false;
    private static boolean localSukunaDomain = false;
    private static boolean anySukunaDomainActive = false;
    private static long sukunaDomainStartMs = 0L;
    private static int localDomainPhase = DomainExpansionEntity.PHASE_HAND_SIGN;
    private static float localSignBlend = 0.0f;
    private static int localSignTicks = 0;
    private static int localWarpTicks = 0;
    private static int titleTicks = -1;

    private static boolean viewerInsideVoidDomain = false;
    private static double voidDomainCenterX = 0.0;
    private static double voidDomainCenterY = 0.0;
    private static double voidDomainCenterZ = 0.0;
    private static double voidDomainRadius = 20.0;

    private static final Map<Integer, RemoteSign> REMOTE_SIGNS = new HashMap<>();
    private static final Set<Integer> CAPTURED_ENTITY_IDS = new HashSet<>();

    public static final class RemoteSign {
        public boolean active;
        public boolean sukuna;
        public float blend;
        public int ticks;
    }

    private DomainClientState() {}

    public static void onPayload(DomainStatePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        int localId = mc.player != null ? mc.player.getId() : -1;
        boolean isSukuna = payload.phase() >= MalevolentShrineManager.PHASE_SUKUNA_HAND_SIGN;
        boolean wasLocalActive = localDomainActive;

        if (isSukuna) {
            if (payload.domainActive()) {
                anySukunaDomainActive = true;
                sukunaDomainStartMs = System.currentTimeMillis();
            } else if (payload.phase() == MalevolentShrineManager.PHASE_SUKUNA_COLLAPSING) {
                anySukunaDomainActive = false;
                sukunaDomainStartMs = 0L;
            }
        }

        if (payload.casterEntityId() == localId) {
            localHandSignActive = payload.handSignActive();
            localDomainActive = payload.domainActive();
            localDomainPhase = payload.phase();
            localSukunaDomain = isSukuna;
            if (payload.handSignActive()) {
                localSignTicks = 0;
            }
            if (payload.phase() == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
                localWarpTicks = 0;
            }
            if (!isSukuna && !payload.domainActive() && payload.phase() == DomainExpansionEntity.PHASE_HAND_SIGN) {
                clearVoidDomainView();
            }
        } else {
            RemoteSign sign = REMOTE_SIGNS.computeIfAbsent(payload.casterEntityId(), ignored -> new RemoteSign());
            sign.active = payload.handSignActive();
            sign.sukuna = isSukuna;
            if (payload.handSignActive()) {
                sign.ticks = 0;
            }
        }

        if (isSukuna && payload.phase() == MalevolentShrineManager.PHASE_SUKUNA_IMPACT && payload.domainActive()) {
            titleTicks = 0;
        } else if (!isSukuna && !wasLocalActive && payload.phase() == DomainExpansionEntity.PHASE_ACTIVE && payload.domainActive()) {
            titleTicks = 0;
        }

        CAPTURED_ENTITY_IDS.clear();
        List<Integer> ids = payload.capturedEntityIds();
        if (ids != null) {
            CAPTURED_ENTITY_IDS.addAll(ids);
        }
    }

    public static void updateVoidDomainView(boolean inside, double cx, double cy, double cz, double radius) {
        if (inside) {
            if (!viewerInsideVoidDomain) {
                // Efface les particules deja en vol (feuilles qui tombent, etc.) a l'entree du domaine.
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.particleEngine != null) {
                    mc.particleEngine.clearParticles();
                }
            }
            viewerInsideVoidDomain = true;
            voidDomainCenterX = cx;
            voidDomainCenterY = cy;
            voidDomainCenterZ = cz;
            voidDomainRadius = radius;
        } else if (isMatchingVoidDomain(cx, cy, cz)) {
            clearVoidDomainView();
        }
    }

    public static void clearVoidDomainView() {
        viewerInsideVoidDomain = false;
    }

    public static void syncVoidDomainView(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            clearVoidDomainView();
            return;
        }
        Vec3 eye = mc.player.getEyePosition();
        List<DomainExpansionEntity> domains = mc.level.getEntitiesOfClass(
            DomainExpansionEntity.class,
            mc.player.getBoundingBox().inflate(48.0)
        );
        for (DomainExpansionEntity domain : domains) {
            int phase = domain.getPhase();
            if (phase != DomainExpansionEntity.PHASE_WARP_TRANSITION
                    && phase != DomainExpansionEntity.PHASE_ACTIVE) {
                continue;
            }
            double r = domain.getDomainRadius();
            Vec3 center = domain.position();
            if (eye.distanceTo(center) <= r + 1.5) {
                updateVoidDomainView(true, center.x, center.y, center.z, r);
                return;
            }
        }
        clearVoidDomainView();
    }

    public static boolean isViewerInsideVoidDomain() {
        return viewerInsideVoidDomain;
    }

    public static boolean isMatchingVoidDomain(double cx, double cy, double cz) {
        if (!viewerInsideVoidDomain) {
            return false;
        }
        double dx = cx - voidDomainCenterX;
        double dy = cy - voidDomainCenterY;
        double dz = cz - voidDomainCenterZ;
        return (dx * dx + dy * dy + dz * dz) < 1.0;
    }

    public static boolean isInsideVoidDomainBounds(double x, double y, double z) {
        if (!viewerInsideVoidDomain) {
            return true;
        }
        double dx = x - voidDomainCenterX;
        double dy = y - voidDomainCenterY;
        double dz = z - voidDomainCenterZ;
        double maxDist = voidDomainRadius + 1.5;
        return (dx * dx + dy * dy + dz * dz) <= (maxDist * maxDist);
    }

    public static void tick() {
        if (anySukunaDomainActive && sukunaDomainStartMs > 0L
                && System.currentTimeMillis() - sukunaDomainStartMs > 38_500L) {
            anySukunaDomainActive = false;
            sukunaDomainStartMs = 0L;
            if (localSukunaDomain) {
                localDomainActive = false;
                localHandSignActive = false;
            }
        }
        if (titleTicks >= 0) {
            titleTicks++;
            if (titleTicks > 100) {
                titleTicks = -1;
            }
        }

        if (localHandSignActive) {
            localSignBlend = Math.min(1.0f, localSignBlend + 0.18f);
            localSignTicks++;
        } else {
            localSignBlend = Math.max(0.0f, localSignBlend - 0.18f);
            if (localSignBlend == 0.0f) {
                localSignTicks = 0;
            }
        }

        if (localDomainPhase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            localWarpTicks++;
        } else {
            localWarpTicks = 0;
        }

        REMOTE_SIGNS.values().removeIf(sign -> {
            if (sign.active) {
                sign.blend = Math.min(1.0f, sign.blend + 0.18f);
                sign.ticks++;
            } else {
                sign.blend = Math.max(0.0f, sign.blend - 0.18f);
            }
            return !sign.active && sign.blend <= 0.0f;
        });
    }

    public static int getTitleTicks() { return titleTicks; }

    public static double getSukunaElapsedSec() {
        if (!anySukunaDomainActive || sukunaDomainStartMs <= 0L) {
            return -1.0;
        }
        return MalevolentShrineManager.CAST_DURATION_SEC
                + (System.currentTimeMillis() - sukunaDomainStartMs) / 1000.0;
    }

    public static boolean isLocalDomainActive() { return localDomainActive; }
    public static boolean isLocalSukunaDomain() { return localSukunaDomain; }
    public static boolean isAnySukunaDomainActive() { return anySukunaDomainActive; }

    public static boolean hasAnySukunaSign() {
        if (localSukunaDomain && localSignBlend > 0.02f) return true;
        for (RemoteSign s : REMOTE_SIGNS.values()) {
            if (s.sukuna && s.blend > 0.02f) return true;
        }
        return false;
    }

    public static boolean isWarpTransitionActive() { return localDomainPhase == DomainExpansionEntity.PHASE_WARP_TRANSITION; }
    public static int getLocalWarpTicks() { return localWarpTicks; }
    public static boolean isLocalHandSignVisible() { return localSignBlend > 0.02f; }
    public static float getLocalSignBlend() { return localSignBlend; }
    public static int getLocalSignTicks() { return localSignTicks; }
    public static RemoteSign getRemoteSign(int entityId) { return REMOTE_SIGNS.get(entityId); }
    public static Set<Integer> getCapturedEntityIds() { return CAPTURED_ENTITY_IDS; }
    public static boolean isEntityCaptured(int entityId) { return CAPTURED_ENTITY_IDS.contains(entityId); }

    public static void reset() {
        localDomainActive = false;
        localHandSignActive = false;
        localSukunaDomain = false;
        anySukunaDomainActive = false;
        sukunaDomainStartMs = 0L;
        localDomainPhase = DomainExpansionEntity.PHASE_HAND_SIGN;
        localSignBlend = 0.0f;
        localSignTicks = 0;
        localWarpTicks = 0;
        titleTicks = -1;
        clearVoidDomainView();
        REMOTE_SIGNS.clear();
        CAPTURED_ENTITY_IDS.clear();
    }
}
