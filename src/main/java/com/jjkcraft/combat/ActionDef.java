package com.jjkcraft.combat;

import java.util.EnumSet;
import java.util.Set;

/**
 * Définition (en ticks) d'une action de combat : démarrage -> active -> récupération.
 *
 * @param cancelFrom tick (depuis le début de l'action) à partir duquel on peut l'annuler vers {@code cancelInto}
 * @param cancelInto catégories d'actions vers lesquelles l'annulation est permise
 */
public record ActionDef(
	ActionKind kind,
	int startupTicks,
	int activeTicks,
	int recoveryTicks,
	int cancelFrom,
	Set<ActionKind> cancelInto
) {
	public static final Set<ActionKind> ANY = EnumSet.allOf(ActionKind.class);

	public int totalTicks() {
		return startupTicks + activeTicks + recoveryTicks;
	}

	/**
	 * @param next    catégorie de la nouvelle action demandée
	 * @param elapsed ticks écoulés depuis le début de l'action courante
	 */
	public boolean allowsNext(ActionKind next, int elapsed) {
		if (elapsed >= totalTicks()) {
			return true;
		}
		// Une mobilité (dash / blink) annule toujours la récupération (endlag) de l'action en cours.
		if (next == ActionKind.MOBILITY && elapsed >= startupTicks + activeTicks) {
			return true;
		}
		return elapsed >= cancelFrom && cancelInto.contains(next);
	}
}
