package com.jjkcraft.combat;

import com.jjkcraft.parameter.SukunaParameters;

/**
 * Timings partages (serveur + client) du combo M1 de Sukuna.
 * Un seul endroit a regler : l'animation, les degats et l'enchainement restent synchronises.
 */
public final class SukunaM1Timing {
	public static final int COMBO_LENGTH = SukunaParameters.M1_COMBO_LENGTH;

	/** Duree totale de chaque coup (en ticks, 20 ticks = 1 seconde). */
	public static final int[] DURATIONS = SukunaParameters.M1_DURATION_TICKS;

	/** Tick ou le coup touche vraiment (les degats partent a ce moment). */
	public static final int[] HIT_FRAMES = SukunaParameters.M1_HIT_TICKS;

	/**
	 * Tick a partir duquel on peut deja lancer le coup suivant (annulation de la fin du coup).
	 * C'est ce qui rend le combo fluide : pas besoin d'attendre la fin complete de l'animation.
	 * Pour le dernier coup (finisseur), c'est la fin complete + un petit temps de recuperation.
	 */
	public static final int[] CHAIN_FROM = SukunaParameters.M1_CHAIN_FROM_TICKS;

	/** Apres ce delai sans attaquer, le combo repart du premier coup. */
	public static final int COMBO_RESET_TICKS = SukunaParameters.M1_COMBO_RESET_TICKS;

	/** Un clic fait un peu trop tot est garde en memoire pendant ce nombre de ticks. */
	public static final int INPUT_BUFFER_TICKS = SukunaParameters.M1_INPUT_BUFFER_TICKS;

	/** Tolerance du serveur (latence reseau) sur la fenetre d'enchainement. */
	public static final int SERVER_SLACK_TICKS = SukunaParameters.M1_SERVER_SLACK_TICKS;

	private SukunaM1Timing() {}
}
