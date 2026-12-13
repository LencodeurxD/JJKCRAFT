package com.jjkcraft.combat;

import com.jjkcraft.spell.CombatSpell;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Table des actions de combat. Valeurs PROVISOIRES (à régler en jeu).
 * Un sort sans définition (null) n'est pas contrôlé par la machine à états : comportement inchangé.
 * Pour l'instant seul Infinity (Gojo) est branché.
 */
public final class ActionDefs {
	/** Coups 1 et 2 (Bim / Bam) : démarrage 3, impact 2, récupération 5 ; enchaînable au tick 10 (0,50 s, même rythme que la preview). */
	public static final ActionDef M1 = new ActionDef(ActionKind.M1, 3, 2, 5, 10,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	/** Coup 3 finisseur (Boum) : démarrage 4, impact 2, cooldown 10 ticks (0,50 s) après l'impact avant le combo suivant. */
	public static final ActionDef M1_FINISHER = new ActionDef(ActionKind.M1, 4, 2, 10, 16,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	private ActionDefs() {}

	@Nullable
	public static ActionDef of(CombatSpell spell) {
		return switch (spell) {
			case INFINITE_PULSE -> new ActionDef(ActionKind.SPELL, 2, 6, 6, 8,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case INFINITE_PROJECTILE -> new ActionDef(ActionKind.SPELL, 3, 4, 8, 7,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case LIMITLESS_MAXIMUM -> new ActionDef(ActionKind.SPELL, 4, 10, 10, 14,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case LIMITLESS_MOBILITY -> new ActionDef(ActionKind.MOBILITY, 1, 4, 4, 1, ActionDef.ANY);
			default -> null; // Domaine, Sukuna, Eagle : pas encore migrés
		};
	}
}
