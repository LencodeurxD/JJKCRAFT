package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Écran de la victime prise dans le Vide Illimité : bords sombres qui pulsent, teinte bleutée
 * et petits blocs d'« information » qui clignotent (surcharge d'information).
 * Ne s'affiche que si le joueur local est figé dans le domaine de quelqu'un d'autre.
 */
public final class DomainVictimOverlayHud {
	private static final int[] DATA_COLORS = { 0x6638BDF8, 0x66FFFFFF, 0x66D946EF, 0x6699F6E4 };

	private DomainVictimOverlayHud() {}

	/** Teinte tres douce et bords legerement sombres qui respirent lentement. Aucun clignotement. */
	private static void renderCalm(GuiGraphicsExtractor graphics, int w, int h, float sec) {
		float breathe = 0.5f + 0.5f * (float) Math.sin(sec * 0.8f);
		int tint = 8 + Math.round(breathe * 6.0f);
		graphics.fill(0, 0, w, h, (tint << 24) | 0xBFE3FF);
		int layers = 10;
		int thick = Math.max(2, Math.round(h / 60.0f));
		for (int i = 0; i < layers; i++) {
			float k = 1.0f - i / (float) layers;
			int alpha = Math.round(38.0f * k * k);
			int color = (alpha << 24) | 0x0A1430;
			int off = i * thick;
			graphics.fill(0, off, w, off + thick, color);
			graphics.fill(0, h - off - thick, w, h - off, color);
			graphics.fill(off, off + thick, off + thick, h - off - thick, color);
			graphics.fill(w - off - thick, off + thick, w - off, h - off - thick, color);
		}
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !DomainClientState.isEntityCaptured(mc.player.getId())) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		float sec = (mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(false)) / 20.0f;
		float pulse = 0.5f + 0.5f * (float) Math.sin(sec * 3.0f);

		// Vide Illimite de Gojo : tout est paisible (le chaos est dans les souvenirs, pas ici)
		if (DomainClientState.isLocalGojoVictim()) {
			if (!DomainClientState.isPlayerInsideVoidDomain()) {
				return;
			}
			if (!DomainMemoryHud.isActive()) {
				renderCalm(graphics, w, h, sec);
			}
			return;
		}

		// 1. Teinte bleutée légère qui pulse
		int tint = 14 + Math.round(pulse * 12.0f);
		graphics.fill(0, 0, w, h, (tint << 24) | 0x38BDF8);

		// 2. Bords sombres (vignette) qui se resserrent un peu avec le pouls
		int layers = 16;
		int thick = Math.max(2, Math.round(h / 60.0f));
		for (int i = 0; i < layers; i++) {
			float k = 1.0f - i / (float) layers;
			int alpha = Math.round(120.0f * k * k * (0.8f + 0.2f * pulse));
			int color = (alpha << 24) | 0x050A24;
			int off = i * thick;
			graphics.fill(0, off, w, off + thick, color);
			graphics.fill(0, h - off - thick, w, h - off, color);
			graphics.fill(off, off + thick, off + thick, h - off - thick, color);
			graphics.fill(w - off - thick, off + thick, w - off, h - off - thick, color);
		}

		// 3. Blocs d'information qui clignotent (12 fois par seconde)
		int step = (int) Math.floor(sec * 12.0f);
		for (int i = 0; i < 16; i++) {
			int hash = ((step * 73856093) ^ (i * 19349663) ^ 0x5F3759DF) & 0x7FFFFFFF;
			int x = hash % Math.max(1, w);
			int y = (hash / 7) % Math.max(1, h);
			int bw = 20 + hash % 90;
			int bh = 2 + (hash / 13) % 4;
			graphics.fill(x, y, Math.min(w, x + bw), Math.min(h, y + bh), DATA_COLORS[hash % DATA_COLORS.length]);
		}
	}
}
