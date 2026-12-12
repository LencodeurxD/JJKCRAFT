package com.jjkcraft.mixin;

import com.jjkcraft.spell.EagleFlightManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Verrouille la vitesse de vol serveur d'Eagle exactement à 1.8x le vol créatif (aucun boost de sprint).
 */
@Mixin(Player.class)
public abstract class PlayerEagleSpeedMixin {
	@Inject(method = "getFlyingSpeed", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$lockServerEagleFlySpeed(CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof ServerPlayer player && EagleFlightManager.isFlying(player)) {
			cir.setReturnValue(EagleFlightManager.EAGLE_FLY_SPEED);
		}
	}
}
