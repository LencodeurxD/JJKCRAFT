package com.jjkcraft.client.skilltree;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Left-side category tabs for the JJKCRAFT Skill Tree menu.
 * - Occult Energy and Body are visible by default for all players.
 * - Innate Technique appears when a character is equipped.
 */
public enum SkillTreeTab {
	OCCULT_ENERGY(
		"occult_energy",
		"gui.jjkcraft.skill_tree.tab.occult_energy",
		"gui.jjkcraft.skill_tree.node.empty.desc.occult_energy",
		JjkcraftMod.id("textures/gui/tab_occult_energy.png"),
		0xFF2AF5EA,
		false
	),
	BODY(
		"body",
		"gui.jjkcraft.skill_tree.tab.body",
		"gui.jjkcraft.skill_tree.node.empty.desc.body",
		JjkcraftMod.id("textures/gui/tab_body.png"),
		0xFFF59E0B,
		false
	),
	INNATE_TECHNIQUE(
		"innate_technique",
		"gui.jjkcraft.skill_tree.tab.innate_technique",
		"gui.jjkcraft.skill_tree.node.empty.desc.innate_technique",
		JjkcraftMod.id("textures/gui/tab_innate_technique.png"),
		0xFFC084FC,
		true
	);

	private final String id;
	private final String titleKey;
	private final String emptyNodeDescriptionKey;
	private final Identifier iconTexture;
	private final int accentArgb;
	private final boolean requiresCharacter;

	SkillTreeTab(
		String id,
		String titleKey,
		String emptyNodeDescriptionKey,
		Identifier iconTexture,
		int accentArgb,
		boolean requiresCharacter
	) {
		this.id = id;
		this.titleKey = titleKey;
		this.emptyNodeDescriptionKey = emptyNodeDescriptionKey;
		this.iconTexture = iconTexture;
		this.accentArgb = accentArgb;
		this.requiresCharacter = requiresCharacter;
	}

	public String id() {
		return this.id;
	}

	public Component title() {
		return Component.translatable(this.titleKey);
	}

	public Component emptyNodeDescription() {
		return Component.translatable(this.emptyNodeDescriptionKey);
	}

	public Identifier iconTexture() {
		return this.iconTexture;
	}

	public int accentArgb() {
		return this.accentArgb;
	}

	public boolean isUnlocked() {
		return !this.requiresCharacter || ClientCharacterState.hasCombatPowers();
	}

	public static List<SkillTreeTab> visibleTabs() {
		List<SkillTreeTab> list = new ArrayList<>(3);
		for (SkillTreeTab tab : values()) {
			if (tab.isUnlocked()) {
				list.add(tab);
			}
		}
		return list;
	}
}
