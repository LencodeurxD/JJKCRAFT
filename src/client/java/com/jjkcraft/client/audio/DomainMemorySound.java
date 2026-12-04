package com.jjkcraft.client.audio;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Son court (non boucle) joue "dans la tete" de la victime : relatif a la camera, sans attenuation.
 * Utilise la categorie MASTER pour rester audible quoi qu'il arrive aux curseurs par categorie.
 */
public final class DomainMemorySound extends AbstractTickableSoundInstance {
	public DomainMemorySound(SoundEvent event, float volume, float pitch) {
		super(event, SoundSource.MASTER, RandomSource.create());
		this.looping = false;
		this.delay = 0;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.volume = volume;
		this.pitch = pitch;
	}

	@Override
	public void tick() {
		// rien : le son joue une fois et s'arrete tout seul
	}
}
