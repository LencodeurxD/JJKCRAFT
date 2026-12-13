package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public enum CombatSpell {
	// INFINITY — 5 sorts Blox Fruits (Z, X, C, V, F)
	// Mugen / Infinity est désormais actif par défaut avec sa propre jauge au-dessus de Mastery 600.
	INFINITE_PULSE(
		0, "spell.jjkcraft.infinity_z", "Z", 1, true, 16, 28, 0xFF38BDF8, JjkCharacter.GOJO
	),
	INFINITE_PROJECTILE(
		1, "spell.jjkcraft.infinity_x", "X", 100, false, 18, 25, 0xFFEF4444, JjkCharacter.GOJO
	),
	LIMITLESS_MAXIMUM(
		2, "spell.jjkcraft.infinity_c", "C", 250, false, 140, 120, 0xFFEC4899, JjkCharacter.GOJO
	),
	DOMAIN_EXPANSION(
		3, "spell.jjkcraft.infinity_v", "V", 500, false, 900, 900, 0xFF38BDF8, JjkCharacter.GOJO
	),
	LIMITLESS_MOBILITY(
		4, "spell.jjkcraft.infinity_f", "F", 150, false, 35, 30, 0xFF60A5FA, JjkCharacter.GOJO
	),

	// SLASH — 4 sorts Blox Fruits (Z, X, C, V)
	SUKUNA_DISMANTLE(
		0, "spell.jjkcraft.slash_z", "Z", 1, false, 8, 10, 0xFFF1F5F9, JjkCharacter.SUKUNA
	),
	SUKUNA_CLEAVE(
		1, "spell.jjkcraft.slash_x", "X", 100, false, 50, 50, 0xFFEF4444, JjkCharacter.SUKUNA
	),
	SUKUNA_WORLD_SLASH(
		2, "spell.jjkcraft.slash_c", "C", 300, false, 220, 220, 0xFFDC2626, JjkCharacter.SUKUNA
	),
	SUKUNA_DOMAIN(
		3, "spell.jjkcraft.slash_v", "V", 500, false, 900, 900, 0xFFDC2626, JjkCharacter.SUKUNA
	),

	// EAGLE — 5 sorts Blox Fruits (Z, X, C, V, F)
	EAGLE_Z(
		0, "spell.jjkcraft.eagle_z", "Z", 1, false, 0, 0, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_X(
		1, "spell.jjkcraft.eagle_x", "X", 50, false, 140, 140, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_C(
		2, "spell.jjkcraft.eagle_c", "C", 150, false, 180, 180, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_V(
		3, "spell.jjkcraft.eagle_v", "V", 300, false, 220, 220, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_FLIGHT(
		4, "spell.jjkcraft.eagle_f", "F", 150, false, 0, 0, 0xFFDC2626, JjkCharacter.EAGLE
	);

	private final int slotIndex;
	private final String translationKey;
	private final String defaultKeyLabel;
	private final int masteryRequirement;
	private final boolean channeled;
	private final int redCooldownTicks;
	private final int blueCooldownTicks;
	private final int accentArgb;
	private final JjkCharacter owner;

	CombatSpell(
		int slotIndex,
		String translationKey,
		String defaultKeyLabel,
		int masteryRequirement,
		boolean channeled,
		int redCooldownTicks,
		int blueCooldownTicks,
		int accentArgb,
		JjkCharacter owner
	) {
		this.slotIndex = slotIndex;
		this.translationKey = translationKey;
		this.defaultKeyLabel = defaultKeyLabel;
		this.masteryRequirement = masteryRequirement;
		this.channeled = channeled;
		this.redCooldownTicks = redCooldownTicks;
		this.blueCooldownTicks = blueCooldownTicks;
		this.accentArgb = accentArgb;
		this.owner = owner;
	}

	public int slotIndex() {
		return slotIndex;
	}

	public String translationKey() {
		return translationKey;
	}

	public String defaultKeyLabel() {
		return defaultKeyLabel;
	}

	public int masteryRequirement() {
		return masteryRequirement;
	}

	public boolean isChanneled() {
		return channeled;
	}

	public boolean isRightClickChanneled() {
		return channeled || this == LIMITLESS_MAXIMUM;
	}

	public boolean isDualInputSpell() {
		return false;
	}

	public boolean hasHoldVariant() {
		return this == INFINITE_PULSE
			|| this == INFINITE_PROJECTILE
			|| this == LIMITLESS_MAXIMUM
			|| this == LIMITLESS_MOBILITY
			|| this == SUKUNA_DISMANTLE;
	}

	public int cooldownTicks(boolean shortTapRed) {
		return shortTapRed ? redCooldownTicks : blueCooldownTicks;
	}

	public int accentArgb() {
		return accentArgb;
	}

	public JjkCharacter owner() {
		return owner;
	}

	@Nullable
	public static CombatSpell bySlot(int slotIndex) {
		return byCharacterAndSlot(JjkCharacter.GOJO, slotIndex);
	}

	@Nullable
	public static CombatSpell byCharacterAndSlot(JjkCharacter character, int slotIndex) {
		for (CombatSpell spell : values()) {
			if (spell.owner == character && spell.slotIndex == slotIndex) {
				return spell;
			}
		}
		return null;
	}

	public static List<CombatSpell> forCharacter(JjkCharacter character) {
		List<CombatSpell> result = new ArrayList<>();
		for (CombatSpell spell : values()) {
			if (spell.owner == character) {
				result.add(spell);
			}
		}
		return result;
	}
}
