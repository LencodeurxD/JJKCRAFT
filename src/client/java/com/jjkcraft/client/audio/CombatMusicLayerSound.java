package com.jjkcraft.client.audio;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Instance audio cliente en boucle continue avec fondu progressif par tick (20 Hz).
 * Utilise SoundSource.RECORDS (comme domain_music / sukuna_domain dans JJKCRAFT)
 * pour rester audible même si la musique vanilla de Minecraft est baissée.
 */
public final class CombatMusicLayerSound extends AbstractTickableSoundInstance {
	private float currentVolume;
	private float targetVolume;
	private final float fadeUpPerTick;
	private final float fadeDownPerTick;
	private boolean stopping = false;
	private final long createdAtMs = System.currentTimeMillis();

	public CombatMusicLayerSound(
		SoundEvent event,
		float initialVolume,
		float fadeUpPerSec,
		float fadeDownPerSec
	) {
		super(event, SoundSource.RECORDS, RandomSource.create());
		this.looping = true;
		this.delay = 0;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.currentVolume = Mth.clamp(initialVolume, 0.02f, 1.0f);
		this.targetVolume = this.currentVolume;
		this.volume = this.currentVolume;
		this.pitch = 1.0f;
		this.fadeUpPerTick = Math.max(0.01f, fadeUpPerSec / 20.0f);
		this.fadeDownPerTick = Math.max(0.01f, fadeDownPerSec / 20.0f);
	}

	public void setTargetVolume(float target) {
		this.targetVolume = Mth.clamp(target, 0.0f, 1.0f);
	}

	public void requestStop() {
		this.stopping = true;
		this.targetVolume = 0.0f;
	}

	public float getCurrentVolume() {
		return currentVolume;
	}

	public float getTargetVolume() {
		return targetVolume;
	}

	public long getAgeMs() {
		return System.currentTimeMillis() - createdAtMs;
	}

	@Override
	public boolean canPlaySound() {
		return true;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		float step = targetVolume >= currentVolume ? fadeUpPerTick : fadeDownPerTick;
		if (Math.abs(targetVolume - currentVolume) <= step) {
			currentVolume = targetVolume;
		} else {
			currentVolume += Math.signum(targetVolume - currentVolume) * step;
		}

		if (stopping && currentVolume <= 0.002f) {
			this.volume = 0.0f;
			this.stop();
			return;
		}
		if (currentVolume <= 0.001f) {
			this.volume = 0.0f;
			return;
		}
		// Courbe à puissance constante (equal-power) pour éviter tout creux sonore pendant les transitions Normal <-> Épique
		float equalPower = (float) Math.sin(Mth.clamp(currentVolume, 0.0f, 1.0f) * (Math.PI * 0.5));
		this.volume = Math.max(0.01f, equalPower);
	}
}
