package com.jjkcraft.client.render;

import com.jjkcraft.client.SpiderCutRenderer;
import com.jjkcraft.entity.SpiderCutFxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * Renderer d'entité pour Spider Cut (MC 26.3 SubmitNodeCollector).
 */
public class SpiderCutFxEntityRenderer extends EntityRenderer<SpiderCutFxEntity, SpiderCutFxRenderState> {
	public SpiderCutFxEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(SpiderCutFxEntity entity) {
		return false;
	}

	@Override
	public SpiderCutFxRenderState createRenderState() {
		return new SpiderCutFxRenderState();
	}

	@Override
	public void extractRenderState(SpiderCutFxEntity entity, SpiderCutFxRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.ageTicks = entity.getSmoothAgeTicks(partialTick);
	}

	@Override
	public void submit(
		SpiderCutFxRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		SpiderCutRenderer.submit(poseStack, collector, state.ageTicks);
	}
}