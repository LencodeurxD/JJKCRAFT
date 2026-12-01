package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaSlashPayload;
import com.jjkcraft.spell.CombatSpell;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Commandes de la Lacération de Sukuna :
 * - CLIC DROIT (toujours) : coupure en X devant le joueur.
 * - CLIC GAUCHE MAINTENU : le curseur de la souris devient libre INSTANTANÉMENT. Quand on le déplace VITE,
 *   une coupure part à cet endroit, dans le sens du mouvement (aucune ligne affichée à l'écran).
 *   On peut enchaîner plusieurs coupures tant que le clic gauche reste maintenu.
 */
public final class SukunaDragState {
	/** Attente avant de libérer le curseur : 0 = instantané dès que le clic gauche est enfoncé. */
	private static final int HOLD_THRESHOLD_TICKS = 0;
	/** Mouvement minimum par tick (en pixels) pour compter comme « rapide ». */
	private static final double MIN_FLICK_PIXELS = 45.0;
	/** Ou 3 % de la largeur de la fenêtre par tick, si c'est plus grand (écrans très larges). */
	private static final double FLICK_WINDOW_FRACTION = 0.03;

	private static boolean leftHeld = false;
	private static int holdTicks = 0;
	private static boolean cursorUnlocked = false;
	private static double lastX = 0.0;
	private static double lastY = 0.0;

	private SukunaDragState() {}

	public static boolean isCursorUnlocked() { return cursorUnlocked; }

	public static void tick(Minecraft mc, boolean leftDown, int rightClicks) {
		if (mc.player == null || ClientCharacterState.get() != JjkCharacter.SUKUNA
				|| !CombatModeState.isCombatModeActive()
				|| CombatModeState.getSelectedSpellSlot() != CombatSpell.SUKUNA_DISMANTLE.slotIndex()) {
			if (cursorUnlocked) {
				relockCursor(mc);
			}
			reset();
			return;
		}

		// 1. Clic droit : TOUJOURS une coupure en X
		if (rightClicks > 0 && !cursorUnlocked && !CombatModeState.isSlotOnCooldown(0)) {
			CombatModeState.activateSlot(0, true);
			ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_CROSS_X, 0.0f);
			ClientPlayNetworking.send(new SukunaSlashPayload(0, 0.0f, 0.0f, 0.0f));
		}

		// 2. Clic gauche maintenu : curseur libre + mouvement rapide = coupure
		if (leftDown) {
			if (!leftHeld) {
				leftHeld = true;
				holdTicks = 0;
			} else {
				holdTicks++;
			}

			if (holdTicks >= HOLD_THRESHOLD_TICKS && !cursorUnlocked) {
				cursorUnlocked = true;
				mc.mouseHandler.releaseMouse();
				lastX = mc.mouseHandler.xpos();
				lastY = mc.mouseHandler.ypos();
			} else if (cursorUnlocked) {
				double x = mc.mouseHandler.xpos();
				double y = mc.mouseHandler.ypos();
				double dx = x - lastX;
				double dy = y - lastY;
				double prevX = lastX;
				double prevY = lastY;
				lastX = x;
				lastY = y;

				int winW = Math.max(1, mc.getWindow().getScreenWidth());
				int winH = Math.max(1, mc.getWindow().getScreenHeight());
				double threshold = Math.max(MIN_FLICK_PIXELS, winW * FLICK_WINDOW_FRACTION);

				if (Math.hypot(dx, dy) >= threshold && !CombatModeState.isSlotOnCooldown(0)) {
					double midX = (prevX + x) * 0.5;
					double midY = (prevY + y) * 0.5;
					float ndcX = Mth.clamp((float) ((midX / winW) * 2.0 - 1.0), -0.95f, 0.95f);
					float ndcY = Mth.clamp((float) (1.0 - (midY / winH) * 2.0), -0.95f, 0.95f);
					float rollAngle = (float) Math.atan2(dy, dx);

					CombatModeState.activateSlot(0, false);
					ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_PROJECTILE, rollAngle);
					ClientPlayNetworking.send(new SukunaSlashPayload(1, ndcX, ndcY, rollAngle));
				}
			}

			// Posture « prêt à trancher » tant que le curseur est libre
			ClientSukunaAnimState.setLocalHold(cursorUnlocked, 0.0f);
		} else if (leftHeld) {
			if (cursorUnlocked) {
				relockCursor(mc);
			}
			reset();
		}
	}

	private static void relockCursor(Minecraft mc) {
		cursorUnlocked = false;
		if (mc.gui.screen() == null) {
			mc.mouseHandler.grabMouse();
		}
	}

	public static void reset() {
		leftHeld = false;
		holdTicks = 0;
		cursorUnlocked = false;
		ClientSukunaAnimState.setLocalHold(false, 0.0f);
	}
}
