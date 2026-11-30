package com.jjkcraft.entity;

import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit les orbes de sort en vol pour pouvoir les retirer proprement quand le joueur quitte
 * la partie ou que le serveur s'arrête : elles ne doivent jamais être sauvegardées figées en l'air.
 */
public final class OrbSafety {
	private static final Set<Entity> LIVE_SPELL_ORBS = ConcurrentHashMap.newKeySet();

	private OrbSafety() {
	}

	public static void track(Entity orb) {
		LIVE_SPELL_ORBS.add(orb);
	}

	public static void untrack(Entity orb) {
		LIVE_SPELL_ORBS.remove(orb);
	}

	/** Retire toutes les orbes en vol (arrêt du serveur / sortie du monde). */
	public static void discardAll() {
		for (Entity orb : List.copyOf(LIVE_SPELL_ORBS)) {
			orb.discard();
		}
		LIVE_SPELL_ORBS.clear();
	}

	/** Oublie simplement les orbes suivies (les niveaux sont déjà fermés, on ne touche plus aux entités). */
	public static void forgetAll() {
		LIVE_SPELL_ORBS.clear();
	}

	/** Retire les orbes d'un joueur précis (déconnexion). */
	public static void discardOwnedBy(UUID ownerUuid) {
		for (Entity orb : List.copyOf(LIVE_SPELL_ORBS)) {
			if (orb instanceof SpellOrb spellOrb && ownerUuid.equals(spellOrb.getOwnerUuid())) {
				orb.discard();
			}
		}
	}
}
