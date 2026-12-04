package com.jjkcraft.client.audio;

import com.jjkcraft.client.combat.DomainClientState;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Son du Vide Illimite de Gojo joue uniquement tant que le joueur se trouve
 * physiquement a l'interieur du dome. S'arrete immediatement des qu'il en sort.
 */
public final class DomainVoidSound extends AbstractTickableSoundInstance {
    private final int domainEntityId;
    private final int expectedPhase;
    private boolean stopping = false;

    public DomainVoidSound(
        int domainEntityId,
        int expectedPhase,
        SoundEvent event,
        SoundSource source,
        float volume
    ) {
        super(event, source, RandomSource.create());
        this.domainEntityId = domainEntityId;
        this.expectedPhase = expectedPhase;
        this.looping = false;
        this.delay = 0;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.volume = volume;
        this.pitch = 1.0f;
    }

    public int getDomainEntityId() {
        return domainEntityId;
    }

    public int getExpectedPhase() {
        return expectedPhase;
    }

    public void requestStop() {
        this.stopping = true;
        this.volume = 0.0f;
        this.stop();
    }

    @Override
    public boolean canPlaySound() {
        return !stopping && DomainClientState.shouldKeepVoidSoundPlaying(domainEntityId, expectedPhase);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (stopping || !DomainClientState.shouldKeepVoidSoundPlaying(domainEntityId, expectedPhase)) {
            this.volume = 0.0f;
            this.stop();
        }
    }
}
