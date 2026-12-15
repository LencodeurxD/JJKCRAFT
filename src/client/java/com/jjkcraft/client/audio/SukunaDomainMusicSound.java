package com.jjkcraft.client.audio;

import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.MalevolentShrineManager;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Musique de Malevolent Shrine, jouée tant que le domaine reste déployé. */
public final class SukunaDomainMusicSound extends AbstractTickableSoundInstance {
	private static final long MAX_DURATION_MS = MalevolentShrineManager.TOTAL_TICKS * 50L;
	private static final long FADE_OUT_MS = 1_200L;
	private final long startMs = System.currentTimeMillis();
	private long fadeOutStartMs = -1L;
	private boolean stopping;

	public SukunaDomainMusicSound() {
		super(ModSounds.SUKUNA_DOMAIN, SoundSource.RECORDS, RandomSource.create());
		this.looping = true;
		this.delay = 0;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.volume = 1.0f;
		this.pitch = 1.0f;
	}

	public void fadeOut() {
		if (fadeOutStartMs < 0L) {
			fadeOutStartMs = System.currentTimeMillis();
		}
	}

	public void requestStop() {
		this.stopping = true;
		this.stop();
	}

	@Override
	public boolean canPlaySound() {
		return !this.stopping;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		long now = System.currentTimeMillis();
		if (fadeOutStartMs < 0L && now - startMs >= MAX_DURATION_MS) {
			fadeOut();
		}
		if (fadeOutStartMs >= 0L) {
			float progress = Math.min(1.0f, (now - fadeOutStartMs) / (float) FADE_OUT_MS);
			this.volume = 1.0f - progress * progress * (3.0f - 2.0f * progress);
		}
		if (fadeOutStartMs >= 0L && now - fadeOutStartMs >= FADE_OUT_MS) {
			this.stopping = true;
			this.stop();
		}
	}
}
