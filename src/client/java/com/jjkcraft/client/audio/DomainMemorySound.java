package com.jjkcraft.client.audio;

import com.jjkcraft.client.combat.DomainClientState;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Son court (non boucle) joue "dans la tete" de la victime : relatif a la camera, sans attenuation.
 * S'arrete immediatement si le joueur n'est plus a l'interieur du dome.
 */
public final class DomainMemorySound extends AbstractTickableSoundInstance {
	private boolean stopping = false;

	public DomainMemorySound(SoundEvent event, float volume, float pitch) {
		super(event, SoundSource.MASTER, RandomSource.create());
		this.looping = false;
		this.delay = 0;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.volume = volume;
		this.pitch = pitch;
	}

	public void requestStop() {
		this.stopping = true;
		this.volume = 0.0f;
		this.stop();
	}

	@Override
	public boolean canPlaySound() {
		return !stopping && DomainClientState.isPlayerInsideVoidDomain() && DomainClientState.isLocalGojoVictim();
	}

	@Override
	public void tick() {
		if (stopping || !DomainClientState.isPlayerInsideVoidDomain() || !DomainClientState.isLocalGojoVictim()) {
			this.volume = 0.0f;
			this.stop();
		}
	}
}
