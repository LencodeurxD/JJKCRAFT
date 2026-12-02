package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Overlay plein écran du néant pendant les 5s de transition (appelé automatiquement par ImpactFrameHud).
 * - Fond 100% noir absolu (0xFF020107) pour ne plus voir le monde réel.
 * - Lignes mauves, magenta et rouges filant toutes en ligne droite dans la même direction.
 */
public final class DomainWarpOverlayHud {
	private static final Identifier WARP_STREAKS_TEX = JjkcraftMod.id("textures/entity/domain_warp_streaks.png");

	private DomainWarpOverlayHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !DomainClientState.isWarpTransitionActive()) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		float sec = (DomainClientState.getLocalWarpTicks() + deltaTracker.getGameTimeDeltaPartialTick(false)) / 20.0f;

		// 1. Fond noir absolu du néant (aucun bloc du monde réel visible)
		graphics.fill(0, 0, w, h, 0xFF020107);

		// 2. Couche spritesheet pixel art animée
		int frame = Math.floorMod((int) Math.floor(sec * 20.0f), 4);
		float vOffset = frame * (float) h;
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			WARP_STREAKS_TEX,
			0, 0,
			0.0f, vOffset,
			w, h,
			w, h * 4
		);

		// 3. 72 faisceaux lumineux mauves et rouges filant tous en ligne droite dans la même direction (gauche -> droite)
		int streakCount = 72;
		for (int i = 0; i < streakCount; i++) {
			int hash1 = ((i * 73856093) ^ 0x5F3759DF) & 0x7FFFFFFF;
			int hash2 = ((i * 19349663) ^ 0x1B873593) & 0x7FFFFFFF;

			float speed = 1.65f + (hash1 % 140) / 100.0f;
			float progress = (sec * speed + (hash2 % 1000) / 1000.0f) % 1.0f;
			int len = Math.max(48, Math.round(w * (0.14f + (hash1 % 22) / 100.0f)));
			int thickness = 1 + (hash2 % 3);

			int xStart = Math.round(progress * (w + len * 2)) - len;
			int y = Math.round(((hash2 % 980) / 1000.0f) * h);

			int col = switch (i % 5) {
				case 0, 1 -> 0xEE9333EA; // Mauve cosmique
				case 2, 3 -> 0xEEF43F5E; // Rouge vif
				default -> 0xFFD946EF;   // Magenta lumineux
			};
			graphics.fill(xStart, y, xStart + len, y + thickness, col);

			// Coeur blanc brillant sur les lignes principales
			if (i % 4 == 0) {
				int coreX = xStart + len / 3;
				graphics.fill(coreX, y, coreX + len / 2, y + 1, 0xCCFCE7F3);
			}
		}

		// 4. Dans les dernières 0,7 s, l'écran s'embrase de blanc juste avant l'impact
		float flash = Math.max(0.0f, Math.min(1.0f, (sec - 4.3f) / 0.7f));
		if (flash > 0.0f) {
			int alpha = Math.round(flash * flash * 255.0f);
			graphics.fill(0, 0, w, h, (alpha << 24) | 0xFFFFFF);
		}
	}
}
