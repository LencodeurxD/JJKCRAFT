package com.jjkcraft.combat;

import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.parameter.GojoParameters;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Table des actions de combat.
 */
public final class ActionDefs {
	/** Coups 1 et 2 (Bim / Bam) */
	public static final ActionDef M1 = new ActionDef(ActionKind.M1, GojoParameters.M1_STARTUP, GojoParameters.M1_ACTIVE, GojoParameters.M1_RECOVERY, GojoParameters.M1_CANCEL_FROM,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	/** Coup 3 finisseur (Boum) */
	public static final ActionDef M1_FINISHER = new ActionDef(ActionKind.M1, GojoParameters.M1_FINISHER_STARTUP, GojoParameters.M1_FINISHER_ACTIVE, GojoParameters.M1_FINISHER_RECOVERY, GojoParameters.M1_FINISHER_CANCEL_FROM,
		EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));

	private ActionDefs() {}

	@Nullable
	public static ActionDef of(CombatSpell spell) {
		return switch (spell) {
			case RED_REPULSE -> new ActionDef(ActionKind.SPELL, GojoParameters.RED_REPULSE_STARTUP, GojoParameters.RED_REPULSE_ACTIVE, GojoParameters.RED_REPULSE_RECOVERY, GojoParameters.RED_REPULSE_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case BLUE_GRASP -> new ActionDef(ActionKind.SPELL, GojoParameters.BLUE_GRASP_STARTUP, GojoParameters.BLUE_GRASP_ACTIVE, GojoParameters.BLUE_GRASP_RECOVERY, GojoParameters.BLUE_GRASP_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case INFINITY_FLASH -> new ActionDef(ActionKind.MOBILITY, GojoParameters.INFINITY_FLASH_STARTUP, GojoParameters.INFINITY_FLASH_ACTIVE, GojoParameters.INFINITY_FLASH_RECOVERY, GojoParameters.INFINITY_FLASH_CANCEL_FROM, ActionDef.ANY);
			case RED_DETONATION -> new ActionDef(ActionKind.SPELL, GojoParameters.RED_DETONATION_STARTUP, GojoParameters.RED_DETONATION_ACTIVE, GojoParameters.RED_DETONATION_RECOVERY, GojoParameters.RED_DETONATION_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case BLUE_SINGULARITY -> new ActionDef(ActionKind.SPELL, GojoParameters.BLUE_SINGULARITY_STARTUP, GojoParameters.BLUE_SINGULARITY_ACTIVE, GojoParameters.BLUE_SINGULARITY_RECOVERY, GojoParameters.BLUE_SINGULARITY_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case CRIMSON_ORBIT -> new ActionDef(ActionKind.SPELL, GojoParameters.CRIMSON_ORBIT_STARTUP, GojoParameters.CRIMSON_ORBIT_ACTIVE, GojoParameters.CRIMSON_ORBIT_RECOVERY, GojoParameters.CRIMSON_ORBIT_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case HOLLOW_PURPLE -> new ActionDef(ActionKind.ULTIMATE, GojoParameters.HOLLOW_PURPLE_STARTUP, GojoParameters.HOLLOW_PURPLE_ACTIVE, GojoParameters.HOLLOW_PURPLE_RECOVERY, GojoParameters.HOLLOW_PURPLE_CANCEL_FROM,
				EnumSet.of(ActionKind.M1, ActionKind.SPELL, ActionKind.MOBILITY, ActionKind.ULTIMATE));
			case SUKUNA_REALITY_SLASH -> new ActionDef(ActionKind.SPELL,
				com.jjkcraft.parameter.SukunaParameters.REALITY_SLASH_CHARGE_TICKS, 1,
				com.jjkcraft.parameter.SukunaParameters.REALITY_SLASH_RELEASE_TICKS,
				com.jjkcraft.parameter.SukunaParameters.REALITY_SLASH_CHARGE_TICKS + 1,
				EnumSet.noneOf(ActionKind.class));
			case SUKUNA_FUGA -> new ActionDef(ActionKind.SPELL,
				com.jjkcraft.parameter.SukunaParameters.FUGA_CHARGE_TICKS, 1,
				com.jjkcraft.parameter.SukunaParameters.FUGA_RELEASE_ANIMATION_TICKS,
				com.jjkcraft.parameter.SukunaParameters.FUGA_CHARGE_TICKS + 1,
				EnumSet.noneOf(ActionKind.class));
			default -> null; // Domaine, Sukuna, Eagle
		};
	}
}
