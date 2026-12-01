package com.jjkcraft.character;

import com.jjkcraft.spell.CombatSpell;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum JjkCharacter {
	EMPTY("empty", "character.jjkcraft.empty", false, false),
	GOJO("gojo", "character.jjkcraft.gojo", true, true),
	SUKUNA("sukuna", "character.jjkcraft.sukuna", false, true);

	private final String id;
	private final String translationKey;
	private final boolean sixEyes;
	private final boolean combatPowers;

	JjkCharacter(String id, String translationKey, boolean sixEyes, boolean combatPowers) {
		this.id = id;
		this.translationKey = translationKey;
		this.sixEyes = sixEyes;
		this.combatPowers = combatPowers;
	}

	public String id() { return id; }
	public String translationKey() { return translationKey; }
	public boolean hasSixEyes() { return sixEyes; }
	public boolean hasCombatPowers() { return combatPowers; }

	public boolean canUseSpell(@Nullable CombatSpell spell) {
		return spell != null && spell.owner() == this;
	}

	@Nullable
	public static JjkCharacter fromId(@Nullable String raw) {
		if (raw == null || raw.isBlank()) return null;
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		for (JjkCharacter character : values()) {
			if (character.id.equals(normalized)) return character;
		}
		return null;
	}
}
