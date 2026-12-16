package com.jjkcraft.client.audio;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Lance et arrete la musique de fond de chaque joueur Gojo, Sukuna ou Black Knife proche.
 * C'est le serveur qui decide qui est quel personnage (il l'annonce a tous les joueurs) ;
 * chaque client joue alors la musique a la position du joueur concerne.
 */
public final class CharacterThemeClient {
	/** On lance la musique quand le joueur est a moins de 20 blocs. */
	private static final double START_DISTANCE = 20.0;
	/** On l'arrete quand il passe au-dela de 24 blocs (marge pour eviter les allers-retours). */
	private static final double STOP_DISTANCE = 24.0;

	private static final Map<Integer, CharacterThemeSound> ACTIVE = new HashMap<>();

	private CharacterThemeClient() {}

	/** Musique associee a un personnage, ou null s'il n'en a pas. */
	private static SoundEvent themeOf(JjkCharacter character) {
		return switch (character) {
			case GOJO -> ModSounds.GOJO_THEME;
			case SUKUNA -> ModSounds.SUKUNA_THEME;
			case BLACK_KNIFE -> ModSounds.BLACK_KNIFE_THEME;
			default -> null;
		};
	}

	private static boolean isThemeReady(int entityId, JjkCharacter character) {
		if (character == JjkCharacter.BLACK_KNIFE) {
			return BlackKnifeIntroState.isThemeReady(entityId);
		}
		return true;
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			stopAll(mc);
			return;
		}

		// 1) Arrete ce qui ne doit plus jouer
		Iterator<Map.Entry<Integer, CharacterThemeSound>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, CharacterThemeSound> entry = it.next();
			CharacterThemeSound sound = entry.getValue();
			int id = entry.getKey();
			Entity entity = mc.level.getEntity(id);
			boolean isLocal = id == mc.player.getId();
			boolean keep = !sound.isStopped()
				&& entity != null
				&& entity.isAlive()
				&& ClientCharacterState.getEntityCharacter(id, isLocal) == sound.getCharacter()
				&& isThemeReady(id, sound.getCharacter())
				&& mc.player.position().distanceTo(entity.position()) <= STOP_DISTANCE;
			if (!keep) {
				sound.requestStop();
				mc.getSoundManager().stop(sound);
				it.remove();
			}
		}

		// 2) Lance la musique des joueurs Gojo / Sukuna / Black Knife proches (joueur local + autres joueurs annonces par le serveur)
		Set<Integer> candidates = new LinkedHashSet<>();
		candidates.addAll(ClientCharacterState.getOtherEntityIds(JjkCharacter.GOJO));
		candidates.addAll(ClientCharacterState.getOtherEntityIds(JjkCharacter.SUKUNA));
		candidates.addAll(ClientCharacterState.getOtherEntityIds(JjkCharacter.BLACK_KNIFE));
		candidates.add(mc.player.getId());
		for (Integer id : candidates) {
			if (ACTIVE.containsKey(id)) {
				continue;
			}
			boolean isLocal = id == mc.player.getId();
			JjkCharacter character = ClientCharacterState.getEntityCharacter(id, isLocal);
			SoundEvent theme = themeOf(character);
			if (theme == null || !isThemeReady(id, character)) {
				continue;
			}
			Entity entity = mc.level.getEntity(id);
			if (entity == null || !entity.isAlive() || entity.isSpectator()) {
				continue;
			}
			if (mc.player.position().distanceTo(entity.position()) > START_DISTANCE) {
				continue;
			}
			CharacterThemeSound sound = new CharacterThemeSound(id, character, theme, entity.getX(), entity.getY(), entity.getZ());
			ACTIVE.put(id, sound);
			mc.getSoundManager().play(sound);
		}
	}

	public static void stopAll(Minecraft mc) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		for (CharacterThemeSound sound : ACTIVE.values()) {
			sound.requestStop();
			if (mc != null) {
				mc.getSoundManager().stop(sound);
			}
		}
		ACTIVE.clear();
	}
}
