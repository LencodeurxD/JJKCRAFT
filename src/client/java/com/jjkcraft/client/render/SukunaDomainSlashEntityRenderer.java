package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.SukunaDomainSlashEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class SukunaDomainSlashEntityRenderer extends EntityRenderer<SukunaDomainSlashEntity, SukunaDomainSlashEntityRenderer.DomainSlashRenderState> {
	private static final Identifier SLASH_TEX = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	public static class DomainSlashRenderState extends EntityRenderState {
		public float yaw;
		public float pitch;
		public float roll;
		public float length;
		public float ageTicks;
	}

	public SukunaDomainSlashEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public DomainSlashRenderState createRenderState() {
		return new DomainSlashRenderState();
	}

	@Override
	public void extractRenderState(SukunaDomainSlashEntity entity, DomainSlashRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yaw = entity.getSlashYaw();
		state.pitch = entity.getSlashPitch();
		state.roll = entity.getRollAngle();
		state.length = entity.getSlashLength();
		state.ageTicks = entity.getAgeTicks() + partialTick;
	}

	@Override
	public void submit(
		DomainSlashRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float life = Mth.clamp(state.ageTicks / SukunaDomainSlashEntity.LIFE_TICKS, 0.0f, 1.0f);
		float sweepHead = Mth.clamp(state.ageTicks / 2.2f, 0.15f, 1.0f);
		float sweepTail = Mth.clamp((state.ageTicks - 4.5f) / 4.5f, 0.0f, 0.90f);
		if (sweepHead <= sweepTail + 0.02f) {
			return;
		}

		int alpha = Math.round(245.0f * (1.0f - life * 0.45f));
		float halfW = state.length * 0.5f;
		float halfH = 0.24f * (1.0f - life * 0.45f);

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY((float) Math.toRadians(-state.yaw))
				.rotateX((float) Math.toRadians(state.pitch))
				.rotateZ(-state.roll)
		);

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SLASH_TEX),
			(pose, consumer) -> emitArc(pose, consumer, halfW * 1.06f, halfH * 1.55f, 0.55f, sweepTail, sweepHead, 165, 18, 28, Math.round(alpha * 0.65f))
		);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SLASH_TEX),
			(pose, consumer) -> emitArc(pose, consumer, halfW, halfH, 0.45f, sweepTail, sweepHead, 8, 8, 12, alpha)
		);

		poseStack.popPose();
	}

	private static void emitArc(
		PoseStack.Pose pose, VertexConsumer c,
		float halfW, float halfH, float arcDepth,
		float sweepTail, float sweepHead,
		int r, int g, int b, int a
	) {
		int segs = 8;
		for (int i = 0; i < segs; i++) {
			float t0 = i / (float) segs;
			float t1 = (i + 1) / (float) segs;
			float u0 = Mth.lerp(t0, sweepTail, sweepHead);
			float u1 = Mth.lerp(t1, sweepTail, sweepHead);
			float n0 = u0 * 2.0f - 1.0f;
			float n1 = u1 * 2.0f - 1.0f;
			float x0 = n0 * halfW;
			float x1 = n1 * halfW;
			float z0 = (1.0f - n0 * n0) * arcDepth;
			float z1 = (1.0f - n1 * n1) * arcDepth;
			float h0 = halfH * Mth.clamp(Mth.sin(t0 * (float) Math.PI), 0.1f, 1.0f);
			float h1 = halfH * Mth.clamp(Mth.sin(t1 * (float) Math.PI), 0.1f, 1.0f);
			addV(pose, c, x0, -h0, z0, u0, 1f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x1, -h1, z1, u1, 1f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x1, h1, z1, u1, 0f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x0, h0, z0, u0, 0f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x1, -h1, z1, u1, 1f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x0, -h0, z0, u0, 1f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x0, h0, z0, u0, 0f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x1, h1, z1, u1, 0f, 0, -1, 0, r, g, b, a);
		}
	}

	private static void addV(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v, float nx, float ny, float nz, int r, int g, int b, int a) {
		c.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, nx, ny, nz);
	}
}
