package com.jjkcraft.spell;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public enum CombatSpell {
	LIMITLESS_HOLD(
		0,
		"spell.jjkcraft.limitless_hold",
		true,
		3,
		3,
		0xFF38BDF8,
		JjkcraftMod.id("textures/gui/spell_limitless_hold.png")
	),
	INFINITE_PROJECTILE(
		1,
		"spell.jjkcraft.infinite_projectile",
		false,
		40,
		120,
		0xFFA78BFA,
		JjkcraftMod.id("textures/gui/spell_infinite_projectile.png")
	),
	LIMITLESS_MOBILITY(
		2,
		"spell.jjkcraft.limitless_mobility",
		false,
		35,
		30,
		0xFF60A5FA,
		JjkcraftMod.id("textures/gui/spell_limitless_mobility.png")
	),
	LIMITLESS_MAXIMUM(
		3,
		"spell.jjkcraft.limitless_maximum",
		false,
		140,
		120,
		0xFFEC4899,
		JjkcraftMod.id("textures/gui/spell_limitless_maximum.png")
	),
	/**
	 * Sort 5 — Équation Imaginaire : Pourpre (Hollow Purple) :
	 * Clic gauche = sphère rouge à gauche (entre Sort 2 et Sort 4).
	 * Clic droit = sphère bleue à droite (entre Sort 2 et Sort 4).
	 * Déplacement libre autorisé pendant l'invocation.
	 * Clic gauche + clic droit simultanés = convergence fluide, lutte des deux infinis,
	 * fusion progressive vers sphère mauve 2x plus grosse qui reste au joueur tant qu'il maintient.
	 * Au relâchement des clics : Impact Frame Freeze 0.5s (tout l'écran teinté mauve, pause totale)
	 * puis traversée 100 blocs (tunnel 7x7).
	 */
	HOLLOW_PURPLE(
		4,
		"spell.jjkcraft.hollow_purple",
		false,
		120,
		120,
		0xFFC026D3,
		JjkcraftMod.id("textures/gui/spell_hollow_purple.png")
	),
	/**
	 * Sort 6 — Mugen (l'Infini) : ON / OFF au clic (gauche ou droit).
	 * Tout ralentit à l'infini autour du joueur, personne ne peut le blesser, aucun signe visible.
	 * Voir {@link MugenManager}.
	 */
	MUGEN(
		5,
		"spell.jjkcraft.mugen",
		false,
		10,
		10,
		0xFF67E8F9,
		JjkcraftMod.id("textures/gui/spell_mugen.png")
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

	public int slotIndex() { return slotIndex; }
	public String translationKey() { return translationKey; }
	public boolean isChanneled() { return channeled; }
	public boolean isRightClickChanneled() { return channeled || this == LIMITLESS_MAXIMUM; }
	public boolean isDualInputSpell() { return this == HOLLOW_PURPLE; }
	public int cooldownTicks(boolean leftClick) { return leftClick ? redCooldownTicks : blueCooldownTicks; }
	public int accentArgb() { return accentArgb; }
	public Identifier iconTexture() { return iconTexture; }

	@Nullable
	public static CombatSpell bySlot(int slotIndex) {
		for (CombatSpell spell : values()) {
			if (spell.slotIndex == slotIndex) return spell;
		}
		return null;
	}
}