package com.jjkcraft.client.skilltree;

import com.jjkcraft.network.SkillTreePayloads;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class ClientSkillTreeState {
	private static int skillPoints = 25;
	private static double currentCe = 0.0;
	private static double maxCe = 0.0;
	private static boolean ceControlActive = false;
	private static boolean simpleDomainActive = false;
	private static boolean lastHopeActive = false;
	private static int lastHopeTicksLeft = 0;
	private static final Set<String> UNLOCKED = new HashSet<>();

	private ClientSkillTreeState() {}

	public static void applySync(SkillTreePayloads.SyncSkillTreePayload payload) {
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
		return UNLOCKED.contains(categoryId + ":" + nodeId);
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
		currentCe = 0.0;
		maxCe = 0.0;
		ceControlActive = false;
		simpleDomainActive = false;
		lastHopeActive = false;
		lastHopeTicksLeft = 0;
		UNLOCKED.clear();
	}
}
