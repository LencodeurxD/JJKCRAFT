package com.jjkcraft.client.combat;

import net.minecraft.client.Minecraft;

/** Hitstun côté client : tant que dure l'étourdissement, déplacement et sorts sont bloqués. */
public final class ClientHitstunState {
	private static int ticks = 0;

	private ClientHitstunState() {}

	public static void start(int durationTicks) {
		ticks = Math.max(ticks, durationTicks);
	}

	public static boolean isStunned() {
		return ticks > 0;
	}

	/** Début de tick client. Relâche les touches de déplacement tant que le joueur est étourdi. */
	public static void tick(Minecraft client) {
		if (ticks <= 0) {
			return;
		}
		ticks--;
		if (client.player == null) {
			ticks = 0;
			return;
		}
		client.options.keyUp.setDown(false);
		client.options.keyDown.setDown(false);
		client.options.keyLeft.setDown(false);
		client.options.keyRight.setDown(false);
		client.options.keyJump.setDown(false);
		client.options.keySprint.setDown(false);
		client.player.setSprinting(false);
	}

	public static void reset() {
		ticks = 0;
	}
}
