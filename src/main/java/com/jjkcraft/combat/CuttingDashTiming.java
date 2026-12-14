package com.jjkcraft.combat;

import com.jjkcraft.parameter.SukunaParameters;

/**
 * Timings et valeurs partages (serveur + client) du "Cutting Dash" de Sukuna (touche [2]).
 * Deroule : dash de 10 blocs (0,3 s) pendant lequel les mains tracent des griffures dans la realite,
 * puis a 0,5 s les griffures "coupent" l'espace (distorsion) et blessent tout le couloir du dash.
 */
public final class CuttingDashTiming {
	/** Duree du dash : 0,3 seconde. */
	public static final int DASH_TICKS = SukunaParameters.CUTTING_DASH_TICKS;

	/** Tick (depuis le debut) ou les griffures tranchent la realite : 0,5 seconde. */
	public static final int SLASH_TICK = SukunaParameters.CUTTING_DASH_SLASH_TICK;

	/** Duree totale de l'attaque (fin de l'animation et du blocage du M1). */
	public static final int TOTAL_TICKS = SukunaParameters.CUTTING_DASH_TOTAL_TICKS;

	/** Duree de vie de l'effet visuel (la coupure reste visible un moment apres le tranchage). */
	public static final int FX_LIFE_TICKS = SukunaParameters.CUTTING_DASH_FX_LIFE_TICKS;

	/** Recharge : 6 secondes. */
	public static final int COOLDOWN_TICKS = SukunaParameters.CUTTING_DASH_COOLDOWN;

	/** Distance du dash, en blocs. */
	public static final double DASH_DISTANCE = SukunaParameters.CUTTING_DASH_DISTANCE;

	/** Vitesse horizontale pendant le dash (blocs par tick). */
	public static final double DASH_SPEED = DASH_DISTANCE / DASH_TICKS;

	/** 3 coeurs pour le dash, 4 coeurs pour les griffures. */
	public static final float DASH_DAMAGE = SukunaParameters.CUTTING_DASH_DAMAGE;
	public static final float SLASH_DAMAGE = SukunaParameters.CUTTING_DASH_SLASH_DAMAGE;

	/** Demi-largeur du couloir touche par les griffures (blocs). */
	public static final double CORRIDOR_HALF_WIDTH = SukunaParameters.CUTTING_DASH_CORRIDOR_HALF_WIDTH;

	/** Index d'animation (canal M1) du Cutting Dash : juste apres le coup de pied inverse. */
	public static final int ANIM_DASH = SukunaM1Timing.COMBO_LENGTH + 1;

	private CuttingDashTiming() {}
}
