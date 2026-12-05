package com.jjkcraft.client.skilltree;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.mixin.AbstractContainerScreenAccessor;
import com.jjkcraft.mixin.ScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Ajoute les deux onglets rectangulaires (Coffre Survie + Énergie Occulte)
 * au-dessus du coin supérieur gauche de l'inventaire Survie du joueur.
 * Aucune touche clavier dédiée n'ouvre le menu : tout passe par l'inventaire.
 */
public final class InventoryTabsHandler {
	private static final Identifier CHEST_ICON =
		JjkcraftMod.id("textures/gui/tab_survival_chest.png");
	private static final Identifier CURSED_ENERGY_ICON =
		JjkcraftMod.id("textures/gui/tab_cursed_energy.png");

	private InventoryTabsHandler() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (!(screen instanceof InventoryScreen)) {
				return;
			}
			if (!(screen instanceof AbstractContainerScreenAccessor containerAccessor)
					|| !(screen instanceof ScreenAccessor screenAccessor)) {
				return;
			}
			if (client.player != null && client.player.isSpectator()) {
				return;
			}

			// Onglet 1 : Inventaire Survie (actif)
			screenAccessor.jjkcraft$addRenderableWidget(new InventoryTopTabWidget(
				Component.translatable("gui.jjkcraft.tab.survival_inventory"),
				CHEST_ICON,
				true,
				InventoryTopTabWidget.Theme.VANILLA_INVENTORY,
				containerAccessor::jjkcraft$getLeftPos,
				() -> containerAccessor.jjkcraft$getTopPos() - InventoryTopTabWidget.TAB_HEIGHT_ACTIVE + 3,
				() -> {}
			));

			// Onglet 2 : Menu Arbre de Compétences JJKCRAFT (logo énergie occulte)
			screenAccessor.jjkcraft$addRenderableWidget(new InventoryTopTabWidget(
				Component.translatable("gui.jjkcraft.tab.skill_tree"),
				CURSED_ENERGY_ICON,
				false,
				InventoryTopTabWidget.Theme.VANILLA_INVENTORY,
				() -> containerAccessor.jjkcraft$getLeftPos() + InventoryTopTabWidget.TAB_WIDTH + 1,
				() -> containerAccessor.jjkcraft$getTopPos() - InventoryTopTabWidget.TAB_HEIGHT_INACTIVE,
				() -> client.gui.setScreen(new JjkSkillTreeScreen())
			));
		});
	}
}
