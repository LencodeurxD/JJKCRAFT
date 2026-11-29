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
