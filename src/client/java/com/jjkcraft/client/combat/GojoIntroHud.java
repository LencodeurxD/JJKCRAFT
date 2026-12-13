package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Habillage de l'entree de Gojo (la descente et la camera sont dans GojoIntroState / GojoIntroCamera).
 *
 * 1) Bandes noires : la bande du HAUT glisse horizontalement de gauche a droite jusqu'a sa position, la bande du BAS
 *    de droite a gauche. Meme duree, meme courbe, donc parfaitement synchronisees. A la fin elles repartent dans le
 *    meme sens (haut vers la droite, bas vers la gauche).
 * 2) Citation « NAH, I'D WIN. » : AUCUNE bulle. Un panneau de manga en noir et blanc (cadre d'encre, trames, lignes de
 *    concentration) dessine dans des textures, avec un lettrage haut et lourd. Les mots tombent l'un apres l'autre
 *    (« NAH, » puis une pause, puis « I'D WIN. »). A la fin, le panneau se « coupe » en deux et les moities partent
 *    en sens inverse, comme les bandes.
 *
 * Tout est dessine avec des fill et des textures (aucune police Minecraft).
 */
public final class GojoIntroHud {
	private static final Identifier TEX_PANEL = JjkcraftMod.id("textures/gui/gojo_intro_panel.png");
	private static final Identifier TEX_NAH = JjkcraftMod.id("textures/gui/gojo_intro_nah.png");
	private static final Identifier TEX_WIN = JjkcraftMod.id("textures/gui/gojo_intro_win.png");

	// Dimensions des textures, en pixels (voir assets/jjkcraft/textures/gui)
	private static final int PANEL_W = 1600;
	private static final int PANEL_H = 640;
	private static final int NAH_W = 410;
	private static final int NAH_H = 270;
	private static final int WIN_W = 1008;
	private static final int WIN_H = 381;
	// Position des mots dans le panneau
	private static final int NAH_X = 125;
	private static final int NAH_Y = 60;
	private static final int WIN_X = 395;
	private static final int WIN_Y = 215;

	// Bandes
	private static final float BAR_HEIGHT_RATIO = 0.125f;

	// Panneau (temps en ticks depuis le debut de l'animation)
	private static final float PANEL_IN = 88.0f;
	private static final float PANEL_IN_TICKS = 8.0f;
	private static final float NAH_AT = 96.0f;
	private static final float NAH_TICKS = 4.0f;
	private static final float WIN_AT = 112.0f;
	private static final float WIN_TICKS = 5.0f;
	private static final float PANEL_OUT = 142.0f;
	private static final float PANEL_OUT_TICKS = 12.0f;

	/** Largeur du panneau en part de l'ecran, et position de son centre (haut gauche : Gojo reste visible a droite). */
	private static final float PANEL_WIDTH_RATIO = 0.54f;
	private static final float PANEL_CENTER_X = 0.31f;
	private static final float PANEL_CENTER_Y = 0.35f;

	private GojoIntroHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		float t = GojoIntroState.getElapsed(deltaTracker.getGameTimeDeltaPartialTick(false));
		if (t < 0.0f) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int barH = Math.round(h * BAR_HEIGHT_RATIO);

		drawVeil(graphics, w, h, t);
		drawPanel(graphics, w, h, barH, t);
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
	// Voile + flashs
	// ------------------------------------------------------------------

	/** Assombrit legerement le monde pendant le panneau, pour que le noir et blanc ressorte. */
	private static void drawVeil(GuiGraphicsExtractor graphics, int w, int h, float t) {
		float in = smooth((t - PANEL_IN) / 6.0f);
		float out = 1.0f - smooth((t - PANEL_OUT) / (PANEL_OUT_TICKS + 4.0f));
		float a = in * out;
		int alpha = Math.round(255.0f * 0.30f * a);
		if (alpha > 0) {
			graphics.fill(0, 0, w, h, argb(alpha, 0x000000));
		}
	}

	/** Eclairs blancs tres brefs a l'arrivee du panneau et sur « I'D WIN. » (comme une image d'impact d'anime). */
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

	// ------------------------------------------------------------------
	// Panneau de manga
	// ------------------------------------------------------------------

	private static void drawPanel(GuiGraphicsExtractor graphics, int w, int h, int barH, float t) {
		if (t < PANEL_IN || t >= PANEL_OUT + PANEL_OUT_TICKS) {
			return;
		}
		float s = PANEL_WIDTH_RATIO * w / PANEL_W;
		// le panneau ne doit jamais depasser sous la bande du haut ni sur celle du bas
		float maxH = (h - 2.0f * barH) * 0.86f;
		s = Math.min(s, maxH / PANEL_H);
		float cx = w * PANEL_CENTER_X;
		float cy = Mth.clamp(h * PANEL_CENTER_Y, barH + PANEL_H * s * 0.5f + 4.0f, h - barH - PANEL_H * s * 0.5f - 4.0f);

		// --- apparition : balayage de gauche a droite + petit coup de zoom
		float inP = Mth.clamp((t - PANEL_IN) / PANEL_IN_TICKS, 0.0f, 1.0f);
		float reveal = easeOutCubic(inP);
		float punch = 1.0f + 0.10f * (1.0f - easeOutCubic(inP));
		// --- zoom lent pendant que la citation est a l'ecran + recul quand « I'D WIN. » tombe
		float slow = 1.0f + 0.035f * Mth.clamp((t - PANEL_IN) / (PANEL_OUT - PANEL_IN), 0.0f, 1.0f);
		float recoil = 0.03f * decay(t - WIN_AT, 7.0f);
		float zoom = punch * slow * (1.0f + recoil);

		// --- sortie : le panneau se coupe en deux au milieu, haut vers la droite, bas vers la gauche
		float outP = Mth.clamp((t - PANEL_OUT) / PANEL_OUT_TICKS, 0.0f, 1.0f);
		float eOut = outP * outP * outP;
		int offTop = Math.round(PANEL_W * 1.15f * eOut);
		int offBottom = -offTop;
		int splitY = PANEL_H / 2;

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(s * zoom, s * zoom);
		graphics.pose().translate(-PANEL_W / 2.0f, -PANEL_H / 2.0f);

		drawTex(graphics, TEX_PANEL, 0, 0, PANEL_W, PANEL_H, reveal, splitY, offTop, offBottom);

		// --- « NAH, » : tombe en premier
		float nahT = t - NAH_AT;
		if (nahT >= 0.0f) {
			drawWord(graphics, TEX_NAH, NAH_X, NAH_Y, NAH_W, NAH_H, nahT, NAH_TICKS, 1.55f, 14.0f, 7.0f, splitY, offTop, offBottom);
		}
		// --- pause d'une demi-seconde, puis « I'D WIN. » : plus gros, plus lourd
		float winT = t - WIN_AT;
		if (winT >= 0.0f) {
			drawWord(graphics, TEX_WIN, WIN_X, WIN_Y, WIN_W, WIN_H, winT, WIN_TICKS, 1.85f, 30.0f, 9.0f, splitY, offTop, offBottom);
		}

		// --- trait blanc de la coupe, au moment ou le panneau se fend
		if (outP > 0.0f && outP < 0.55f) {
			int la = Math.round(255.0f * (1.0f - outP / 0.55f));
			graphics.fill(0, splitY - 3, PANEL_W, splitY + 3, argb(la, 0xFFFFFF));
		}
		graphics.pose().popMatrix();
	}

	/**
	 * Un mot du lettrage : balayage de gauche a droite (comme une encre qui se pose), mise a l'echelle depuis une taille
	 * trop grande, et secousse qui s'eteint. Les coordonnees sont celles du panneau, en pixels de texture.
	 */
	private static void drawWord(
		GuiGraphicsExtractor graphics,
		Identifier tex,
		int x,
		int y,
		int tw,
		int th,
		float localT,
		float revealTicks,
		float startScale,
		float shakeAmp,
		float shakeTicks,
		int panelSplitY,
		int offTop,
		int offBottom
	) {
		float reveal = easeOutCubic(Mth.clamp(localT / revealTicks, 0.0f, 1.0f));
		float scale = Mth.lerp(easeOutBack(Mth.clamp(localT / (revealTicks + 1.0f), 0.0f, 1.0f)), startScale, 1.0f);
		float shake = shakeAmp * decay(localT, shakeTicks);
		int sx = Math.round(shake * Mth.sin(localT * 7.3f + 1.0f));
		int sy = Math.round(shake * 0.7f * Mth.cos(localT * 9.1f));

		float cx = x + tw * 0.5f;
		float cy = y + th * 0.5f;
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx + sx, cy + sy);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-cx, -cy);
		drawTex(graphics, tex, x, y, tw, th, reveal, panelSplitY - y, offTop, offBottom);
		graphics.pose().popMatrix();
	}

	/**
	 * Dessine une texture entiere (ou ses `reveal` premiers pour cent, de gauche a droite), eventuellement coupee en
	 * deux a la hauteur splitY (en pixels de texture) dont les deux moities sont decalees horizontalement.
	 */
	private static void drawTex(
		GuiGraphicsExtractor graphics,
		Identifier tex,
		int x,
		int y,
		int tw,
		int th,
		float reveal,
		int splitY,
		int offTop,
		int offBottom
	) {
		int rw = Math.round(tw * Mth.clamp(reveal, 0.0f, 1.0f));
		if (rw <= 0) {
			return;
		}
		if (offTop == 0 && offBottom == 0) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, rw, th, tw, th);
			return;
		}
		int topH = Mth.clamp(splitY, 0, th);
		int botH = th - topH;
		if (topH > 0) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, tex, x + offTop, y, 0.0f, 0.0f, rw, topH, tw, th);
		}
		if (botH > 0) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, tex, x + offBottom, y + topH, 0.0f, (float) topH, rw, botH, tw, th);
		}
	}

	// ------------------------------------------------------------------
	// Outils
	// ------------------------------------------------------------------

	/** 1 au moment t = 0, puis redescend a 0 en `ticks` ticks (0 avant et apres). */
	private static float decay(float t, float ticks) {
		if (t < 0.0f || t >= ticks) {
			return 0.0f;
		}
		float k = 1.0f - t / ticks;
		return k * k;
	}

	private static float easeOutCubic(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		float inv = 1.0f - c;
		return 1.0f - inv * inv * inv;
	}

	private static float easeInOutCubic(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c < 0.5f ? 4.0f * c * c * c : 1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3.0) / 2.0f;
	}

	/** Part de 0, depasse un peu 1, revient a 1 : donne l'effet « le mot s'abat puis se stabilise ». */
	private static float easeOutBack(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		float k1 = 1.2f;
		float k3 = k1 + 1.0f;
		float p = c - 1.0f;
		return 1.0f + k3 * p * p * p + k1 * p * p;
	}

	private static float smooth(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}

	private static int argb(int alpha255, int rgb) {
		int a = Math.max(0, Math.min(255, alpha255));
		return (a << 24) | (rgb & 0x00FFFFFF);
	}
}
