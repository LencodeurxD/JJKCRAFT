package com.jjkcraft.client.render;

import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.DomainWorldTour;
import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.spell.DomainExpansionManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renderer 3D GLSL de Muryokusho (JJKCRAFT · Minecraft 26.3).
 * - Aucun sprite pixel art : utilise uniquement les shaders GLSL de JjkcraftDomainPipelines.
 * - PHASE_WARP_TRANSITION : dome noir centre sur la camera + 56 faisceaux 3D physiques.
 * - PHASE_ACTIVE : ciel cosmique infini centre sur la camera + Trou Noir lointain dans le ciel.
 * - Aucune phase d'Impact ni de Fracture.
 */
public class DomainExpansionEntityRenderer extends EntityRenderer<DomainExpansionEntity, DomainExpansionRenderState> {
    private static final float SKYBOX_RADIUS = 56.0f;
    private static final int WARP_BEAM_COUNT = 90;

    // Bulle d'encre (naissance pendant le signe de main, disparition a la fin du domaine)
    private static final float ACTIVE_TICKS = DomainExpansionManager.ACTIVE_END - DomainExpansionManager.WARP_TRANSITION_END;
    private static final float INK_BIRTH_TICKS = DomainExpansionManager.HAND_SIGN_END - 4;
    // L'encre est completement noire quelques ticks AVANT la fin du deblayage des blocs (tout ce qui disparait reste cache)
    private static final float INK_COVER_TICKS = INK_BIRTH_TICKS - 6.0f;
    private static final float INK_FADE_TICKS = 28.0f;
    // L'encre finit de tout recouvrir avec de la marge avant la fin du domaine (le monde est restaure juste apres)
    private static final float COLLAPSE_INK_LEAD_TICKS = 46.0f;
    private static final float COLLAPSE_INK_TICKS = 36.0f;
    // Bulle d'encre collee a la camera (1re personne) : recouvre TOUT, y compris les blocs proches du joueur,
    // contrairement a la grande coque a ~19 blocs devant laquelle les blocs restants restaient visibles.
    private static final float COCOON_RADIUS = 0.28f;
    // Monde d'ailleurs : le fond de la transition est colle a la camera (le shader ne depend que de la direction),
    // pour que TOUT le terrain d'ailleurs soit derriere lui et se voie a travers sa transparence.
    private static final float GHOST_DOME_RADIUS = 0.45f;
    private static final float GROUND_LOCAL_Y = -0.46f;
    // Inclinaison des faisceaux : meme point de fuite que le fond du tunnel, l'anneau noir et le Trou Noir
    private static final float BEAM_TILT_RAD = (float) Math.atan2(0.30, 0.95);
    private static final float WORLD_FADE_IN_TICKS = 60.0f;
    private static final int[][] WARP_COLORS = {
        {147, 51, 234},
        {244, 63, 94},
        {217, 70, 239},
        {192, 38, 211},
        {255, 228, 246}
    };

    public DomainExpansionEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected boolean affectedByCulling(DomainExpansionEntity entity) {
        return false;
    }

    @Override
    public DomainExpansionRenderState createRenderState() {
        return new DomainExpansionRenderState();
    }

    @Override
    public void extractRenderState(DomainExpansionEntity entity, DomainExpansionRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.phase = entity.getPhase();
        state.ageTicks = entity.getClientVisualTicks() + partialTick;
        state.phaseTicks = entity.getClientPhaseTicks() + partialTick;
        state.radius = entity.getDomainRadius();
        state.facingYaw = entity.getFacingYaw();
        state.capturedOffsets.clear();

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            // la camera peut etre ailleurs que sur le joueur (visite du monde des faux souvenirs)
            net.minecraft.world.entity.Entity viewEntity = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
            Vec3 eye = viewEntity.getEyePosition(partialTick);
            Vec3 entPos = entity.getPosition(partialTick);
            state.camRelX = (float) (eye.x - entPos.x);
            state.camRelY = (float) (eye.y - entPos.y);
            state.camRelZ = (float) (eye.z - entPos.z);
            // Double exposition : la camera est ailleurs (cote client seulement), la transition se pose par-dessus
            // (quelle que soit la phase : la camera distante ne doit JAMAIS voir le domaine de l'exterieur)
            state.ghostView = DomainWorldTour.isActive();
            state.ghostOpacity = state.ghostView ? DomainWorldTour.ghostOpacity(partialTick) : 0.0f;
            state.viewerInside = state.ghostView || eye.distanceTo(entPos) <= (state.radius - 0.5);
            state.firstPerson = state.ghostView || mc.options.getCameraType().isFirstPerson();
            if (state.viewerInside) {
                state.skyOffsetX = (float) (eye.x - entPos.x);
                state.skyOffsetY = (float) (eye.y - entPos.y);
                state.skyOffsetZ = (float) (eye.z - entPos.z);
            } else {
                state.skyOffsetX = 0.0f;
                state.skyOffsetY = 0.0f;
                state.skyOffsetZ = 0.0f;
            }
            if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION
                    || state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
                DomainClientState.updateVoidDomainView(state.viewerInside, entPos.x, entPos.y, entPos.z, state.radius);
            } else if (DomainClientState.isMatchingVoidDomain(entPos.x, entPos.y, entPos.z)) {
                DomainClientState.clearVoidDomainView();
            }
        } else {
            state.viewerInside = false;
            state.firstPerson = false;
            state.ghostView = false;
            state.ghostOpacity = 0.0f;
            state.camRelX = 0.0f;
            state.camRelY = 0.0f;
            state.camRelZ = 0.0f;
            state.skyOffsetX = 0.0f;
            state.skyOffsetY = 0.0f;
            state.skyOffsetZ = 0.0f;
            DomainClientState.clearVoidDomainView();
        }
    }

    @Override
    public void submit(
        DomainExpansionRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        CameraRenderState cameraState
    ) {
        super.submit(state, poseStack, collector, cameraState);
        // Monde d'ailleurs : la camera est hors du domaine, qui ne doit pas apparaitre de l'exterieur.
        // Seules la transition (camera-centree) et l'encre noire du debut sont dessinees.
        if (state.ghostView
                && state.phase != DomainExpansionEntity.PHASE_HAND_SIGN
                && state.phase != DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            return;
        }
        float r = state.radius;
        Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);

        // --- Bulle d'encre : nait pendant le signe de main, s'efface au debut de la transition,
        //     revient recouvrir la bulle juste avant la fin du domaine ---
        float inkCoverage = 0.0f;
        float inkAlpha = 1.0f;
        if (state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
            inkCoverage = smooth01(state.phaseTicks / INK_COVER_TICKS);
        } else if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            inkCoverage = 1.0f;
            inkAlpha = 1.0f - smooth01(state.phaseTicks / INK_FADE_TICKS);
        } else if (state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
            inkCoverage = smooth01((state.phaseTicks - (ACTIVE_TICKS - COLLAPSE_INK_LEAD_TICKS)) / COLLAPSE_INK_TICKS);
        } else if (state.phase == DomainExpansionEntity.PHASE_COLLAPSING) {
            // Disparition = naissance a l'envers : l'encre se retire et laisse revoir le monde
            inkCoverage = 1.0f - smooth01(state.phaseTicks / COLLAPSE_INK_TICKS);
        }
        if (state.ghostView && state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
            // la camera est deja ailleurs mais la transition n'a pas commence : tout reste noir
            inkCoverage = 1.0f;
            inkAlpha = 1.0f;
        }
        // Vu de l'exterieur : uniquement une bulle d'encre noire opaque (aucun effet interieur visible).
        if (!state.viewerInside) {
            if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION
                    || state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
                inkCoverage = 1.0f;
                inkAlpha = 1.0f;
            }
            renderInkDome(poseStack, collector, r - 0.90f, inkCoverage, inkAlpha,
                false, state.camRelX, state.camRelY, state.camRelZ, true);
            return;
        }

        // L'encre laisse voir le monde d'ailleurs a mesure qu'il apparait
        inkAlpha *= (1.0f - state.ghostOpacity);
        if (state.firstPerson) {
            // Vu de l'interieur : l'encre est collee a la camera, donc rien du monde (blocs en train de disparaitre,
            // blocs restaures a la fin) ne peut s'afficher devant elle.
            poseStack.pushPose();
            poseStack.translate(state.camRelX, state.camRelY, state.camRelZ);
            renderInkDome(poseStack, collector, COCOON_RADIUS, inkCoverage, inkAlpha,
                true, 0.0f, 0.0f, 0.0f, false);
            poseStack.popPose();
        } else {
            renderInkDome(poseStack, collector, r - 0.90f, inkCoverage, inkAlpha,
                true, state.camRelX, state.camRelY, state.camRelZ, true);
        }

        if (state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
            return;
        }

        if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            float p = Mth.clamp(state.phaseTicks / (float) (DomainExpansionManager.WARP_TRANSITION_END - DomainExpansionManager.HAND_SIGN_END), 0.0f, 1.0f);
            poseStack.pushPose();
            poseStack.translate(state.skyOffsetX, state.skyOffsetY, state.skyOffsetZ);
            float domeRadius = state.ghostView ? GHOST_DOME_RADIUS : SKYBOX_RADIUS;
            renderWarpField3D(poseStack, collector, domeRadius, r, state.facingYaw, p, state.ghostOpacity);
            poseStack.popPose();
            return;
        }

        if (state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
            // Le monde du vide se leve doucement depuis le noir (pas de flash blanc)
            int worldLight = Math.round(255.0f * (0.04f + 0.96f * smooth01(state.phaseTicks / WORLD_FADE_IN_TICKS)));
            poseStack.pushPose();
            poseStack.translate(state.skyOffsetX, state.skyOffsetY, state.skyOffsetZ);
            renderVoidSkyDome(poseStack, collector, SKYBOX_RADIUS, state.facingYaw, worldLight, worldLight, worldLight, 255);
            renderBlackHoleSingularity(poseStack, collector, camMat, SKYBOX_RADIUS, state.facingYaw, state.ageTicks / 20.0f);
            poseStack.popPose();
        }
    }

    private static float smooth01(float x) {
        float c = Mth.clamp(x, 0.0f, 1.0f);
        return c * c * (3.0f - 2.0f * c);
    }

    /**
     * Sphere d'encre noire : des taches naissent sur le pourtour, grossissent, se lient puis recouvrent tout.
     * Vu de l'exterieur, seule la moitie tournee vers la camera est dessinee.
     */
    private static void renderInkDome(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float radius,
        float coverage,
        float alpha,
        boolean viewerInside,
        float camX,
        float camY,
        float camZ,
        boolean withGround
    ) {
        if (coverage <= 0.004f || alpha <= 0.004f) {
            return;
        }
        final int cov = Math.round(Mth.clamp(coverage, 0.0f, 1.0f) * 255.0f);
        final int a = Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        final float camDist = Mth.sqrt(camX * camX + camY * camY + camZ * camZ);
        final boolean cullBack = !viewerInside && camDist > 1.0e-3f;
        final float cdx = cullBack ? camX / camDist : 0.0f;
        final float cdy = cullBack ? camY / camDist : 0.0f;
        final float cdz = cullBack ? camZ / camDist : 0.0f;
        final float minDot = cullBack ? Math.min(0.98f, radius / camDist) - 0.22f : -2.0f;

        collector.order(2).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_INK_DOME_TYPE, (pose, c) -> {
            int lonSteps = 48;
            int latSteps = 24;
            for (int lat = 0; lat < latSteps; lat++) {
                float phi0 = (float) (-Math.PI * 0.5 + Math.PI * (lat / (float) latSteps));
                float phi1 = (float) (-Math.PI * 0.5 + Math.PI * ((lat + 1) / (float) latSteps));
                float phiM = (phi0 + phi1) * 0.5f;
                float v0 = lat / (float) latSteps;
                float v1 = (lat + 1) / (float) latSteps;

                for (int lon = 0; lon < lonSteps; lon++) {
                    float theta0 = (float) (Math.PI * 2.0 * (lon / (float) lonSteps));
                    float theta1 = (float) (Math.PI * 2.0 * ((lon + 1) / (float) lonSteps));
                    float thetaM = (theta0 + theta1) * 0.5f;
                    if (cullBack) {
                        float nx = Mth.cos(phiM) * Mth.cos(thetaM);
                        float ny = Mth.sin(phiM);
                        float nz = Mth.cos(phiM) * Mth.sin(thetaM);
                        if (nx * cdx + ny * cdy + nz * cdz < minDot) {
                            continue;
                        }
                    }
                    float u0 = lon / (float) lonSteps;
                    float u1 = (lon + 1) / (float) lonSteps;

                    c.addVertex(pose, radius * Mth.cos(phi0) * Mth.cos(theta0), radius * Mth.sin(phi0), radius * Mth.cos(phi0) * Mth.sin(theta0))
                        .setUv(u0, v0).setColor(cov, 0, 0, a);
                    c.addVertex(pose, radius * Mth.cos(phi1) * Mth.cos(theta0), radius * Mth.sin(phi1), radius * Mth.cos(phi1) * Mth.sin(theta0))
                        .setUv(u0, v1).setColor(cov, 0, 0, a);
                    c.addVertex(pose, radius * Mth.cos(phi1) * Mth.cos(theta1), radius * Mth.sin(phi1), radius * Mth.cos(phi1) * Mth.sin(theta1))
                        .setUv(u1, v1).setColor(cov, 0, 0, a);
                    c.addVertex(pose, radius * Mth.cos(phi0) * Mth.cos(theta1), radius * Mth.sin(phi0), radius * Mth.cos(phi0) * Mth.sin(theta1))
                        .setUv(u1, v0).setColor(cov, 0, 0, a);
                }
            }

            if (!cullBack && withGround) {
                // Sol : l'encre recouvre aussi le sol (l'hemisphere du bas est projete a plat sur le sol)
                int rings = 16;
                int sectors = 48;
                float discR = radius * 0.999f;
                for (int k = 0; k < rings; k++) {
                    float psi0 = (float) (Math.PI * 0.5 * (1.0 - k / (float) rings));
                    float psi1 = (float) (Math.PI * 0.5 * (1.0 - (k + 1) / (float) rings));
                    float rho0 = Mth.cos(psi0) * discR;
                    float rho1 = Mth.cos(psi1) * discR;
                    float dv0 = 0.5f - psi0 / (float) Math.PI;
                    float dv1 = 0.5f - psi1 / (float) Math.PI;
                    for (int s = 0; s < sectors; s++) {
                        float th0 = (float) (Math.PI * 2.0 * (s / (float) sectors));
                        float th1 = (float) (Math.PI * 2.0 * ((s + 1) / (float) sectors));
                        float du0 = s / (float) sectors;
                        float du1 = (s + 1) / (float) sectors;
                        c.addVertex(pose, rho0 * Mth.cos(th0), GROUND_LOCAL_Y, rho0 * Mth.sin(th0)).setUv(du0, dv0).setColor(cov, 0, 0, a);
                        c.addVertex(pose, rho1 * Mth.cos(th0), GROUND_LOCAL_Y, rho1 * Mth.sin(th0)).setUv(du0, dv1).setColor(cov, 0, 0, a);
                        c.addVertex(pose, rho1 * Mth.cos(th1), GROUND_LOCAL_Y, rho1 * Mth.sin(th1)).setUv(du1, dv1).setColor(cov, 0, 0, a);
                        c.addVertex(pose, rho0 * Mth.cos(th1), GROUND_LOCAL_Y, rho0 * Mth.sin(th1)).setUv(du1, dv0).setColor(cov, 0, 0, a);
                    }
                }
            }
        });
    }

    private static void renderWarpField3D(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float domeRadius,
        float beamRadius,
        float facingYawDeg,
        float progress,
        float ghostOpacity
    ) {
        float envelope = Mth.sin(Math.min(1.0f, progress * 1.15f) * Mth.PI * 0.5f) * (1.0f - smooth01((progress - 0.86f) / 0.14f));
        int beamEnvelopeAlpha = Math.round(245 * envelope * (1.0f - 0.55f * ghostOpacity));

        // Fond du tunnel (traits violets/roses + anneau noir), centre sur le joueur (impossible de voir a travers)
        // La direction du tunnel (vers l'avant au lancement) est transmise au shader dans le vert et le bleu
        float yawRad = facingYawDeg * ((float) Math.PI / 180.0f);
        int fwdX = Math.round((-Mth.sin(yawRad) * 0.5f + 0.5f) * 255.0f);
        int fwdZ = Math.round((Mth.cos(yawRad) * 0.5f + 0.5f) * 255.0f);
        renderSkySphere(poseStack, collector, domeRadius, facingYawDeg,
            JjkcraftDomainPipelines.DOMAIN_WARP_BACKDROP_TYPE, Math.round(progress * 255.0f), fwdX, fwdZ,
            Math.round(255.0f * (1.0f - ghostOpacity)));

        if (beamEnvelopeAlpha <= 4) {
            return;
        }

        // Tous les faisceaux 3D filent rapidement dans la meme direction rectiligne (+Z dans l'espace oriente)
        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotateY(-facingYawDeg * ((float) Math.PI / 180.0f)).rotateX(-BEAM_TILT_RAD));
        collector.order(1).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_WARP_3D_BEAM_TYPE, (pose, c) -> {
            float maxRadial = beamRadius * 0.78f;
            float sphereBound = beamRadius * 0.86f;
            for (int i = 0; i < WARP_BEAM_COUNT; i++) {
                int h1 = ((i * 73856093) ^ 0x5F3759DF) & 0x7FFFFFFF;
                int h2 = ((i * 19349663) ^ 0x1B873593) & 0x7FFFFFFF;
                int h3 = ((i * 83492791) ^ 0x27D4EB2D) & 0x7FFFFFFF;

                float ang = ((h1 % 3600) / 3600.0f) * (Mth.PI * 2.0f);
                float radFrac = 0.18f + 0.82f * Mth.sqrt((h2 % 1000) / 1000.0f);
                float radialDist = maxRadial * radFrac;
                float bx = Mth.cos(ang) * radialDist;
                float by = Mth.sin(ang) * radialDist * 0.78f + beamRadius * 0.08f;

                float crossSq = bx * bx + by * by;
                if (crossSq >= sphereBound * sphereBound - 4.0f) {
                    continue;
                }
                float zSpan = Mth.sqrt(sphereBound * sphereBound - crossSq);
                float halfW = 0.07f + ((h3 % 100) / 100.0f) * 0.14f;
                float uStart = (h1 % 1000) / 250.0f;
                float uEnd = uStart + zSpan * 0.24f;
                float zMid1 = -zSpan * 0.65f;
                float zMid2 = zSpan * 0.65f;
                float uMid1 = Mth.lerp(0.175f, uStart, uEnd);
                float uMid2 = Mth.lerp(0.825f, uStart, uEnd);

                int[] col = WARP_COLORS[i % WARP_COLORS.length];
                int rCol = col[0];
                int gCol = col[1];
                int bCol = col[2];

                emitCrossedBeamSegment(pose, c, bx, by, -zSpan, zMid1, halfW, uStart, uMid1, rCol, gCol, bCol, 0, beamEnvelopeAlpha);
                emitCrossedBeamSegment(pose, c, bx, by, zMid1, zMid2, halfW, uMid1, uMid2, rCol, gCol, bCol, beamEnvelopeAlpha, beamEnvelopeAlpha);
                emitCrossedBeamSegment(pose, c, bx, by, zMid2, zSpan, halfW, uMid2, uEnd, rCol, gCol, bCol, beamEnvelopeAlpha, 0);
            }
        });
        poseStack.popPose();
    }

    private static void emitCrossedBeamSegment(
        PoseStack.Pose pose,
        VertexConsumer c,
        float bx,
        float by,
        float z0,
        float z1,
        float halfW,
        float u0,
        float u1,
        int r,
        int g,
        int b,
        int a0,
        int a1
    ) {
        // Ruban horizontal (X-Z)
        c.addVertex(pose, bx - halfW, by, z0).setUv(u0, 0.0f).setColor(r, g, b, a0);
        c.addVertex(pose, bx - halfW, by, z1).setUv(u1, 0.0f).setColor(r, g, b, a1);
        c.addVertex(pose, bx + halfW, by, z1).setUv(u1, 1.0f).setColor(r, g, b, a1);
        c.addVertex(pose, bx + halfW, by, z0).setUv(u0, 1.0f).setColor(r, g, b, a0);

        // Ruban vertical croise (Y-Z) pour volume 3D sous tous les angles
        c.addVertex(pose, bx, by - halfW, z0).setUv(u0, 0.0f).setColor(r, g, b, a0);
        c.addVertex(pose, bx, by - halfW, z1).setUv(u1, 0.0f).setColor(r, g, b, a1);
        c.addVertex(pose, bx, by + halfW, z1).setUv(u1, 1.0f).setColor(r, g, b, a1);
        c.addVertex(pose, bx, by + halfW, z0).setUv(u0, 1.0f).setColor(r, g, b, a0);
    }

    private static void renderVoidSkyDome(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float radius,
        float facingYawDeg,
        int rCol,
        int gCol,
        int bCol,
        int alpha
    ) {
        renderSkySphere(poseStack, collector, radius, facingYawDeg, JjkcraftDomainPipelines.DOMAIN_VOID_SKY_TYPE, rCol, gCol, bCol, alpha);
    }

    private static void renderSkySphere(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float radius,
        float facingYawDeg,
        RenderType renderType,
        int rCol,
        int gCol,
        int bCol,
        int alpha
    ) {
        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotateY(-facingYawDeg * ((float) Math.PI / 180.0f)));
        collector.order(0).submitCustomGeometry(poseStack, renderType, (pose, c) -> {
            int lonSteps = 28;
            int latSteps = 16;
            for (int lat = 0; lat < latSteps; lat++) {
                float phi0 = (float) (-Math.PI * 0.5 + Math.PI * (lat / (float) latSteps));
                float phi1 = (float) (-Math.PI * 0.5 + Math.PI * ((lat + 1) / (float) latSteps));
                float v0 = lat / (float) latSteps;
                float v1 = (lat + 1) / (float) latSteps;

                for (int lon = 0; lon < lonSteps; lon++) {
                    float theta0 = (float) (Math.PI * 2.0 * (lon / (float) lonSteps));
                    float theta1 = (float) (Math.PI * 2.0 * ((lon + 1) / (float) lonSteps));
                    float u0 = lon / (float) lonSteps;
                    float u1 = (lon + 1) / (float) lonSteps;

                    float x00 = radius * Mth.cos(phi0) * Mth.cos(theta0);
                    float y00 = radius * Mth.sin(phi0);
                    float z00 = radius * Mth.cos(phi0) * Mth.sin(theta0);

                    float x10 = radius * Mth.cos(phi0) * Mth.cos(theta1);
                    float y10 = radius * Mth.sin(phi0);
                    float z10 = radius * Mth.cos(phi0) * Mth.sin(theta1);

                    float x11 = radius * Mth.cos(phi1) * Mth.cos(theta1);
                    float y11 = radius * Mth.sin(phi1);
                    float z11 = radius * Mth.cos(phi1) * Mth.sin(theta1);

                    float x01 = radius * Mth.cos(phi1) * Mth.cos(theta0);
                    float y01 = radius * Mth.sin(phi1);
                    float z01 = radius * Mth.cos(phi1) * Mth.sin(theta0);

                    c.addVertex(pose, x00, y00, z00).setUv(u0, v0).setColor(rCol, gCol, bCol, alpha);
                    c.addVertex(pose, x01, y01, z01).setUv(u0, v1).setColor(rCol, gCol, bCol, alpha);
                    c.addVertex(pose, x11, y11, z11).setUv(u1, v1).setColor(rCol, gCol, bCol, alpha);
                    c.addVertex(pose, x10, y10, z10).setUv(u1, v0).setColor(rCol, gCol, bCol, alpha);
                }
            }
        });
        poseStack.popPose();
    }

    private static void renderBlackHoleSingularity(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        Matrix4f camMat,
        float skyRadius,
        float facingYawDeg,
        float ageSec
    ) {
        float yawRad = facingYawDeg * ((float) Math.PI / 180.0f);
        float radialDist = skyRadius * 0.80f;
        float horizDist = radialDist * 0.95f;
        float bx = -Mth.sin(yawRad) * horizDist;
        float by = radialDist * 0.30f;
        float bz = Mth.cos(yawRad) * horizDist;

        float halfSize = skyRadius * 0.28f * (1.0f + 0.02f * Mth.sin(ageSec * 2.2f));

        poseStack.pushPose();
        poseStack.translate(bx, by, bz);
        poseStack.mulPose(camMat);

        collector.order(1).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_BLACK_HOLE_TYPE, (pose, c) -> {
            c.addVertex(pose, -halfSize, -halfSize, 0.0f).setUv(0.0f, 1.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, halfSize, -halfSize, 0.0f).setUv(1.0f, 1.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, halfSize, halfSize, 0.0f).setUv(1.0f, 0.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, -halfSize, halfSize, 0.0f).setUv(0.0f, 0.0f).setColor(255, 255, 255, 255);
        });
        poseStack.popPose();
    }
}
