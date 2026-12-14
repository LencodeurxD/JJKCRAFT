package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class ImpactFrameHud {
	private static final Identifier TEX_KA =
		JjkcraftMod.id("textures/gui/impact_frame_ka.png");
	private static final Identifier TEX_FREEZE =
		JjkcraftMod.id("textures/gui/impact_frame_freeze.png");
	private static final Identifier TEX_BOOM =
		JjkcraftMod.id("textures/gui/impact_frame.png");
	private static final Identifier TEX_AFTERSHOCK =
		JjkcraftMod.id("textures/gui/impact_frame_aftershock.png");
	private static final Identifier TEX_PURPLE_FREEZE =
		JjkcraftMod.id("textures/gui/impact_frame_purple_freeze.png");
	private static final Identifier TEX_PURPLE_BOOM =
		JjkcraftMod.id("textures/gui/impact_frame_purple_boom.png");
	private static final Identifier TEX_DOMAIN_INVERT =
		JjkcraftMod.id("textures/gui/impact_frame_domain_invert.png");
	private static final Identifier TEX_DOMAIN_EYE =
		JjkcraftMod.id("textures/gui/impact_frame_domain_eye.png");
	private static final Identifier TEX_DOMAIN_BURST =
		JjkcraftMod.id("textures/gui/impact_frame_domain_burst.png");

	private ImpactFrameHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		renderInner(graphics, deltaTracker);
		CuttingDashFlashHud.render(graphics, deltaTracker);
		// Souvenirs / blanc du Vide Illimite : dessines en dernier pour couvrir le reste
		DomainMemoryHud.render(graphics, deltaTracker);
	}

	private static void renderInner(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (DomainClientState.isWarpTransitionActive()) {
			DomainWarpOverlayHud.render(graphics, deltaTracker);
			return;
		}
		DomainVictimOverlayHud.render(graphics, deltaTracker);
		DomainTitleHud.render(graphics, deltaTracker);
		if (!ImpactFrameState.isActive()) {
			return;
		}

		ImpactFrameState.Phase phase = ImpactFrameState.getPhase();
		float p = ImpactFrameState.getPhaseProgress();
		float strength = ImpactFrameState.getIntensity();
		boolean purpleMode = ImpactFrameState.isPurpleFreezeMode();
		boolean domainMode = ImpactFrameState.isDomainMode();

		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int shakeX = Math.round(ImpactFrameState.getShakeOffsetX(w));
		int shakeY = Math.round(ImpactFrameState.getShakeOffsetY(h));
		int bleed = Math.max(18, Math.round(Math.max(w, h) * 0.025f));

		if (domainMode) {
			renderDomainImpact(graphics, phase, p, w, h, shakeX, shakeY, bleed);
			return;
		}

		if (!purpleMode && strength < 0.62f) {
			renderDistantImpact(graphics, phase, p, strength, w, h, shakeX, shakeY, bleed);
			return;
		}

		int maxBarH = Math.max(12, Math.round(h * (purpleMode ? 0.085f : 0.12f) * strength));
		int accent = purpleMode ? 0xFFD946EF : 0xFFF43F5E;
		int boomAccent = purpleMode ? 0xFFE879F9 : 0xFFFF1E42;

		switch (phase) {
			case KA -> {
				if (p < 0.45f) {
					int flashAlpha = Math.round((1.0f - p / 0.45f) * 140.0f * strength);
					graphics.fill(0, 0, w, h, argb(flashAlpha, 0xFFFFFF));
				} else {
					graphics.fill(0, 0, w, h, argb(Math.round(52 * strength), accent));
				}
				drawTextureWithBleed(graphics, TEX_KA, w, h, bleed, shakeX, shakeY);
				drawChromaticSplitStreaks(graphics, w, h, maxBarH, 0.55f * strength, 1);
				int barH = Math.max(4, Math.round(maxBarH * (0.35f + 0.65f * easeOutCubic(p))));
				drawCinemaBars(graphics, w, h, barH, 0xF504050A, accent, 0xFFFFFFFF);
			}
			case FREEZE -> {
				if (purpleMode) {
					graphics.fill(0, 0, w, h, argb(122, 0x7E18B5));
					drawThinPerimeterVignette(graphics, w, h, Math.max(16, Math.round(w * 0.045f)), Math.max(14, Math.round(h * 0.055f)), argb(95, 0x3B0764));
				} else if (p < 0.10f) {
					graphics.fill(0, 0, w, h, 0x70FFFFFF);
				} else {
					graphics.fill(0, 0, w, h, argb(42, 0x05060C));
				}
				drawTextureWithBleed(graphics, purpleMode ? TEX_PURPLE_FREEZE : TEX_FREEZE, w, h, bleed, 0, 0);
				drawCinemaBars(graphics, w, h, maxBarH, 0xFA030408, 0xFFFFFFFF, accent);
			}
			case BOOM -> {
				if (p < 0.20f) {
					int flashA = Math.round((1.0f - p / 0.20f) * (purpleMode ? 145.0f : 185.0f) * strength);
					graphics.fill(0, 0, w, h, argb(flashA, p < 0.10f ? 0xFFFFFF : boomAccent));
				}
				drawTextureWithBleed(graphics, purpleMode ? TEX_PURPLE_BOOM : TEX_BOOM, w, h, bleed, shakeX, shakeY);
				float streakPower = (1.0f - p) * strength;
				drawChromaticSplitStreaks(graphics, w, h, maxBarH, streakPower, 2);
				int barH = Math.round(maxBarH * (1.08f - 0.18f * p));
				drawCinemaBars(graphics, w, h, barH, 0xFA040509, boomAccent, 0xFFFFFFFF);
			}
			case AFTERSHOCK -> {
				float fade = 1.0f - easeInCubic(p);
				if (p < 0.65f) {
					drawTextureWithBleed(graphics, purpleMode ? TEX_PURPLE_BOOM : TEX_AFTERSHOCK, w, h, bleed, shakeX, shakeY);
				}
				int rimAlpha = Math.round(145 * fade * strength);
				if (rimAlpha > 3) {
					int rimPadX = Math.max(6, Math.round(w * 0.018f * fade));
					int rimPadY = Math.max(6, Math.round(h * 0.022f * fade));
					drawThinPerimeterVignette(graphics, w, h, rimPadX, rimPadY, argb(rimAlpha, accent));
				}
				int barH = Math.round(maxBarH * 0.90f * fade);
				if (barH > 1) {
					drawCinemaBars(graphics, w, h, barH, argb(Math.round(235 * fade), 0x05060C), argb(Math.round(220 * fade), accent), 0);
				}
			}
			case IDLE -> {
			}
		}
	}

	private static void renderDomainImpact(
		GuiGraphicsExtractor graphics,
		ImpactFrameState.Phase phase,
		float p,
		int w,
		int h,
		int shakeX,
		int shakeY,
		int bleed
	) {
		int maxBarH = Math.max(12, Math.round(h * 0.11f));
		switch (phase) {
			case KA -> {
				if (p < 0.35f) {
					graphics.fill(0, 0, w, h, 0xD8FFFFFF);
				} else {
					graphics.fill(0, 0, w, h, 0xE6030408);
				}
				drawTextureWithBleed(graphics, TEX_DOMAIN_INVERT, w, h, bleed, shakeX, shakeY);
				drawCinemaBars(graphics, w, h, maxBarH, 0xFF030408, 0xFFFFFFFF, 0xFF38BDF8);
			}
			case FREEZE -> {
				graphics.fill(0, 0, w, h, 0xCC030408);
				drawTextureWithBleed(graphics, TEX_DOMAIN_EYE, w, h, bleed, 0, 0);
				drawCinemaBars(graphics, w, h, maxBarH, 0xFF030408, 0xFF38BDF8, 0xFFFFFFFF);
			}
			case BOOM -> {
				if (p < 0.25f) {
					int flashA = Math.round((1.0f - p / 0.25f) * 165.0f);
					graphics.fill(0, 0, w, h, argb(flashA, 0x38BDF8));
				}
				drawTextureWithBleed(graphics, TEX_DOMAIN_BURST, w, h, bleed, shakeX, shakeY);
				drawChromaticSplitStreaks(graphics, w, h, maxBarH, 1.0f - p, 2);
				drawCinemaBars(graphics, w, h, maxBarH, 0xFA030408, 0xFFC026D3, 0xFFFFFFFF);
			}
			case AFTERSHOCK -> {
				float fade = 1.0f - easeInCubic(p);
				int barH = Math.round(maxBarH * fade);
				if (barH > 1) {
					drawCinemaBars(graphics, w, h, barH, argb(Math.round(230 * fade), 0x030408), argb(Math.round(210 * fade), 0x38BDF8), 0);
				}
			}
			case IDLE -> {
			}
		}
	}

	private static void renderDistantImpact(
		GuiGraphicsExtractor graphics,
		ImpactFrameState.Phase phase,
		float p,
		float strength,
		int w,
		int h,
		int shakeX,
		int shakeY,
		int bleed
	) {
		float scale = strength / 0.62f;
		switch (phase) {
			case KA -> drawThinPerimeterVignette(graphics, w, h, Math.round(10 * scale), Math.round(10 * scale), argb(Math.round(160 * scale), 0xFFFFFF));
			case FREEZE -> {
				drawTextureWithBleed(graphics, TEX_AFTERSHOCK, w, h, bleed, 0, 0);
				drawThinPerimeterVignette(graphics, w, h, Math.round(14 * scale), Math.round(12 * scale), argb(Math.round(190 * scale), 0x04050A));
			}
			case BOOM -> {
				drawTextureWithBleed(graphics, TEX_AFTERSHOCK, w, h, bleed, shakeX, shakeY);
				int a = Math.round(205 * (1.0f - p * 0.35f) * scale);
				drawThinPerimeterVignette(graphics, w, h, Math.round(16 * scale), Math.round(12 * scale), argb(a, 0xF43F5E));
			}
			case AFTERSHOCK -> {
				float fade = 1.0f - easeInCubic(p);
				int a = Math.round(140 * fade * scale);
				if (a > 3) {
					drawThinPerimeterVignette(graphics, w, h, Math.round(10 * scale), Math.round(8 * scale), argb(a, 0xE11D48));
				}
			}
			case IDLE -> {
			}
		}
	}

	private static void drawTextureWithBleed(
		GuiGraphicsExtractor graphics,
		Identifier texture,
		int w,
		int h,
		int bleed,
		int offsetX,
		int offsetY
	) {
		int drawW = w + bleed * 2;
		int drawH = h + bleed * 2;
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			texture,
			-bleed + offsetX,
			-bleed + offsetY,
			0.0f,
			0.0f,
			drawW,
			drawH,
			drawW,
			drawH
		);
	}

	private static void drawCinemaBars(
		GuiGraphicsExtractor graphics,
		int w,
		int h,
		int barH,
		int barArgb,
		int accentArgb,
		int coreLineArgb
	) {
		if (barH <= 0) return;
		graphics.fill(0, 0, w, barH, barArgb);
		graphics.fill(0, h - barH, w, h, barArgb);
		int border = Math.max(2, Math.round(h / 180.0f));
		if (accentArgb != 0) {
			graphics.fill(0, barH, w, barH + border, accentArgb);
			graphics.fill(0, h - barH - border, w, h - barH, accentArgb);
		}
		if (coreLineArgb != 0) {
			graphics.fill(0, barH + border, w, barH + border + 1, coreLineArgb);
			graphics.fill(0, h - barH - border - 1, w, h - barH - border, coreLineArgb);
		}
	}

	private static void drawChromaticSplitStreaks(
		GuiGraphicsExtractor graphics,
		int w,
		int h,
		int barH,
		float power,
		int seedOffset
	) {
		if (power < 0.08f) return;
		int cyanA = Math.round(170 * power);
		int redA = Math.round(190 * power);
		int cyanCol = argb(cyanA, 0x38E8FF);
		int redCol = argb(redA, 0xFF1E42);

		int yTop = barH + 5;
		int yBot = h - barH - 7;
		int streakW = Math.max(24, Math.round(w * 0.18f * power));
		if (seedOffset % 2 == 0) {
			graphics.fill(0, yTop, streakW, yTop + 2, cyanCol);
			graphics.fill(w - streakW, yTop + 4, w, yTop + 6, redCol);
			graphics.fill(w - streakW * 2 / 3, yBot, w, yBot + 2, cyanCol);
			graphics.fill(0, yBot - 4, streakW * 2 / 3, yBot - 2, redCol);
		} else {
			graphics.fill(w - streakW, yTop + 2, w, yTop + 4, redCol);
			graphics.fill(0, yBot - 2, streakW, yBot, cyanCol);
		}
	}

	private static void drawThinPerimeterVignette(
		GuiGraphicsExtractor graphics,
		int w,
		int h,
		int padX,
		int padY,
		int col
	) {
		graphics.fill(0, 0, padX, h, col);
		graphics.fill(w - padX, 0, w, h, col);
		graphics.fill(padX, 0, w - padX, padY, col);
		graphics.fill(padX, h - padY, w - padX, h, col);
	}

	private static float easeOutCubic(float t) {
		float inv = 1.0f - Math.max(0.0f, Math.min(1.0f, t));
		return 1.0f - inv * inv * inv;
	}

	private static float easeInCubic(float t) {
		float c = Math.max(0.0f, Math.min(1.0f, t));
		return c * c * c;
	}

	private static int argb(int alpha255, int rgb) {
		int a = Math.max(0, Math.min(255, alpha255));
		return (a << 24) | (rgb & 0x00FFFFFF);
	}
}
