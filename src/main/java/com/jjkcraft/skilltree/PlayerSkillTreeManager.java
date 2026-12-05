package com.jjkcraft.skilltree;

import com.jjkcraft.network.SkillTreePayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gère les points de compétences, les déblocages et les prérequis pour chaque joueur.
 */
public final class PlayerSkillTreeManager {
	private static final int DEFAULT_STARTING_POINTS = 25;
	private static final Map<UUID, Set<String>> UNLOCKED = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> POINTS = new ConcurrentHashMap<>();

	private PlayerSkillTreeManager() {}

	public static void ensureInitialized(UUID playerId) {
		POINTS.putIfAbsent(playerId, DEFAULT_STARTING_POINTS);
		UNLOCKED.computeIfAbsent(playerId, ignored -> ConcurrentHashMap.newKeySet());
	}

	public static boolean hasSkill(ServerPlayer player, String categoryId, String nodeId) {
		return hasSkill(player.getUUID(), categoryId, nodeId);
	}

	public static boolean hasSkill(UUID playerId, String categoryId, String nodeId) {
		Set<String> set = UNLOCKED.get(playerId);
		return set != null && set.contains(categoryId + ":" + nodeId);
	}

	public static int getPoints(UUID playerId) {
		ensureInitialized(playerId);
		return POINTS.getOrDefault(playerId, DEFAULT_STARTING_POINTS);
	}

	public static void grantPoints(ServerPlayer player, int amount) {
		if (amount <= 0) return;
		UUID id = player.getUUID();
		ensureInitialized(id);
		POINTS.put(id, POINTS.getOrDefault(id, 0) + amount);
		syncToPlayer(player);
	}

	public static boolean tryUnlock(ServerPlayer player, String categoryId, String nodeId) {
		UUID id = player.getUUID();
		ensureInitialized(id);
		SkillTreeDefinition.SkillNodeDef node = SkillTreeDefinition.getNode(categoryId, nodeId);
		if (node == null) {
			return false;
		}
		Set<String> unlocked = UNLOCKED.get(id);
		if (unlocked.contains(node.fullKey())) {
			return false;
		}
		for (String parentId : node.parentIds()) {
			if (!unlocked.contains(categoryId + ":" + parentId)) {
				return false;
			}
		}
		int available = POINTS.getOrDefault(id, 0);
		if (available < node.cost()) {
			return false;
		}
		POINTS.put(id, available - node.cost());
		unlocked.add(node.fullKey());
		BodyCombatMechanics.refreshAttributes(player);
		OccultEnergyMechanics.onSkillUnlocked(player, categoryId, nodeId);
		syncToPlayer(player);
		return true;
	}

	public static void resetAll(ServerPlayer player) {
		UUID id = player.getUUID();
		UNLOCKED.put(id, ConcurrentHashMap.newKeySet());
		POINTS.put(id, DEFAULT_STARTING_POINTS);
		BodyCombatMechanics.refreshAttributes(player);
		OccultEnergyMechanics.resetPlayer(player);
		syncToPlayer(player);
	}

	public static void syncToPlayer(ServerPlayer player) {
		UUID id = player.getUUID();
		ensureInitialized(id);
		List<String> keys = new ArrayList<>(UNLOCKED.get(id));
		ServerPlayNetworking.send(
			player,
			new SkillTreePayloads.SyncSkillTreePayload(
				getPoints(id),
				OccultEnergyMechanics.getCurrentCe(id),
				OccultEnergyMechanics.getMaxCe(id),
				OccultEnergyMechanics.isControlActive(id),
				OccultEnergyMechanics.isSimpleDomainActive(id),
				BodyCombatMechanics.isLastHopeActive(id),
				BodyCombatMechanics.getLastHopeTicksLeft(id),
				keys
			)
		);
	}

	public static void forget(UUID playerId) {
		UNLOCKED.remove(playerId);
		POINTS.remove(playerId);
	}
}
