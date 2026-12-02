package com.jjkcraft.mixin;

import com.jjkcraft.client.render.ClientMobRigCache;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererCaptureMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
	@Shadow public abstract M getModel();
	@Shadow public abstract Identifier getTextureLocation(S state);

	@Inject(method = "submit", at = @At("HEAD"))
	private void jjkcraft$captureMobRig(
		S state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState,
		CallbackInfo ci
	) {
		if (state.entityType == null) {
			return;
		}
		M model = this.getModel();
		Identifier texture = this.getTextureLocation(state);
		if (model != null && texture != null) {
			ClientMobRigCache.record(state.entityType, texture, model);
		}
	}
}
