package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Réticule du mode Battleground. Le réticule vanilla n'existe pas en 3e personne : on dessine le nôtre au centre
 * de l'écran, qui est exactement le point visé par les sorts.
 */
public final class BattleReticleHud {
	private static final int ARM = 4;
	private static final int GAP = 3;
	private static final int OUTLINE = 0xAA000000;
	private static final int COLOR = 0xFFE6F6FF;

	private BattleReticleHud() {}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (!BattleCameraController.isActive(mc) || mc.gui.screen() != null || GojoIntroState.isPlaying() || BlackKnifeIntroState.isPlaying()) {
			return;
		}
		int cx = graphics.guiWidth() / 2;
		int cy = graphics.guiHeight() / 2;

		// point central
		graphics.fill(cx - 1, cy - 1, cx + 1, cy + 1, OUTLINE);
		graphics.fill(cx, cy, cx + 1, cy + 1, COLOR);

		// quatre traits, avec contour sombre pour rester lisible sur tous les fonds
		arm(graphics, cx - GAP - ARM, cy, cx - GAP, cy + 1);
		arm(graphics, cx + GAP + 1, cy, cx + GAP + 1 + ARM, cy + 1);
		arm(graphics, cx, cy - GAP - ARM, cx + 1, cy - GAP);
		arm(graphics, cx, cy + GAP + 1, cx + 1, cy + GAP + 1 + ARM);
	}

	private static void arm(GuiGraphicsExtractor graphics, int x1, int y1, int x2, int y2) {
		graphics.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, OUTLINE);
		graphics.fill(x1, y1, x2, y2, COLOR);
	}
}
