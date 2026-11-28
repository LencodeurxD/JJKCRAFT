package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.BlueOrbEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class BlueOrbEntityRenderer extends EntityRenderer<BlueOrbEntity, BlueOrbRenderState> {
	private static final Identifier ORB_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb.png");
	private static final Identifier ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_electric.png");
	private static final Identifier ARCS_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_arcs.png");

	private static final int FRAME_COUNT = 5;
	private static final float ANIMATION_FPS = 8.0f;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	// Orb is 2x smaller (0.25f half-size = 0.5 blocks wide), while lightning & arcs sit further out.
	private static final float ORB_HALF_SIZE = 0.25f;
	private static final float ELECTRIC_HALF_SIZE = 0.65f;
	private static final float ARCS_HALF_SIZE = 0.85f;

	public BlueOrbEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public BlueOrbRenderState createRenderState() {
		return new BlueOrbRenderState();
	}

	@Override
	public void extractRenderState(BlueOrbEntity entity, BlueOrbRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.orbAgeTicks = entity.tickCount + partialTick;
	}

	@Override
	public void submit(
		BlueOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);

		int frameIndex = Math.floorMod((int) Math.floor((state.orbAgeTicks / 20.0f) * ANIMATION_FPS), FRAME_COUNT);
		float v0 = frameIndex / (float) FRAME_COUNT;
		float v1 = (frameIndex + 1) / (float) FRAME_COUNT;
		float bobOffset = Mth.sin(state.orbAgeTicks * 0.08f) * 0.12f;

		// Camera-facing billboard layers: bright core orb + spaced inner lightning
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.5f + bobOffset, 0.0f);
		poseStack.mulPose(new Matrix4f().rotate(cameraState.orientation));

		// Layer 1: 19x19 base animated orb (emissive, 2x fewer pixels at 0.25f half-size)
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ORB_HALF_SIZE, 0.0f, v0, v1, 255, 255, 255, 255)
		);

		// Layer 2: Additive luminous halo pass to make the orb brighter
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ORB_HALF_SIZE * 1.16f, 0.0015f, v0, v1, 195, 230, 255, 255)
		);

		// Layer 3: Spaced CCW inner lightning (79x79)
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ELECTRIC_HALF_SIZE, 0.003f, v0, v1, 255, 255, 255, 255)
		);

		// Layer 4: Additive glow pass for inner lightning
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ELECTRIC_HALF_SIZE, 0.004f, v0, v1, 170, 215, 255, 255)
		);

		poseStack.popPose();

		// Orthogonal 90-degree horizontal XZ plane for outer clockwise arcs
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.5f + bobOffset, 0.0f);
		poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0)));

		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(ARCS_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ARCS_HALF_SIZE, 0.0f, v0, v1, 255, 255, 255, 255)
		);

		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ARCS_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ARCS_HALF_SIZE, 0.001f, v0, v1, 155, 205, 255, 255)
		);

		poseStack.popPose();
	}

	private static void renderDoubleSidedQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfSize,
		float zSeparation,
		float v0,
		float v1,
		int r,
		int g,
		int b,
		int a
	) {
		emitQuad(pose, consumer, halfSize, zSeparation, v0, v1, 1.0f, r, g, b, a);
		emitQuad(pose, consumer, halfSize, -zSeparation, v0, v1, -1.0f, r, g, b, a);
	}

	private static void emitQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float h,
		float z,
		float v0,
		float v1,
		float nz,
		int r,
		int g,
		int b,
		int a
	) {
		if (nz > 0.0f) {
			addVertex(pose, consumer, -h, -h, z, 0.0f, v1, nz, r, g, b, a);
			addVertex(pose, consumer, h, -h, z, 1.0f, v1, nz, r, g, b, a);
			addVertex(pose, consumer, h, h, z, 1.0f, v0, nz, r, g, b, a);
			addVertex(pose, consumer, -h, h, z, 0.0f, v0, nz, r, g, b, a);
		} else {
			addVertex(pose, consumer, h, -h, z, 1.0f, v1, nz, r, g, b, a);
			addVertex(pose, consumer, -h, -h, z, 0.0f, v1, nz, r, g, b, a);
			addVertex(pose, consumer, -h, h, z, 0.0f, v0, nz, r, g, b, a);
			addVertex(pose, consumer, h, h, z, 1.0f, v0, nz, r, g, b, a);
		}
	}

	private static void addVertex(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x,
		float y,
		float z,
		float u,
		float v,
		float nz,
		int r,
		int g,
		int b,
		int a
	) {
		consumer.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT_LIGHT)
			.setNormal(pose, 0.0f, 0.0f, nz);
	}
}
