package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public enum CombatSpell {
	// INFINITY (Gojo) — 8 techniques sur les touches numériques [1] à [8]
	RED_REPULSE(
		0, "spell.jjkcraft.gojo_1", "1", false, 35, 35, 0xFFEF4444, JjkCharacter.GOJO
	),
	BLUE_GRASP(
		1, "spell.jjkcraft.gojo_2", "2", false, 50, 50, 0xFF38BDF8, JjkCharacter.GOJO
	),
	INFINITY_FLASH(
		2, "spell.jjkcraft.gojo_3", "3", false, 25, 25, 0xFFE0F2FE, JjkCharacter.GOJO
	),
	RED_DETONATION(
		3, "spell.jjkcraft.gojo_4", "4", false, 40, 40, 0xFFFB7185, JjkCharacter.GOJO
	),
	BLUE_SINGULARITY(
		4, "spell.jjkcraft.gojo_5", "5", false, 70, 70, 0xFF0EA5E9, JjkCharacter.GOJO
	),
	CRIMSON_ORBIT(
		5, "spell.jjkcraft.gojo_6", "6", false, 110, 110, 0xFFDC2626, JjkCharacter.GOJO
	),
	HOLLOW_PURPLE(
		6, "spell.jjkcraft.gojo_7", "7", false, 140, 140, 0xFFA855F7, JjkCharacter.GOJO
	),
	DOMAIN_EXPANSION(
		7, "spell.jjkcraft.gojo_8", "8", false, 260, 260, 0xFF8B5CF6, JjkCharacter.GOJO
	),

	// SLASH (Sukuna) — 4 sorts (Z, X, C, V)
	SUKUNA_DISMANTLE(
		0, "spell.jjkcraft.slash_z", "Z", false, 8, 10, 0xFFF1F5F9, JjkCharacter.SUKUNA
	),
	SUKUNA_CLEAVE(
		1, "spell.jjkcraft.slash_x", "X", false, 50, 50, 0xFFEF4444, JjkCharacter.SUKUNA
	),
	SUKUNA_WORLD_SLASH(
		2, "spell.jjkcraft.slash_c", "C", false, 220, 220, 0xFFDC2626, JjkCharacter.SUKUNA
	),
	SUKUNA_DOMAIN(
		3, "spell.jjkcraft.slash_v", "V", false, 900, 900, 0xFFDC2626, JjkCharacter.SUKUNA
	),

	// EAGLE — 5 sorts (Z, X, C, V, F)
	EAGLE_Z(
		0, "spell.jjkcraft.eagle_z", "Z", false, 0, 0, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_X(
		1, "spell.jjkcraft.eagle_x", "X", false, 140, 140, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_C(
		2, "spell.jjkcraft.eagle_c", "C", false, 180, 180, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_V(
		3, "spell.jjkcraft.eagle_v", "V", false, 220, 220, 0xFFDC2626, JjkCharacter.EAGLE
	),
	EAGLE_FLIGHT(
		4, "spell.jjkcraft.eagle_f", "F", false, 0, 0, 0xFFDC2626, JjkCharacter.EAGLE
	);

	private final int slotIndex;
	private final String translationKey;
	private final String defaultKeyLabel;
	private final boolean channeled;
	private final int redCooldownTicks;
	private final int blueCooldownTicks;
	private final int accentArgb;
	private final JjkCharacter owner;

	CombatSpell(
		int slotIndex,
		String translationKey,
		String defaultKeyLabel,
		boolean channeled,
		int redCooldownTicks,
		int blueCooldownTicks,
		int accentArgb,
		JjkCharacter owner
	) {
		this.slotIndex = slotIndex;
		this.translationKey = translationKey;
		this.defaultKeyLabel = defaultKeyLabel;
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

	public boolean isChanneled() {
		return channeled;
	}

	public boolean isRightClickChanneled() {
		return false;
	}

	public boolean isDualInputSpell() {
		return false;
	}

	public boolean hasHoldVariant() {
		return this == SUKUNA_DISMANTLE;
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
