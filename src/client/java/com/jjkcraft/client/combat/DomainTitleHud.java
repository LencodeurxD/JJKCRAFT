package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Titre « 領域展開 無量空処 » affiché juste après l'impact (apparition en fondu, petit zoom, puis disparition en fondu).
 * Le fondu utilise 4 versions de l'image (25 %, 50 %, 75 %, 100 % d'opacité).
 */
public final class DomainTitleHud {
	private static final Identifier[] TITLE = {
		JjkcraftMod.id("textures/gui/domain_title_1.png"),
		JjkcraftMod.id("textures/gui/domain_title_2.png"),
		JjkcraftMod.id("textures/gui/domain_title_3.png"),
		JjkcraftMod.id("textures/gui/domain_title_4.png")
	};

	private static final int START_DELAY = 14;  // laisse passer les impact frames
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
		int idx = Math.max(0, Math.min(3, Math.round(level * 4.0f) - 1));

		// Petit zoom d'arrivée : 1.25x -> 1.0x pendant l'apparition
		float zoom = t < FADE_IN ? 1.0f + 0.25f * (1.0f - t / FADE_IN) : 1.0f;
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int drawW = Math.round(Math.min(w * 0.62f, 560.0f) * zoom);
		int drawH = Math.round(drawW * (320.0f / 1024.0f));
		int x = (w - drawW) / 2;
		int y = Math.round(h * 0.20f) - drawH / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, TITLE[idx], x, y, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
	}
}
