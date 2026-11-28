package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.CombatModeState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiHotbarMixin {
	@Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$hideVanillaHotbarInCombatMode(
		GuiGraphicsExtractor graphics,
		DeltaTracker deltaTracker,
		CallbackInfo ci
	) {
		if (CombatModeState.isCombatModeActive()) {
			ci.cancel();
		}
	}
}
