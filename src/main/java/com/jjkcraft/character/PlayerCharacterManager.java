package com.jjkcraft.character;

import com.jjkcraft.combat.ActionManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.combat.M1Manager;
import com.jjkcraft.entity.OrbSafety;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.network.EntityCharacterStatePayload;
import com.jjkcraft.spell.ChannelWatchdog;
import com.jjkcraft.spell.DomainExpansionManager;
import com.jjkcraft.spell.EagleAttackManager;
import com.jjkcraft.spell.EagleFlightManager;
import com.jjkcraft.spell.GiantBlueOrbManager;
import com.jjkcraft.spell.HollowPurpleManager;
import com.jjkcraft.spell.LimitlessHoldManager;
import com.jjkcraft.spell.MalevolentShrineManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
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
		// Vrai changement de personnage : tous les joueurs voient l'animation d'entree
		syncToPlayer(player, false, previous != character && character != JjkCharacter.EMPTY);
	}

	public static void syncToPlayer(ServerPlayer player) {
		syncToPlayer(player, false);
	}

	public static void syncToPlayer(ServerPlayer player, boolean resetFlightOnRespawn) {
		syncToPlayer(player, resetFlightOnRespawn, false);
	}

	private static void syncToPlayer(ServerPlayer player, boolean resetFlightOnRespawn, boolean playIntro) {
		JjkCharacter character = getCharacter(player);
		ServerPlayNetworking.send(player, new CharacterStatePayload(character.id()));
		broadcastEntityState(player, character, playIntro);
		EagleFlightManager.syncForCharacter(player, character, resetFlightOnRespawn);
	}

	public static void syncAllToPlayer(ServerPlayer recipient) {
		MinecraftServer server = recipient.level().getServer();
		if (server == null) {
			return;
		}
		for (ServerPlayer other : server.getPlayerList().getPlayers()) {
			JjkCharacter ch = getCharacter(other);
			ServerPlayNetworking.send(recipient, new EntityCharacterStatePayload(other.getId(), ch.id(), false));
		}
		EagleFlightManager.syncAllToPlayer(recipient);
	}

	public static void broadcastDisconnected(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		EntityCharacterStatePayload payload = new EntityCharacterStatePayload(player.getId(), JjkCharacter.EMPTY.id(), false);
		for (ServerPlayer other : server.getPlayerList().getPlayers()) {
			if (other != player) {
				ServerPlayNetworking.send(other, payload);
			}
		}
	}

	private static void broadcastEntityState(ServerPlayer subject, JjkCharacter character, boolean playIntro) {
		MinecraftServer server = subject.level().getServer();
		if (server == null) {
			return;
		}
		EntityCharacterStatePayload payload = new EntityCharacterStatePayload(subject.getId(), character.id(), playIntro);
		for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
			ServerPlayNetworking.send(recipient, payload);
		}
	}

	public static void stopActivePowers(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID playerId = player.getUUID();
		LimitlessHoldManager.stopForPlayer(player);
		GiantBlueOrbManager.stopForPlayer(player);
		HollowPurpleManager.stopForPlayer(player);
		EagleAttackManager.stopForPlayer(player);
		EagleFlightManager.stopForPlayer(player);
		DomainExpansionManager.stopForPlayer(player);
		MalevolentShrineManager.stopForPlayer(player);
		ChannelWatchdog.forget(playerId);
		ActionManager.clear(playerId);
		M1Manager.clear(playerId);
		OrbSafety.discardOwnedBy(playerId);
		cooldownMap.remove(playerId);
	}

	public static void forget(UUID playerId) {
		PLAYER_CHARACTERS.remove(playerId);
		ActionManager.clear(playerId);
		M1Manager.clear(playerId);
		HitstunManager.clear(playerId);
		EagleAttackManager.forgetPlayer(playerId);
		EagleFlightManager.forgetPlayer(playerId);
	}

	public static void clearAll() {
		PLAYER_CHARACTERS.clear();
		ActionManager.clearAll();
		M1Manager.clearAll();
		HitstunManager.clearAll();
		EagleAttackManager.clearAll();
		EagleFlightManager.clearAll();
	}
}
