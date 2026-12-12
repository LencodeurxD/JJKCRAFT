package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class DomainTitleHud {
	private static final Identifier[] TITLE = {
		JjkcraftMod.id("textures/gui/domain_title_1.png"),
		JjkcraftMod.id("textures/gui/domain_title_2.png"),
		JjkcraftMod.id("textures/gui/domain_title_3.png"),
		JjkcraftMod.id("textures/gui/domain_title_4.png")
	};

	private static final int START_DELAY = 14;
	private static final int FADE_IN = 8;
	private static final int HOLD = 44;
	private static final int FADE_OUT = 16;

	private DomainTitleHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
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

		if (DomainClientState.isLocalSukunaDomain()) {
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
			return;
		}
		if (!DomainClientState.isPlayerInsideVoidDomain()) {
			return;
		}

		int idx = Math.max(0, Math.min(3, Math.round(level * 4.0f) - 1));
		float zoom = t < FADE_IN ? 1.0f + 0.25f * (1.0f - t / FADE_IN) : 1.0f;
		int drawW = Math.round(Math.min(w * 0.62f, 560.0f) * zoom);
		int drawH = Math.round(drawW * (320.0f / 1024.0f));
		int x = (w - drawW) / 2;
		int y = Math.round(h * 0.20f) - drawH / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, TITLE[idx], x, y, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
	}
}
