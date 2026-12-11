package com.jjkcraft.client.skilltree;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Compact top icon-only category tabs for the JJKCRAFT Skill Tree screen.
 * Updated: uses crisp outlined 16x16 pixel-art icons without flat white backing boxes.
 */
public enum SkillTreeTab {
	OCCULT_ENERGY(
		"occult_energy",
		"gui.jjkcraft.skill_tree.tab.occult_energy",
		"gui.jjkcraft.skill_tree.node.empty.desc.occult_energy",
		"Cursed",
		"Energy",
		JjkcraftMod.id("textures/gui/tab_occult_energy.png"),
		0xFF2AF5EA,
		false,
		false
	),
	BODY(
		"body",
		"gui.jjkcraft.skill_tree.tab.body",
		"gui.jjkcraft.skill_tree.node.empty.desc.body",
		"Body",
		"Combat",
		JjkcraftMod.id("textures/gui/tab_body.png"),
		0xFFF59E0B,
		false,
		false
	),
	INNATE_TECHNIQUE(
		"innate_technique",
		"gui.jjkcraft.skill_tree.tab.innate_technique",
		"gui.jjkcraft.skill_tree.node.empty.desc.innate_technique",
		"Innate",
		"Technique",
		JjkcraftMod.id("textures/gui/tab_innate_technique.png"),
		0xFFC084FC,
		true,
		false
	);

	private final String id;
	private final String titleKey;
	private final String emptyNodeDescriptionKey;
	private final String line1;
	private final String line2;
	private final Identifier iconTexture;
	private final int accentArgb;
	private final boolean requiresCharacter;
	private final boolean whiteIconTile;

	SkillTreeTab(
		String id,
		String titleKey,
		String emptyNodeDescriptionKey,
		String line1,
		String line2,
		Identifier iconTexture,
		int accentArgb,
		boolean requiresCharacter,
		boolean whiteIconTile
	) {
		this.id = id;
		this.titleKey = titleKey;
		this.emptyNodeDescriptionKey = emptyNodeDescriptionKey;
		this.line1 = line1;
		this.line2 = line2;
		this.iconTexture = iconTexture;
		this.accentArgb = accentArgb;
		this.requiresCharacter = requiresCharacter;
		this.whiteIconTile = whiteIconTile;
	}

	public String id() { return this.id; }
	public Component title() { return Component.translatable(this.titleKey); }
	public Component emptyNodeDescription() { return Component.translatable(this.emptyNodeDescriptionKey); }
	public String line1() { return this.line1; }
	public String line2() { return this.line2; }
	public Identifier iconTexture() { return this.iconTexture; }
	public int accentArgb() { return this.accentArgb; }
	public boolean useWhiteIconTile() { return this.whiteIconTile; }
	public boolean isUnlocked() { return !this.requiresCharacter || ClientCharacterState.hasCombatPowers(); }

	public static List<SkillTreeTab> visibleTabs() {
		List<SkillTreeTab> list = new ArrayList<>(3);
		for (SkillTreeTab tab : values()) {
			if (tab.isUnlocked()) list.add(tab);
		}
		return list;
	}
}
