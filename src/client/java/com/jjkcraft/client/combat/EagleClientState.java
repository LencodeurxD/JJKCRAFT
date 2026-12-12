package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * État client du pouvoir Eagle :
 * - Suit le vol actif et la jauge "Feather" (0..100%) du joueur local.
 * - Suit l'état de vol des joueurs distants pour animer leurs ailes.
 */
public final class EagleClientState {
	private static boolean flying = false;
	private static float feather = 100.0f;
	private static final Map<Integer, Boolean> REMOTE_FLYING = new ConcurrentHashMap<>();

	private EagleClientState() {
	}

	public static boolean isFlying() {
		return flying;
	}

	public static boolean isLocalEagleFlying() {
		return ClientCharacterState.get() == JjkCharacter.EAGLE && flying;
	}

	public static float getFeather() {
		return feather;
	}

	public static void setLocalState(boolean nextFlying, float nextFeather) {
		flying = nextFlying;
		feather = Math.max(0.0f, Math.min(100.0f, nextFeather));
	}

	public static void setRemoteFlying(int entityId, boolean nextFlying) {
		if (nextFlying) {
			REMOTE_FLYING.put(entityId, Boolean.TRUE);
		} else {
			REMOTE_FLYING.remove(entityId);
		}
	}

	public static boolean isEntityFlying(int entityId, boolean isLocalPlayer) {
		if (isLocalPlayer) {
			return isLocalEagleFlying();
		}
		return Boolean.TRUE.equals(REMOTE_FLYING.get(entityId));
	}

	public static void reset() {
		flying = false;
		feather = 100.0f;
		REMOTE_FLYING.clear();
	}
}
