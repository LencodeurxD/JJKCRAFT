package com.jjkcraft.combat;

import com.jjkcraft.parameter.SukunaParameters;

/**
 * Timings partages (serveur + client) de l'attaque "Slash Projectile" de Sukuna (touche [1]).
 * Deroule : coup de pied tournant (Zip) -> pause -> coup de pied tournant inverse (Zap).
 * Un seul endroit a regler : animation, lancers de slash et recharge restent synchronises.
 */
public final class SukunaSlashProjectileTiming {
	/** Duree de chaque coup de pied tournant (ticks, 20 ticks = 1 seconde). */
	public static final int KICK_TICKS = SukunaParameters.SLASH_PROJECTILE_KICK_TICKS;

	/** Tick (dans le coup de pied) ou le slash part : le contact de l'animation (40 % du coup). */
	public static final int HIT_TICK = SukunaParameters.SLASH_PROJECTILE_HIT_TICK;

	/** Pause entre la fin du 1er coup de pied et le debut du 2e : 0,2 seconde. */
	public static final int PAUSE_TICKS = SukunaParameters.SLASH_PROJECTILE_PAUSE_TICKS;

	/** Tick (depuis le debut de l'attaque) ou demarre le 2e coup de pied. */
	public static final int SECOND_KICK_START = KICK_TICKS + PAUSE_TICKS;

	/** Duree totale de la sequence. */
	public static final int TOTAL_TICKS = SECOND_KICK_START + KICK_TICKS;

	/** Recharge, comptee depuis le debut de l'attaque (3 secondes). */
	public static final int COOLDOWN_TICKS = SukunaParameters.SLASH_PROJECTILE_COOLDOWN;

	/** Index d'animation du coup de pied tournant du M1 (2e coup). */
	public static final int ANIM_KICK = 1;

	/** Index d'animation du meme coup de pied, inverse (miroir). Valeur speciale hors du combo M1. */
	public static final int ANIM_KICK_MIRRORED = SukunaM1Timing.COMBO_LENGTH;

	private SukunaSlashProjectileTiming() {}
}
