package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.CombatModeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerScrollMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true, require = 0)
	private void jjkcraft$scrollCombatSpells(long window, double xOffset, double yOffset, CallbackInfo ci) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!CombatModeState.isCombatModeActive()
			|| minecraft.player == null
			|| minecraft.player.isSpectator()
			|| minecraft.gui.screen() != null) {
			return;
		}

		double delta = yOffset != 0.0 ? yOffset : xOffset;
		CombatModeState.handleScroll(delta);
		// Empêche vanilla de changer l'objet tenu en main
		ci.cancel();
	}
}
