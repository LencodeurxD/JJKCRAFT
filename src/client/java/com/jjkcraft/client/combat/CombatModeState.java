package com.jjkcraft.client.combat;

import com.jjkcraft.spell.CombatSpell;

public final class CombatModeState {
	public static final int SLOT_COUNT = 9;
	private static final int FLASH_DURATION_TICKS = 8;

	private static boolean combatModeActive = false;
	private static int selectedSpellSlot = 0;
	private static double scrollAccumulator = 0.0;
	private static final int[] slotFlashTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTotalTicks = new int[SLOT_COUNT];
	// Slot de la barre d'objets vanilla au moment où le Mode Combat est actif (-1 = pas encore verrouillé)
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
	}

	public static void setCombatModeActive(boolean active) {
		combatModeActive = active;
	}

	public static int getSelectedSpellSlot() {
		return selectedSpellSlot;
	}

	/** Déplace seulement le carré de sélection, sans lancer le sort. */
	public static void selectSlot(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return;
		}
		selectedSpellSlot = slotIndex;
	}

	/** Molette : vers le haut = sort précédent, vers le bas = sort suivant (comme la barre d'objets vanilla). */
	public static void handleScroll(double delta) {
		scrollAccumulator += delta;
		int steps = (int) scrollAccumulator;
		if (steps == 0) {
			return;
		}
		scrollAccumulator -= steps;
		selectedSpellSlot = Math.floorMod(selectedSpellSlot - steps, SLOT_COUNT);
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

	/** leftClick : vrai = orbe rouge (clic gauche), faux = orbe bleue (clic droit). */
	public static boolean activateSlot(int slotIndex, boolean leftClick) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return false;
		}
		selectedSpellSlot = slotIndex;
		if (slotCooldownTicks[slotIndex] > 0) {
			return false;
		}
		slotFlashTicks[slotIndex] = FLASH_DURATION_TICKS;
		CombatSpell spell = CombatSpell.bySlot(slotIndex);
		if (spell != null) {
			int cooldown = spell.cooldownTicks(leftClick);
			slotCooldownTicks[slotIndex] = cooldown;
			slotCooldownTotalTicks[slotIndex] = cooldown;
		}
		return true;
	}

	/**
	 * Mode Combat : la molette change le slot vanilla de la barre d'objets. On convertit ce changement
	 * en déplacement du carré de sélection des sorts, puis on renvoie le slot vanilla à restaurer
	 * (ou -1 s'il n'y a rien à restaurer). Ainsi l'objet tenu en main ne change jamais.
	 */
	public static int absorbVanillaHotbarChange(int currentVanillaSlot) {
		if (lockedVanillaSlot < 0) {
			lockedVanillaSlot = currentVanillaSlot;
			return -1;
		}
		if (currentVanillaSlot == lockedVanillaSlot) {
			return -1;
		}
		// Plus court chemin sur la barre circulaire : molette vers le haut = slot précédent
		int diff = Math.floorMod(currentVanillaSlot - lockedVanillaSlot, SLOT_COUNT);
		if (diff > SLOT_COUNT / 2) {
			diff -= SLOT_COUNT;
		}
		selectedSpellSlot = Math.floorMod(selectedSpellSlot + diff, SLOT_COUNT);
		return lockedVanillaSlot;
	}

	public static void lockVanillaSlot(int vanillaSlot) {
		lockedVanillaSlot = vanillaSlot;
	}

	public static void releaseVanillaSlot() {
		lockedVanillaSlot = -1;
	}

	/** Remet tout à zéro en quittant une partie (rien ne doit survivre d'un monde à l'autre). */
	public static void reset() {
		combatModeActive = false;
		selectedSpellSlot = 0;
		scrollAccumulator = 0.0;
		lockedVanillaSlot = -1;
		for (int i = 0; i < SLOT_COUNT; i++) {
			slotFlashTicks[i] = 0;
			slotCooldownTicks[i] = 0;
			slotCooldownTotalTicks[i] = 0;
		}
	}

	public static void tick() {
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
