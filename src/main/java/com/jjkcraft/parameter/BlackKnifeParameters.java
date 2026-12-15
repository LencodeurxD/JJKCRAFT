package com.jjkcraft.parameter;

/** Point central des valeurs d'equilibrage du pouvoir Black Knife (Roaring Knight). */
public final class BlackKnifeParameters {
	private BlackKnifeParameters() {}

	/** Soin de 1 point de vie tous les N ticks (20 ticks = 1 seconde). */
	public static final int HEALTH_REGEN_INTERVAL_TICKS = 100;

	// Look du joueur : epaisseur du contour blanc exterieur, en pixels de skin (1 px = 1/16 de bloc).
	// Fix Roaring Knight : 0.35f au lieu de 1.4f pour un contour fin autour de la silhouette.
	public static final float OUTLINE_THICKNESS_PX = 0.35f;

	// true pour un skin Slim / Alex (bras 3 px), false pour un skin large / Steve (bras 4 px).
	public static final boolean SLIM_ARMS = false;

	// Trainee d'echos style Roaring Knight (Deltarune) : silhouette figee qui derive derriere le joueur.
	public static final boolean ECHO_ENABLED = true;
	/** Nombre d'echos apparus par seconde (10/s par defaut). */
	public static final float ECHO_SPAWN_PER_SECOND = 10.0f;
	/** Duree de vie d'un echo en secondes (1s par defaut). */
	public static final float ECHO_LIFETIME_SECONDS = 1.0f;
	/** Distance totale parcourue derriere le joueur avant de disparaitre, en blocs (2 blocs par defaut). */
	public static final float ECHO_TRAVEL_BLOCKS = 2.00f;
	/** Opacite initiale identique pour le noir et le contour blanc d'un echo (0..1), decroit jusqu'a 0. */
	public static final float ECHO_ALPHA = 0.55f;
	/** Opacite initiale du contour blanc d'un echo (egale a ECHO_ALPHA). */
	public static final float ECHO_OUTLINE_ALPHA = ECHO_ALPHA;
	/** Opacite initiale du coeur noir d'un echo (egale a ECHO_ALPHA). */
	public static final float ECHO_BODY_ALPHA = ECHO_ALPHA;

	// Flottement cosmetique du Roaring Knight (sans vol : gravite et saut bloc par bloc normaux).
	/** Hauteur minimale au-dessus du sol a la position la plus basse, en blocs. */
	public static final float FLOAT_MIN_HEIGHT_BLOCKS = 0.50f;
	/** Oscillation verticale totale au-dessus du point bas, en blocs (0.50 -> 0.80). */
	public static final float FLOAT_BOB_RANGE_BLOCKS = 0.30f;
	/** Frequence du flottement vertical (cycles par seconde). */
	public static final float FLOAT_BOB_FREQUENCY_HZ = 0.75f;
}
