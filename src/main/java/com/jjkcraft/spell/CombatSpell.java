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
	 * Sort 2 — Infinite Projectile :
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
	),

	/**
	 * Sort 3 — Déplacement Infini :
	 * Clic droit = mini orbe bleue jusqu'à 50 blocs + téléportation précise après 0,5 s.
	 * Clic gauche = orbe rouge côté opposé au regard + propulsion aérienne de ~20 blocs.
	 */
	LIMITLESS_MOBILITY(
		2,
		"spell.jjkcraft.limitless_mobility",
		false,
		35,
		30,
		0xFF60A5FA,
		JjkcraftMod.id("textures/gui/spell_limitless_mobility.png")
	),

	/**
	 * Sort 4 — Singularité Absolue :
	 * Clic droit (maintien jusqu'à 5 s) = immense orbe bleue (3.5x3.5) pilotée par le curseur qui aspire tout sur 7 blocs (5 dmg/s), zone 3x3 du joueur protégée, fermeture portail.
	 * Clic gauche = immense orbe rouge (3.5x3.5) qui monte à ~10 blocs puis repousse tout sur 20 blocs pendant 5 s (5 dmg/s + gros effets de vent).
	 */
	LIMITLESS_MAXIMUM(
		3,
		"spell.jjkcraft.limitless_maximum",
		false,
		140,
		120,
		0xFFEC4899,
		JjkcraftMod.id("textures/gui/spell_limitless_maximum.png")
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

	public boolean isChanneled() {
		return channeled;
	}

	/** Vrai si le clic droit fonctionne par maintien (Sort 1 ou Sort 4). */
	public boolean isRightClickChanneled() {
		return channeled || this == LIMITLESS_MAXIMUM;
	}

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
