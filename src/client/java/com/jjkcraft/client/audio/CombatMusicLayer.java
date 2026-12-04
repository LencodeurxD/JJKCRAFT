package com.jjkcraft.client.audio;

import com.jjkcraft.sound.ModSounds;
import net.minecraft.sounds.SoundEvent;

/**
 * Les deux parties de la bande-son dynamique de combat JJKCRAFT :
 * - COMBAT_NORMAL : Partie 1 (boucle sans coupure de 8 mesures = 13.74 s), combats standards & Mode Combat.
 * - COMBAT_EPIC   : Partie 2 (boucle sans coupure de 8 mesures = 13.74 s), boss, PV critiques & climax.
 */
public enum CombatMusicLayer {
	COMBAT_NORMAL("combat_normal", ModSounds.MUSIC_COMBAT_NORMAL),
	COMBAT_EPIC("combat_epic", ModSounds.MUSIC_COMBAT_EPIC);

	private final String id;
	private final SoundEvent soundEvent;

	CombatMusicLayer(String id, SoundEvent soundEvent) {
		this.id = id;
		this.soundEvent = soundEvent;
	}

	public String id() {
		return id;
	}

	public SoundEvent soundEvent() {
		return soundEvent;
	}
}
