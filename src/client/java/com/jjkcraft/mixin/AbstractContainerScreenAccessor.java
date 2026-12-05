package com.jjkcraft.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Expose leftPos et topPos pour garder les onglets de l'inventaire Survie
 * collés au coin supérieur gauche même quand le Livre de recettes s'ouvre.
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int jjkcraft$getLeftPos();

	@Accessor("topPos")
	int jjkcraft$getTopPos();
}
