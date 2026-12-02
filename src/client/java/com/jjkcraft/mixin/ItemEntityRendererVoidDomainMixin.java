package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.DomainClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererVoidDomainMixin {
	@Inject(method = "submit", at = @At("HEAD"), cancellable = true, require = 0)
	private void jjkcraft$hideDroppedItemsInVoidDomain(
		ItemEntityRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState,
		CallbackInfo ci
	) {
		if (DomainClientState.isViewerInsideVoidDomain()) {
			ci.cancel();
		}
	}
}
