package com.jjkcraft.parameter;

/** Point central des valeurs d'equilibrage des attaques de Sukuna. */
public final class SukunaParameters {
	private SukunaParameters() {}

	// Cooldowns (ticks).
	public static final int DISMANTLE_COOLDOWN = 8;
	public static final int DISMANTLE_HELD_COOLDOWN = 10;
	public static final int CLEAVE_COOLDOWN = 50;
	public static final int WORLD_SLASH_COOLDOWN = 220;
	public static final int DOMAIN_COOLDOWN = 900;
	public static final int SLASH_PROJECTILE_COOLDOWN = 60;
	public static final int CUTTING_DASH_COOLDOWN = 120;
	public static final int SPIDER_CUT_COOLDOWN = 110;
	public static final int REALITY_SLASH_COOLDOWN = 300;
	public static final int REALITY_SLASH_CHARGE_TICKS = 20;
	public static final int REALITY_SLASH_ANIMATION_TICKS = 24;
	public static final int REALITY_SLASH_RELEASE_TICKS = 8;
	public static final float REALITY_SLASH_DAMAGE = 8.0f;
	public static final int FUGA_COOLDOWN = 160;
	public static final int FUGA_CHARGE_TICKS = 40;
	public static final int FUGA_RELEASE_ANIMATION_TICKS = 8;
	public static final float FUGA_DAMAGE = 6.0f;
	public static final double FUGA_ARROW_SPEED = 3.0;
	public static final int FUGA_ARROW_LIFETIME_TICKS = 80;
	public static final int FUGA_PILLAR_LIFETIME_TICKS = 24;
	public static final double FUGA_PILLAR_RADIUS = 3.5;
	public static final double FUGA_PILLAR_HEIGHT = 10.0;
	public static final int HEALTH_REGEN_INTERVAL_TICKS = 100;

	// M1 a quatre coups : valeurs par index de coup.
	public static final int M1_COMBO_LENGTH = 4;
	public static final int[] M1_DURATION_TICKS = { 10, 12, 13, 15 };
	public static final int[] M1_HIT_TICKS = { 4, 5, 6, 7 };
	public static final int[] M1_CHAIN_FROM_TICKS = { 6, 8, 9, 18 };
	public static final int M1_COMBO_RESET_TICKS = 38;
	public static final int M1_INPUT_BUFFER_TICKS = 9;
	public static final int M1_SERVER_SLACK_TICKS = 1;
	public static final double M1_REACH = 3.3;
	public static final float[] M1_DAMAGE = { 1f, 1.5f, 1.5f, 3f };
	public static final double[] M1_LUNGE_SPEED = { 0.50, 0.40, 0.34, 0.60 };
	public static final double[] M1_HOP = { 0.0, 0.22, 0.34, 0.0 };
	public static final float[] M1_CAMERA_SHAKE = { 0.20f, 0.26f, 0.34f, 0.70f };
	public static final double[] M1_KNOCKBACK = { 0.24, 0.24, 0.24, 0.62 };
	public static final double[] M1_KNOCKBACK_UP = { 0.03, 0.12, 0.12, 0.30 };
	public static final int[] M1_STUN_TICKS = { 5, 5, 7, 11 };

	// Slash Projectile (1): timings synchronises avec l'animation.
	public static final int SLASH_PROJECTILE_KICK_TICKS = 10;
	public static final int SLASH_PROJECTILE_HIT_TICK = 4;
	public static final int SLASH_PROJECTILE_PAUSE_TICKS = 4;

	// Dismantle / slash.
	public static final float SLASH_DAMAGE = 2.0f;
	public static final double CLEAVE_RANGE = 22.0;
	public static final float CLEAVE_MAX_HEALTH_FRACTION = 0.05f;
	public static final int CLEAVE_ANIMATION_TICKS = 8;
	public static final int CLEAVE_IMPACT_TICK = 5;
	public static final float WORLD_SLASH_MIN_DAMAGE = 35.0f;
	public static final float WORLD_SLASH_MAX_HEALTH_FRACTION = 0.65f;
	public static final double SLASH_PROJECTILE_SPEED = 10.0;
	public static final int SLASH_PROJECTILE_LIFE_TICKS = 20;
	public static final double DISMANTLE_CUT_DISTANCE = 100.0;
	public static final int DISMANTLE_MAX_BLOCKS = 5;
	public static final int CROSS_LIFE_TICKS = 10;
	public static final int CLEAVE_LIFE_TICKS = 10;
	public static final int WORLD_SLASH_LIFE_TICKS = 20;
	public static final double WORLD_SLASH_HALF_SPAN = 7.0;
	public static final int WORLD_SLASH_MAX_SLICED_ENTITIES = 48;

	// Cutting Dash.
	public static final int CUTTING_DASH_TICKS = 6;
	public static final int CUTTING_DASH_SLASH_TICK = 10;
	public static final int CUTTING_DASH_TOTAL_TICKS = 16;
	public static final int CUTTING_DASH_FX_LIFE_TICKS = 26;
	public static final double CUTTING_DASH_DISTANCE = 10.0;
	public static final float CUTTING_DASH_DAMAGE = 2.0f;
	public static final float CUTTING_DASH_SLASH_DAMAGE = 4.0f;
	public static final double CUTTING_DASH_CORRIDOR_HALF_WIDTH = 2.0;
	public static final double CUTTING_DASH_KNOCKBACK = 0.35;
	public static final double CUTTING_DASH_KNOCKBACK_UP = 0.12;
	public static final int CUTTING_DASH_STUN_TICKS = 8;
	public static final double CUTTING_DASH_SLASH_KNOCKBACK = 0.25;
	public static final double CUTTING_DASH_SLASH_KNOCKBACK_UP = 0.28;
	public static final int CUTTING_DASH_SLASH_STUN_TICKS = 10;

	// Spider Cut (touche [3]) — 12x12 Anime Pro.
	public static final int SPIDER_CUT_TOTAL_TICKS = 24;
	public static final int SPIDER_CUT_BUSY_TICKS = 6;
	public static final double SPIDER_CUT_HALF_SIZE = 6.0;
	public static final float SPIDER_CUT_DAMAGE = 6.0f;
	public static final int SPIDER_CUT_STUN_TICKS = 14;

	// Malevolent Shrine (domaine).
	public static final int DOMAIN_RADIUS = 200;
	public static final int DOMAIN_CAST_TICKS = 42;
	public static final int DOMAIN_OUTRO_TICKS = 42;
	public static final int DOMAIN_TOTAL_TICKS = 799;
	public static final int DOMAIN_HAND_SIGN_PHASE = 10;
	public static final int DOMAIN_IMPACT_PHASE = 13;
	public static final int DOMAIN_COLLAPSING_PHASE = 14;
	public static final float DOMAIN_DAMAGE_MIN = 1.5f;
	public static final float DOMAIN_DAMAGE_MAX_HEALTH_FRACTION = 0.10f;
}
