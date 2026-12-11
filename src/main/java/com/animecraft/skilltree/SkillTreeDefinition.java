package com.animecraft.skilltree;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Définition compacte et sans chevauchement de l'arbre AnimeCraft (conservée mais désactivée).
 * Fichier prêt à copier-coller dans src/main/java/com/animecraft/skilltree/SkillTreeDefinition.java
 */
public final class SkillTreeDefinition {
	/** Active/désactive totalement tout le menu des capacités/pouvoirs sans supprimer le code. */
	public static final boolean ENABLE_SKILL_TREE_MENU = false;
	/** Active/désactive totalement le menu de pouvoir inné sans supprimer sa définition. */
	public static final boolean ENABLE_INNATE_POWER_MENU = false;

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
		new BranchDef("core", "gui.animecraft.skill_tree.body.branch.core", "Martial Arts", 0xFFE2E8F0),
		new BranchDef("force", "gui.animecraft.skill_tree.body.branch.force", "Force & Impact", 0xFFF59E0B),
		new BranchDef("mobility", "gui.animecraft.skill_tree.body.branch.mobility", "Velocity", 0xFF38BDF8),
		new BranchDef("vitality", "gui.animecraft.skill_tree.body.branch.vitality", "Endurance", 0xFF10B981),
		new BranchDef("restriction", "gui.animecraft.skill_tree.body.branch.restriction", "Heavenly Restriction", 0xFFF43F5E)
	);

	public static final List<SkillNodeDef> BODY_NODES = List.of(
		new SkillNodeDef(
			"body",
			"body_core",
			"core",
			"gui.animecraft.skill_tree.body.node.body_core",
			"Cursed Martial Arts",
			"gui.animecraft.skill_tree.body.node.body_core.desc",
			"Unlocks AnimeCraft melee style: frontal sweep punches and frontal parry on Right-Click.",
			0,
			"SP",
			0,
			0, -9,
			"swords",
			true,
			List.of()
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort",
			"force",
			"gui.animecraft.skill_tree.body.node.nouveau_sort",
			"Reinforced Fist",
			"gui.animecraft.skill_tree.body.node.nouveau_sort.desc",
			"Adds +2 unarmed attack damage (3 damage per hit).",
			1,
			"SP",
			0,
			-12, -6,
			"fist",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_2",
			"vitality",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_2",
			"Shell I",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_2.desc",
			"Reduces all incoming damage by 10%.",
			1,
			"SP",
			0,
			0, -6,
			"shield",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_4",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_4",
			"Swift Step",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_4.desc",
			"Increases your movement speed by +10%.",
			1,
			"SP",
			0,
			12, -6,
			"feather",
			false,
			List.of("body_core")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_3",
			"force",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_3",
			"Brutal Strike",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_3.desc",
			"Raises base unarmed attack damage to 5 per hit.",
			2,
			"SP",
			0,
			-15, -2,
			"gauntlet",
			false,
			List.of("nouveau_sort")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_5",
			"core",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_5",
			"Adrenaline",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_5.desc",
			"After 2 min of continuous combat, ramps up to +35% attack and +25% defense.",
			2,
			"SP",
			0,
			-8, -2,
			"adrenaline",
			false,
			List.of("nouveau_sort", "nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_14",
			"vitality",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_14",
			"Shell II",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_14.desc",
			"Increases incoming damage reduction to 30%.",
			3,
			"SP",
			0,
			-2, -2,
			"armor",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_10",
			"vitality",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_10",
			"Vigor I",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_10.desc",
			"Grants +10 Max HP (+5 hearts), reaching 30 HP total.",
			2,
			"SP",
			0,
			4, -2,
			"heart",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_6",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_6",
			"Leap I",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_6.desc",
			"Increases your jump height by +50%.",
			2,
			"SP",
			0,
			9, -2,
			"jump",
			false,
			List.of("nouveau_sort_4")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_8",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_8",
			"Flash Dash",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_8.desc",
			"Mid-air double jump: dashes 3 blocks in your look direction.",
			2,
			"SP",
			2,
			15, -2,
			"dash",
			false,
			List.of("nouveau_sort_4")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_7",
			"force",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_7",
			"Crushing Might",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_7.desc",
			"Raises base unarmed attack damage to 10 per hit.",
			4,
			"SP",
			0,
			-15, 2,
			"hammer",
			false,
			List.of("nouveau_sort_3")
		),
		new SkillNodeDef(
			"body",
			"resistance_copie",
			"vitality",
			"gui.animecraft.skill_tree.body.node.resistance_copie",
			"Shell III",
			"gui.animecraft.skill_tree.body.node.resistance_copie.desc",
			"Increases incoming damage reduction to 50%.",
			5,
			"SP",
			0,
			-2, 2,
			"bastion",
			false,
			List.of("nouveau_sort_14")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_15",
			"vitality",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_15",
			"Vigor II",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_15.desc",
			"Increases maximum health to 40 HP (20 hearts).",
			3,
			"SP",
			0,
			4, 2,
			"heart_plus",
			false,
			List.of("nouveau_sort_10")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_11",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_11",
			"Leap II",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_11.desc",
			"Lets you jump up to 5 blocks high while cushioning fall impact.",
			3,
			"SP",
			0,
			9, 2,
			"sky_leap",
			false,
			List.of("nouveau_sort_6")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_13",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_13",
			"Lightning Dash",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_13.desc",
			"Extends Flash Dash distance to 5 blocks.",
			4,
			"SP",
			2,
			15, 2,
			"sonic_dash",
			false,
			List.of("nouveau_sort_8")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_9",
			"force",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_9",
			"Seismic Wave",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_9.desc",
			"Punching the ground unleashes a 10-block shockwave dealing 10 damage.",
			4,
			"SP",
			3,
			-15, 5,
			"shockwave",
			false,
			List.of("nouveau_sort_7")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_17",
			"vitality",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_17",
			"Last Breath",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_17.desc",
			"Survive 30s after a fatal blow: invincibility, +50% damage, and +50% speed.",
			7,
			"SP",
			300,
			-2, 5,
			"phoenix",
			false,
			List.of("resistance_copie", "nouveau_sort_15")
		),
		new SkillNodeDef(
			"body",
			"vitalite_copie",
			"vitality",
			"gui.animecraft.skill_tree.body.node.vitalite_copie",
			"Vigor III",
			"gui.animecraft.skill_tree.body.node.vitalite_copie.desc",
			"Increases maximum health to 50 HP (25 hearts).",
			4,
			"SP",
			0,
			4, 5,
			"vital_orb",
			false,
			List.of("nouveau_sort_15")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_16",
			"mobility",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_16",
			"Wall Kick",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_16.desc",
			"Dashing near a wall launches you farther with no cooldown, chainable.",
			2,
			"SP",
			0,
			12, 5,
			"wall_kick",
			false,
			List.of("nouveau_sort_11", "nouveau_sort_13")
		),
		new SkillNodeDef(
			"body",
			"nouveau_sort_12",
			"core",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_12",
			"Meteor Impact",
			"gui.animecraft.skill_tree.body.node.nouveau_sort_12.desc",
			"Punching downward mid-air triggers a dive slam with zero fall damage.",
			5,
			"SP",
			0,
			-8, 9,
			"meteor",
			false,
			List.of("nouveau_sort_9", "nouveau_sort_11")
		),
		new SkillNodeDef(
			"body",
			"vitalite_copie_2",
			"vitality",
			"gui.animecraft.skill_tree.body.node.vitalite_copie_2",
			"Vigor IV",
			"gui.animecraft.skill_tree.body.node.vitalite_copie_2.desc",
			"Increases maximum health to 60 HP (30 hearts).",
			5,
			"SP",
			0,
			4, 9,
			"immortal",
			false,
			List.of("vitalite_copie")
		)
	);

	public static final List<BranchDef> OCCULT_BRANCHES = List.of(
		new BranchDef("oe_core", "gui.animecraft.skill_tree.occult_energy.branch.oe_core", "Flow Mastery", 0xFF2AF5EA),
		new BranchDef("oe_barrier", "gui.animecraft.skill_tree.occult_energy.branch.oe_barrier", "Barriers & Domain", 0xFF60A5FA)
	);

	public static final List<SkillNodeDef> OCCULT_NODES = List.of(
		new SkillNodeDef(
			"occult_energy",
			"oe_awakening",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.oe_awakening",
			"Cursed Awakening",
			"gui.animecraft.skill_tree.occult_energy.node.oe_awakening.desc",
			"Awakens your Cursed Energy: grants 100 base CE and reveals Curses.",
			0,
			"SP",
			0,
			0, -9,
			"eye",
			true,
			List.of()
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort",
			"Flow Mastery",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort.desc",
			"Toggled in combat bar: +30% damage, defense, and speed while active.",
			1,
			"SP",
			0,
			-7, -4,
			"aura",
			false,
			List.of("oe_awakening")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_3",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_3",
			"Vessel I",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_3.desc",
			"Increases your maximum Cursed Energy reserve to 200 CE.",
			2,
			"SP",
			0,
			7, -4,
			"vessel_1",
			false,
			List.of("oe_awakening")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_2",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_2",
			"Overclocked Flow",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_2.desc",
			"Doubles Flow Mastery bonuses: +60% damage, defense, and speed.",
			3,
			"SP",
			0,
			-11, 2,
			"overdrive",
			false,
			List.of("nouveau_sort")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_8",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_8",
			"Occult Reach",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_8.desc",
			"Projects energy forward to gain +2 blocks of melee attack range.",
			2,
			"SP",
			0,
			-2, 2,
			"projection",
			false,
			List.of("nouveau_sort")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_4",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_4",
			"Vessel II",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_4.desc",
			"Increases your maximum Cursed Energy reserve to 300 CE.",
			3,
			"SP",
			0,
			7, 2,
			"vessel_2",
			false,
			List.of("nouveau_sort_3")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_5",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_5",
			"Black Flash",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_5.desc",
			"10% Black Flash chance on melee strikes: x3 damage, burst, and +15 CE.",
			4,
			"SP",
			0,
			-13, 7,
			"black_flash",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_6",
			"oe_barrier",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_6",
			"Simple Domain",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_6.desc",
			"Deploys a 3x3x3 barrier negating sure-hit attacks and granting +50% power.",
			4,
			"SP",
			12,
			-6, 7,
			"domain",
			false,
			List.of("nouveau_sort_2")
		),
		new SkillNodeDef(
			"occult_energy",
			"nouveau_sort_7",
			"oe_core",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_7",
			"Vessel III",
			"gui.animecraft.skill_tree.occult_energy.node.nouveau_sort_7.desc",
			"Increases your maximum Cursed Energy reserve to 500 CE.",
			5,
			"SP",
			0,
			7, 7,
			"vessel_3",
			false,
			List.of("nouveau_sort_4")
		)
	);

	public static final List<BranchDef> INNATE_BRANCHES = List.of(
		new BranchDef("it_core", "gui.animecraft.skill_tree.innate_technique.branch.it_core", "Innate Technique", 0xFFC084FC)
	);

	public static final List<SkillNodeDef> INNATE_NODES = List.of(
		new SkillNodeDef(
			"innate_technique",
			"it_awakening",
			"it_core",
			"gui.animecraft.skill_tree.innate_technique.node.it_awakening",
			"Innate Technique Seal",
			"gui.animecraft.skill_tree.innate_technique.node.it_awakening.desc",
			"Unlocks the innate technique tree specific to your equipped character.",
			0,
			"SP",
			0,
			0, -7,
			"star",
			true,
			List.of()
		),
		new SkillNodeDef(
			"innate_technique",
			"it_domain",
			"it_core",
			"gui.animecraft.skill_tree.innate_technique.node.it_domain",
			"Domain Expansion",
			"gui.animecraft.skill_tree.innate_technique.node.it_domain.desc",
			"Manifests your personal Domain with guaranteed sure-hit attacks.",
			12,
			"SP",
			45,
			0, 6,
			"crown",
			false,
			List.of("it_awakening")
		)
	);

	private static final Map<String, SkillNodeDef> BY_FULL_KEY = new LinkedHashMap<>();

	static {
		for (SkillNodeDef node : BODY_NODES) BY_FULL_KEY.put(node.fullKey(), node);
		for (SkillNodeDef node : OCCULT_NODES) BY_FULL_KEY.put(node.fullKey(), node);
		if (ENABLE_INNATE_POWER_MENU) {
			for (SkillNodeDef node : INNATE_NODES) BY_FULL_KEY.put(node.fullKey(), node);
		}
	}

	private SkillTreeDefinition() {}

	public static List<BranchDef> branchesFor(String categoryId) {
		if (!ENABLE_SKILL_TREE_MENU) return List.of();
		return switch (categoryId) {
			case "body" -> BODY_BRANCHES;
			case "occult_energy" -> OCCULT_BRANCHES;
			case "innate_technique" -> ENABLE_INNATE_POWER_MENU ? INNATE_BRANCHES : List.of();
			default -> List.of();
		};
	}

	public static BranchDef getBranch(String categoryId, String branchId) {
		if (!ENABLE_SKILL_TREE_MENU) return null;
		for (BranchDef b : branchesFor(categoryId)) {
			if (b.id().equals(branchId)) return b;
		}
		return null;
	}

	public static List<SkillNodeDef> nodesFor(String categoryId) {
		if (!ENABLE_SKILL_TREE_MENU) return List.of();
		return switch (categoryId) {
			case "body" -> BODY_NODES;
			case "occult_energy" -> OCCULT_NODES;
			case "innate_technique" -> ENABLE_INNATE_POWER_MENU ? INNATE_NODES : List.of();
			default -> List.of();
		};
	}

	public static SkillNodeDef getNode(String categoryId, String nodeId) {
		if (!ENABLE_SKILL_TREE_MENU) return null;
		if (!ENABLE_INNATE_POWER_MENU && "innate_technique".equals(categoryId)) return null;
		return BY_FULL_KEY.get(categoryId + ":" + nodeId);
	}

	public static List<SkillNodeDef> allNodes() {
		if (!ENABLE_SKILL_TREE_MENU) return List.of();
		return new ArrayList<>(BY_FULL_KEY.values());
	}
}
