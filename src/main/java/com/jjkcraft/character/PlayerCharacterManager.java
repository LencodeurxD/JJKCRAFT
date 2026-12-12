package com.jjkcraft.character;

import com.jjkcraft.entity.OrbSafety;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.spell.ChannelWatchdog;
import com.jjkcraft.spell.DomainExpansionManager;
import com.jjkcraft.spell.GiantBlueOrbManager;
import com.jjkcraft.spell.HollowPurpleManager;
import com.jjkcraft.spell.LimitlessHoldManager;
import com.jjkcraft.spell.MalevolentShrineManager;
import com.jjkcraft.spell.MugenManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerCharacterManager {
	private static final Map<UUID, JjkCharacter> PLAYER_CHARACTERS = new ConcurrentHashMap<>();

	private PlayerCharacterManager() {}

	public static JjkCharacter getCharacter(ServerPlayer player) {
		return getCharacter(player.getUUID());
	}

	public static JjkCharacter getCharacter(UUID playerId) {
		return PLAYER_CHARACTERS.getOrDefault(playerId, JjkCharacter.EMPTY);
	}

	public static void setCharacter(ServerPlayer player, JjkCharacter character, Map<UUID, long[]> cooldownMap) {
		UUID playerId = player.getUUID();
		JjkCharacter previous = getCharacter(playerId);
		if (previous != character || !character.hasCombatPowers()) {
			stopActivePowers(player, cooldownMap);
		}
		if (character == JjkCharacter.EMPTY) {
			PLAYER_CHARACTERS.remove(playerId);
		} else {
			PLAYER_CHARACTERS.put(playerId, character);
		}
		syncToPlayer(player);
	}

	public static void syncToPlayer(ServerPlayer player) {
		syncToPlayer(player, false);
	}

	public static void syncToPlayer(ServerPlayer player, boolean resetMugenOnRespawn) {
		JjkCharacter character = getCharacter(player);
		ServerPlayNetworking.send(player, new CharacterStatePayload(character.id()));
		MugenManager.syncForCharacter(player, character, resetMugenOnRespawn);
	}

	public static void stopActivePowers(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID playerId = player.getUUID();
		LimitlessHoldManager.stopForPlayer(player);
		GiantBlueOrbManager.stopForPlayer(player);
		HollowPurpleManager.stopForPlayer(player);
		MugenManager.stopForPlayer(player);
		DomainExpansionManager.stopForPlayer(player);
		MalevolentShrineManager.stopForPlayer(player);
		ChannelWatchdog.forget(playerId);
		OrbSafety.discardOwnedBy(playerId);
		cooldownMap.remove(playerId);
	}

	public static void forget(UUID playerId) {
		PLAYER_CHARACTERS.remove(playerId);
		MugenManager.forgetPlayer(playerId);
	}

	public static void clearAll() {
		PLAYER_CHARACTERS.clear();
	}
}
