package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.BlackKnifeIntroState;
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
 * Pendant l'entree de Gojo ou de Black Knife, seul l'avatar rendu est decale vers le haut (PlayerRendererMixin) :
 * on etend la boite de visibilite vers le haut pour eviter qu'ils ne soient coupes par le frustum culling.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererIntroCullingMixin {
	@Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true, require = 0)
	private void jjkcraft$liftCullingBox(Entity entity, float partialTick, CallbackInfoReturnable<AABB> cir) {
		if (!(entity instanceof Player)) {
			return;
		}
		double expandUp = 0.0;
		if (GojoIntroState.isEntityIntroPlaying(entity.getId())) {
			float lift = GojoIntroState.getLift(entity.getId(), entity.tickCount);
			expandUp = Math.max(expandUp, lift > 0.0f ? GojoIntroState.START_HEIGHT : 2.2);
		}
		if (BlackKnifeIntroState.isEntityIntroPlaying(entity.getId())) {
			expandUp = Math.max(expandUp, BlackKnifeIntroState.FX_CULL_EXPAND_BLOCKS);
		}
		if (expandUp > 0.0) {
			cir.setReturnValue(cir.getReturnValue().expandTowards(0.0, expandUp, 0.0));
		}
	}
}
