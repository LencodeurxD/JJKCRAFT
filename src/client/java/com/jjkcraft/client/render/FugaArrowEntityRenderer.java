package com.jjkcraft.client.render;

import com.jjkcraft.entity.FugaArrowEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/** Le projectile est dessiné par sa comète de particules; le pilier par ses gerbes multicouches. */
public class FugaArrowEntityRenderer extends EntityRenderer<FugaArrowEntity, FugaArrowRenderState> {
	public FugaArrowEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(FugaArrowEntity entity) {
		return false;
	}

	@Override
	public FugaArrowRenderState createRenderState() {
		return new FugaArrowRenderState();
	}

	@Override
	public void extractRenderState(FugaArrowEntity entity, FugaArrowRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.exploding = entity.isExploding();
		state.ageTicks = entity.getAgeTicks() + partialTick;
	}

	@Override
	public void submit(FugaArrowRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
		super.submit(state, poseStack, collector, cameraState);
	}
}
