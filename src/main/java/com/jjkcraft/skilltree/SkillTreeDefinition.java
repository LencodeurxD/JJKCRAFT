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
		new BranchDef("core", "gui.jjkcraft.skill_tree.body.branch.core", "Arts Martiaux", 0xFFE2E8F0),
		new BranchDef("force", "gui.jjkcraft.skill_tree.body.branch.force", "Force & Impact", 0xFFF59E0B),
		new BranchDef("mobility", "gui.jjkcraft.skill_tree.body.branch.mobility", "Vélocité", 0xFF38BDF8),
		new BranchDef("vitality", "gui.jjkcraft.skill_tree.body.branch.vitality", "Endurance", 0xFF10B981),
		new BranchDef("restriction", "gui.jjkcraft.skill_tree.body.branch.restriction", "Restriction Céleste", 0xFFF43F5E)
	);

	public static final List<SkillNodeDef> BODY_NODES = List.of(
		new SkillNodeDef(
			"body",
			"body_core",
			"core",
			"gui.jjkcraft.skill_tree.body.node.body_core",
			"Art Martial Occulte",
			"gui.jjkcraft.skill_tree.body.node.body_core.desc",
			"Débloque le style de combat JJK : vos coups de poing balaient devant vous sur une portée étendue et maintenez clic droit pour parer les attaques frontales.",
			0,
			"PC",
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
			"Poing Renforcé",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort.desc",
			"Ajoute +2 dégâts à mains nues (3 dégâts par coup).",
			1,
			"PC",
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
			"Carapace I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_2.desc",
			"Réduit tous les dégâts subis de 10 %.",
			1,
			"PC",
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
			"Frappe Brutale",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_3.desc",
			"Porte les dégâts de base à mains nues à 5 par coup.",
			2,
			"PC",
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
			"Pas Vif",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_4.desc",
			"Augmente votre vitesse de déplacement de +10 %.",
			1,
			"PC",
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
			"Adrénaline",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_5.desc",
			"Passé 2 min de combat continu, augmente progressivement votre attaque (jusqu’à +35 %) et votre défense (+25 %).",
			2,
			"PC",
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
			"Impulsion I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_6.desc",
			"Augmente la hauteur de vos sauts de +50 %.",
			2,
			"PC",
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
			"Puissance Écrasante",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_7.desc",
			"Porte les dégâts de base à mains nues à 10 par coup.",
			4,
			"PC",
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
			"Ruée Éclair",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_8.desc",
			"Double-saut en plein air : propulse de 3 blocs dans la direction du regard (2 s de recharge).",
			2,
			"PC",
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
			"Onde Sismique",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_9.desc",
			"Frapper le sol libère une onde sur 10 blocs infligeant 10 dégâts et repoussant les ennemis (3 s de recharge).",
			4,
			"PC",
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
			"Vigueur I",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_10.desc",
			"Octroie +10 PV max (+5 cœurs), soit 30 PV au total.",
			2,
			"PC",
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
			"Impulsion II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_11.desc",
			"Permet de sauter jusqu’à 5 blocs de hauteur tout en amortissant la chute.",
			3,
			"PC",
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
			"Impact Météore",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_12.desc",
			"Frapper vers le bas en plein vol provoque un piqué sans dégâts de chute et amplifie l’onde selon l’altitude.",
			5,
			"PC",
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
			"Ruée Fulgurante",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_13.desc",
			"Étend la distance de Ruée Éclair à 5 blocs (2 s de recharge).",
			4,
			"PC",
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
			"Carapace II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_14.desc",
			"Porte la réduction des dégâts subis à 30 %.",
			3,
			"PC",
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
			"Vigueur II",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_15.desc",
			"Porte la santé maximale à 40 PV (20 cœurs).",
			3,
			"PC",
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
			"Rebond Mural",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_16.desc",
			"Une ruée près d’un mur vous propulse plus loin sans temps de recharge, enchaînable sur chaque paroi.",
			2,
			"PC",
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
			"Vigueur III",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie.desc",
			"Porte la santé maximale à 50 PV (25 cœurs).",
			4,
			"PC",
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
			"Vigueur IV",
			"gui.jjkcraft.skill_tree.body.node.vitalite_copie_2.desc",
			"Porte la santé maximale à 60 PV (30 cœurs).",
			5,
			"PC",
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
			"Carapace III",
			"gui.jjkcraft.skill_tree.body.node.resistance_copie.desc",
			"Porte la réduction des dégâts subis à 50 %.",
			5,
			"PC",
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
			"Dernier Souffle",
			"gui.jjkcraft.skill_tree.body.node.nouveau_sort_17.desc",
			"Survie 30 s après un coup fatal : invincibilité, +50 % dégâts et +50 % vitesse avant de succomber (5 min de recharge).",
			7,
			"PC",
			300,
			-4, 33,
			"phoenix",
			false,
			List.of("nouveau_sort_15", "resistance_copie")
		)
	);

	public static final List<BranchDef> OCCULT_BRANCHES = List.of(
		new BranchDef("oe_core", "gui.jjkcraft.skill_tree.occult_energy.branch.oe_core", "Maîtrise du Flux", 0xFF2AF5EA),
		new BranchDef("oe_barrier", "gui.jjkcraft.skill_tree.occult_energy.branch.oe_barrier", "Barrières & Territoire", 0xFF60A5FA)
	);

	public static final List<SkillNodeDef> OCCULT_NODES = List.of(
		new SkillNodeDef(
			"occult_energy",
			"oe_awakening",
			"oe_core",
			"gui.jjkcraft.skill_tree.occult_energy.node.oe_awakening",
			"Éveil Occulte",
			"gui.jjkcraft.skill_tree.occult_energy.node.oe_awakening.desc",
			"Éveille votre énergie occulte : octroie 100 CE de base et révèle la présence des Fléaux.",
			0,
			"PC",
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
			"Maîtrise du Flux",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort.desc",
			"Activé en barre de combat : +30 % dégâts, défense et vitesse tant qu’actif (−2 CE/s).",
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
			"Flux Surcadencé",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_2.desc",
			"Double les bonus de Maîtrise du Flux : +60 % dégâts, défense et vitesse (−4 CE/s).",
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
			"Réservoir I",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_3.desc",
			"Porte votre réserve maximale à 200 CE.",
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
			"Réservoir II",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_4.desc",
			"Porte votre réserve maximale à 300 CE.",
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
			"Rayon Noir",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_5.desc",
			"10 % de chance de Black Flash en mêlée : dégâts ×3, explosion d’énergie et +15 CE.",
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
			"Territoire Simple",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_6.desc",
			"Déploie une barrière 3×3×3 annulant les coups garantis adverses et +50 % puissance.",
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
			"Réservoir III",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_7.desc",
			"Porte votre réserve maximale à 500 CE.",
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
			"Allonge Occulte",
			"gui.jjkcraft.skill_tree.occult_energy.node.nouveau_sort_8.desc",
			"Projette votre énergie pour gagner +2 blocs de portée en mêlée.",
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
		new BranchDef("it_core", "gui.jjkcraft.skill_tree.innate_technique.branch.it_core", "Technique Innée", 0xFFC084FC)
	);

	public static final List<SkillNodeDef> INNATE_NODES = List.of(
		new SkillNodeDef(
			"innate_technique",
			"it_awakening",
			"it_core",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_awakening",
			"Sceau du Sort Inné",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_awakening.desc",
			"Débloque l’arbre de techniques propres au personnage équipé.",
			0,
			"PC",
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
			"Extension du Territoire",
			"gui.jjkcraft.skill_tree.innate_technique.node.it_domain.desc",
			"Manifeste votre domaine personnel avec coup garanti.",
			12,
			"PC",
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
