package com.jjkcraft.spell;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.character.JjkCharacter;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public enum CombatSpell {
	LIMITLESS_HOLD(
		0, "spell.jjkcraft.limitless_hold", true, 30, 25, 0xFF38BDF8,
		JjkcraftMod.id("textures/gui/spell_limitless_hold.png"), JjkCharacter.GOJO
	),
	INFINITE_PROJECTILE(
		1, "spell.jjkcraft.infinite_projectile", false, 18, 12, 0xFFEF4444,
		JjkcraftMod.id("textures/gui/spell_infinite_projectile.png"), JjkCharacter.GOJO
	),
	LIMITLESS_MOBILITY(
		2, "spell.jjkcraft.limitless_mobility", false, 35, 30, 0xFF60A5FA,
		JjkcraftMod.id("textures/gui/spell_limitless_mobility.png"), JjkCharacter.GOJO
	),
	LIMITLESS_MAXIMUM(
		3, "spell.jjkcraft.limitless_maximum", false, 140, 120, 0xFFEC4899,
		JjkcraftMod.id("textures/gui/spell_limitless_maximum.png"), JjkCharacter.GOJO
	),
	HOLLOW_PURPLE(
		4, "spell.jjkcraft.hollow_purple", false, 120, 120, 0xFFC026D3,
		JjkcraftMod.id("textures/gui/spell_hollow_purple.png"), JjkCharacter.GOJO
	),
	MUGEN(
		5, "spell.jjkcraft.mugen", false, 10, 10, 0xFF67E8F9,
		JjkcraftMod.id("textures/gui/spell_mugen.png"), JjkCharacter.GOJO
	),
	DOMAIN_EXPANSION(
		6, "spell.jjkcraft.domain_expansion", false, 900, 900, 0xFF38BDF8,
		JjkcraftMod.id("textures/gui/spell_domain_expansion.png"), JjkCharacter.GOJO
	),
	SUKUNA_DISMANTLE(
		0, "spell.jjkcraft.sukuna_dismantle", false, 8, 10, 0xFFF1F5F9,
		JjkcraftMod.id("textures/gui/spell_sukuna_dismantle.png"), JjkCharacter.SUKUNA
	),
	SUKUNA_CLEAVE(
		1, "spell.jjkcraft.sukuna_cleave", false, 50, 50, 0xFFEF4444,
		JjkcraftMod.id("textures/gui/spell_sukuna_cleave.png"), JjkCharacter.SUKUNA
	),
	SUKUNA_WORLD_SLASH(
		2, "spell.jjkcraft.sukuna_world_slash", false, 220, 220, 0xFFDC2626,
		JjkcraftMod.id("textures/gui/spell_world_cutting_slash.png"), JjkCharacter.SUKUNA
	),
	SUKUNA_DOMAIN(
		3, "spell.jjkcraft.sukuna_domain", false, 900, 900, 0xFFDC2626,
		JjkcraftMod.id("textures/gui/spell_domain_expansion.png"), JjkCharacter.SUKUNA
	);

	private final int slotIndex;
	private final String translationKey;
	private final boolean channeled;
	private final int redCooldownTicks;
	private final int blueCooldownTicks;
	private final int accentArgb;
	private final Identifier iconTexture;
	private final JjkCharacter owner;

	CombatSpell(
		int slotIndex, String translationKey, boolean channeled,
		int redCooldownTicks, int blueCooldownTicks, int accentArgb,
		Identifier iconTexture, JjkCharacter owner
	) {
		this.slotIndex = slotIndex;
		this.translationKey = translationKey;
		this.channeled = channeled;
		this.redCooldownTicks = redCooldownTicks;
		this.blueCooldownTicks = blueCooldownTicks;
		this.accentArgb = accentArgb;
		this.iconTexture = iconTexture;
		this.owner = owner;
	}

	public int slotIndex() { return slotIndex; }
	public String translationKey() { return translationKey; }
	public boolean isChanneled() { return channeled; }
	public boolean isRightClickChanneled() { return channeled || this == LIMITLESS_MAXIMUM; }
	public boolean isDualInputSpell() { return this == HOLLOW_PURPLE; }
	public int cooldownTicks(boolean leftClick) { return leftClick ? redCooldownTicks : blueCooldownTicks; }
	public int accentArgb() { return accentArgb; }
	public Identifier iconTexture() { return iconTexture; }
	public JjkCharacter owner() { return owner; }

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
}
