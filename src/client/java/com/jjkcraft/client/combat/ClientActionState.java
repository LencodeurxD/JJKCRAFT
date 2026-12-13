package com.jjkcraft.client.combat;

import com.jjkcraft.combat.ActionDef;
import com.jjkcraft.combat.ActionDefs;
import com.jjkcraft.combat.ActionTimeline;
import com.jjkcraft.spell.CombatSpell;

/**
 * Prédiction client de l'action en cours + tampon d'entrée (input buffer).
 * Même logique que le serveur (ActionTimeline) : le joueur voit tout de suite le résultat,
 * le serveur reste l'autorité et resynchronise via ActionRejectPayload.
 */
public final class ClientActionState {
	/** Un appui reste "en attente" 4 ticks (200 ms) : appuyer un peu trop tôt n'est pas perdu. */
	public static final int BUFFER_TICKS = 4;
	/** Slot virtuel du tampon pour le clic gauche (M1), qui n'est pas un sort. */
	public static final int M1_SLOT = 100;

	private static final ActionTimeline TIMELINE = new ActionTimeline();
	private static long now = 0L;

	private static int bufferedSlot = -1;
	private static boolean bufferedAlt = false;
	private static long bufferExpireTick = 0L;

	private ClientActionState() {}

	/** Appelé une fois par tick client (début de tick). */
	public static void tick() {
		now++;
		if (bufferedSlot >= 0 && now > bufferExpireTick) {
			clearBuffer();
		}
	}

	public static void buffer(int slot, boolean alt) {
		bufferedSlot = slot;
		bufferedAlt = alt;
		bufferExpireTick = now + BUFFER_TICKS;
	}

	public static boolean hasBuffered() {
		return bufferedSlot >= 0;
	}

	public static int bufferedSlot() {
		return bufferedSlot;
	}

	public static boolean bufferedAlt() {
		return bufferedAlt;
	}

	public static void clearBuffer() {
		bufferedSlot = -1;
		bufferedAlt = false;
	}

	/** @return true si le sort peut démarrer maintenant (et démarre l'action locale). */
	public static boolean tryStart(CombatSpell spell) {
		ActionDef def = ActionDefs.of(spell);
		if (def == null) {
			return true;
		}
		if (!TIMELINE.canStart(def, now, 0)) {
			return false;
		}
		TIMELINE.start(def, now);
		return true;
	}

	/** @return true si un coup M1 peut démarrer maintenant (et démarre l'action locale). */
	public static boolean tryStartM1() {
		if (!TIMELINE.canStart(ActionDefs.M1, now, 0)) {
			return false;
		}
		TIMELINE.start(ActionDefs.M1, now);
		return true;
	}

	public static ActionTimeline.Phase phase() {
		return TIMELINE.phase(now);
	}

	/** Le serveur a refusé : on oublie l'action prédite. */
	public static void onServerReject() {
		TIMELINE.clear();
		clearBuffer();
	}

	public static void reset() {
		TIMELINE.clear();
		clearBuffer();
	}
}
