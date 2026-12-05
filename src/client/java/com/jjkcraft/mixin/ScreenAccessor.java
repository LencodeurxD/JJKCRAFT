package com.jjkcraft.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Permet d'ajouter directement des widgets à l'InventoryScreen via ScreenEvents.AFTER_INIT.
 */
@Mixin(Screen.class)
public interface ScreenAccessor {
	@Invoker("addRenderableWidget")
	GuiEventListener jjkcraft$addRenderableWidget(GuiEventListener widget);
}
