package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.SukunaSlashEntity;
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
 * Modèle 3D animé de la coupure de Sukuna :
 * déploiement progressif de la lame d'un bout à l'autre de l'arc (sweepHead -> sweepTail),
 * pincement de l'épaisseur, pointes effilées et rémanence cinétique à 100 blocs/s.
 */
public class SukunaSlashEntityRenderer extends EntityRenderer<SukunaSlashEntity, SukunaSlashRenderState> {
	private static final Identifier SLASH_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_slash.png");
	private static final Identifier SLASH_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_slash_glow.png");
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	public SukunaSlashEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public SukunaSlashRenderState createRenderState() {
		return new SukunaSlashRenderState();
	}

	@Override
	public void extractRenderState(SukunaSlashEntity entity, SukunaSlashRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.slashMode = entity.getSlashMode();
		state.rollAngle = entity.getRollAngle();
		state.baseYaw = entity.getBaseYaw();
		state.basePitch = entity.getBasePitch();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.delayTicks = entity.getDelayTicks();
	}

	@Override
	public void submit(
		SukunaSlashRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float activeAge = state.ageTicks - state.delayTicks;
		if (activeAge < 0.0f) {
			return;
		}

		boolean isProj = state.slashMode == SukunaSlashEntity.MODE_PROJECTILE;
		float maxTicks = isProj ? SukunaSlashEntity.PROJECTILE_LIFE_TICKS : SukunaSlashEntity.CROSS_LIFE_TICKS;
		float life = Mth.clamp(activeAge / maxTicks, 0.0f, 1.0f);

		// Animation de balayage progressif (sweep de la lame le long de sa courbe)
		float sweepDuration = isProj ? 3.5f : 4.2f;
		float sweepHead = Mth.clamp(activeAge / sweepDuration, 0.08f, 1.0f);
		float sweepTail = isProj
			? Mth.clamp((activeAge - 14.0f) / 6.0f, 0.0f, 0.90f)
			: Mth.clamp((activeAge - 5.2f) / 4.8f, 0.0f, 0.92f);
		if (sweepHead <= sweepTail + 0.02f) {
			return;
		}

		int alpha = Math.round(255.0f * (1.0f - life * 0.55f));
		float scaleGrow = 0.85f + sweepHead * 0.22f;
		float halfW = (isProj ? 1.62f : 1.82f) * scaleGrow;
		float thicknessPinch = 1.0f - life * 0.42f;
		float halfH = 0.56f * thicknessPinch;
		float forwardSnap = isProj ? 0.0f : sweepHead * 0.24f;

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY((float) Math.toRadians(-state.baseYaw))
				.rotateX((float) Math.toRadians(state.basePitch))
				.rotateZ(-state.rollAngle)
		);
		poseStack.translate(0.0f, 0.0f, forwardSnap);

		// Sillage blanc derrière la coupure rapide (100 blocs/s)
		if (isProj && activeAge > 0.6f) {
			poseStack.pushPose();
			poseStack.translate(0.0f, 0.0f, -0.58f);
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(SLASH_GLOW_TEXTURE),
				(pose, consumer) -> emitCurvedBlade(
					pose, consumer, halfW * 0.98f, halfH * 0.90f, 0.32f,
					sweepTail, sweepHead, 255, 255, 255, Math.round(alpha * 0.45f)
				)
			);
			poseStack.popPose();
		}

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SLASH_GLOW_TEXTURE),
			(pose, consumer) -> emitCurvedBlade(
				pose, consumer, halfW * 1.12f, halfH * 1.25f, 0.44f,
				sweepTail, sweepHead, 255, 255, 255, Math.round(alpha * 0.78f)
			)
		);
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SLASH_TEXTURE),
			(pose, consumer) -> emitCurvedBlade(
				pose, consumer, halfW, halfH, 0.36f,
				sweepTail, sweepHead, 255, 255, 255, alpha
			)
		);
		poseStack.popPose();
	}

	private static void emitCurvedBlade(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfW,
		float halfH,
		float arcDepth,
		float sweepTail,
		float sweepHead,
		int r, int g, int b, int a
	) {
		int segments = 10;
		for (int i = 0; i < segments; i++) {
			float t0 = i / (float) segments;
			float t1 = (i + 1) / (float) segments;
			float u0 = Mth.lerp(t0, sweepTail, sweepHead);
			float u1 = Mth.lerp(t1, sweepTail, sweepHead);

			float n0 = u0 * 2.0f - 1.0f;
			float n1 = u1 * 2.0f - 1.0f;
			float x0 = n0 * halfW;
			float x1 = n1 * halfW;
			float z0 = (1.0f - n0 * n0) * arcDepth;
			float z1 = (1.0f - n1 * n1) * arcDepth;

			// Pointes effilées aux extrémités du balayage
			float tip0 = (float) Math.pow(Mth.clamp(Mth.sin(t0 * (float) Math.PI), 0.12f, 1.0f), 0.65);
			float tip1 = (float) Math.pow(Mth.clamp(Mth.sin(t1 * (float) Math.PI), 0.12f, 1.0f), 0.65);
			float h0 = halfH * tip0;
			float h1 = halfH * tip1;

			addV(pose, consumer, x0, -h0, z0, u0, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, -h1, z1, u1, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, h1, z1, u1, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, h0, z0, u0, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);

			addV(pose, consumer, x1, -h1, z1, u1, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, -h0, z0, u0, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, h0, z0, u0, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, h1, z1, u1, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
		}
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z, float u, float v,
		float nx, float ny, float nz, int r, int g, int b, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT_LIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
