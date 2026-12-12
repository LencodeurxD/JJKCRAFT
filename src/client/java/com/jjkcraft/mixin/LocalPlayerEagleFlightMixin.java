package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.spell.EagleFlightManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Contrôle client strict du vol Eagle :
 * - Empêche la désactivation du vol par double-espace.
 * - Empêche le sprint en plein vol.
 * - Maintient la vitesse de vol créatif constante à 1.8x la valeur par défaut.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerEagleFlightMixin {
	@Inject(method = "aiStep", at = @At("HEAD"))
	private void jjkcraft$eaglePreAiStep(CallbackInfo ci) {
		if (!EagleClientState.isLocalEagleFlying()) {
			return;
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		self.setSprinting(false);
		Abilities abilities = ((Player) (Object) this).getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(EagleFlightManager.EAGLE_FLY_SPEED);
	}

	@Inject(method = "aiStep", at = @At("TAIL"))
	private void jjkcraft$eaglePostAiStep(CallbackInfo ci) {
		if (!EagleClientState.isLocalEagleFlying()) {
			return;
		}
		LocalPlayer self = (LocalPlayer) (Object) this;
		self.setSprinting(false);
		Abilities abilities = ((Player) (Object) this).getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(EagleFlightManager.EAGLE_FLY_SPEED);
	}

	@Inject(method = "onUpdateAbilities", at = @At("HEAD"))
	private void jjkcraft$eagleKeepAbilitiesOnUpdate(CallbackInfo ci) {
		if (!EagleClientState.isLocalEagleFlying()) {
			return;
		}
		Abilities abilities = ((Player) (Object) this).getAbilities();
		abilities.mayfly = true;
		abilities.flying = true;
		abilities.setFlyingSpeed(EagleFlightManager.EAGLE_FLY_SPEED);
	}
}
