package com.jjkcraft.parameter;

/** Point central des valeurs d'equilibrage du pouvoir Black Knife (Roaring Knight). */
public final class BlackKnifeParameters {
	private BlackKnifeParameters() {}

	/** Soin de 1 point de vie tous les N ticks (20 ticks = 1 seconde). */
	public static final int HEALTH_REGEN_INTERVAL_TICKS = 100;

	// Look du joueur : epaisseur du contour blanc exterieur, en pixels de skin (1 px = 1/16 de bloc).
	public static final float OUTLINE_THICKNESS_PX = 0.35f;
	public static final boolean SLIM_ARMS = false;

	// Trainee d'echos style Roaring Knight (Deltarune)
	public static final boolean ECHO_ENABLED = true;
	public static final float ECHO_SPAWN_PER_SECOND = 10.0f;
	public static final float ECHO_LIFETIME_SECONDS = 1.0f;
	public static final float ECHO_TRAVEL_BLOCKS = 2.00f;
	public static final float ECHO_ALPHA = 0.55f;
	public static final float ECHO_OUTLINE_ALPHA = ECHO_ALPHA;
	public static final float ECHO_BODY_ALPHA = ECHO_ALPHA;

	// Flottement cosmetique du Roaring Knight
	public static final float FLOAT_MIN_HEIGHT_BLOCKS = 0.50f;
	public static final float FLOAT_BOB_RANGE_BLOCKS = 0.30f;
	public static final float FLOAT_BOB_FREQUENCY_HZ = 0.75f;

	// Intro d'entree de Black Knife
	public static final float INTRO_TOTAL_TICKS = 280.0f;
	public static final float INTRO_LOCK_END_TICKS = 212.0f;
	public static final float INTRO_HIT_TICK = 90.0f;
	public static final float INTRO_GLITCH_END_TICK = 44.0f;
	public static final int INTRO_GHOST_COUNT = 6;
	public static final float INTRO_GHOST_STEP_BLOCKS = 0.16f;
	public static final float INTRO_SILHOUETTE_START_TICK = 70.0f;
	public static final float INTRO_SILHOUETTE_END_TICK = 90.0f;
	public static final float INTRO_SWORD_APPEAR_TICK = 90.0f;
	public static final float INTRO_SWORD_APPEAR_END_TICK = 98.0f;
	public static final float INTRO_LINE_START_TICK = 194.0f;
	public static final float INTRO_LINE_END_TICK = 268.0f;
	public static final float INTRO_BLADE_HEIGHT_BLOCKS = 30.0f;
	public static final float INTRO_WORLD_DOME_RADIUS = 64.0f;
	public static final float INTRO_RED_START_TICK = 94.0f;
	public static final float INTRO_RED_FADE_START_TICK = 188.0f;
	public static final float INTRO_RED_FADE_END_TICK = 196.0f;

	// M1 : deux gros coups d'epee lourds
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

	// Attaque [1] : Roaring Knight Star Attack (flux continu qui depasse la zone, attraction, verrou rouge et explosion)
	public static final int STAR_ATTACK_COOLDOWN = 200;
	public static final int STAR_TOTAL_TICKS = 150;
	public static final int STAR_CONE_SNAP_TICK = 16;
	public static final int STAR_WINDUP_TICKS = 20;
	public static final int STAR_EMIT_START_TICK = 18;
	public static final int STAR_EMIT_END_TICK = 82;
	public static final int STAR_PAUSE_TICK = 88;
	public static final int STAR_LOCK_START_TICK = 94;
	public static final int STAR_RED_FLASH_TICK = 99;
	public static final int STAR_EXPLODE_TICK = 113;
	public static final int STAR_CASTER_FREEZE_TICKS = 116;
	public static final int STAR_SHARD_LIFE_TICKS = 38;
	public static final int STAR_COUNT = 44;
	public static final int STAR_SHARDS_PER_STAR = 8;
	public static final double STAR_CAPTURE_MIN_DIST = 1.5;
	public static final double STAR_CAPTURE_MAX_DIST = 21.5;
	public static final double STAR_DESPAWN_DIST = 28.5;
	public static final double STAR_CONE_LENGTH = 21.5;
	public static final double STAR_CONE_HALF_WIDTH = 4.6;
	public static final double STAR_CONE_HALF_HEIGHT = 1.65;
	public static final double STAR_GRAZE_DAMAGE = 1.5;
	public static final double STAR_BURST_RADIUS = 4.2;
	public static final double STAR_SHARD_SPEED = 0.78;
	public static final float STAR_BURST_DAMAGE = 3.5f;
	public static final float STAR_SHARD_DAMAGE = 1.5f;
	public static final float STAR_MAX_DAMAGE_PER_TARGET = 20.0f;
	public static final int STAR_HITSTUN_TICKS = 10;
	public static final float STAR_BURST_CAMERA_SHAKE = 0.85f;
}
