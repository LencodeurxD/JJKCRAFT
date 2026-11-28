package com.jjkcraft.spell;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public enum CombatSpell {
	/**
	 * Infinite Projectile : clic gauche = orbe rouge, clic droit = orbe bleue.
	 * Le cooldown dépend de l'orbe lancée (rouge 2 s, bleue 6 s) et bloque tout le sort.
	 */
	INFINITE_PROJECTILE(
		0,
		"spell.jjkcraft.infinite_projectile",
		40,
		120,
		0xFFA78BFA,
		JjkcraftMod.id("textures/gui/spell_infinite_projectile.png")
	);

	private final int slotIndex;
	private final String translationKey;
	private final int redCooldownTicks;
	private final int blueCooldownTicks;
	private final int accentArgb;
	private final Identifier iconTexture;

	CombatSpell(
		int slotIndex,
		String translationKey,
		int redCooldownTicks,
		int blueCooldownTicks,
		int accentArgb,
		Identifier iconTexture
	) {
		this.slotIndex = slotIndex;
		this.translationKey = translationKey;
		this.redCooldownTicks = redCooldownTicks;
		this.blueCooldownTicks = blueCooldownTicks;
		this.accentArgb = accentArgb;
		this.iconTexture = iconTexture;
	}

	public int slotIndex() {
		return slotIndex;
	}

	public String translationKey() {
		return translationKey;
	}

	/** Cooldown selon l'orbe lancée : clic gauche = rouge, clic droit = bleue. */
	public int cooldownTicks(boolean leftClick) {
		return leftClick ? redCooldownTicks : blueCooldownTicks;
	}

	public int accentArgb() {
		return accentArgb;
	}

	public Identifier iconTexture() {
		return iconTexture;
	}

	@Nullable
	public static CombatSpell bySlot(int slotIndex) {
		for (CombatSpell spell : values()) {
			if (spell.slotIndex == slotIndex) {
				return spell;
			}
		}
		return null;
	}
}
