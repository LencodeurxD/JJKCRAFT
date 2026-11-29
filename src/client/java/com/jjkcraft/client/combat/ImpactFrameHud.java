package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class ImpactFrameHud {
	private static final Identifier IMPACT_FRAME_TEXTURE =
		JjkcraftMod.id("textures/gui/impact_frame.png");

	private ImpactFrameHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!ImpactFrameState.isActive()) {
			return;
		}

		float p = ImpactFrameState.getProgress();
		float strength = ImpactFrameState.getIntensity();
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();

		// Explosion lointaine : contour anime net sur les bords et coins sans voile gris au centre
		if (strength < 0.62f) {
			float fade = 1.0f - p;
			int rimThickX = Math.max(8, Math.round(w * 0.05f * strength));
			int rimThickY = Math.max(8, Math.round(h * 0.06f * strength));
			int cornerSize = Math.max(24, Math.round(Math.min(w, h) * 0.14f * strength));

			if (p < 0.25f) {
				drawPerimeterRim(graphics, w, h, rimThickX, rimThickY, argb(190, 0xFFFFFF));
				drawCornerInkFractures(graphics, w, h, cornerSize, argb(215, 0x05060C));
			} else if (p < 0.55f) {
				drawPerimeterRim(graphics, w, h, rimThickX + 4, rimThickY + 4, argb(210, 0x05060C));
				drawPerimeterRim(graphics, w, h, Math.max(3, rimThickX / 3), Math.max(3, rimThickY / 3), argb(220, 0xF43F5E));
				drawCornerInkFractures(graphics, w, h, cornerSize, argb(225, 0xF43F5E));
			} else {
				drawPerimeterRim(graphics, w, h, rimThickX, rimThickY, argb((int) (175 * fade), 0xF43F5E));
			}
			return;
		}

		int barH = Math.max(12, Math.round((h / 10.0f) * strength));
		int rimX = Math.max(18, Math.round(w * 0.075f * strength));
		int rimY = Math.max(14, Math.round(h * 0.085f * strength));
		int cornerSize = Math.max(36, Math.round(Math.min(w, h) * 0.19f * strength));

		// Phase 1 (0% -> 15%) : Flash blanc rapide + barres cinéma + lignes de vitesse sur les bords
		if (p < 0.15f) {
			graphics.fill(0, 0, w, h, argb(115, 0xFFFFFF));
			drawPerimeterRim(graphics, w, h, rimX, rimY, argb(235, 0xFFFFFF));
			drawFullScreenSpeedLines(graphics, w, h);
			graphics.fill(0, 0, w, barH, 0xF505060B);
			graphics.fill(0, h - barH, w, h, 0xF505060B);
			return;
		}

		// Phase 2 (15% -> 48%) : Cadre encre noire + éclats aux 4 coins + liseré cramoisi/blanc (centre dégagé)
		if (p < 0.48f) {
			drawPerimeterRim(graphics, w, h, rimX + 8, rimY + 6, argb(238, 0x04050A));
			drawCornerInkFractures(graphics, w, h, cornerSize, argb(245, 0x04050A));
			drawCornerInkFractures(graphics, w, h, Math.max(14, cornerSize / 2), argb(240, 0xF43F5E));
			drawFullScreenSpeedLines(graphics, w, h);

			graphics.fill(0, 0, w, barH, 0xFA040509);
			graphics.fill(0, h - barH, w, h, 0xFA040509);

			int border = Math.max(3, Math.round(h / 52.0f));
			graphics.fill(0, barH, w, barH + border, 0xFFF43F5E);
			graphics.fill(0, h - barH - border, w, h - barH, 0xFFF43F5E);
			graphics.fill(0, barH + border, w, barH + border + 2, 0xFFFFFFFF);
			graphics.fill(0, h - barH - border - 2, w, h - barH - border, 0xFFFFFFFF);
			return;
		}

		// Phase 3 (48% -> 70%) : Contre-flash d'inversion sur le contour et lignes de vitesse
		if (p < 0.70f) {
			float local = (p - 0.48f) / 0.22f;
			drawPerimeterRim(graphics, w, h, rimX, rimY, argb((int) (200 * (1.0f - local * 0.4f)), 0xFFE4EA));
			drawCornerInkFractures(graphics, w, h, Math.max(18, (int) (cornerSize * (1.0f - local * 0.35f))), argb(215, 0xF43F5E));
			drawFullScreenSpeedLines(graphics, w, h);
			graphics.fill(0, 0, w, barH / 2, 0xCC05060C);
			graphics.fill(0, h - barH / 2, w, h, 0xCC05060C);
			return;
		}

		// Phase 4 (70% -> 100%) : Rémanence cramoisie sur les bords qui se dissipe
		float fade = 1.0f - (p - 0.70f) / 0.30f;
		int rimAlpha = Math.max(0, (int) (185 * fade * strength));
		if (rimAlpha > 2) {
			drawPerimeterRim(graphics, w, h, rimX, rimY, argb(rimAlpha, 0xF43F5E));
			drawCornerInkFractures(graphics, w, h, cornerSize / 2, argb(rimAlpha, 0x05060B));
		}
	}

	private static void drawPerimeterRim(GuiGraphicsExtractor graphics, int w, int h, int padX, int padY, int col) {
		graphics.fill(0, 0, padX, h, col);
		graphics.fill(w - padX, 0, w, h, col);
		graphics.fill(padX, 0, w - padX, padY, col);
		graphics.fill(padX, h - padY, w - padX, h, col);
	}

	private static void drawCornerInkFractures(GuiGraphicsExtractor graphics, int w, int h, int size, int col) {
		int steps = 4;
		for (int i = 0; i < steps; i++) {
			int len = (size * (steps - i)) / steps;
			int thick = Math.max(4, (size * (i + 1)) / (steps * 3));
			int yStart = (i * size) / (steps * 2);
			// Haut-gauche & Haut-droite
			graphics.fill(0, yStart, len, yStart + thick, col);
			graphics.fill(w - len, yStart, w, yStart + thick, col);
			// Bas-gauche & Bas-droite
			graphics.fill(0, h - yStart - thick, len, h - yStart, col);
			graphics.fill(w - len, h - yStart - thick, w, h - yStart, col);
		}
	}

	private static int argb(int alpha255, int rgb) {
		int a = Math.max(0, Math.min(255, alpha255));
		return (a << 24) | (rgb & 0x00FFFFFF);
	}

	private static void drawFullScreenSpeedLines(GuiGraphicsExtractor graphics, int w, int h) {
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			IMPACT_FRAME_TEXTURE,
			0,
			0,
			0.0f,
			0.0f,
			w,
			h,
			w,
			h
		);
	}
}
