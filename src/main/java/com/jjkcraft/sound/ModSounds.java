package com.jjkcraft.sound;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent BLUE_OPEN = register("blue_orb_open");
	public static final SoundEvent BLUE_LOOP = register("blue_orb_loop");
	public static final SoundEvent BLUE_CLOSE = register("blue_orb_close");
	public static final SoundEvent RED_LAUNCH = register("red_orb_launch");
	public static final SoundEvent RED_EXPLOSION = register("red_orb_explosion");

	// Sort 1 (maintien) : sons du rouge = sons du bleu joués à l'envers
	public static final SoundEvent RED_HOLD_OPEN = register("red_hold_open");
	public static final SoundEvent RED_HOLD_LOOP = register("red_hold_loop");
	public static final SoundEvent RED_HOLD_CLOSE = register("red_hold_close");

	// Sort 5 (Hollow Purple)
	public static final SoundEvent HOLLOW_PURPLE_CONVERGE = register("hollow_purple_converge");
	public static final SoundEvent HOLLOW_PURPLE_EMERGE = register("hollow_purple_emerge");
	public static final SoundEvent HOLLOW_PURPLE_READY_LOOP = register("hollow_purple_ready_loop");
	public static final SoundEvent HOLLOW_PURPLE_FREEZE = register("hollow_purple_freeze");
	public static final SoundEvent HOLLOW_PURPLE_LAUNCH = register("hollow_purple_launch");
	public static final SoundEvent HOLLOW_PURPLE_TRAVEL = register("hollow_purple_travel");
	public static final SoundEvent HOLLOW_PURPLE_END = register("hollow_purple_end");

	// Sort 7 (Domain Expansion : Vide Illimité)
	public static final SoundEvent DOMAIN_HAND_SIGN = register("domain_hand_sign");
	public static final SoundEvent DOMAIN_WARP = register("domain_warp");
	public static final SoundEvent DOMAIN_IMPACT = register("domain_impact");
	public static final SoundEvent DOMAIN_AMBIENT = register("domain_ambient");
	public static final SoundEvent DOMAIN_COLLAPSE = register("domain_collapse");

	private ModSounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = JjkcraftMod.id(name);
		ResourceKey<SoundEvent> key = ResourceKey.create(Registries.SOUND_EVENT, id);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, key, SoundEvent.createVariableRangeEvent(id));
	}

	public static void initialize() {
	}
}