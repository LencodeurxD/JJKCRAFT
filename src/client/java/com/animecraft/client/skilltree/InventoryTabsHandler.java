package com.animecraft.client.skilltree;

import com.animecraft.skilltree.SkillTreeDefinition;

/**
 * Gestionnaire des onglets d'inventaire AnimeCraft.
 * Tant que SkillTreeDefinition.ENABLE_SKILL_TREE_MENU == false, aucun onglet n'est ajouté à l'inventaire Survie.
 * Fichier prêt à copier-coller dans src/client/java/com/animecraft/client/skilltree/InventoryTabsHandler.java
 */
public final class InventoryTabsHandler {
	private InventoryTabsHandler() {}

	public static void register() {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return;
		}
	}
}
