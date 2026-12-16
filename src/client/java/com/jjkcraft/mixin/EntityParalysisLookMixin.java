package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.GojoIntroState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Camera verrouillee pour la victime du Vide Illimite : les mouvements de souris ne tournent plus le joueur.
 * require = 0 : si la methode change de nom dans une autre version, le mixin est ignore sans faire planter le jeu
 * (DomainClientState.applyParalysis() remet alors la camera en place a chaque tick).
 */
@Mixin(Entity.class)
public abstract class EntityParalysisLookMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true, require = 0)
	private void jjkcraft$noLookWhenParalyzed(double yRot, double xRot, CallbackInfo ci) {
		if ((DomainClientState.isLocalParalyzed() || GojoIntroState.isInputLocked() || BlackKnifeIntroState.isInputLocked())
				&& (Object) this == Minecraft.getInstance().player) {
			ci.cancel();
		}
	}
}
