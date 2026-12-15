package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;

/**
 * Comportements serveur du personnage Black Knife (Roaring Knight) :
 * - annule tous les degats de chute (le flottement reste purement cosmetique).
 */
public final class BlackKnifeManager {
	private BlackKnifeManager() {}

	/** Annule tous les degats de chute lorsque le joueur incarne Black Knife. */
	public static void registerFallDamageProtection() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer defender
					&& PlayerCharacterManager.getCharacter(defender) == JjkCharacter.BLACK_KNIFE
					&& source.is(DamageTypeTags.IS_FALL)) {
				return false;
			}
			return true;
		});
	}

	/** Reinitialise la distance de chute a chaque tick pour eviter tout bruit ou particule de chute. */
	public static void tick(MinecraftServer server) {
		if (server == null) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (PlayerCharacterManager.getCharacter(player) == JjkCharacter.BLACK_KNIFE) {
				player.resetFallDistance();
			}
		}
	}
}
