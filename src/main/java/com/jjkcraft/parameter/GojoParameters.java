package com.jjkcraft.parameter;

/**
 * Point central pour les valeurs d'equilibrage des attaques de Gojo.
 * Les durees sont en ticks (20 ticks = 1 seconde), les distances en blocs.
 */
public final class GojoParameters {
	private GojoParameters() {}

	// Cooldowns (ticks), dans l'ordre des slots 1 a 8.
	public static final int RED_REPULSE_COOLDOWN = 60;
	public static final int BLUE_GRASP_COOLDOWN = 80;
	public static final int INFINITY_FLASH_COOLDOWN = 30;
	public static final int RED_DETONATION_COOLDOWN = 120;
	public static final int BLUE_SINGULARITY_COOLDOWN = 160;
	public static final int CRIMSON_ORBIT_COOLDOWN = 160;
	public static final int HOLLOW_PURPLE_COOLDOWN = 300;
	public static final int UNLIMITED_VOID_COOLDOWN = 500;
	public static final int HEALTH_REGEN_INTERVAL_TICKS = 100;

	// M1 : enchainement de trois coups.
	public static final int M1_COMBO_LENGTH = 3;
	public static final int M1_COMBO_WINDOW_TICKS = 22;
	public static final double M1_REACH = 3.4;
	public static final double M1_MIN_DOT = 0.45;
	public static final int M1_MAX_TARGETS = 3;
	public static final double M1_LUNGE = 0.30;
	public static final float M1_DAMAGE = 1f;
	public static final float M1_FINISHER_DAMAGE = 2;
	public static final double M1_KNOCKBACK = 0.22;
	public static final double M1_KNOCKBACK_UP = 0.05;
	public static final int M1_STUN_TICKS = 8;
	public static final double M1_FINISHER_KNOCKBACK = 0.95;
	public static final double M1_FINISHER_KNOCKBACK_UP = 0.42;
	public static final int M1_FINISHER_STUN_TICKS = 14;
	// Startup, active, recovery et debut d'annulation des actions (ticks).
	public static final int M1_STARTUP = 3, M1_ACTIVE = 2, M1_RECOVERY = 5, M1_CANCEL_FROM = 10;
	public static final int M1_FINISHER_STARTUP = 4, M1_FINISHER_ACTIVE = 2, M1_FINISHER_RECOVERY = 10, M1_FINISHER_CANCEL_FROM = 16;
	public static final int RED_REPULSE_STARTUP = 9, RED_REPULSE_ACTIVE = 5, RED_REPULSE_RECOVERY = 4, RED_REPULSE_CANCEL_FROM = 18;
	public static final int BLUE_GRASP_STARTUP = 5, BLUE_GRASP_ACTIVE = 11, BLUE_GRASP_RECOVERY = 9, BLUE_GRASP_CANCEL_FROM = 25;
	public static final int INFINITY_FLASH_STARTUP = 2, INFINITY_FLASH_ACTIVE = 6, INFINITY_FLASH_RECOVERY = 2, INFINITY_FLASH_CANCEL_FROM = 10;
	public static final int RED_DETONATION_STARTUP = 6, RED_DETONATION_ACTIVE = 3, RED_DETONATION_RECOVERY = 3, RED_DETONATION_CANCEL_FROM = 12;
	public static final int BLUE_SINGULARITY_STARTUP = 8, BLUE_SINGULARITY_ACTIVE = 2, BLUE_SINGULARITY_RECOVERY = 2, BLUE_SINGULARITY_CANCEL_FROM = 12;
	public static final int CRIMSON_ORBIT_STARTUP = 8, CRIMSON_ORBIT_ACTIVE = 2, CRIMSON_ORBIT_RECOVERY = 2, CRIMSON_ORBIT_CANCEL_FROM = 12;
	public static final int HOLLOW_PURPLE_STARTUP = 47, HOLLOW_PURPLE_ACTIVE = 5, HOLLOW_PURPLE_RECOVERY = 40, HOLLOW_PURPLE_CANCEL_FROM = 92;

	// Red Repulse.
	public static final double REPULSE_DETECT_RADIUS = 4.0;
	public static final double REPULSE_TARGET_DISTANCE = 6.0;
	public static final float REPULSE_DAMAGE = 2f;
	public static final int REPULSE_VICTIM_STUN_TICKS = 10;
	public static final int REPULSE_CASTER_LOCK_TICKS = 4;
	public static final int REPULSE_EXPLODE_TICK = 9;
	public static final int REPULSE_TOTAL_TICKS = 18;

	// Blue Grasp.
	public static final double GRASP_MAX_RANGE = 10.0;
	public static final double GRASP_MIN_AIM_DOT = 0.68;
	public static final float GRASP_SLAM_DAMAGE = 1f;
	public static final int GRASP_HITSTOP_TICKS = 6;
	public static final int GRASP_PULL_START_TICK = 4;
	public static final int GRASP_CATCH_TICK = 11;
	public static final int GRASP_SLAM_TICK = 14;
	public static final int GRASP_IMPACT_TICK = 16;
	public static final int GRASP_TOTAL_TICKS = 25;

	// Infinity Flash.
	public static final double FLASH_MAX_DISTANCE = 10.0;
	public static final int FLASH_PULL_START_TICK = 2;
	public static final int FLASH_PULL_END_TICK = 7;
	public static final int FLASH_TOTAL_TICKS = 10;
	public static final double[] FLASH_PULL_CURVE = { 0.22, 0.48, 0.72, 0.90, 0.98, 1.00 };

	// Autres techniques : tick de lancement et duree totale.
	public static final int DETONATION_LAUNCH_TICK = 6, DETONATION_TOTAL_TICKS = 12;
	public static final int SINGULARITY_LAUNCH_TICK = 8, SINGULARITY_TOTAL_TICKS = 12;
	public static final int ORBIT_RELEASE_TICK = 8, ORBIT_TOTAL_TICKS = 12;
	public static final int PURPLE_LAUNCH_TICK = 47, PURPLE_RECOIL_TICKS = 40;
	public static final int PURPLE_TOTAL_TICKS = 52 + PURPLE_RECOIL_TICKS;

	// Degats appliques par les entites de techniques.
	public static final float GRASP_DAMAGE = GRASP_SLAM_DAMAGE;
	public static final float SINGULARITY_DAMAGE = 4f;
	public static final float DETONATION_DAMAGE = 4f;
	public static final float CRIMSON_ORBIT_TOTAL_DAMAGE = 2.0f;
	public static final float ORB_GIANT_DAMAGE_PER_HIT = 2.5f;
	public static final float HOLLOW_PURPLE_DAMAGE = 8.0f;
	// Unlimited Void (technique 8).
	public static final int DOMAIN_RADIUS = 15;
	public static final int DOMAIN_HAND_SIGN_END_TICK = 16;
	public static final int DOMAIN_WARP_END_TICK = 36;
	public static final int DOMAIN_ACTIVE_END_TICK = 136;
	public static final int DOMAIN_VISUAL_RECEDING_TICKS = 42;
	public static final double DOMAIN_INFINITE_WALK_TRIGGER_RADIUS = 10.5;
	public static final double DOMAIN_VISIBLE_RADIUS = 13.5;
	public static final double DOMAIN_PARK_HEIGHT = 40.0;
	public static final int DOMAIN_BLINK_TICKS = 3;
}
