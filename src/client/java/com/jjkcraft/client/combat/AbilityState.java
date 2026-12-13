package com.jjkcraft.client.combat;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.spell.CombatSpell;

public final class AbilityState {
	public static final int SLOT_COUNT = 5;
	public static final int DEFAULT_MASTERY = 600;
	private static final int FLASH_DURATION_TICKS = 6;

	private static final int[] slotFlashTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTicks = new int[SLOT_COUNT];
	private static final int[] slotCooldownTotalTicks = new int[SLOT_COUNT];

	private AbilityState() {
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
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return 0.0f;
		}
		int total = slotCooldownTotalTicks[slotIndex];
		if (total <= 0) {
			return 0.0f;
		}
		return Math.min(1.0f, slotCooldownTicks[slotIndex] / (float) total);
	}

	public static float getSlotFlashProgress(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return 0.0f;
		}
		return slotFlashTicks[slotIndex] / (float) FLASH_DURATION_TICKS;
	}

	public static boolean activateSlot(int slotIndex, boolean shortTapRed) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return false;
		}
		if (slotCooldownTicks[slotIndex] > 0) {
			return false;
		}
		slotFlashTicks[slotIndex] = FLASH_DURATION_TICKS;
		CombatSpell spell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slotIndex);
		if (spell != null) {
			int cooldown = spell.cooldownTicks(shortTapRed);
			slotCooldownTicks[slotIndex] = cooldown;
			slotCooldownTotalTicks[slotIndex] = cooldown;
		}
		return true;
	}

	/** Annule le cooldown prédit d'un slot (sort refusé par le serveur). */
	public static void clearSlotCooldown(int slotIndex) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return;
		}
		slotCooldownTicks[slotIndex] = 0;
		slotCooldownTotalTicks[slotIndex] = 0;
	}

	public static void applyChannelReleaseCooldown(int slotIndex, boolean shortTapRed) {
		if (slotIndex < 0 || slotIndex >= SLOT_COUNT) {
			return;
		}
		CombatSpell spell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slotIndex);
		if (spell != null && (spell.isRightClickChanneled() || spell.isChanneled())) {
			int cooldown = spell.cooldownTicks(shortTapRed);
			slotCooldownTicks[slotIndex] = cooldown;
			slotCooldownTotalTicks[slotIndex] = cooldown;
			slotFlashTicks[slotIndex] = FLASH_DURATION_TICKS;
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
				if (slotCooldownTicks[i] == 0) {
					slotCooldownTotalTicks[i] = 0;
				}
			}
		}
	}

	public static void reset() {
		ClientSpellChannelState.reset();
		for (int i = 0; i < SLOT_COUNT; i++) {
			slotFlashTicks[i] = 0;
			slotCooldownTicks[i] = 0;
			slotCooldownTotalTicks[i] = 0;
		}
	}
}
