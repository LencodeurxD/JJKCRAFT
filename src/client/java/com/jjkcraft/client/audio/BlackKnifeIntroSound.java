package com.jjkcraft.client.audio;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Effet sonore ponctuel de l'intro de Black Knife. */
public final class BlackKnifeIntroSound extends AbstractTickableSoundInstance {
	private int ageTicks = 0;

	public BlackKnifeIntroSound(
		SoundEvent event,
		SoundSource source,
		float volume,
		float pitch,
		double x,
		double y,
		double z,
		boolean relative
	) {
		super(event, source, RandomSource.create());
		this.looping = false;
		this.delay = 0;
		this.relative = relative;
		this.attenuation = relative ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
		this.volume = volume;
		this.pitch = pitch;
		this.x = x;
		this.y = y;
		this.z = z;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		ageTicks++;
		if (ageTicks > 320) {
			this.stop();
		}
	}
}
