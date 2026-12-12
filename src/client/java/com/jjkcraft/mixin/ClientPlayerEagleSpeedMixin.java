package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.spell.EagleFlightManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Verrouille la vitesse de vol côté client exactement à 1.8x la vitesse par défaut du vol créatif.
 */
@Mixin(Player.class)
public abstract class ClientPlayerEagleSpeedMixin {
	@Inject(method = "getFlyingSpeed", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$lockClientEagleFlySpeed(CallbackInfoReturnable<Float> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == (Object) this && EagleClientState.isLocalEagleFlying()) {
			cir.setReturnValue(EagleFlightManager.EAGLE_FLY_SPEED);
		}
	}
}
