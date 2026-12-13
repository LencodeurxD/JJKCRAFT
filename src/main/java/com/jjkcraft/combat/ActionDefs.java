package com.jjkcraft.combat;

import com.jjkcraft.spell.CombatSpell;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Table des actions de combat.
 */
public final class ActionDefs {
	/** Coups 1 et 2 (Bim / Bam) */
	public static final ActionDef M1 = new ActionDef(ActionKind.M1, 3, 2, 5, 10,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	/** Coup 3 finisseur (Boum) */
	public static final ActionDef M1_FINISHER = new ActionDef(ActionKind.M1, 4, 2, 10, 16,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	private ActionDefs() {}

	@Nullable
	public static ActionDef of(CombatSpell spell) {
		return switch (spell) {
			case RED_REPULSE -> new ActionDef(ActionKind.SPELL, 9, 5, 4, 18,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case BLUE_GRASP -> new ActionDef(ActionKind.SPELL, 5, 11, 9, 25,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case INFINITY_FLASH -> new ActionDef(ActionKind.MOBILITY, 2, 6, 2, 10, ActionDef.ANY);
			case RED_DETONATION -> new ActionDef(ActionKind.SPELL, 6, 3, 3, 12,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case BLUE_SINGULARITY -> new ActionDef(ActionKind.SPELL, 8, 2, 2, 12,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case CRIMSON_ORBIT -> new ActionDef(ActionKind.SPELL, 8, 2, 2, 12,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case HOLLOW_PURPLE -> new ActionDef(ActionKind.ULTIMATE, 47, 5, 40, 92,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			default -> null; // Domaine, Sukuna, Eagle
		};
	}
}
