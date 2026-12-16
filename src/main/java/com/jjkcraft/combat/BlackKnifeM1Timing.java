package com.jjkcraft.combat;

import com.jjkcraft.parameter.BlackKnifeParameters;

/**
 * Timings partages (serveur + client) des deux M1 lourds de Black Knife.
 * Il n'y a pas de reset de combo : les deux coups d'epee alternent simplement (0 <-> 1).
 */
public final class BlackKnifeM1Timing {
	public static final int COMBO_LENGTH = BlackKnifeParameters.M1_COMBO_LENGTH;
	public static final int[] DURATIONS = BlackKnifeParameters.M1_DURATION_TICKS;
	public static final int[] HIT_FRAMES = BlackKnifeParameters.M1_HIT_TICKS;
	public static final int[] CHAIN_FROM = BlackKnifeParameters.M1_CHAIN_FROM_TICKS;
	public static final int INPUT_BUFFER_TICKS = BlackKnifeParameters.M1_INPUT_BUFFER_TICKS;
	public static final int SERVER_SLACK_TICKS = BlackKnifeParameters.M1_SERVER_SLACK_TICKS;

	private BlackKnifeM1Timing() {}
}
