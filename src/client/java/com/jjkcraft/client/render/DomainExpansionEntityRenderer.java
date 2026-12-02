package com.jjkcraft.client.render;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renderer 3D GLSL de Muryokusho (JJKCRAFT · Minecraft 26.3).
 * - Aucun sprite pixel art : utilise uniquement les shaders GLSL de JjkcraftDomainPipelines.
 * - PHASE_WARP_TRANSITION : dome noir + 56 faisceaux 3D physiques filant rapidement dans la meme direction.
 * - PHASE_ACTIVE : vide cosmique noir pur + nebuleuse cyan-blanc + Trou Noir geant (sans effets au sol ni rubans).
 * - Aucune phase d'Impact ni de Fracture.
 */
public class DomainExpansionEntityRenderer extends EntityRenderer<DomainExpansionEntity, DomainExpansionRenderState> {
    private static final int WARP_BEAM_COUNT = 56;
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
    }

    @Override
    public void submit(
        DomainExpansionRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        CameraRenderState cameraState
    ) {
        super.submit(state, poseStack, collector, cameraState);
        float r = state.radius;
        Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);

        if (state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
            float p = Mth.clamp(state.phaseTicks / 60.0f, 0.0f, 1.0f);
            renderHandSignRing(poseStack, collector, 1.35f + p * 2.4f, Math.round(190 * p));
            return;
        }

        if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
            float p = Mth.clamp(state.phaseTicks / 100.0f, 0.0f, 1.0f);
            renderWarpField3D(poseStack, collector, r, state.facingYaw, p);
            return;
        }

        if (state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
            renderVoidSkyDome(poseStack, collector, r - 1.35f, state.facingYaw, 255, 255, 255, 255);
            renderBlackHoleSingularity(poseStack, collector, camMat, r, state.facingYaw, state.ageTicks / 20.0f);
        }
    }

    private static void renderHandSignRing(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float halfSize,
        int alpha
    ) {
        if (alpha <= 4) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0f, 0.06f, 0.0f);
        collector.order(1).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_BLACK_HOLE_TYPE, (pose, c) -> {
            c.addVertex(pose, -halfSize, 0.0f, -halfSize).setUv(0.0f, 0.0f).setColor(110, 215, 255, alpha);
            c.addVertex(pose, -halfSize, 0.0f, halfSize).setUv(0.0f, 1.0f).setColor(110, 215, 255, alpha);
            c.addVertex(pose, halfSize, 0.0f, halfSize).setUv(1.0f, 1.0f).setColor(110, 215, 255, alpha);
            c.addVertex(pose, halfSize, 0.0f, -halfSize).setUv(1.0f, 0.0f).setColor(110, 215, 255, alpha);
        });
        poseStack.popPose();
    }

    private static void renderWarpField3D(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        float radius,
        float facingYawDeg,
        float progress
    ) {
        float envelope = Mth.sin(Math.min(1.0f, progress * 1.15f) * Mth.PI * 0.5f);
        int beamEnvelopeAlpha = Math.round(245 * envelope);

        // Sphere de vide noir profond (pas d'overlay 2D sur la camera)
        renderVoidSkyDome(poseStack, collector, radius * 0.90f, facingYawDeg, 6, 3, 14, 248);

        if (beamEnvelopeAlpha <= 4) {
            return;
        }

        // Tous les faisceaux 3D filent rapidement dans la meme direction rectiligne (+Z dans l'espace oriente)
        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotateY(-facingYawDeg * ((float) Math.PI / 180.0f)));
        collector.order(1).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_WARP_3D_BEAM_TYPE, (pose, c) -> {
            float maxRadial = radius * 0.78f;
            float sphereBound = radius * 0.86f;
            for (int i = 0; i < WARP_BEAM_COUNT; i++) {
                int h1 = ((i * 73856093) ^ 0x5F3759DF) & 0x7FFFFFFF;
                int h2 = ((i * 19349663) ^ 0x1B873593) & 0x7FFFFFFF;
                int h3 = ((i * 83492791) ^ 0x27D4EB2D) & 0x7FFFFFFF;

                float ang = ((h1 % 3600) / 3600.0f) * (Mth.PI * 2.0f);
                float radFrac = 0.18f + 0.82f * Mth.sqrt((h2 % 1000) / 1000.0f);
                float radialDist = maxRadial * radFrac;
                float bx = Mth.cos(ang) * radialDist;
                float by = Mth.sin(ang) * radialDist * 0.78f + radius * 0.08f;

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
        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotateY(-facingYawDeg * ((float) Math.PI / 180.0f)));
        collector.order(0).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_VOID_SKY_TYPE, (pose, c) -> {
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
        float domainRadius,
        float facingYawDeg,
        float ageSec
    ) {
        float yawRad = facingYawDeg * ((float) Math.PI / 180.0f);
        float dist = domainRadius * 0.66f;
        float bx = -Mth.sin(yawRad) * dist;
        float by = domainRadius * 0.28f;
        float bz = Mth.cos(yawRad) * dist;

        float halfSize = domainRadius * 0.48f * (1.0f + 0.02f * Mth.sin(ageSec * 2.2f));

        poseStack.pushPose();
        poseStack.translate(bx, by, bz);
        poseStack.mulPose(camMat);

        collector.order(2).submitCustomGeometry(poseStack, JjkcraftDomainPipelines.DOMAIN_BLACK_HOLE_TYPE, (pose, c) -> {
            c.addVertex(pose, -halfSize, -halfSize, 0.0f).setUv(0.0f, 1.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, halfSize, -halfSize, 0.0f).setUv(1.0f, 1.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, halfSize, halfSize, 0.0f).setUv(1.0f, 0.0f).setColor(255, 255, 255, 255);
            c.addVertex(pose, -halfSize, halfSize, 0.0f).setUv(0.0f, 0.0f).setColor(255, 255, 255, 255);
        });
        poseStack.popPose();
    }
}
