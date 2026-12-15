package com.jjkcraft.mixin;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cache la barre de faim quand un personnage en mode combat (Gojo, Sukuna, Black Knife) est sélectionné. */
@Mixin(Hud.class)
public abstract class CombatFoodHudMixin {
	@Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$hideCombatFoodHud(CallbackInfo ci) {
		JjkCharacter character = ClientCharacterState.get();
		if (character.usesBattleMode()) {
			ci.cancel();
		}
	}
}
