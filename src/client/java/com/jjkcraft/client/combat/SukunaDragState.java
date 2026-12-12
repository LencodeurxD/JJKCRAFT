package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaSlashPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public final class SukunaDragState {
	private static final double FLICK_WINDOW_FRACTION = 0.095;
	private static final double MIN_FLICK_PIXELS = 42.0;

	private static boolean cursorUnlocked = false;
	private static double lastX = 0.0;
	private static double lastY = 0.0;

	private SukunaDragState() {}

	public static boolean isCursorUnlocked() { return cursorUnlocked; }

	public static void tick(Minecraft mc, boolean dragHeld) {
		if (mc.player == null || ClientCharacterState.get() != JjkCharacter.SUKUNA) {
			if (cursorUnlocked) {
				relockCursor(mc);
			}
			reset();
			return;
		}

		if (dragHeld) {
			if (!cursorUnlocked) {
				cursorUnlocked = true;
				mc.mouseHandler.releaseMouse();
				lastX = mc.mouseHandler.xpos();
				lastY = mc.mouseHandler.ypos();
			} else {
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

				if (Math.hypot(dx, dy) >= threshold && !AbilityState.isSlotOnCooldown(0)) {
					double midX = (prevX + x) * 0.5;
					double midY = (prevY + y) * 0.5;
					float ndcX = Mth.clamp((float) ((midX / winW) * 2.0 - 1.0), -0.95f, 0.95f);
					float ndcY = Mth.clamp((float) (1.0 - (midY / winH) * 2.0), -0.95f, 0.95f);
					float rollAngle = (float) Math.atan2(dy, dx);

					AbilityState.activateSlot(0, false);
					ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_PROJECTILE, rollAngle);
					ClientPlayNetworking.send(new SukunaSlashPayload(1, ndcX, ndcY, rollAngle));
				}
			}
			ClientSukunaAnimState.setLocalHold(cursorUnlocked, 0.0f);
		} else if (cursorUnlocked) {
			relockCursor(mc);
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
		cursorUnlocked = false;
		ClientSukunaAnimState.setLocalHold(false, 0.0f);
	}
}
