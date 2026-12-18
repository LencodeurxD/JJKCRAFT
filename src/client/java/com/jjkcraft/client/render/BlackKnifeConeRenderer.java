package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.BlackKnifeConeEntity;
import com.jjkcraft.parameter.BlackKnifeParameters;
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

/**
 * Rendu du cône violet translucide + faisceau blanc de visée + flash horizontal à t=95 ticks.
 */
public class BlackKnifeConeRenderer extends EntityRenderer<BlackKnifeConeEntity, BlackKnifeConeRenderState> {
	private static final Identifier BEAM_TEX = JjkcraftMod.id("textures/entity/knight_star_beam.png");
	private static final Identifier GLOW_TEX = JjkcraftMod.id("textures/entity/knight_star_glow.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	public BlackKnifeConeRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(BlackKnifeConeEntity entity) {
		return false;
	}

	@Override
	public BlackKnifeConeRenderState createRenderState() {
		return new BlackKnifeConeRenderState();
	}

	@Override
	public void extractRenderState(BlackKnifeConeEntity entity, BlackKnifeConeRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.baseYaw = entity.getBaseYaw();
		state.basePitch = entity.getBasePitch();
		state.ageTicks = entity.getAgeTicks() + partialTick;
	}

	@Override
	public void submit(
		BlackKnifeConeRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float age = state.ageTicks;
		if (age > BlackKnifeParameters.STAR_EXPLODE_TICK + 8.0f) {
			return;
		}

		float open = age < BlackKnifeParameters.STAR_CONE_SNAP_TICK ? 0.0f
			: Mth.clamp((age - BlackKnifeParameters.STAR_CONE_SNAP_TICK) / (float) Math.max(1, BlackKnifeParameters.STAR_WINDUP_TICKS - BlackKnifeParameters.STAR_CONE_SNAP_TICK), 0.0f, 1.0f);
		float easeOpen = 1.0f - (1.0f - open) * (1.0f - open) * (1.0f - open);
		float coneFadeOut = age < BlackKnifeParameters.STAR_PAUSE_TICK
			? 1.0f
			: 1.0f - Mth.clamp((age - BlackKnifeParameters.STAR_PAUSE_TICK) / 6.0f, 0.0f, 1.0f);
		float coneAlpha = (age < BlackKnifeParameters.STAR_CONE_SNAP_TICK ? 0.0f : Mth.clamp((age - BlackKnifeParameters.STAR_CONE_SNAP_TICK) / 4.0f, 0.0f, 1.0f)) * coneFadeOut * (0.88f + 0.12f * Mth.sin(age * 0.45f));

		float len = (float) BlackKnifeParameters.STAR_CONE_LENGTH * (0.25f + 0.75f * easeOpen);
		float endW = (float) BlackKnifeParameters.STAR_CONE_HALF_WIDTH * easeOpen;
		float endH = (float) BlackKnifeParameters.STAR_CONE_HALF_HEIGHT * easeOpen;

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY((float) Math.toRadians(-state.baseYaw))
				.rotateX((float) Math.toRadians(state.basePitch))
		);

		// 1. Cône d'aspiration violet/magenta translucide (deux plans croisés visibles sous tous angles)
		if (coneAlpha > 0.02f) {
			int aEdge = Math.round(78.0f * coneAlpha);
			int aCore = Math.round(132.0f * coneAlpha);
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(GLOW_TEX),
				(pose, c) -> {
					emitWedgeQuad(pose, c, len, endW, 0.0f, aCore, aEdge);
					emitWedgeQuad(pose, c, len, 0.0f, endH, aCore, aEdge);
				}
			);
		}

		// 2. Rayon blanc de visée continu + flash horizontal à t=95 ticks
		float aimAlpha = Mth.clamp(age / 4.0f, 0.0f, 1.0f)
			* (1.0f - Mth.clamp((age - BlackKnifeParameters.STAR_PAUSE_TICK) / 22.0f, 0.0f, 1.0f));
		float flashDelta = Math.abs(age - (BlackKnifeParameters.STAR_PAUSE_TICK - 1.0f));
		float flashBoost = flashDelta < 5.0f ? (float) Math.pow(1.0f - flashDelta / 5.0f, 1.6f) : 0.0f;
		float beamK = Mth.clamp(aimAlpha * 0.75f + flashBoost, 0.0f, 1.0f);

		if (beamK > 0.02f) {
			float halfThickness = 0.06f + flashBoost * 0.22f;
			int alpha = Math.round(255.0f * beamK);
			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.eyes(BEAM_TEX),
				(pose, c) -> {
					emitBeamPlane(pose, c, len * 1.15f, halfThickness, 0.0f, alpha);
					emitBeamPlane(pose, c, len * 1.15f, 0.0f, halfThickness, alpha);
				}
			);
		}

		poseStack.popPose();
	}

	private static void emitWedgeQuad(
		PoseStack.Pose pose, VertexConsumer c, float len, float w, float h, int aTip, int aFar
	) {
		v(pose, c, -0.05f, -0.05f, 0.0f, 0.5f, 0.5f, 148, 42, 210, aTip);
		v(pose, c, 0.05f, 0.05f, 0.0f, 0.5f, 0.5f, 148, 42, 210, aTip);
		v(pose, c, w, h, len, 0.5f, 0.1f, 192, 38, 211, aFar);
		v(pose, c, -w, -h, len, 0.5f, 0.9f, 192, 38, 211, aFar);
	}

	private static void emitBeamPlane(
		PoseStack.Pose pose, VertexConsumer c, float len, float halfX, float halfY, int alpha
	) {
		v(pose, c, -halfX, -halfY, 0.0f, 0.0f, 0.5f, 255, 255, 255, alpha);
		v(pose, c, halfX, halfY, 0.0f, 0.0f, 0.5f, 255, 255, 255, alpha);
		v(pose, c, halfX, halfY, len, 1.0f, 0.5f, 255, 255, 255, 0);
		v(pose, c, -halfX, -halfY, len, 1.0f, 0.5f, 255, 255, 255, 0);
	}

	private static void v(
		PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float vv,
		int r, int g, int b, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, vv)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}
}
