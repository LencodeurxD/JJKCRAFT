package com.jjkcraft.client.combat;

/**
 * État du Mugen du joueur local, tel que confirmé par le serveur.
 * Sert uniquement à l'indicateur du HUD de combat : rien n'est rendu dans le monde.
 */
public final class MugenClientState {
	private static boolean active = false;

	private MugenClientState() {
	}

	public static boolean isActive() {
		return active;
	}

	public static void setActive(boolean value) {
		active = value;
	}

	public static void reset() {
		active = false;
	}
}
