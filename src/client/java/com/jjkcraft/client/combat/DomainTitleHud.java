package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class DomainTitleHud {
	private static final int START_DELAY = 14;
	private static final int FADE_IN = 8;
	private static final int HOLD = 44;
	private static final int FADE_OUT = 16;

	private DomainTitleHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!DomainClientState.isLocalSukunaDomain()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		int ticks = DomainClientState.getTitleTicks();
		if (mc.player == null || ticks < START_DELAY) {
			return;
		}

		float t = ticks - START_DELAY + deltaTracker.getGameTimeDeltaPartialTick(false);
		float level;
		if (t < FADE_IN) {
			level = t / FADE_IN;
		} else if (t < FADE_IN + HOLD) {
			level = 1.0f;
		} else {
			level = 1.0f - (t - FADE_IN - HOLD) / FADE_OUT;
		}
		if (level <= 0.05f) {
			return;
		}

		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int alpha = Math.max(20, Math.min(255, Math.round(level * 255.0f)));
		int bgAlpha = Math.round(alpha * 0.65f);
		Component kanji = Component.literal("CRIMSON SHRINE");
		Component sub = Component.translatable("hud.jjkcraft.sukuna_domain_active");
		int kw = mc.font.width(kanji);
		int sw = mc.font.width(sub);
		int boxW = Math.max(kw, sw) + 32;
		int cx = w / 2;
		int cy = Math.round(h * 0.16f);
		graphics.fill(cx - boxW / 2, cy - 10, cx + boxW / 2, cy + 28, (bgAlpha << 24) | 0x160508);
		graphics.fill(cx - boxW / 2, cy - 10, cx + boxW / 2, cy - 9, (alpha << 24) | 0xDC2626);
		graphics.fill(cx - boxW / 2, cy + 27, cx + boxW / 2, cy + 28, (alpha << 24) | 0xDC2626);
		graphics.text(mc.font, kanji, cx - kw / 2, cy - 3, (alpha << 24) | 0xF8FAFC, true);
		graphics.text(mc.font, sub, cx - sw / 2, cy + 12, (alpha << 24) | 0xFCA5A5, true);
	}
}
