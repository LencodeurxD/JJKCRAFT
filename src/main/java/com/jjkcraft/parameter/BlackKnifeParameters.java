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

	// Intro d'entree de Black Knife (reproduction de la video "The Roaring Knight's Roar", 14 s).
	// Le theme demarre a la fin de l'intro. Tous les temps sont en ticks (20 ticks = 1 seconde).
	/** Duree totale de la mise en scene d'entree (280 ticks = 14 s, comme la video et son son). */
	public static final float INTRO_TOTAL_TICKS = 280.0f;
	/** Tick ou le joueur retrouve la liberte de mouvement et de camera (10,6 s : le rouge est parti). */
	public static final float INTRO_LOCK_END_TICKS = 212.0f;
	/** Le gros coup du rugissement (4,5 s dans la video). */
	public static final float INTRO_HIT_TICK = 90.0f;
	/** Debut : le Knight glitche, son corps laisse des traînees (copies decalees vers sa droite) jusqu'a ce tick (2,2 s). */
	public static final float INTRO_GLITCH_END_TICK = 44.0f;
	/** Nombre maximum de copies de traînee et ecart entre deux copies (en blocs). */
	public static final int INTRO_GHOST_COUNT = 6;
	public static final float INTRO_GHOST_STEP_BLOCKS = 0.16f;
	/** Silhouette blanche pleine du Knight (3,5 s -> 4,5 s dans la video) : le corps devient entierement blanc. */
	public static final float INTRO_SILHOUETTE_START_TICK = 70.0f;
	public static final float INTRO_SILHOUETTE_END_TICK = 90.0f;
	/** L'epee apparait dans la main entre 90 et 98 (elle grandit depuis la poignee). */
	public static final float INTRO_SWORD_APPEAR_TICK = 90.0f;
	public static final float INTRO_SWORD_APPEAR_END_TICK = 98.0f;
	/** Fil blanc vertical qui pend du ciel jusqu'a la main du Knight (10,0 s -> 13,4 s dans la video). */
	public static final float INTRO_LINE_START_TICK = 194.0f;
	public static final float INTRO_LINE_END_TICK = 268.0f;
	/** Hauteur du fil blanc au-dessus de la main (en blocs) : il sort de l'ecran par le haut. */
	public static final float INTRO_BLADE_HEIGHT_BLOCKS = 30.0f;
	/** Rayon des domes de couleur (monde sombre / monde rouge) autour du joueur, en blocs (22 laissait voir le bord du dome et le ciel non teinte). */
	public static final float INTRO_WORLD_DOME_RADIUS = 64.0f;
	/** Debut de la vague rose qui devient rouge (4,7 s), debut et fin du fondu du rouge (9,4 s -> 9,8 s : mesure image par image sur la video). */
	public static final float INTRO_RED_START_TICK = 94.0f;
	public static final float INTRO_RED_FADE_START_TICK = 188.0f;
	public static final float INTRO_RED_FADE_END_TICK = 196.0f;

	// M1 : deux gros coups d'epee lourds qui alternent (0 <-> 1, aucun reset de combo, cadence maitrisee anti-spam).
	public static final int M1_COMBO_LENGTH = 2;
	public static final int[] M1_DURATION_TICKS = { 22, 24 };
	public static final int[] M1_HIT_TICKS = { 7, 8 };
	public static final int[] M1_CHAIN_FROM_TICKS = { 24, 26 };
	public static final int M1_INPUT_BUFFER_TICKS = 4;
	public static final int M1_SERVER_SLACK_TICKS = 1;
	public static final double M1_REACH = 3.5;
	public static final float[] M1_DAMAGE = { 3.0f, 3.0f };
	public static final double[] M1_LUNGE_SPEED = { 0.58, 0.62 };
	public static final float[] M1_CAMERA_SHAKE = { 0.70f, 0.72f };
	public static final double[] M1_KNOCKBACK = { 0.62, 0.62 };
	public static final double[] M1_KNOCKBACK_UP = { 0.28, 0.30 };
	public static final int[] M1_STUN_TICKS = { 11, 11 };
}
