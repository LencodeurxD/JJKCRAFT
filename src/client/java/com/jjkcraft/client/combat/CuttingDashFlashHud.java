package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Effet d'ecran du Cutting Dash au moment ou la realite est tranchee :
 * eclat blanc, franges rouge / cyan (decalage de couleurs) sur les bords et ondes de choc qui deforment visuellement le cadre.
 * Son intensite depend de la distance entre le joueur et le couloir tranche.
 */
public final class CuttingDashFlashHud {
	private static final int DURATION_TICKS = 14;

	private static int ticksLeft = 0;
	private static float intensity = 0.0f;

	private CuttingDashFlashHud() {}

	public static void trigger(double x, double y, double z, float halfLength) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition();
		double dist = Math.max(0.0, Math.sqrt(eye.distanceToSqr(x, y, z)) - halfLength);
		float k = (float) Mth.clamp(1.0 - dist / 38.0, 0.0, 1.0);
		if (k <= 0.02f) {
			return;
		}
		intensity = 0.25f + 0.75f * k;
		ticksLeft = DURATION_TICKS;
		ClientGojoActionState.addCameraShake(0.35f + 0.65f * k);
	}

	public static void tick() {
		if (ticksLeft > 0) {
			ticksLeft--;
		}
	}

	public static void reset() {
		ticksLeft = 0;
		intensity = 0.0f;
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (ticksLeft <= 0) {
			return;
		}
		float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
		float t = Mth.clamp((DURATION_TICKS - ticksLeft + partial) / DURATION_TICKS, 0.0f, 1.0f);
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		float fade = (1.0f - t) * (1.0f - t);

		// Eclat blanc : tres bref
		if (t < 0.28f) {
			float f = 1.0f - t / 0.28f;
			graphics.fill(0, 0, w, h, argb(Math.round(185.0f * f * f * intensity), 0xFFFFFF));
		}

		// Franges de couleurs sur les bords : le rouge d'un cote, le cyan de l'autre, qui glissent vers l'exterieur
		int fringe = Math.round(w * (0.02f + 0.07f * t));
		int redA = Math.round(120.0f * fade * intensity);
		int cyanA = Math.round(120.0f * fade * intensity);
		int shift = Math.round(w * 0.012f * (1.0f - t));
		graphics.fill(shift, 0, shift + fringe, h, argb(redA, 0xFF2846));
		graphics.fill(w - shift - fringe, 0, w - shift, h, argb(cyanA, 0x28E1FF));
		int fringeV = Math.round(h * (0.02f + 0.05f * t));
		graphics.fill(0, 0, w, fringeV, argb(Math.round(redA * 0.6f), 0xFF2846));
		graphics.fill(0, h - fringeV, w, h, argb(Math.round(cyanA * 0.6f), 0x28E1FF));

		// Ondes de choc : cadres concentriques qui s'etendent depuis le centre (rouge, blanc, cyan decales)
		int cx = w / 2;
		int cy = h / 2;
		for (int ring = 0; ring < 3; ring++) {
			float tr = Mth.clamp(t * 1.35f - ring * 0.16f, 0.0f, 1.0f);
			if (tr <= 0.0f || tr >= 1.0f) {
				continue;
			}
			float grow = 1.0f - (1.0f - tr) * (1.0f - tr);
			int hw = Math.round(w * (0.08f + 0.62f * grow));
			int hh = Math.round(h * (0.08f + 0.62f * grow));
			float a = (1.0f - tr) * intensity;
			outline(graphics, cx, cy, Math.round(hw * 1.05f), Math.round(hh * 1.05f), 2, argb(Math.round(150.0f * a), 0xFF2846));
			outline(graphics, cx, cy, hw, hh, 2, argb(Math.round(190.0f * a), 0xFFFFFF));
			outline(graphics, cx, cy, Math.round(hw * 0.95f), Math.round(hh * 0.95f), 2, argb(Math.round(150.0f * a), 0x28E1FF));
		}
	}

	private static void outline(GuiGraphicsExtractor g, int cx, int cy, int hw, int hh, int thick, int color) {
		g.fill(cx - hw, cy - hh, cx + hw, cy - hh + thick, color);
		g.fill(cx - hw, cy + hh - thick, cx + hw, cy + hh, color);
		g.fill(cx - hw, cy - hh, cx - hw + thick, cy + hh, color);
		g.fill(cx + hw - thick, cy - hh, cx + hw, cy + hh, color);
	}

	private static int argb(int alpha, int rgb) {
		return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
	}
}
