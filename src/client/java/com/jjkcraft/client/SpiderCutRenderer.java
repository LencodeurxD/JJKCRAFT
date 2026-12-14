package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.ability.SpiderCutAbility;
import com.jjkcraft.parameter.SukunaParameters;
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
 * Rendu 12x12 Anime Pro de Spider Cut (package com.jjkcraft.client) :
 * - Toile au sol : sukuna_line_glow + sukuna_line (étages Y séparés, zéro Z-fighting)
 * - Lames verticales (ticks 12..20) : UV v=[0.12..0.50] pour placer le tranchant blanc/cramoisi
 *   tout en haut des lames (3.85 blocs) sans brouillard rose au milieu de l'écran.
 */
public final class SpiderCutRenderer {
	public record WebSegment(
		float x1, float z1, float x2, float z2,
		float normRadius, float drawStart, float drawEnd, float weight
	) {}

	private static final Identifier TEX_LINE = JjkcraftMod.id("textures/entity/sukuna_line.png");
	private static final Identifier TEX_LINE_GLOW = JjkcraftMod.id("textures/entity/sukuna_line_glow.png");
	private static final Identifier TEX_RING = JjkcraftMod.id("textures/entity/eagle_ring.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	private static final double HALF_SIZE = SukunaParameters.SPIDER_CUT_HALF_SIZE; // 6.0 -> 12x12 blocs
	private static final float BLADE_MAX_HEIGHT = 3.85F;

	private static final int[] INK = {12, 7, 16};
	private static final int[] CRIMSON = {245, 34, 58};

	private static final List<WebSegment> SEGMENTS = buildWebSegments();

	private SpiderCutRenderer() {}

	@FunctionalInterface
	private interface Geo {
		void draw(PoseStack.Pose pose, VertexConsumer c);
	}

	private static void addLayer(SubmitNodeCollector col, PoseStack ps, int order, Identifier tex, Geo g) {
		col.order(order).submitCustomGeometry(ps, RenderTypes.eyes(tex), (pose, c) -> g.draw(pose, c));
	}

	private static void alphaLayer(SubmitNodeCollector col, PoseStack ps, int order, Identifier tex, Geo g) {
		col.order(order).submitCustomGeometry(ps, RenderTypes.entityTranslucentEmissive(tex), (pose, c) -> g.draw(pose, c));
	}

	private static float sstep(float a, float b, float x) {
		float t = Mth.clamp((x - a) / Math.max(1e-4F, b - a), 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	private static float eo(float t) {
		float k = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
		return 1.0F - k * k * k;
	}

	private static float eo5(float t) {
		float k = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
		return 1.0F - k * k * k * k * k;
	}

	private static double distToSquare(double theta) {
		double cos = Math.abs(Math.cos(theta));
		double sin = Math.abs(Math.sin(theta));
		double dx = cos > 1e-6 ? HALF_SIZE / cos : Double.POSITIVE_INFINITY;
		double dz = sin > 1e-6 ? HALF_SIZE / sin : Double.POSITIVE_INFINITY;
		return Math.min(dx, dz);
	}

	private static List<WebSegment> buildWebSegments() {
		List<WebSegment> list = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			double a = i * Math.PI / 4.0 + 0.12;
			float dx = (float) Math.cos(a) * 0.65F;
			float dz = (float) Math.sin(a) * 0.65F;
			list.add(new WebSegment(-dx, -dz, dx, dz, 0.04F, 0.0F, 0.14F, 1.15F));
		}

		int spokes = 12;
		double[] angles = new double[spokes];
		double[] maxLens = new double[spokes];
		for (int i = 0; i < spokes; i++) {
			double jitter = ((i % 2 == 0 ? 1 : -1) * 0.035) + Math.sin(i * 2.1) * 0.025;
			angles[i] = (i * Math.PI * 2.0) / spokes + 0.13 + jitter;
			maxLens[i] = distToSquare(angles[i]) * 0.985;
			float x2 = (float) (Math.cos(angles[i]) * maxLens[i]);
			float z2 = (float) (Math.sin(angles[i]) * maxLens[i]);
			float stagger = (i % 3) * 0.035F;
			list.add(new WebSegment(0F, 0F, x2, z2, 0.55F, 0.03F + stagger, 0.54F + stagger * 0.5F, 1.05F));
		}

		double[] rings = { 0.16, 0.31, 0.47, 0.64, 0.81, 0.97 };
		for (int r = 0; r < rings.length; r++) {
			float baseStart = 0.18F + r * 0.11F;
			for (int i = 0; i < spokes; i++) {
				int next = (i + 1) % spokes;
				double r1 = rings[r] * (1.0 - (i % 2) * 0.025);
				double r2 = rings[r] * (1.0 - (next % 2) * 0.025);
				float x1 = (float) (Math.cos(angles[i]) * maxLens[i] * r1);
				float z1 = (float) (Math.sin(angles[i]) * maxLens[i] * r1);
				float x2 = (float) (Math.cos(angles[next]) * maxLens[next] * r2);
				float z2 = (float) (Math.sin(angles[next]) * maxLens[next] * r2);
				float normR = (float) (Math.max(Math.abs((x1 + x2) * 0.5), Math.abs((z1 + z2) * 0.5)) / HALF_SIZE);
				list.add(new WebSegment(x1, z1, x2, z2, Math.min(1F, normR), baseStart, Math.min(1F, baseStart + 0.18F), r == rings.length - 1 ? 1.15F : 0.92F));
			}
		}
		return list;
	}

	public static void submit(PoseStack poseStack, SubmitNodeCollector collector, float tickProgress) {
		if (tickProgress < SpiderCutAbility.TICK_STOMP_IMPACT || tickProgress >= SpiderCutAbility.TOTAL_TICKS) {
			return;
		}

		float stompAge = tickProgress - SpiderCutAbility.TICK_STOMP_IMPACT;
		float rawDraw = Mth.clamp(stompAge / 6.0F, 0.0F, 1.0F);
		float webDraw = 1.0F - (float) Math.pow(2.0, -10.0 * rawDraw);

		float telegraph = (tickProgress >= SpiderCutAbility.TICK_TELEGRAPH_START && tickProgress < SpiderCutAbility.TICK_PHASE5_DISSIPATE)
			? Mth.clamp((tickProgress - SpiderCutAbility.TICK_TELEGRAPH_START) / 2.0F, 0.0F, 1.0F)
			: 0.0F;
		float dissipate = tickProgress >= SpiderCutAbility.TICK_PHASE5_DISSIPATE
			? Mth.clamp((tickProgress - SpiderCutAbility.TICK_PHASE5_DISSIPATE) / 6.0F, 0.0F, 1.0F)
			: 0.0F;

		// Onde de choc circulaire au stomp (ticks 4..11)
		if (stompAge < 7.0F) {
			float u = stompAge / 7.0F;
			float half = 0.55F + (float) (HALF_SIZE * 0.95) * (1.0F - (1.0F - u) * (1.0F - u));
			int a = Math.round(220.0F * (1.0F - u));
			if (a > 4) {
				addLayer(collector, poseStack, 0, TEX_RING, (pose, vc) ->
					drawGroundRing(pose, vc, 0.032F, half, CRIMSON[0], CRIMSON[1], CRIMSON[2], a));
			}
		}

		// Toile au sol 3 couches (Encre noire -> Halo cramoisi -> Noyau blanc sukuna_line)
		alphaLayer(collector, poseStack, 1, TEX_LINE_GLOW, (pose, vc) -> drawWebLayer(pose, vc, webDraw, telegraph, dissipate, 0.036F, 0.145F, INK[0], INK[1], INK[2], 210));
		alphaLayer(collector, poseStack, 2, TEX_LINE_GLOW, (pose, vc) -> drawWebLayer(pose, vc, webDraw, telegraph, dissipate, 0.048F, 0.095F, CRIMSON[0], Math.round(CRIMSON[1] + telegraph * 80), Math.round(CRIMSON[2] + telegraph * 80), 225));
		alphaLayer(collector, poseStack, 3, TEX_LINE, (pose, vc) -> drawWebLayer(pose, vc, webDraw, telegraph, dissipate, 0.060F, 0.046F, 255, 255, 255, 255));

		// Lames de guillotine VERTICALES 12x12 (ticks 12..20 : jaillissement net jusqu'à 3.85 blocs)
		float bladeEnd = SpiderCutAbility.TICK_PHASE5_DISSIPATE + 2.0F;
		if (tickProgress >= SpiderCutAbility.TICK_GUILLOTINE_TRIGGER && tickProgress < bladeEnd) {
			float span = bladeEnd - SpiderCutAbility.TICK_GUILLOTINE_TRIGGER;
			float u = (tickProgress - SpiderCutAbility.TICK_GUILLOTINE_TRIGGER) / span;
			float rise = u < 0.22F ? eo5(u / 0.22F) : 1.0F - sstep(0.65F, 1.0F, u) * 0.25F;
			float h = rise * BLADE_MAX_HEIGHT;
			int a = Math.round(255.0F * (u < 0.22F ? 1.0F : 1.0F - sstep(0.55F, 1.0F, u)));
			if (h > 0.08F && a > 6) {
				// Contour sombre subtil + rideau cramoisi dégradé vers le haut (v: 0.12 -> 0.50)
				alphaLayer(collector, poseStack, 4, TEX_LINE_GLOW, (pose, vc) ->
					drawBlades(pose, vc, 0.04F, h * 1.02F, 0.12F, 0.50F, INK[0], INK[1], INK[2], Math.round(a * 0.08F), Math.round(a * 0.52F)));
				alphaLayer(collector, poseStack, 5, TEX_LINE_GLOW, (pose, vc) ->
					drawBlades(pose, vc, 0.04F, h, 0.12F, 0.50F, CRIMSON[0], 26, 48, Math.round(a * 0.08F), Math.round(a * 0.68F)));
				// Crête tranchante blanche-cramoisi tout en haut de chaque lame (sukuna_line v: 0.16 -> 0.50)
				alphaLayer(collector, poseStack, 6, TEX_LINE, (pose, vc) ->
					drawBlades(pose, vc, Math.max(0.06F, h * 0.72F), h, 0.16F, 0.50F, 255, 255, 255, 0, a));
			}
		}
	}

	private static void drawWebLayer(
		PoseStack.Pose pose, VertexConsumer vc,
		float webDraw, float telegraph, float dissipate,
		float y, float baseHalfW, int r, int g, int b, int maxAlpha
	) {
		for (WebSegment seg : SEGMENTS) {
			float rawT = Mth.clamp((webDraw - seg.drawStart) / Math.max(0.01F, seg.drawEnd - seg.drawStart), 0.0F, 1.0F);
			if (rawT <= 0.005F) continue;
			float fadeStart = (1.0F - seg.normRadius) * 0.45F;
			float fade = dissipate > 0.0F ? sstep(fadeStart, Math.min(1.0F, fadeStart + 0.55F), dissipate) : 0.0F;
			float alphaK = 1.0F - fade;
			if (alphaK <= 0.01F) continue;
			float tDraw = eo(rawT);
			float ex = seg.x1 + (seg.x2 - seg.x1) * tDraw;
			float ez = seg.z1 + (seg.z2 - seg.z1) * tDraw;
			float hw = baseHalfW * seg.weight * (1.0F + telegraph * 0.25F) * Math.max(0.08F, 1.0F - fade * 0.85F);
			drawGroundRibbon(pose, vc, seg.x1, seg.z1, ex, ez, y, hw, r, g, b, Math.round(maxAlpha * alphaK));
		}
	}

	private static void drawBlades(
		PoseStack.Pose pose, VertexConsumer vc,
		float yBottom, float yTop, float vBottom, float vTop,
		int r, int g, int b, int alphaBottom, int alphaTop
	) {
		for (WebSegment seg : SEGMENTS) {
			drawVerticalGuillotineBlade(pose, vc, seg.x1, seg.z1, seg.x2, seg.z2, yBottom, yTop, vBottom, vTop, r, g, b, alphaBottom, r, g, b, alphaTop);
		}
	}

	private static void drawGroundRing(PoseStack.Pose pose, VertexConsumer vc, float y, float half, int r, int g, int b, int a) {
		addV(pose, vc, -half, y, -half, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y, -half, 1.0F, 1.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc,  half, y,  half, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
		addV(pose, vc, -half, y,  half, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, r, g, b, a);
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
	}

	private static void drawVerticalGuillotineBlade(
		PoseStack.Pose pose, VertexConsumer vc,
		float x1, float z1, float x2, float z2, float yBottom, float yTop,
		float vBottom, float vTop,
		int br, int bg, int bb, int ba,
		int tr, int tg, int tb, int ta
	) {
		float dx = x2 - x1;
		float dz = z2 - z1;
		float len = (float) Math.hypot(dx, dz);
		if (len < 1e-4F) return;
		float nx = -dz / len;
		float nz = dx / len;
		addV(pose, vc, x1, yBottom, z1, 0.0F, vBottom, nx, 0.0F, nz, br, bg, bb, ba);
		addV(pose, vc, x2, yBottom, z2, 1.0F, vBottom, nx, 0.0F, nz, br, bg, bb, ba);
		addV(pose, vc, x2, yTop,    z2, 1.0F, vTop,    nx, 0.0F, nz, tr, tg, tb, ta);
		addV(pose, vc, x1, yTop,    z1, 0.0F, vTop,    nx, 0.0F, nz, tr, tg, tb, ta);
		addV(pose, vc, x1, yTop,    z1, 0.0F, vTop,    -nx, 0.0F, -nz, tr, tg, tb, ta);
		addV(pose, vc, x2, yTop,    z2, 1.0F, vTop,    -nx, 0.0F, -nz, tr, tg, tb, ta);
		addV(pose, vc, x2, yBottom, z2, 1.0F, vBottom, -nx, 0.0F, -nz, br, bg, bb, ba);
		addV(pose, vc, x1, yBottom, z1, 0.0F, vBottom, -nx, 0.0F, -nz, br, bg, bb, ba);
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