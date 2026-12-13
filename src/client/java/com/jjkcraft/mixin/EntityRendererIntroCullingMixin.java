package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.GojoIntroState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pendant l'entree de Gojo, l'avatar est dessine plus haut que le vrai joueur. Sans ce correctif, le jeu teste la boite
 * du vrai joueur (restee au sol) pour decider s'il est visible : en regardant vers le ciel, l'avatar disparaitrait.
 * On remonte donc la boite de visibilite de la meme hauteur.
 * require = 0 : si la methode change de nom dans une autre version, le mixin est ignore sans faire planter le jeu.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererIntroCullingMixin {
	@Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true, require = 0)
	private void jjkcraft$liftCullingBox(Entity entity, float partialTick, CallbackInfoReturnable<AABB> cir) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || entity != mc.player) {
			return;
		}
		float lift = GojoIntroState.getLift(entity.getId(), entity.tickCount);
		if (lift <= 0.0f) {
			return;
		}
		// la hauteur varie pendant la descente : on couvre toute la zone entre le sol et la hauteur de depart
		cir.setReturnValue(cir.getReturnValue().expandTowards(0.0, GojoIntroState.START_HEIGHT, 0.0));
	}
}
