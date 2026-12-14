package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Rendu client strictement séparé (placé dans src/client/java pour Fabric Split Sources) :
 * - Phase 1 impact (tick 6..12) : onde circulaire au sol
 * - Phase 2 (ticks 6..17) : toile d'araignée géométrique plaquée AU SOL (0 lame verticale)
 * - Phase 3 (ticks 17..25) : signal lumineux puis guillotines verticales le long de la toile
 * - Phase 5 (ticks 25..32) : dissipation extérieure -> centre
 */
public final class SpiderCutRenderer {
	public record WebSegment(
		float x1, float z1, float x2, float z2,
		float normRadius, float drawStart, float drawEnd
	) {}

	private static final Identifier LINE_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_line.png");
	private static final Identifier LINE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_line_glow.png");
	private static final Identifier RING_TEXTURE = JjkcraftMod.id("textures/entity/eagle_ring.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	private static final double HALF_SIZE = 3.0;
	private static final float BLADE_MAX_HEIGHT = 2.65F;
	private static final List<WebSegment> SEGMENTS = buildWebSegments();

	private SpiderCutRenderer() {}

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
		if (tickProgress < 6.0F || tickProgress >= 32.0F) {
			return; // Phase 1 avant impact du pied
		}

		// Onde circulaire au sol lors de l'impact du pied (ticks 6..12)
		if (tickProgress < 12.0F) {
			float u = Mth.clamp((tickProgress - 6.0F) / 6.0F, 0.0F, 1.0F);
			float half = 0.45F + 2.55F * (1.0F - (1.0F - u) * (1.0F - u));
			int a = Math.round(210.0F * (1.0F - u));
			if (a > 4) {
				collector.order(0).submitCustomGeometry(poseStack, RenderTypes.eyes(RING_TEXTURE), (pose, vc) ->
					drawGroundRing(pose, vc, 0.03F, half, 220, 36, 52, a)
				);
			}
		}

		float webDraw = Mth.clamp((tickProgress - 6.0F) / 7.0F, 0.0F, 1.0F);
		float telegraph = (tickProgress >= 17.0F && tickProgress < 25.0F)
			? Mth.clamp((tickProgress - 17.0F) / 2.0F, 0.0F, 1.0F)
			: 0.0F;
		float dissipate = tickProgress >= 25.0F
			? Mth.clamp((tickProgress - 25.0F) / 7.0F, 0.0F, 1.0F)
			: 0.0F;

		float vibe = (tickProgress >= 17.0F && tickProgress < 19.0F)
			? Mth.sin(tickProgress * 4.5F) * 0.015F
			: 0.0F;

		// 1) Toile au sol : halo rouge maudit + noyau tranchant (0 lame verticale en Phase 2)
		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE), (pose, vc) -> {
			for (WebSegment seg : SEGMENTS) {
				float tDraw = Mth.clamp((webDraw - seg.drawStart) / Math.max(0.01F, seg.drawEnd - seg.drawStart), 0.0F, 1.0F);
				if (tDraw <= 0.01F) continue;
				if (dissipate > 0.0F && seg.normRadius > (1.05F - dissipate * 1.15F)) continue;
				float ex = seg.x1 + (seg.x2 - seg.x1) * tDraw;
				float ez = seg.z1 + (seg.z2 - seg.z1) * tDraw;
				drawGroundRibbon(pose, vc, seg.x1 + vibe, seg.z1 - vibe, ex + vibe, ez - vibe, 0.022F, 0.068F,
					Math.round(215 + telegraph * 40), Math.round(24 + telegraph * 100), Math.round(40 + telegraph * 100),
					Math.round(180 * (1.0F - dissipate * 0.75F)));
			}
		});

		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(LINE_TEXTURE), (pose, vc) -> {
			for (WebSegment seg : SEGMENTS) {
				float tDraw = Mth.clamp((webDraw - seg.drawStart) / Math.max(0.01F, seg.drawEnd - seg.drawStart), 0.0F, 1.0F);
				if (tDraw <= 0.01F) continue;
				if (dissipate > 0.0F && seg.normRadius > (1.05F - dissipate * 1.15F)) continue;
				float ex = seg.x1 + (seg.x2 - seg.x1) * tDraw;
				float ez = seg.z1 + (seg.z2 - seg.z1) * tDraw;
				drawGroundRibbon(pose, vc, seg.x1 + vibe, seg.z1 - vibe, ex + vibe, ez - vibe, 0.026F, 0.030F,
					Math.round(190 + telegraph * 65), Math.round(20 + telegraph * 210), Math.round(26 + telegraph * 210),
					Math.round(240 * (1.0F - dissipate * 0.65F)));
			}
		});

		// 2) Phase 3 : Lames de guillotine VERTICALES (strictement tickProgress >= 19.0F)
		if (tickProgress >= 19.0F && tickProgress < 25.0F) {
			float u = (tickProgress - 19.0F) / 6.0F;
			float rise = u < 0.35F ? (u / 0.35F) : Math.max(0.0F, 1.0F - (u - 0.35F) / 0.65F);
			float h = rise * BLADE_MAX_HEIGHT;
			if (h > 0.02F) {
				int bladeAlpha = Math.round(240.0F * (u < 0.35F ? 1.0F : 1.0F - (u - 0.35F) * 0.65F));
				collector.order(3).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE), (pose, vc) -> {
					for (WebSegment seg : SEGMENTS) {
						drawVerticalGuillotineBlade(pose, vc, seg.x1, seg.z1, seg.x2, seg.z2, h,
							30, 6, 12, Math.round(bladeAlpha * 0.55F),
							245, 55, 70, bladeAlpha);
					}
				});
				collector.order(4).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(LINE_TEXTURE), (pose, vc) -> {
					for (WebSegment seg : SEGMENTS) {
						drawVerticalGuillotineBlade(pose, vc, seg.x1, seg.z1, seg.x2, seg.z2, h * 0.96F,
							18, 4, 8, Math.round(bladeAlpha * 0.40F),
							255, 225, 225, bladeAlpha);
					}
				});
			}
		}
	}

	private static void drawGroundRing(
		PoseStack.Pose pose, VertexConsumer vc, float y, float half, int r, int g, int b, int a
	) {
		addV(pose, vc, -half, y, -half, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y, -half, 1.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y,  half, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, -half, y,  half, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);

		addV(pose, vc, -half, y,  half, 0.0F, 0.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y,  half, 1.0F, 0.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y, -half, 1.0F, 1.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, -half, y, -half, 0.0F, 1.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
	}

	private static void drawGroundRibbon(
		PoseStack.Pose pose, VertexConsumer vc,
		float x1, float z1, float x2, float z2,
		float y, float halfWidth, int r, int g, int b, int a
	) {
		float dx = x2 - x1;
		float dz = z2 - z1;
		float len = (float) Math.hypot(dx, dz);
		if (len < 1e-4F) return;
		float nx = (-dz / len) * halfWidth;
		float nz = (dx / len) * halfWidth;

		addV(pose, vc, x1 - nx, y, z1 - nz, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x2 - nx, y, z2 - nz, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x2 + nx, y, z2 + nz, 1.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x1 + nx, y, z1 + nz, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);

		addV(pose, vc, x1 + nx, y, z1 + nz, 0.0F, 1.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x2 + nx, y, z2 + nz, 1.0F, 1.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x2 - nx, y, z2 - nz, 1.0F, 0.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, x1 - nx, y, z1 - nz, 0.0F, 0.0F, 0.0F, -1.0F, 0.0F, r, g, b, a);
	}

	private static void drawVerticalGuillotineBlade(
		PoseStack.Pose pose, VertexConsumer vc,
		float x1, float z1, float x2, float z2, float height,
		int br, int bg, int bb, int ba,
		int tr, int tg, int tb, int ta
	) {
		float dx = x2 - x1;
		float dz = z2 - z1;
		float len = (float) Math.hypot(dx, dz);
		if (len < 1e-4F) return;
		float nx = -dz / len;
		float nz = dx / len;

		addV(pose, vc, x1, 0.02F, z1, 0.0F, 0.0F, nx, 0.0F, nz, br, bg, bb, ba);
		addV(pose, vc, x2, 0.02F, z2, 1.0F, 0.0F, nx, 0.0F, nz, br, bg, bb, ba);
		addV(pose, vc, x2, height, z2, 1.0F, 1.0F, nx, 0.0F, nz, tr, tg, tb, ta);
		addV(pose, vc, x1, height, z1, 0.0F, 1.0F, nx, 0.0F, nz, tr, tg, tb, ta);

		addV(pose, vc, x1, height, z1, 0.0F, 1.0F, -nx, 0.0F, -nz, tr, tg, tb, ta);
		addV(pose, vc, x2, height, z2, 1.0F, 1.0F, -nx, 0.0F, -nz, tr, tg, tb, ta);
		addV(pose, vc, x2, 0.02F, z2, 1.0F, 0.0F, -nx, 0.0F, -nz, br, bg, bb, ba);
		addV(pose, vc, x1, 0.02F, z1, 0.0F, 0.0F, -nx, 0.0F, -nz, br, bg, bb, ba);
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer vc,
		float x, float y, float z, float u, float v,
		float nx, float ny, float nz, int r, int g, int b, int a
	) {
		vc.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
