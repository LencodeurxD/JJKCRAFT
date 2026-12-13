package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.GojoIntroState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pendant l'entree de Gojo (la sienne ou celle d'un autre joueur), seul l'avatar rendu est decale vers le haut (PlayerRendererMixin) et la bulle 3D flotte
 * au-dessus de sa tete : on etend la boite de visibilite vers le haut pour eviter qu'ils ne soient coupes par le
 * frustum culling.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererIntroCullingMixin {
	@Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true, require = 0)
	private void jjkcraft$liftCullingBox(Entity entity, float partialTick, CallbackInfoReturnable<AABB> cir) {
		if (!(entity instanceof Player) || !GojoIntroState.isEntityIntroPlaying(entity.getId())) {
			return;
		}
		float lift = GojoIntroState.getLift(entity.getId(), entity.tickCount);
		double expandUp = lift > 0.0f ? GojoIntroState.START_HEIGHT : 2.2;
		cir.setReturnValue(cir.getReturnValue().expandTowards(0.0, expandUp, 0.0));
	}
}
