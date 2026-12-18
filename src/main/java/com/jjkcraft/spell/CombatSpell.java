package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.parameter.SukunaParameters;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public enum CombatSpell {
	// INFINITY (Gojo) — 8 techniques sur les touches numériques [1] à [8]
	RED_REPULSE(
		0, "spell.jjkcraft.gojo_1", "1", false, GojoParameters.RED_REPULSE_COOLDOWN, GojoParameters.RED_REPULSE_COOLDOWN, 0xFFEF4444, JjkCharacter.GOJO
	),
	BLUE_GRASP(
		1, "spell.jjkcraft.gojo_2", "2", false, GojoParameters.BLUE_GRASP_COOLDOWN, GojoParameters.BLUE_GRASP_COOLDOWN, 0xFF38BDF8, JjkCharacter.GOJO
	),
	INFINITY_FLASH(
		2, "spell.jjkcraft.gojo_3", "3", false, GojoParameters.INFINITY_FLASH_COOLDOWN, GojoParameters.INFINITY_FLASH_COOLDOWN, 0xFFE0F2FE, JjkCharacter.GOJO
	),
	RED_DETONATION(
		3, "spell.jjkcraft.gojo_4", "4", false, GojoParameters.RED_DETONATION_COOLDOWN, GojoParameters.RED_DETONATION_COOLDOWN, 0xFFFB7185, JjkCharacter.GOJO
	),
	BLUE_SINGULARITY(
		4, "spell.jjkcraft.gojo_5", "5", false, GojoParameters.BLUE_SINGULARITY_COOLDOWN, GojoParameters.BLUE_SINGULARITY_COOLDOWN, 0xFF0EA5E9, JjkCharacter.GOJO
	),
	CRIMSON_ORBIT(
		5, "spell.jjkcraft.gojo_6", "6", false, GojoParameters.CRIMSON_ORBIT_COOLDOWN, GojoParameters.CRIMSON_ORBIT_COOLDOWN, 0xFFDC2626, JjkCharacter.GOJO
	),
	HOLLOW_PURPLE(
		6, "spell.jjkcraft.gojo_7", "7", false, GojoParameters.HOLLOW_PURPLE_COOLDOWN, GojoParameters.HOLLOW_PURPLE_COOLDOWN, 0xFFA855F7, JjkCharacter.GOJO
	),
	DOMAIN_EXPANSION(
		7, "spell.jjkcraft.gojo_8", "8", false, GojoParameters.UNLIMITED_VOID_COOLDOWN, GojoParameters.UNLIMITED_VOID_COOLDOWN, 0xFF8B5CF6, JjkCharacter.GOJO
	),

	// SLASH (Sukuna) — 4 sorts (Z, X, C, V)
	SUKUNA_DISMANTLE(
		0, "spell.jjkcraft.slash_z", "Z", false, SukunaParameters.DISMANTLE_COOLDOWN, SukunaParameters.DISMANTLE_HELD_COOLDOWN, 0xFFF1F5F9, JjkCharacter.SUKUNA
	),
	SUKUNA_CLEAVE(
		7, "spell.jjkcraft.slash_cleave", "4", false, SukunaParameters.CLEAVE_COOLDOWN, SukunaParameters.CLEAVE_COOLDOWN, 0xFFEF4444, JjkCharacter.SUKUNA
	),
	SUKUNA_REALITY_SLASH(
		8, "spell.jjkcraft.reality_slash", "5", false, SukunaParameters.REALITY_SLASH_COOLDOWN, SukunaParameters.REALITY_SLASH_COOLDOWN, 0xFFDC2626, JjkCharacter.SUKUNA
	),
	SUKUNA_FUGA(
		9, "spell.jjkcraft.fuga", "6", false, SukunaParameters.FUGA_COOLDOWN, SukunaParameters.FUGA_COOLDOWN, 0xFFFF7A18, JjkCharacter.SUKUNA
	),
	SUKUNA_WORLD_SLASH(
		2, "spell.jjkcraft.slash_c", "C", false, SukunaParameters.WORLD_SLASH_COOLDOWN, SukunaParameters.WORLD_SLASH_COOLDOWN, 0xFFDC2626, JjkCharacter.SUKUNA
	),

	// SLASH (Sukuna) — nouvelle attaque sur la touche [1] (slot 4 interne : pas de touche Z/X/C/V/F associee)
	SUKUNA_SLASH_PROJECTILE(
		4, "spell.jjkcraft.slash_projectile", "1", false, SukunaParameters.SLASH_PROJECTILE_COOLDOWN, SukunaParameters.SLASH_PROJECTILE_COOLDOWN, 0xFFEF4444, JjkCharacter.SUKUNA
	),

	// SLASH (Sukuna) — 2e attaque sur la touche [2] (slot 5 interne) : Cutting Dash
	SUKUNA_CUTTING_DASH(
		5, "spell.jjkcraft.cutting_dash", "2", false, SukunaParameters.CUTTING_DASH_COOLDOWN, SukunaParameters.CUTTING_DASH_COOLDOWN, 0xFFEF4444, JjkCharacter.SUKUNA
	),
	// SLASH (Sukuna) — 3e attaque sur la touche [3] (slot 6 interne) : Spider Cut
	SUKUNA_SPIDER_CUT(
		6, "spell.jjkcraft.spider_cut", "3", false, SukunaParameters.SPIDER_CUT_COOLDOWN, SukunaParameters.SPIDER_CUT_COOLDOWN, 0xFFDC2626, JjkCharacter.SUKUNA
	),
	// Dernière aptitude Sukuna, déclenchée par la touche [7].
	SUKUNA_DOMAIN(
		10, "spell.jjkcraft.slash_v", "7", false, SukunaParameters.DOMAIN_COOLDOWN, SukunaParameters.DOMAIN_COOLDOWN, 0xFFDC2626, JjkCharacter.SUKUNA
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
	),

	// BLACK KNIFE (Roaring Knight) — touche [1]
	BLACK_KNIFE_STAR(
		0, "spell.jjkcraft.black_knife_star", "1", false,
		BlackKnifeParameters.STAR_ATTACK_COOLDOWN, BlackKnifeParameters.STAR_ATTACK_COOLDOWN,
		0xFFE11D48, JjkCharacter.BLACK_KNIFE
	);

	public static final int SLOT_COUNT = 11;

	/**
	 * Interrupteur des anciennes attaques de Sukuna (Z, X, C, V). A false : elles restent desactivees,
	 * tandis que les nouvelles techniques jouables gardent leurs raccourcis dedies.
	 */
	public static final boolean LEGACY_SUKUNA_ATTACKS_ENABLED = false;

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

	/** Vrai si ce sort est une ancienne attaque de Sukuna actuellement desactivee. */
	public boolean isLegacyDisabled() {
		return !LEGACY_SUKUNA_ATTACKS_ENABLED && owner == JjkCharacter.SUKUNA
			&& this != SUKUNA_SLASH_PROJECTILE && this != SUKUNA_CUTTING_DASH
			&& this != SUKUNA_SPIDER_CUT && this != SUKUNA_CLEAVE && this != SUKUNA_REALITY_SLASH
			&& this != SUKUNA_FUGA && this != SUKUNA_DOMAIN;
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
