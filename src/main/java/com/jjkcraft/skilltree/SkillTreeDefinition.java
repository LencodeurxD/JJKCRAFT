package com.jjkcraft.skilltree;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Définition complète de l'arbre de compétences JJKCRAFT (Body, Occult Energy, Innate Technique).
 * Généré depuis JJKCRAFT Atelier pour Minecraft 26.3 / Fabric.
 */
public final class SkillTreeDefinition {
	public record BranchDef(String id, String titleKey, String defaultTitle, int accentArgb) {}

	public record SkillNodeDef(
		String categoryId,
		String id,
		String branchId,
		String titleKey,
		String defaultTitle,
		String descriptionKey,
		String defaultDescription,
		int cost,
		String costUnit,
		int cooldownSeconds,
		int gridX,
		int gridY,
		String iconId,
		boolean isRoot,
		List<String> parentIds
	) {
		public String fullKey() {
			return categoryId + ":" + id;
		}
	}

	public static final List<BranchDef> BODY_BRANCHES = List.of(
		new BranchDef("core", "gui.jjkcraft.skill_tree.body.branch.core", "Martial Arts", 0xFFE2E8F0),
		new BranchDef("force", "gui.jjkcraft.skill_tree.body.branch.force", "Force & Impact", 0xFFF59E0B),
		new BranchDef("mobility", "gui.jjkcraft.skill_tree.body.branch.mobility", "Velocity", 0xFF38BDF8),
		new BranchDef("vitality", "gui.jjkcraft.skill_tree.body.branch.vitality", "Endurance", 0xFF10B981),
		new BranchDef("restriction", "gui.jjkcraft.skill_tree.body.branch.restriction", "Heavenly Restriction", 0xFFF43F5E)
	);

	public static final List<SkillNodeDef> BODY_NODES = List.of(
		new SkillNodeDef(
			"body",
			"body_core",
			"core",
			"gui.jjkcraft.skill_tree.body.node.body_core",
			"Cursed Martial Arts",
			"gui.jjkcraft.skill_tree.body.node.body_core.desc",
			"Unlocks JJK melee style: your punches deliver a wide close-range horizontal sweep in front of you, and holding Right-Click parries frontal attacks.",
			0,
			"SP",
			0,
			0, -15,
			"swords",
			true,
			List.of()
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort",
			"force",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort",
			"Reinforced Fist",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort.desc",
			"Adds +2 unarmed attack damage (3 damage per hit).",
			1,
			"SP",
			0,
			-14, -7,
			"fist",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_2",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_2",
			"Shell I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_2.desc",
			"Reduces all incoming damage by 10%.",
			1,
			"SP",
			0,
			11, -7,
			"shield",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_3",
			"force",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_3",
			"Brutal Strike",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_3.desc",
			"Raises base unarmed attack damage to 5 per hit.",
			2,
			"SP",
			0,
			-22, 1,
			"gauntlet",
			false,
			List.of("nouveau_sort")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_4",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_4",
			"Swift Step",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_4.desc",
			"Increases your movement speed by +10%.",
			1,
			"SP",
			0,
			29, -8,
			"feather",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_5",
			"core",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_5",
			"Adrenaline",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_5.desc",
			"After 2 min of continuous combat, gradually increases attack (up to +35%) and defense (+25%).",
			2,
			"SP",
			0,
			-16, 7,
			"adrenaline",
			false,
			List.of("nouveau_sort", "nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_6",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_6",
			"Leap I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_6.desc",
			"Increases your jump height by +50%.",
			2,
			"SP",
			0,
			24, 1,
			"jump",
			false,
			List.of("nouveau_sort_4")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_7",
			"force",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_7",
			"Crushing Might",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_7.desc",
			"Raises base unarmed attack damage to 10 per hit.",
			4,
			"SP",
			0,
			-30, 8,
			"hammer",
			false,
			List.of("nouveau_sort_3")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_8",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_8",
			"Flash Dash",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_8.desc",
			"Mid-air double jump: dashes 3 blocks in your look direction (2s cooldown).",
			2,
			"SP",
			2,
			43, 1,
			"dash",
			false,
			List.of("nouveau_sort_4")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_9",
			"force",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_9",
			"Seismic Wave",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_9.desc",
			"Punching the ground unleashes a 10-block shockwave dealing 10 damage and knocking enemies back (3s cooldown).",
			4,
			"SP",
			3,
			-34, 16,
			"shockwave",
			false,
			List.of("nouveau_sort_7")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_10",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_10",
			"Vigor I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_10.desc",
			"Grants +10 Max HP (+5 hearts), reaching 30 HP total.",
			2,
			"SP",
			0,
			11, 4,
			"heart",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_11",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_11",
			"Leap II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_11.desc",
			"Lets you jump up to 5 blocks high while cushioning fall impact.",
			3,
			"SP",
			0,
			24, 10,
			"sky_leap",
			false,
			List.of("nouveau_sort_6")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_12",
			"core",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_12",
			"Meteor Impact",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_12.desc",
			"Punching downward mid-air triggers a dive slam with zero fall damage and altitude-scaled shockwave.",
			5,
			"SP",
			0,
			-19, 31,
			"meteor",
			false,
			List.of("nouveau_sort_11", "nouveau_sort_9")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_13",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_13",
			"Lightning Dash",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_13.desc",
			"Extends Flash Dash distance to 5 blocks (2s cooldown).",
			4,
			"SP",
			2,
			43, 11,
			"sonic_dash",
			false,
			List.of("nouveau_sort_8")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_14",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_14",
			"Shell II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_14.desc",
			"Increases incoming damage reduction to 30%.",
			3,
			"SP",
			0,
			-2, 5,
			"armor",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_15",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_15",
			"Vigor II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_15.desc",
			"Increases maximum health to 40 HP (20 hearts).",
			3,
			"SP",
			0,
			11, 14,
			"heart_plus",
			false,
			List.of("nouveau_sort_10")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_16",
			"mobility",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_16",
			"Wall Kick",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_16.desc",
			"Dashing near a wall launches you farther with no cooldown, chainable off any wall.",
			2,
			"SP",
			0,
			35, 20,
			"wall_kick",
			false,
			List.of("nouveau_sort_13", "nouveau_sort_11")
		),
		new SkillNodeDef(
			"body",
			"vitalite_copie",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie",
			"Vigor III",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie.desc",
			"Increases maximum health to 50 HP (25 hearts).",
			4,
			"SP",
			0,
			11, 23,
			"vital_orb",
			false,
			List.of("nouveau_sort_15")
		),
		new SkillNodeDef(
			"body",
			"vitalite_copie_2",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie_2",
			"Vigor IV",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie_2.desc",
			"Increases maximum health to 60 HP (30 hearts).",
			5,
			"SP",
			0,
			11, 33,
			"immortal",
			false,
			List.of("nouveau_sort_15")
		),
		new SkillNodeDef(
			"body",
			"resistance_copie",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.resistance_copie",
			"Shell III",
			"gui.jjkcraft.skill_tree.body.node.resistance_copie.desc",
			"Increases incoming damage reduction to 50%.",
			5,
			"SP",
			0,
			-2, 14,
			"bastion",
			false,
			List.of("nouveau_sort_14")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_17",
			"vitality",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_17",
			"Last Breath",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_17.desc",
			"Survive 30s after a fatal blow: invincibility, +50% damage, and +50% speed before succumbing (5 min cooldown).",
			7,
			"SP",
			300,
			-4, 33,
			"phoenix",
			false,
			List.of("nouveau_sort_15", "resistance_copie")
		)
	);

	public static final List<BranchDef> OCCULT_BRANCHES = List.of(
		new BranchDef("oe_core", "gui.jjkcraft.skill_tree.occult_energy.branch.oe_core", "Flow Mastery", 0xFF2AF5EA),
		new BranchDef("oe_barrier", "gui.jjkcraft.skill_tree.occult_energy.branch.oe_barrier", "Barriers & Domain", 0xFF60A5FA)
	);

	public static final List<SkillNodeDef> OCCULT_NODES = List.of(
		new SkillNodeDef(
			"occult_energy",
			"oe_awakening",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.oe_awakening",
			"Cursed Awakening",
			"gui.jjkcraft.skill_tree.occult_energy.node.oe_awakening.desc",
			"Awakens your Cursed Energy: grants 100 base CE and reveals the presence of Curses.",
			0,
			"SP",
			0,
			0, -7,
			"eye",
			true,
			List.of()
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort",
			"Flow Mastery",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort.desc",
			"Toggled in combat bar: +30% damage, defense, and speed while active (-2 CE/s).",
			1,
			"CE",
			0,
			-15, 2,
			"aura",
			false,
			List.of("oe_awakening")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_2",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_2",
			"Overclocked Flow",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_2.desc",
			"Doubles Flow Mastery bonuses: +60% damage, defense, and speed (-4 CE/s).",
			3,
			"CE",
			0,
			-23, 11,
			"overdrive",
			false,
			List.of("nouveau_sort")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_3",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_3",
			"Vessel I",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_3.desc",
			"Increases your maximum Cursed Energy reserve to 200 CE.",
			2,
			"CE",
			0,
			8, 2,
			"vessel_1",
			false,
			List.of("oe_awakening")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_4",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_4",
			"Vessel II",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_4.desc",
			"Increases your maximum Cursed Energy reserve to 300 CE.",
			3,
			"CE",
			0,
			15, 10,
			"vessel_2",
			false,
			List.of("nouveau_sort_3")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_5",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_5",
			"Black Flash",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_5.desc",
			"10% Black Flash chance on melee strikes: x3 damage, energy burst, and +15 CE.",
			4,
			"CE",
			0,
			-40, 21,
			"black_flash",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_6",
			"oe_barrier",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_6",
			"Simple Domain",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_6.desc",
			"Deploys a 3x3x3 barrier negating enemy sure-hit attacks and granting +50% power.",
			4,
			"CE",
			0,
			-10, 21,
			"domain",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_7",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_7",
			"Vessel III",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_7.desc",
			"Increases your maximum Cursed Energy reserve to 500 CE.",
			5,
			"CE",
			0,
			20, 19,
			"vessel_3",
			false,
			List.of("nouveau_sort_4")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_8",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_8",
			"Occult Reach",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_8.desc",
			"Projects your energy forward to gain +2 blocks of melee attack range.",
			2,
			"CE",
			0,
			-2, 11,
			"projection",
			false,
			List.of("nouveau_sort")
		)
	);

	public static final List<BranchDef> INNATE_BRANCHES = List.of(
		new BranchDef("it_core", "gui.jjkcraft.skill_tree.innate_technique.branch.it_core", "Innate Technique", 0xFFC084FC)
	);

	public static final List<SkillNodeDef> INNATE_NODES = List.of(
		new SkillNodeDef(
			"innate_technique",
			"it_awakening",
			"it_core",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_awakening",
			"Innate Technique Seal",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_awakening.desc",
			"Unlocks the innate technique tree specific to your equipped character.",
			0,
			"SP",
			0,
			0, -6,
			"star",
			true,
			List.of()
		),
		new SkillNodeDef(
			"innate_technique",
			"it_domain",
			"it_core",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_domain",
			"Domain Expansion",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_domain.desc",
			"Manifests your personal Domain with guaranteed sure-hit attacks.",
			12,
			"SP",
			45,
			0, 5,
			"crown",
			false,
			List.of("it_awakening")
		)
	);

	private static final Map<String, SkillNodeDef> BY_FULL_KEY = new LinkedHashMap<>();

	static {
		for (SkillNodeDef node : BODY_NODES) BY_FULL_KEY.put(node.fullKey(), node);
		for (SkillNodeDef node : OCCULT_NODES) BY_FULL_KEY.put(node.fullKey(), node);
		for (SkillNodeDef node : INNATE_NODES) BY_FULL_KEY.put(node.fullKey(), node);
	}

	private SkillTreeDefinition() {}

	public static List<BranchDef> branchesFor(String categoryId) {
		return switch (categoryId) {
			case "body" -> BODY_BRANCHES;
			case "occult_energy" -> OCCULT_BRANCHES;
			case "innate_technique" -> INNATE_BRANCHES;
			default -> List.of();
		};
	}

	public static BranchDef getBranch(String categoryId, String branchId) {
		for (BranchDef b : branchesFor(categoryId)) {
			if (b.id().equals(branchId)) return b;
		}
		return null;
	}

	public static List<SkillNodeDef> nodesFor(String categoryId) {
		return switch (categoryId) {
			case "body" -> BODY_NODES;
			case "occult_energy" -> OCCULT_NODES;
			case "innate_technique" -> INNATE_NODES;
			default -> List.of();
		};
	}

	public static SkillNodeDef getNode(String categoryId, String nodeId) {
		return BY_FULL_KEY.get(categoryId + ":" + nodeId);
	}

	public static List<SkillNodeDef> allNodes() {
		return new ArrayList<>(BY_FULL_KEY.values());
	}
}
