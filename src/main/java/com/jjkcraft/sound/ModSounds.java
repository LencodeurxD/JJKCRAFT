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

	// Musique dynamique de combat (2 parties issues de votre morceau)
	public static final SoundEvent MUSIC_COMBAT_NORMAL = register("music_combat_normal");
	public static final SoundEvent MUSIC_COMBAT_EPIC = register("music_combat_epic");

	private ModSounds() {}

	private static SoundEvent register(String name) {
		Identifier id = JjkcraftMod.id(name);
		ResourceKey<SoundEvent> key = ResourceKey.create(Registries.SOUND_EVENT, id);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(id));
	}

	public static void initialize() {}
}
