package com.jjkcraft.spell;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public enum CombatSpell {
	/**
	 * Sort 1 — Contrôle Infini (maintien) :
	 * Maintenir clic droit = petite sphère bleue dans les mains qui attire tout près du joueur dans son regard.
	 * Maintenir clic gauche = petite sphère rouge dans les mains qui pousse tout dans son regard.
	 */
	LIMITLESS_HOLD(
		0,
		"spell.jjkcraft.limitless_hold",
		true,
		3,
		3,
		0xFF38BDF8,
		JjkcraftMod.id("textures/gui/spell_limitless_hold.png")
	),

	/**
	 * Sort 2 — Infinite Projectile (ancien Sort 1) :
	 * Clic gauche = orbe rouge courbe + Impact Frames, clic droit = orbe bleue lente.
	 */
	INFINITE_PROJECTILE(
		1,
		"spell.jjkcraft.infinite_projectile",
		false,
		40,
		120,
		0xFFA78BFA,
		JjkcraftMod.id("textures/gui/spell_infinite_projectile.png")
	);

	private final int slotIndex;
	private final String translationKey;
	private final boolean channeled;
	private final int redCooldownTicks;
	private final int blueCooldownTicks;
	private final int accentArgb;
	private final Identifier iconTexture;

	CombatSpell(
		int slotIndex,
		String translationKey,
		boolean channeled,
		int redCooldownTicks,
		int blueCooldownTicks,
		int accentArgb,
		Identifier iconTexture
	) {
		this.slotIndex = slotIndex;
		this.translationKey = translationKey;
		this.channeled = channeled;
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

	/** Vrai si le sort fonctionne par maintien du clic (Sort 1), faux pour un lancement au clic (Sort 2). */
	public boolean isChanneled() {
		return channeled;
	}

	/** Cooldown selon l'orbe : clic gauche = rouge, clic droit = bleue. */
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
