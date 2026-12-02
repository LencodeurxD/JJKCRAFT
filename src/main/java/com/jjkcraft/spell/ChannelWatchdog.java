package com.jjkcraft.spell;

import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chien de garde des pouvoirs maintenus (Sort 1, orbe bleue géante, Hollow Purple).
 *
 * Un pouvoir maintenu reste allumé côté serveur jusqu'à ce que le jeu du joueur dise « arrête ». Si ce message
 * se perd (Alt-Tab, menu ouvert, coupure réseau...), le pouvoir restait allumé tout seul. Maintenant, le jeu du
 * joueur envoie régulièrement un signal de vie ; si le serveur n'entend plus rien pendant {@link #TIMEOUT_TICKS},
 * les gestionnaires coupent eux-mêmes le pouvoir.
 */
public final class ChannelWatchdog {
	/** Silence toléré avant de couper un pouvoir maintenu (en ticks : 25 = un peu plus d'une seconde). */
	public static final long TIMEOUT_TICKS = 25L;

	private static final Map<UUID, Long> LAST_BEAT = new ConcurrentHashMap<>();

	private ChannelWatchdog() {
	}

	/** Le joueur vient de donner signe de vie (début de maintien, maintien en cours, signal de vie). */
	public static void beat(ServerPlayer player) {
		LAST_BEAT.put(player.getUUID(), player.level().getGameTime());
	}

	/** Vrai si le serveur n'a plus rien entendu de ce joueur depuis trop longtemps. */
	public static boolean isSilent(ServerPlayer player) {
		Long last = LAST_BEAT.get(player.getUUID());
		return last == null || player.level().getGameTime() - last > TIMEOUT_TICKS;
	}

	public static void forget(UUID playerId) {
		LAST_BEAT.remove(playerId);
	}

	public static void clearAll() {
		LAST_BEAT.clear();
	}
}
