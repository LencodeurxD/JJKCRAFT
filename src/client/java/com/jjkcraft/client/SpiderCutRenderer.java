package com.jjkcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Rendu client strictement séparé (placé dans src/client/java pour Fabric Split Sources) :
 * - Phase 2 : toile d'araignée géométrique plaquée AU SOL (0 lame verticale)
 * - Phase 3 : lames de guillotine jaillissant verticalement le long des branches de la toile
 * - Phase 5 : dissipation extérieure -> centre
 */
public final class SpiderCutRenderer {
    public record WebSegment(
        float x1, float z1, float x2, float z2,
        float normRadius, float drawStart, float drawEnd
    ) {}

    private static final double HALF_SIZE = 3.0;
    private static final float BLADE_MAX_HEIGHT = 2.65F;
    private static final List<WebSegment> SEGMENTS = buildWebSegments();

    private static double distToSquare(double theta) {
        double cos = Math.abs(Math.cos(theta));
        double sin = Math.abs(Math.sin(theta));
        double dx = cos > 1e-6 ? HALF_SIZE / cos : Double.POSITIVE_INFINITY;
        double dz = sin > 1e-6 ? HALF_SIZE / sin : Double.POSITIVE_INFINITY;
        return Math.min(dx, dz);
    }

    private static List<WebSegment> buildWebSegments() {
        List<WebSegment> list = new ArrayList<>();
        float maxCorner = (float) Math.hypot(HALF_SIZE, HALF_SIZE);

        // Centre sous Sukuna
        list.add(new WebSegment(-0.42F, 0F, 0.42F, 0F, 0.05F, 0.0F, 0.14F));
        list.add(new WebSegment(0F, -0.42F, 0F, 0.42F, 0.05F, 0.02F, 0.16F));

        // 10 branches radiales + 5 anneaux concentriques
        int spokes = 10;
        double[] angles = new double[spokes];
        double[] maxLens = new double[spokes];
        for (int i = 0; i < spokes; i++) {
            angles[i] = (i * Math.PI * 2.0) / spokes + 0.14;
            maxLens[i] = distToSquare(angles[i]) * 0.985;
            float x2 = (float) (Math.cos(angles[i]) * maxLens[i]);
            float z2 = (float) (Math.sin(angles[i]) * maxLens[i]);
            float stagger = (i % 5) * 0.04F;
            list.add(new WebSegment(0F, 0F, x2, z2, 0.5F, 0.08F + stagger, 0.65F));
        }

        double[] rings = { 0.22, 0.40, 0.58, 0.77, 0.95 };
        for (int r = 0; r < rings.length; r++) {
            float baseStart = 0.34F + r * 0.11F;
            for (int i = 0; i < spokes; i++) {
                int next = (i + 1) % spokes;
                float x1 = (float) (Math.cos(angles[i]) * maxLens[i] * rings[r]);
                float z1 = (float) (Math.sin(angles[i]) * maxLens[i] * rings[r]);
                float x2 = (float) (Math.cos(angles[next]) * maxLens[next] * rings[r]);
                float z2 = (float) (Math.sin(angles[next]) * maxLens[next] * rings[r]);
                float normR = (float) Math.hypot((x1 + x2) * 0.5, (z1 + z2) * 0.5) / maxCorner;
                list.add(new WebSegment(x1, z1, x2, z2, Math.min(1F, normR), baseStart, Math.min(1F, baseStart + 0.14F)));
            }
        }
        return list;
    }

    public static void submit(PoseStack poseStack, SubmitNodeCollector collector, float tickProgress) {
        if (tickProgress < 6.0F) return; // Phase 1 avant impact

        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vc) ->
            renderVertices(pose.pose(), vc, tickProgress)
        );
    }

    public static void renderVertices(Matrix4f mat, VertexConsumer vc, float tickProgress) {
        if (tickProgress < 6.0F) return;

        // Phase 2 : dessin progressif au sol (ticks 6..13) puis maintien (13..17)
        float webDraw = Math.min(1.0F, Math.max(0.0F, (tickProgress - 6.0F) / 7.0F));
        float telegraph = tickProgress >= 17.0F && tickProgress < 25.0F
            ? Math.min(1.0F, (tickProgress - 17.0F) / 2.0F) : 0.0F;
        float dissipate = tickProgress >= 25.0F
            ? Math.min(1.0F, (tickProgress - 25.0F) / 7.0F) : 0.0F;

        // 1) Dessin de la toile AU SOL (y = 0.02F)
        for (WebSegment seg : SEGMENTS) {
            float tDraw = Math.max(0F, Math.min(1F, (webDraw - seg.drawStart) / Math.max(0.01F, seg.drawEnd - seg.drawStart)));
            if (tDraw <= 0.01F) continue;
            if (dissipate > 0F && seg.normRadius > (1.05F - dissipate * 1.15F)) continue;

            float ex = seg.x1 + (seg.x2 - seg.x1) * tDraw;
            float ez = seg.z1 + (seg.z2 - seg.z1) * tDraw;
            drawGroundRibbon(vc, mat, seg.x1, seg.z1, ex, ez, 0.022F, 0.03F, telegraph);
        }

        // 2) Phase 3 : Lames de guillotine VERTICALES (strictement tickProgress >= 19.0F)
        if (tickProgress >= 19.0F && tickProgress < 25.0F) {
            float u = (tickProgress - 19.0F) / 6.0F;
            float rise = u < 0.35F ? (u / 0.35F) : Math.max(0.0F, 1.0F - (u - 0.35F) / 0.65F);
            float h = rise * BLADE_MAX_HEIGHT;
            if (h > 0.02F) {
                for (WebSegment seg : SEGMENTS) {
                    drawVerticalGuillotineBlade(vc, mat, seg.x1, seg.z1, seg.x2, seg.z2, h);
                }
            }
        }
    }

    private static void drawGroundRibbon(
        VertexConsumer vc, Matrix4f mat,
        float x1, float z1, float x2, float z2,
        float y, float halfWidth, float telegraph
    ) {
        float dx = x2 - x1;
        float dz = z2 - z1;
        float len = (float) Math.hypot(dx, dz);
        if (len < 1e-4F) return;
        float nx = (-dz / len) * halfWidth;
        float nz = (dx / len) * halfWidth;

        int r = (int) (180 + telegraph * 75);
        int g = (int) (20 + telegraph * 110);
        int b = (int) (25 + telegraph * 110);
        int a = 235;

        vc.addVertex(mat, x1 - nx, y, z1 - nz).setColor(r, g, b, a);
        vc.addVertex(mat, x2 - nx, y, z2 - nz).setColor(r, g, b, a);
        vc.addVertex(mat, x2 + nx, y, z2 + nz).setColor(r, g, b, a);
        vc.addVertex(mat, x1 + nx, y, z1 + nz).setColor(r, g, b, a);
    }

    private static void drawVerticalGuillotineBlade(
        VertexConsumer vc, Matrix4f mat,
        float x1, float z1, float x2, float z2, float height
    ) {
        // Corps sombre en bas -> tranchant rouge vif lumineux en haut
        vc.addVertex(mat, x1, 0.02F, z1).setColor(30, 5, 10, 90);
        vc.addVertex(mat, x2, 0.02F, z2).setColor(30, 5, 10, 90);
        vc.addVertex(mat, x2, height, z2).setColor(248, 90, 90, 245);
        vc.addVertex(mat, x1, height, z1).setColor(248, 90, 90, 245);
    }
}
