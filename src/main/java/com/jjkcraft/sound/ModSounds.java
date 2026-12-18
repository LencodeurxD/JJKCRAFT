package com.jjkcraft.sound;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	// Sons existants de JJKCRAFT
	public static final SoundEvent BLUE_OPEN = register("blue_orb_open");
	public static final SoundEvent BLUE_LOOP = register("blue_orb_loop");
	public static final SoundEvent BLUE_CLOSE = register("blue_orb_close");
	public static final SoundEvent RED_LAUNCH = register("red_orb_launch");
	public static final SoundEvent RED_EXPLOSION = register("red_orb_explosion");
	public static final SoundEvent RED_HOLD_OPEN = register("red_hold_open");
	public static final SoundEvent RED_HOLD_LOOP = register("red_hold_loop");
	public static final SoundEvent RED_HOLD_CLOSE = register("red_hold_close");
	public static final SoundEvent HOLLOW_PURPLE_CONVERGE = register("hollow_purple_converge");
	public static final SoundEvent HOLLOW_PURPLE_EMERGE = register("hollow_purple_emerge");
	public static final SoundEvent HOLLOW_PURPLE_READY_LOOP = register("hollow_purple_ready_loop");
	public static final SoundEvent HOLLOW_PURPLE_FREEZE = register("hollow_purple_freeze");
	public static final SoundEvent HOLLOW_PURPLE_LAUNCH = register("hollow_purple_launch");
	public static final SoundEvent HOLLOW_PURPLE_TRAVEL = register("hollow_purple_travel");
	public static final SoundEvent HOLLOW_PURPLE_END = register("hollow_purple_end");
	public static final SoundEvent DOMAIN_HAND_SIGN = register("domain_hand_sign");
	public static final SoundEvent DOMAIN_WARP = register("domain_warp");
	public static final SoundEvent DOMAIN_IMPACT = register("domain_impact");
	public static final SoundEvent DOMAIN_AMBIENT = register("domain_ambient");
	public static final SoundEvent DOMAIN_MUSIC = register("domain_music");
	public static final SoundEvent DOMAIN_COLLAPSE = register("domain_collapse");
	public static final SoundEvent SUKUNA_DOMAIN = register("sukuna_domain");
	public static final SoundEvent GOJO_THEME = register("gojo_theme");
	public static final SoundEvent SUKUNA_THEME = register("sukuna_theme");
	public static final SoundEvent BLACK_KNIFE_THEME = register("black_knife_theme");

	// Sons Eagle (synthétisés, 100 % originaux)
	public static final SoundEvent EAGLE_FEATHER_SHOT = register("eagle_feather_shot");
	public static final SoundEvent EAGLE_FEATHER_HIT = register("eagle_feather_hit");
	public static final SoundEvent EAGLE_FEATHER_STICK = register("eagle_feather_stick");
	public static final SoundEvent EAGLE_SCREECH = register("eagle_screech");
	public static final SoundEvent EAGLE_SCREECH_SHORT = register("eagle_screech_short");
	public static final SoundEvent EAGLE_STORM_START = register("eagle_storm_start");
	public static final SoundEvent EAGLE_STORM_WHIRL = register("eagle_storm_whirl");
	public static final SoundEvent EAGLE_STORM_TICK = register("eagle_storm_tick");
	public static final SoundEvent EAGLE_STORM_BURST = register("eagle_storm_burst");
	public static final SoundEvent EAGLE_CLAW_LUNGE = register("eagle_claw_lunge");
	public static final SoundEvent EAGLE_CLAW_ASCEND = register("eagle_claw_ascend");
	public static final SoundEvent EAGLE_CLAW_SLAM = register("eagle_claw_slam");
	public static final SoundEvent EAGLE_DIVE_LAUNCH = register("eagle_dive_launch");
	public static final SoundEvent EAGLE_DIVE_HIT = register("eagle_dive_hit");
	public static final SoundEvent EAGLE_DIVE_END = register("eagle_dive_end");
	public static final SoundEvent EAGLE_FLIGHT_START = register("eagle_flight_start");

	// Sons du combo M1 de Sukuna
	public static final SoundEvent SUKUNA_SWING_1 = register("sukuna_swing_1");
	public static final SoundEvent SUKUNA_SWING_2 = register("sukuna_swing_2");
	public static final SoundEvent SUKUNA_SWING_3 = register("sukuna_swing_3");
	public static final SoundEvent SUKUNA_SWING_FINISHER = register("sukuna_swing_finisher");
	public static final SoundEvent SUKUNA_HIT_LIGHT = register("sukuna_hit_light");
	public static final SoundEvent SUKUNA_HIT_HEAVY = register("sukuna_hit_heavy");

	// Sons Spider Cut 12x12 (Anime Cleave / Guillotine)
	public static final SoundEvent SPIDER_CUT_STOMP = register("spider_cut_stomp");
	public static final SoundEvent SPIDER_CUT_WEB = register("spider_cut_web_spread");
	public static final SoundEvent SPIDER_CUT_GUILLOTINE = register("spider_cut_guillotine");
	public static final SoundEvent SPIDER_CUT_HIT = register("spider_cut_hit");

	// Son M1 de Black Knife
	public static final SoundEvent BLACK_KNIFE_M1 = register("black_knife_m1");

	// Son de l'intro de Black Knife (audio de la video "The Roaring Knight's Roar", 14 s).
	// Version stereo pour le joueur local, version mono pour que les autres joueurs l'entendent en 3D.
	public static final SoundEvent ROARING_KNIGHT_INTRO = register("roaring_knight_intro");
	public static final SoundEvent ROARING_KNIGHT_INTRO_3D = register("roaring_knight_intro_3d");
	// Sons de l'attaque [1] Star Attack du Roaring Knight
	public static final SoundEvent KNIGHT_STAR_CHARGE = register("knight_star_charge");
	public static final SoundEvent KNIGHT_STAR_LOCK = register("knight_star_lock");
	public static final SoundEvent KNIGHT_STAR_BURST = register("knight_star_burst");

	private ModSounds() {}

	private static SoundEvent register(String name) {
		Identifier id = JjkcraftMod.id(name);
		ResourceKey<SoundEvent> key = ResourceKey.create(Registries.SOUND_EVENT, id);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(id));
	}

	public static void initialize() {}
}