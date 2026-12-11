package com.animecraft.client.skilltree;

import com.animecraft.network.SkillTreePayloads;
import com.animecraft.skilltree.SkillTreeDefinition;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * État client autonome de l'arbre de compétences AnimeCraft.
 * Fichier prêt à copier-coller dans src/client/java/com/animecraft/client/skilltree/ClientSkillTreeState.java
 */
public final class ClientSkillTreeState {
	private static int skillPoints = 25;
	private static double currentCe = 100.0;
	private static double maxCe = 100.0;
	private static boolean ceControlActive = false;
	private static boolean simpleDomainActive = false;
	private static boolean lastHopeActive = false;
	private static int lastHopeTicksLeft = 0;
	private static final Set<String> UNLOCKED = new HashSet<>();

	private ClientSkillTreeState() {}

	public static void applySync(SkillTreePayloads.SyncSkillTreePayload payload) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return;
		}
		skillPoints = payload.skillPoints();
		currentCe = payload.currentCe();
		maxCe = payload.maxCe();
		ceControlActive = payload.ceControlActive();
		simpleDomainActive = payload.simpleDomainActive();
		lastHopeActive = payload.lastHopeActive();
		lastHopeTicksLeft = payload.lastHopeTicksLeft();
		UNLOCKED.clear();
		UNLOCKED.addAll(payload.unlockedKeys());
	}

	public static boolean hasSkill(String categoryId, String nodeId) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
		return UNLOCKED.contains(categoryId + ":" + nodeId);
	}

	public static boolean unlockLocal(String categoryId, String nodeId, int costSp) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
		String key = categoryId + ":" + nodeId;
		if (UNLOCKED.contains(key) || skillPoints < costSp) {
			return false;
		}
		skillPoints -= Math.max(0, costSp);
		UNLOCKED.add(key);
		return true;
	}

	public static int getSkillPoints() { return skillPoints; }
	public static double getCurrentCe() { return currentCe; }
	public static double getMaxCe() { return maxCe; }
	public static boolean isCeControlActive() { return ceControlActive; }
	public static boolean isSimpleDomainActive() { return simpleDomainActive; }
	public static boolean isLastHopeActive() { return lastHopeActive; }
	public static int getLastHopeTicksLeft() { return lastHopeTicksLeft; }
	public static Set<String> getUnlockedKeys() { return Collections.unmodifiableSet(UNLOCKED); }

	public static void reset() {
		skillPoints = 25;
		currentCe = 100.0;
		maxCe = 100.0;
		ceControlActive = false;
		simpleDomainActive = false;
		lastHopeActive = false;
		lastHopeTicksLeft = 0;
		UNLOCKED.clear();
	}
}
