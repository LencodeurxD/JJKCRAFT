package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.EagleClientState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pilote le déplacement fluide du joueur local pendant les attaques X, C et V d'Eagle
 * sans interférence de la physique vanilla, de la gravité ou du freinage de vol créatif.
 */
@Mixin(Player.class)
public abstract class PlayerEagleActionTravelMixin {
	@Inject(method = "travel", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$eagleActionTravel(Vec3 travelVector, CallbackInfo ci) {
		if (!((Object) this instanceof LocalPlayer localPlayer) || !EagleClientState.isActionMotionControlled()) {
			return;
		}
		Vec3 step = EagleClientState.consumeLocalActionStep(localPlayer);
		localPlayer.setDeltaMovement(step);
		localPlayer.move(MoverType.SELF, step);
		localPlayer.resetFallDistance();
		ci.cancel();
	}
}
