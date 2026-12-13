package com.jjkcraft.client.audio;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Lance et arrete la musique de Gojo pour chaque joueur Gojo proche.
 * C'est le serveur qui decide qui est Gojo (il l'annonce a tous les joueurs) ;
 * chaque client joue alors la musique a la position du joueur Gojo.
 */
public final class GojoThemeClient {
	/** On lance la musique quand le Gojo est a moins de 20 blocs. */
	private static final double START_DISTANCE = 20.0;
	/** On l'arrete quand il passe au-dela de 24 blocs (marge pour eviter les allers-retours). */
	private static final double STOP_DISTANCE = 24.0;

	private static final Map<Integer, GojoThemeSound> ACTIVE = new HashMap<>();

	private GojoThemeClient() {}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			stopAll(mc);
			return;
		}

		// 1) Arrete ce qui ne doit plus jouer
		Iterator<Map.Entry<Integer, GojoThemeSound>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, GojoThemeSound> entry = it.next();
			GojoThemeSound sound = entry.getValue();
			Entity entity = mc.level.getEntity(entry.getKey());
			boolean keep = !sound.isStopped()
				&& entity != null
				&& entity.isAlive()
				&& mc.player.position().distanceTo(entity.position()) <= STOP_DISTANCE;
			if (!keep) {
				sound.requestStop();
				mc.getSoundManager().stop(sound);
				it.remove();
			}
		}

		// 2) Lance la musique des Gojo proches (joueur local + autres joueurs annonces par le serveur)
		List<Integer> candidates = new ArrayList<>(ClientCharacterState.getOtherGojoEntityIds());
		if (ClientCharacterState.get() == JjkCharacter.GOJO) {
			candidates.add(mc.player.getId());
		}
		for (Integer id : candidates) {
			if (ACTIVE.containsKey(id)) {
				continue;
			}
			Entity entity = mc.level.getEntity(id);
			if (entity == null || !entity.isAlive() || entity.isSpectator()) {
				continue;
			}
			if (mc.player.position().distanceTo(entity.position()) > START_DISTANCE) {
				continue;
			}
			GojoThemeSound sound = new GojoThemeSound(id, ModSounds.GOJO_THEME, entity.getX(), entity.getY(), entity.getZ());
			ACTIVE.put(id, sound);
			mc.getSoundManager().play(sound);
		}
	}

	public static void stopAll(Minecraft mc) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		for (GojoThemeSound sound : ACTIVE.values()) {
			sound.requestStop();
			if (mc != null) {
				mc.getSoundManager().stop(sound);
			}
		}
		ACTIVE.clear();
	}
}
