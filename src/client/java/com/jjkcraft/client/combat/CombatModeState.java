package com.jjkcraft.client.combat;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.spell.CombatSpell;

public final class CombatModeState {
	public static final int SLOT_COUNT = 9;
	private static final int FLASH_DURATION_TICKS = 6;

	private static boolean combatModeActive = false;
	private static int selectedSpellSlot = 0;
	private static double scrollAccumulator = 0.0;
	private static final int[] slotFlashTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTotalTicks = new int[SLOT_COUNT];
	private static int lockedVanillaSlot = -1;

	private CombatModeState() {
	}

	public static boolean isCombatModeActive() {
		return combatModeActive;
	}

	public static void toggleCombatMode() {
		combatModeActive = !combatModeActive;
		scrollAccumulator = 0.0;
		lockedVanillaSlot = -1;
		if (!combatModeActive) {
			ClientSpellChannelState.stopLocal();
		}
	}

	public static void setCombatModeActive(boolean active) {
		combatModeActive = active;
		if (!active) {
			ClientSpellChannelState.stopLocal();
		}
	}

	public static int getSelectedSpellSlot() {
		return selectedSpellSlot;
	}

	/** Déplace seulement le carré de sélection, sans lancer le sort. */
	public static void selectSlot(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return;
		}
		if (slotIndex != selectedSpellSlot) {
			ClientSpellChannelState.stopLocal();
		}
		selectedSpellSlot = slotIndex;
	}

	/** Molette : vers le haut = sort précédent, vers le bas = sort suivant. */
	public static void handleScroll(double delta) {
		scrollAccumulator += delta;
		int steps = (int) scrollAccumulator;
		if (steps == 0) {
			return;
		}
		scrollAccumulator -= steps;
		int next = Math.floorMod(selectedSpellSlot - steps, SLOT_COUNT);
		if (next != selectedSpellSlot) {
			ClientSpellChannelState.stopLocal();
		}
		selectedSpellSlot = next;
	}

	public static boolean isSlotOnCooldown(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return false;
		}
		return slotCooldownTicks[slotIndex] > 0;
	}

	public static int getSlotCooldownTicks(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return 0;
		}
		return slotCooldownTicks[slotIndex];
	}

	public static float getSlotCooldownProgress(int slotIndex) {
		int total = slotCooldownTotalTicks[slotIndex];
		if (total <= 0) {
			return 0.0f;
		}
		return Math.min(1.0f, slotCooldownTicks[slotIndex] / (float) total);
	}

	/** Sort au clic (Sorts 2, 3 et clic gauche du Sort 4). */
	public static boolean activateSlot(int slotIndex, boolean leftClick) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return false;
		}
		selectedSpellSlot = slotIndex;
		if (slotCooldownTicks[slotIndex] > 0) {
			return false;
		}
		slotFlashTicks[slotIndex] = FLASH_DURATION_TICKS;
		CombatSpell spell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slotIndex);
		if (spell != null && !spell.isChanneled()) {
			int cooldown = spell.cooldownTicks(leftClick);
			slotCooldownTicks[slotIndex] = cooldown;
			slotCooldownTotalTicks[slotIndex] = cooldown;
		}
		return true;
	}

	/** Applique le cooldown au relâchement du maintien (Sort 1 ou clic droit du Sort 4). */
	public static void applyChannelReleaseCooldown(int slotIndex, boolean leftClick) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return;
		}
		CombatSpell spell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slotIndex);
		if (spell != null && (spell.isRightClickChanneled() || spell.isChanneled())) {
			int cooldown = spell.cooldownTicks(leftClick);
			slotCooldownTicks[slotIndex] = cooldown;
			slotCooldownTotalTicks[slotIndex] = cooldown;
			slotFlashTicks[slotIndex] = FLASH_DURATION_TICKS;
		}
	}

	public static int absorbVanillaHotbarChange(int currentVanillaSlot) {
		if (lockedVanillaSlot < 0) {
			lockedVanillaSlot = currentVanillaSlot;
			return -1;
		}
		if (currentVanillaSlot == lockedVanillaSlot) {
			return -1;
		}
		int diff = Math.floorMod(currentVanillaSlot - lockedVanillaSlot, SLOT_COUNT);
		if (diff > SLOT_COUNT / 2) {
			diff -= SLOT_COUNT;
		}
		int next = Math.floorMod(selectedSpellSlot + diff, SLOT_COUNT);
		if (next != selectedSpellSlot) {
			ClientSpellChannelState.stopLocal();
		}
		selectedSpellSlot = next;
		return lockedVanillaSlot;
	}

	public static void lockVanillaSlot(int vanillaSlot) {
		lockedVanillaSlot = vanillaSlot;
	}

	public static void releaseVanillaSlot() {
		lockedVanillaSlot = -1;
	}

	public static void reset() {
		combatModeActive = false;
		selectedSpellSlot = 0;
		scrollAccumulator = 0.0;
		lockedVanillaSlot = -1;
		ClientSpellChannelState.reset();
		for (int i = 0; i < SLOT_COUNT; i++) {
			slotFlashTicks[i] = 0;
			slotCooldownTicks[i] = 0;
			slotCooldownTotalTicks[i] = 0;
		}
	}

	public static void tick() {
		ClientSpellChannelState.tick();
		for (int i = 0; i < SLOT_COUNT; i++) {
			if (slotFlashTicks[i] > 0) {
				slotFlashTicks[i]--;
			}
			if (slotCooldownTicks[i] > 0) {
				slotCooldownTicks[i]--;
			}
		}
	}

	public static float getSlotFlashProgress(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return 0.0f;
		}
		return slotFlashTicks[slotIndex] / (float) FLASH_DURATION_TICKS;
	}
}
