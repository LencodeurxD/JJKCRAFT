package com.jjkcraft.client.combat;

import com.jjkcraft.client.audio.DomainVoidSound;
import com.jjkcraft.client.audio.SukunaDomainMusicSound;
import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.MalevolentShrineManager;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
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

    // Victime (ennemi) prise dans le Vide Illimite de Gojo : paralysee tant que le domaine tient
    private static boolean localGojoVictim = false;
    private static boolean paralysisLockSet = false;
    private static float paralysisYaw = 0.0f;
    private static float paralysisPitch = 0.0f;

    private static boolean viewerInsideVoidDomain = false;
    private static boolean playerInsideVoidDomain = false;
    private static int insideDomainEntityId = -1;
    private static int insideDomainPhase = -1;
    private static double voidDomainCenterX = 0.0;
    private static double voidDomainCenterY = 0.0;
    private static double voidDomainCenterZ = 0.0;
    private static double voidDomainRadius = 20.0;
    private static boolean voidDomainCenterKnown = false;

    private static final List<DomainVoidSound> ACTIVE_VOID_SOUNDS = new ArrayList<>();
    private static SukunaDomainMusicSound sukunaDomainMusic;
    private static final Set<Integer> HAND_SIGN_PLAYED_IDS = new HashSet<>();
    private static final Set<Integer> WARP_PLAYED_IDS = new HashSet<>();
    private static final Set<Integer> MEMORY_STARTED_IDS = new HashSet<>();
    private static final Set<Integer> MUSIC_EXITED_IDS = new HashSet<>();
    private static final Set<Integer> MUSIC_FINISHED_IDS = new HashSet<>();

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

        if (!isSukuna) {
            syncVoidDomainView(mc);
        }

        if (isSukuna) {
            if (payload.handSignActive()) {
                startSukunaDomainMusic(mc);
            } else if (payload.phase() == MalevolentShrineManager.PHASE_SUKUNA_COLLAPSING) {
                stopSukunaDomainMusic();
            }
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
        } else if (!isSukuna) {
            if (!localSukunaDomain) {
                titleTicks = -1;
            }
        }

        CAPTURED_ENTITY_IDS.clear();
        List<Integer> ids = payload.capturedEntityIds();
        if (ids != null) {
            CAPTURED_ENTITY_IDS.addAll(ids);
        }

        if (!isSukuna) {
            boolean wasVictim = localGojoVictim;
            boolean nowVictim = localId >= 0
                && payload.casterEntityId() != localId
                && ids != null
                && ids.contains(localId);
            localGojoVictim = nowVictim;
            if (nowVictim && !wasVictim && payload.phase() == DomainExpansionEntity.PHASE_WARP_TRANSITION
                    && playerInsideVoidDomain && !DomainMemoryHud.isActive()
                    && (insideDomainEntityId < 0 || MEMORY_STARTED_IDS.add(insideDomainEntityId))) {
                // Debut de la transition : le defilement des souvenirs commence
                DomainMemoryHud.start();
            } else if (!nowVictim || !playerInsideVoidDomain) {
                DomainMemoryHud.stop();
                paralysisLockSet = false;
            }
        }
    }

    /** Vrai si le joueur local est un ennemi fige a l'interieur du Vide Illimite de Gojo. */
    public static boolean isLocalParalyzed() { return localGojoVictim && playerInsideVoidDomain; }
    public static boolean isLocalGojoVictim() { return localGojoVictim; }

    /**
     * Paralysie complete : plus aucune touche de deplacement ni d'action, camera verrouillee.
     * A appeler a chaque tick client tant que isLocalParalyzed() est vrai.
     */
    public static void applyParalysis(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        Options o = mc.options;
        o.keyUp.setDown(false);
        o.keyDown.setDown(false);
        o.keyLeft.setDown(false);
        o.keyRight.setDown(false);
        o.keyJump.setDown(false);
        o.keySprint.setDown(false);
        o.keyShift.setDown(false);
        o.keyAttack.setDown(false);
        o.keyUse.setDown(false);
        while (o.keyAttack.consumeClick()) { }
        while (o.keyUse.consumeClick()) { }
        for (int i = 0; i < o.keyHotbarSlots.length; i++) {
            while (o.keyHotbarSlots[i].consumeClick()) { }
        }
        if (!paralysisLockSet) {
            paralysisYaw = player.getYRot();
            paralysisPitch = player.getXRot();
            paralysisLockSet = true;
        }
        player.setYRot(paralysisYaw);
        player.setXRot(paralysisPitch);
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
            voidDomainCenterKnown = true;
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
            if (insideDomainEntityId >= 0 && insideDomainPhase == DomainExpansionEntity.PHASE_ACTIVE && hasActiveSound(insideDomainEntityId, DomainExpansionEntity.PHASE_ACTIVE)) {
                MUSIC_EXITED_IDS.add(insideDomainEntityId);
            }
            playerInsideVoidDomain = false;
            insideDomainEntityId = -1;
            insideDomainPhase = -1;
            clearVoidDomainView();
            stopAllVoidSounds(mc);
            DomainMemoryHud.stop();
            paralysisLockSet = false;
            return;
        }

        pruneFinishedVoidSounds(mc);

        Vec3 eye = mc.player.getEyePosition();
        List<DomainExpansionEntity> domains = mc.level.getEntitiesOfClass(
            DomainExpansionEntity.class,
            mc.player.getBoundingBox().inflate(48.0)
        );
        DomainExpansionEntity insideDomain = null;
        double insideDist = Double.MAX_VALUE;
        for (DomainExpansionEntity domain : domains) {
            int phase = domain.getPhase();
            if (phase != DomainExpansionEntity.PHASE_HAND_SIGN
                    && phase != DomainExpansionEntity.PHASE_WARP_TRANSITION
                    && phase != DomainExpansionEntity.PHASE_ACTIVE) {
                continue;
            }
            double r = domain.getDomainRadius();
            Vec3 center = domain.position();
            double dist = eye.distanceTo(center);
            if (dist <= r - 0.5) {
                insideDomain = domain;
                insideDist = dist;
                break;
            }
        }

        if (insideDomain == null) {
            if (insideDomainEntityId >= 0 && insideDomainPhase == DomainExpansionEntity.PHASE_ACTIVE
                    && hasActiveSound(insideDomainEntityId, DomainExpansionEntity.PHASE_ACTIVE)) {
                MUSIC_EXITED_IDS.add(insideDomainEntityId);
            }
            playerInsideVoidDomain = false;
            insideDomainEntityId = -1;
            insideDomainPhase = -1;
            clearVoidDomainView();
            stopAllVoidSounds(mc);
            DomainMemoryHud.stop();
            paralysisLockSet = false;
            if (!localSukunaDomain) {
                titleTicks = -1;
            }
            if (domains.isEmpty()) {
                HAND_SIGN_PLAYED_IDS.clear();
                WARP_PLAYED_IDS.clear();
                MEMORY_STARTED_IDS.clear();
                MUSIC_EXITED_IDS.clear();
                MUSIC_FINISHED_IDS.clear();
            }
            return;
        }

        int entityId = insideDomain.getId();
        int phase = insideDomain.getPhase();
        double radius = insideDomain.getDomainRadius();
        Vec3 center = insideDomain.position();

        if (insideDomainEntityId >= 0 && insideDomainEntityId != entityId) {
            stopAllVoidSounds(mc);
        }

        playerInsideVoidDomain = true;
        insideDomainEntityId = entityId;
        insideDomainPhase = phase;

        if (phase == DomainExpansionEntity.PHASE_WARP_TRANSITION || phase == DomainExpansionEntity.PHASE_ACTIVE) {
            updateVoidDomainView(true, center.x, center.y, center.z, radius);
        } else {
            clearVoidDomainView();
        }

        if (phase == DomainExpansionEntity.PHASE_WARP_TRANSITION
                && localGojoVictim
                && !DomainMemoryHud.isActive()
                && MEMORY_STARTED_IDS.add(entityId)) {
            DomainMemoryHud.start();
        }

        syncVoidDomainAudio(mc, insideDomain, insideDist, radius);
    }

    private static void syncVoidDomainAudio(Minecraft mc, DomainExpansionEntity domain, double dist, double radius) {
        SoundManager soundManager = mc.getSoundManager();
        if (soundManager == null) {
            return;
        }
        int entityId = domain.getId();
        int phase = domain.getPhase();
        stopVoidSoundsExceptPhase(mc, entityId, phase);

        if (phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
            if (domain.getOwnerEntityId() >= 0 && HAND_SIGN_PLAYED_IDS.add(entityId)) {
                startVoidSound(soundManager, entityId, phase, ModSounds.DOMAIN_HAND_SIGN, SoundSource.PLAYERS, 1.0f);
            }
        } else if (phase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            if (WARP_PLAYED_IDS.add(entityId)) {
                startVoidSound(soundManager, entityId, phase, ModSounds.DOMAIN_WARP, SoundSource.PLAYERS, 1.0f);
            }
        } else if (phase == DomainExpansionEntity.PHASE_ACTIVE) {
            if (!MUSIC_FINISHED_IDS.contains(entityId) && !hasActiveSound(entityId, DomainExpansionEntity.PHASE_ACTIVE)) {
                if (!MUSIC_EXITED_IDS.contains(entityId) || dist <= radius - 1.0) {
                    MUSIC_EXITED_IDS.remove(entityId);
                    startVoidSound(soundManager, entityId, phase, ModSounds.DOMAIN_MUSIC, SoundSource.RECORDS, 1.0f);
                }
            }
        }
    }

    private static void startSukunaDomainMusic(Minecraft mc) {
        if (sukunaDomainMusic != null && !sukunaDomainMusic.isStopped()) {
            return;
        }
        sukunaDomainMusic = new SukunaDomainMusicSound();
        mc.getSoundManager().play(sukunaDomainMusic);
    }

    public static void startLocalSukunaDomainMusic() {
        startSukunaDomainMusic(Minecraft.getInstance());
    }

    private static void stopSukunaDomainMusic() {
        if (sukunaDomainMusic == null) {
            return;
        }
        sukunaDomainMusic.fadeOut();
    }

    private static void stopVoidSoundsExceptPhase(Minecraft mc, int entityId, int phase) {
        if (ACTIVE_VOID_SOUNDS.isEmpty()) {
            return;
        }
        SoundManager soundManager = mc != null ? mc.getSoundManager() : null;
        Iterator<DomainVoidSound> it = ACTIVE_VOID_SOUNDS.iterator();
        while (it.hasNext()) {
            DomainVoidSound sound = it.next();
            if (sound.getDomainEntityId() != entityId || sound.getExpectedPhase() != phase) {
                sound.requestStop();
                if (soundManager != null) {
                    soundManager.stop(sound);
                }
                it.remove();
            }
        }
    }

    private static void startVoidSound(
        SoundManager soundManager,
        int entityId,
        int phase,
        SoundEvent event,
        SoundSource source,
        float volume
    ) {
        DomainVoidSound sound = new DomainVoidSound(entityId, phase, event, source, volume);
        ACTIVE_VOID_SOUNDS.add(sound);
        soundManager.play(sound);
    }

    private static boolean hasActiveSound(int entityId, int phase) {
        for (DomainVoidSound sound : ACTIVE_VOID_SOUNDS) {
            if (sound.getDomainEntityId() == entityId && sound.getExpectedPhase() == phase && !sound.isStopped()) {
                return true;
            }
        }
        return false;
    }

    private static void pruneFinishedVoidSounds(Minecraft mc) {
        SoundManager soundManager = mc != null ? mc.getSoundManager() : null;
        Iterator<DomainVoidSound> it = ACTIVE_VOID_SOUNDS.iterator();
        while (it.hasNext()) {
            DomainVoidSound sound = it.next();
            boolean stopped = sound.isStopped() || (soundManager != null && !soundManager.isActive(sound));
            if (stopped) {
                if (sound.getExpectedPhase() == DomainExpansionEntity.PHASE_ACTIVE
                        && playerInsideVoidDomain
                        && insideDomainEntityId == sound.getDomainEntityId()
                        && insideDomainPhase == DomainExpansionEntity.PHASE_ACTIVE) {
                    MUSIC_FINISHED_IDS.add(sound.getDomainEntityId());
                }
                it.remove();
            }
        }
    }

    private static void stopAllVoidSounds(Minecraft mc) {
        if (ACTIVE_VOID_SOUNDS.isEmpty()) {
            return;
        }
        SoundManager soundManager = mc != null ? mc.getSoundManager() : null;
        for (DomainVoidSound sound : ACTIVE_VOID_SOUNDS) {
            sound.requestStop();
            if (soundManager != null) {
                soundManager.stop(sound);
            }
        }
        ACTIVE_VOID_SOUNDS.clear();
    }

    public static boolean shouldKeepVoidSoundPlaying(int entityId, int expectedPhase) {
        return playerInsideVoidDomain
            && insideDomainEntityId == entityId
            && insideDomainPhase == expectedPhase;
    }

    /** Vrai si le joueur (physiquement) est a l'interieur du dome de Gojo (y compris pendant les souvenirs). */
    public static boolean isPlayerInsideVoidDomain() {
        return playerInsideVoidDomain;
    }

    /**
     * Pendant le monde d'ailleurs (camera locale posee hors du domaine, voir DomainWorldTour), le spectateur est
     * considere comme EXTERIEUR : le terrain, les mobs et les particules du monde d'ailleurs ne sont pas caches.
     * Tous les mixins du domaine passent par ici ou par isInsideVoidDomainBounds.
     */
    public static boolean isViewerInsideVoidDomain() {
        return viewerInsideVoidDomain && !DomainWorldTour.isActive();
    }

    /** Dernier centre connu du domaine ; null si aucun domaine n'a encore ete vu. */
    public static Vec3 getVoidDomainCenter() {
        return voidDomainCenterKnown ? new Vec3(voidDomainCenterX, voidDomainCenterY, voidDomainCenterZ) : null;
    }

    public static double getVoidDomainRadius() {
        return voidDomainRadius;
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
        if (!viewerInsideVoidDomain || DomainWorldTour.isActive()) {
            return true;
        }
        double dx = x - voidDomainCenterX;
        double dy = y - voidDomainCenterY;
        double dz = z - voidDomainCenterZ;
        double maxDist = voidDomainRadius + 1.5;
        return (dx * dx + dy * dy + dz * dz) <= (maxDist * maxDist);
    }

    public static void tick() {
        DomainMemoryHud.tick();
        if (!isLocalParalyzed()) {
            paralysisLockSet = false;
        }
        if (anySukunaDomainActive && sukunaDomainStartMs > 0L
                && System.currentTimeMillis() - sukunaDomainStartMs > MalevolentShrineManager.ACTIVE_DURATION_NS / 1_000_000L + 3_000L) {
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
        return (System.currentTimeMillis() - sukunaDomainStartMs) / 1000.0;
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
        if (sukunaDomainMusic != null) {
            sukunaDomainMusic.requestStop();
            Minecraft.getInstance().getSoundManager().stop(sukunaDomainMusic);
            sukunaDomainMusic = null;
        }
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
        localGojoVictim = false;
        paralysisLockSet = false;
        stopAllVoidSounds(Minecraft.getInstance());
        DomainMemoryHud.reset();
        playerInsideVoidDomain = false;
        insideDomainEntityId = -1;
        insideDomainPhase = -1;
        HAND_SIGN_PLAYED_IDS.clear();
        WARP_PLAYED_IDS.clear();
        MEMORY_STARTED_IDS.clear();
        MUSIC_EXITED_IDS.clear();
        MUSIC_FINISHED_IDS.clear();
        voidDomainCenterKnown = false;
        clearVoidDomainView();
        REMOTE_SIGNS.clear();
        CAPTURED_ENTITY_IDS.clear();
    }
}
