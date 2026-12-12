package com.jjkcraft.client.combat;

/**
 * État de la barrière passive Infinity du joueur local, confirmé par le serveur.
 * Contient aussi le pourcentage de la jauge (0..100) et le compte à rebours si brisée (4 min).
 */
public final class MugenClientState {
	private static boolean active = false;
	private static float gauge = 100.0f;
	private static int brokenTicks = 0;

	private MugenClientState() {
	}

	public static boolean isActive() {
		return active;
	}

	public static float getGauge() {
		return gauge;
	}

	public static int getBrokenTicks() {
		return brokenTicks;
	}

	public static boolean isBroken() {
		return brokenTicks > 0;
	}

	public static void setState(boolean nextActive, float nextGauge, int nextBrokenTicks) {
		active = nextActive;
		gauge = Math.max(0.0f, Math.min(100.0f, nextGauge));
		brokenTicks = Math.max(0, nextBrokenTicks);
	}

	public static void reset() {
		active = false;
		gauge = 100.0f;
		brokenTicks = 0;
	}
}
