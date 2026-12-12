package com.jjkcraft.character;

import com.jjkcraft.spell.CombatSpell;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum JjkCharacter {
	EMPTY("empty", "power.jjkcraft.empty", "", false, false),
	GOJO("infinity", "power.jjkcraft.infinity", "INFINITY", true, true),
	SUKUNA("slash", "power.jjkcraft.slash", "SLASH", false, true),
	EAGLE("eagle", "power.jjkcraft.eagle", "EAGLE", false, true),
	CHARACTER_74("74", "power.jjkcraft.74", "74", false, false);

	private final String id;
	private final String translationKey;
	private final String hudTitle;
	private final boolean sixEyes;
	private final boolean combatPowers;

	JjkCharacter(String id, String translationKey, String hudTitle, boolean sixEyes, boolean combatPowers) {
		this.id = id;
		this.translationKey = translationKey;
		this.hudTitle = hudTitle;
		this.sixEyes = sixEyes;
		this.combatPowers = combatPowers;
	}

	public String id() { return id; }
	public String translationKey() { return translationKey; }
	public String hudTitle() { return hudTitle; }
	public boolean hasSixEyes() { return sixEyes; }
	public boolean hasCombatPowers() { return combatPowers; }

	public boolean canUseSpell(@Nullable CombatSpell spell) {
		return spell != null && spell.owner() == this;
	}

	@Nullable
	public static JjkCharacter fromId(@Nullable String raw) {
		if (raw == null || raw.isBlank()) return null;
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		if ("none".equals(normalized)) {
			return EMPTY;
		}
		for (JjkCharacter character : values()) {
			if (character.id.equals(normalized)) return character;
		}
		return null;
	}
}
