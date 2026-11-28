package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.CombatModeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftHotbarInputMixin {
	@Shadow @Final public Options options;
	@Shadow public LocalPlayer player;

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void jjkcraft$interceptHotbarKeys(CallbackInfo ci) {
		if (!CombatModeState.isCombatModeActive() || this.player == null || this.player.isSpectator()) {
			return;
		}

		for (int i = 0; i < this.options.keyHotbarSlots.length; i++) {
			boolean triggered = false;
			// Vide la file de clics pour empêcher vanilla de changer inventory.selectedSlot
			while (this.options.keyHotbarSlots[i].consumeClick()) {
				triggered = true;
			}

			// 1-9 : on déplace seulement le carré de sélection (le sort se lance au clic droit)
			if (triggered) {
				CombatModeState.selectSlot(i);
			}
		}
	}
}
