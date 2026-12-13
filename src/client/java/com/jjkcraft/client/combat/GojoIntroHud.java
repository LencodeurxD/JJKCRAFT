package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * Habillage cinematique HUD de l'entree de Gojo (bandes noires et eclairs d'impact).
 * Le texte « Nah, I'd win. » n'est plus dessine sur le GUI : il flotte en 3D au-dessus de Gojo
 * dans le monde via GojoIntroBubbleRenderer.
 */
public final class GojoIntroHud {
	// Bandes
	private static final float BAR_HEIGHT_RATIO = 0.125f;

	// Timings synchronises avec la bulle 3D
	private static final float PANEL_IN = GojoIntroState.BUBBLE_START;
	private static final float WIN_AT = 82.0f;

	private GojoIntroHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		float t = GojoIntroState.getElapsed(deltaTracker.getGameTimeDeltaPartialTick(false));
		if (t < 0.0f) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int barH = Math.round(h * BAR_HEIGHT_RATIO);

		drawBars(graphics, w, h, barH, t);
		drawFlashes(graphics, w, h, t);
	}

	// ------------------------------------------------------------------
	// Bandes noires
	// ------------------------------------------------------------------

	private static void drawBars(GuiGraphicsExtractor graphics, int w, int h, int barH, float t) {
		float in = Mth.clamp((t - GojoIntroState.BARS_IN_START) / (GojoIntroState.BARS_IN_END - GojoIntroState.BARS_IN_START), 0.0f, 1.0f);
		float out = Mth.clamp((t - GojoIntroState.BARS_OUT_START) / (GojoIntroState.BARS_OUT_END - GojoIntroState.BARS_OUT_START), 0.0f, 1.0f);
		if (in <= 0.0f || out >= 1.0f) {
			return;
		}
		float eIn = easeInOutCubic(in);
		float eOut = easeInOutCubic(out);

		// Bande du haut : arrive de la gauche (x = -w -> 0), repart vers la droite (x = 0 -> +w)
		int topX = Math.round(-w * (1.0f - eIn) + w * eOut);
		// Bande du bas : arrive de la droite (x = +w -> 0), repart vers la gauche (x = 0 -> -w)
		int botX = Math.round(w * (1.0f - eIn) - w * eOut);

		graphics.fill(topX, 0, topX + w, barH, 0xFF000000);
		graphics.fill(botX, h - barH, botX + w, h, 0xFF000000);
	}

	// ------------------------------------------------------------------
	// Flashs d'impact
	// ------------------------------------------------------------------

	/** Eclairs blancs tres brefs a l'arrivee de la bulle et sur « I'D WIN. ». */
	private static void drawFlashes(GuiGraphicsExtractor graphics, int w, int h, float t) {
		float a = 0.0f;
		float u = t - PANEL_IN;
		if (u >= 0.0f && u < 3.0f) {
			a = Math.max(a, 0.45f * (1.0f - u / 3.0f));
		}
		float v = t - WIN_AT;
		if (v >= 0.0f && v < 3.0f) {
			a = Math.max(a, 0.55f * (1.0f - v / 3.0f));
		}
		int alpha = Math.round(255.0f * a);
		if (alpha > 4) {
			graphics.fill(0, 0, w, h, argb(alpha, 0xFFFFFF));
		}
	}

	private static float easeInOutCubic(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c < 0.5f ? 4.0f * c * c * c : 1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3.0) / 2.0f;
	}

	private static int argb(int alpha255, int rgb) {
		int a = Math.max(0, Math.min(255, alpha255));
		return (a << 24) | (rgb & 0x00FFFFFF);
	}
}
