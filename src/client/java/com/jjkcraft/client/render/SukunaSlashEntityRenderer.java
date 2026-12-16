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
 * Modèle 3D animé des coupures de Sukuna :
 * - MODE_CROSS_X : coupure en X proche
 * - MODE_PROJECTILE : Dismantle projeté
 * - MODE_CLEAVE : grille d'entaille cramoisie adaptée à la taille de la cible
 * - MODE_WORLD_CUTTING : lame verticale de 200 m avec faille sombre centrale et double plan lisible sous tous les angles
 */
public class SukunaSlashEntityRenderer extends EntityRenderer<SukunaSlashEntity, SukunaSlashRenderState> {
	private static final Identifier SLASH_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_slash.png");
	private static final Identifier SLASH_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_slash_glow.png");
	private static final Identifier LINE_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_line.png");
	private static final Identifier LINE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/sukuna_line_glow.png");
	private static final Identifier BLACK_KNIFE_LINE_TEXTURE = JjkcraftMod.id("textures/entity/black_knife_line.png");
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	public SukunaSlashEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(SukunaSlashEntity entity) {
		return entity.getSlashMode() != SukunaSlashEntity.MODE_WORLD_CUTTING
			&& entity.getSlashMode() != SukunaSlashEntity.MODE_REALITY_SLASH;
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
		state.slashScale = entity.getSlashScale();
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
		boolean isWorldCut = state.slashMode == SukunaSlashEntity.MODE_WORLD_CUTTING
			|| state.slashMode == SukunaSlashEntity.MODE_REALITY_SLASH;
		boolean isCleave = state.slashMode == SukunaSlashEntity.MODE_CLEAVE;
		boolean isBlackKnifeM1 = state.slashMode == SukunaSlashEntity.MODE_BLACK_KNIFE_M1;
		boolean isM1X = state.slashMode == SukunaSlashEntity.MODE_M1_X || isBlackKnifeM1;
		float maxTicks = isWorldCut
			? SukunaSlashEntity.WORLD_SLASH_LIFE_TICKS
			: (isProj
				? SukunaSlashEntity.PROJECTILE_LIFE_TICKS
				: (isCleave ? SukunaSlashEntity.CLEAVE_LIFE_TICKS : SukunaSlashEntity.CROSS_LIFE_TICKS));
		float life = Mth.clamp(activeAge / maxTicks, 0.0f, 1.0f);

		float sweepDuration = isWorldCut ? 1.6f : (isCleave ? 2.6f : (isProj ? 3.5f : 3.0f));
		float rawHead = Mth.clamp(activeAge / sweepDuration, 0.0f, 1.0f);
		float easedHead = 1.0f - (1.0f - rawHead) * (1.0f - rawHead) * (1.0f - rawHead);
		float sweepHead = Mth.lerp(easedHead, isWorldCut ? 0.28f : (isCleave ? 0.18f : 0.08f), 1.0f);
		float sweepTail = isWorldCut
			? Mth.clamp((activeAge - 15.0f) / 5.0f, 0.0f, 0.88f)
			: (isProj
				? Mth.clamp((activeAge - 14.0f) / 6.0f, 0.0f, 0.90f)
				: (isCleave
					? Mth.clamp((activeAge - 4.4f) / 4.6f, 0.0f, 0.92f)
					: Mth.clamp((activeAge - 5.2f) / 4.8f, 0.0f, 0.92f)));
		if (sweepHead <= sweepTail + 0.02f) {
			return;
		}

		float entityScale = (isCleave || isM1X) ? Mth.clamp(state.slashScale, 0.5f, 3.0f) : 1.0f;
		int alpha = Math.round(255.0f * (1.0f - life * (isWorldCut ? 0.28f : 0.52f)));
		float scaleGrow = (isWorldCut ? 0.90f : 0.85f) + sweepHead * 0.22f;
		float halfW = (isWorldCut ? 8.40f : (isCleave ? 1.48f * entityScale : (isM1X ? 2.40f * entityScale : (isProj ? 2.00f : 2.40f)))) * scaleGrow;
		float thicknessPinch = 1.0f - life * (isWorldCut ? 0.24f : 0.42f);
		float halfH = (isWorldCut ? 1.45f : (isCleave ? 0.44f * Mth.sqrt(entityScale) : (isM1X ? 0.56f * Mth.sqrt(entityScale) : 0.56f))) * thicknessPinch;
		float arcDepth = isWorldCut ? 1.38f : (isCleave || isM1X ? 0.38f * Mth.sqrt(entityScale) : 0.36f);
		float forwardSnap = (isProj || isWorldCut) ? 0.0f : sweepHead * 0.24f;
		int segs = isWorldCut ? 24 : 16;

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY((float) Math.toRadians(-state.baseYaw))
				.rotateX((float) Math.toRadians(state.basePitch))
				.rotateZ(-state.rollAngle)
		);
		poseStack.translate(0.0f, 0.0f, forwardSnap);

		if (isWorldCut) {
			if (activeAge > 0.4f) {
				poseStack.pushPose();
				poseStack.translate(0.0f, 0.0f, -1.65f);
				collector.order(0).submitCustomGeometry(
					poseStack,
					RenderTypes.entityTranslucentEmissive(SLASH_GLOW_TEXTURE),
					(pose, consumer) -> emitCurvedBlade(
						pose, consumer, halfW * 1.02f, halfH * 0.96f, arcDepth * 0.88f,
						sweepTail, sweepHead, segs, 210, 24, 58, Math.round(alpha * 0.42f)
					)
				);
				poseStack.popPose();
			}

			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(SLASH_GLOW_TEXTURE),
				(pose, consumer) -> emitCurvedBlade(
					pose, consumer, halfW * 1.12f, halfH * 1.38f, arcDepth * 1.12f,
					sweepTail, sweepHead, segs, 225, 28, 62, Math.round(alpha * 0.86f)
				)
			);

			collector.order(2).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(SLASH_TEXTURE),
				(pose, consumer) -> {
					emitCurvedBlade(
						pose, consumer, halfW, halfH, arcDepth,
						sweepTail, sweepHead, segs, 255, 255, 255, alpha
					);
					emitPerpendicularFin(
						pose, consumer, halfW * 0.98f, halfH * 0.48f, arcDepth,
						sweepTail, sweepHead, segs, 255, 240, 244, Math.round(alpha * 0.88f)
					);
				}
			);

			collector.order(3).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(SLASH_TEXTURE),
				(pose, consumer) -> {
					emitCurvedBlade(
						pose, consumer, halfW * 0.96f, halfH * 0.34f, arcDepth * 1.02f,
						sweepTail, sweepHead, segs, 6, 3, 10, alpha
					);
					emitPerpendicularFin(
						pose, consumer, halfW * 0.95f, halfH * 0.24f, arcDepth * 1.02f,
						sweepTail, sweepHead, segs, 6, 3, 10, alpha
					);
				}
			);

			poseStack.popPose();
			return;
		}

		if (isCleave) {
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE),
				(pose, consumer) -> emitStraightLine(
					pose, consumer, halfW * 1.06f, halfH * 2.4f,
					sweepTail, sweepHead, segs, 235, 28, 46, Math.round(alpha * 0.70f)
				)
			);

			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(LINE_TEXTURE),
				(pose, consumer) -> emitStraightLine(
					pose, consumer, halfW, halfH,
					sweepTail, sweepHead, segs, 255, 255, 255, alpha
				)
			);

			poseStack.popPose();
			return;
		}

		if (isProj && activeAge > 0.6f) {
			poseStack.pushPose();
			poseStack.translate(0.0f, 0.0f, -0.95f);
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE),
				(pose, consumer) -> emitStraightLine(
					pose, consumer, halfW * 0.98f, halfH * 2.0f,
					sweepTail, sweepHead, segs, 235, 28, 46, Math.round(alpha * 0.35f)
				)
			);
			poseStack.popPose();
		}

		if (isBlackKnifeM1) {
			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE),
				(pose, consumer) -> emitStraightLine(
					pose, consumer, halfW * 1.06f, halfH * 2.4f,
					sweepTail, sweepHead, segs, 255, 255, 255, Math.round(alpha * 0.78f)
				)
			);

			collector.order(2).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(BLACK_KNIFE_LINE_TEXTURE),
				(pose, consumer) -> emitStraightLine(
					pose, consumer, halfW, halfH,
					sweepTail, sweepHead, segs, 255, 255, 255, alpha
				)
			);

			poseStack.popPose();
			return;
		}

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(LINE_GLOW_TEXTURE),
			(pose, consumer) -> emitStraightLine(
				pose, consumer, halfW * 1.06f, halfH * 2.6f,
				sweepTail, sweepHead, segs, 235, 28, 46, Math.round(alpha * 0.78f)
			)
		);

		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(LINE_TEXTURE),
			(pose, consumer) -> emitStraightLine(
				pose, consumer, halfW, halfH,
				sweepTail, sweepHead, segs, 255, 255, 255, alpha
			)
		);

		poseStack.popPose();
	}

	/**
	 * Ligne droite, fine et tranchante (comme les coupures de Sukuna sur les images) :
	 * épaisseur constante, bouts pointus (fin de la ligne ET tête qui avance).
	 * La texture porte déjà les couleurs : cœur blanc, bord noir fin, liséré rouge.
	 */
	private static void emitStraightLine(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfW,
		float halfH,
		float sweepTail,
		float sweepHead,
		int segments,
		int r, int g, int b, int a
	) {
		for (int i = 0; i < segments; i++) {
			float t0 = i / (float) segments;
			float t1 = (i + 1) / (float) segments;
			float u0 = Mth.lerp(t0, sweepTail, sweepHead);
			float u1 = Mth.lerp(t1, sweepTail, sweepHead);
			float x0 = (u0 * 2.0f - 1.0f) * halfW;
			float x1 = (u1 * 2.0f - 1.0f) * halfW;

			float h0 = halfH * linePointProfile(t0, u0);
			float h1 = halfH * linePointProfile(t1, u1);

			addV(pose, consumer, x0, -h0, 0.0f, t0, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, -h1, 0.0f, t1, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, h1, 0.0f, t1, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, h0, 0.0f, t0, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);

			addV(pose, consumer, x1, -h1, 0.0f, t1, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, -h0, 0.0f, t0, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, h0, 0.0f, t0, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, h1, 0.0f, t1, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
		}
	}

	private static float linePointProfile(float t, float u) {
		float local = Mth.clamp(Math.min(t, 1.0f - t) * 6.0f, 0.10f, 1.0f);
		float absolute = Mth.clamp(Math.min(u, 1.0f - u) * 12.0f, 0.10f, 1.0f);
		return Math.min(local, absolute);
	}

	private static void emitCurvedBlade(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfW,
		float halfH,
		float arcDepth,
		float sweepTail,
		float sweepHead,
		int segments,
		int r, int g, int b, int a
	) {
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

	private static void emitPerpendicularFin(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfW,
		float halfDepth,
		float arcDepth,
		float sweepTail,
		float sweepHead,
		int segments,
		int r, int g, int b, int a
	) {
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

			float tip0 = (float) Math.pow(Mth.clamp(Mth.sin(t0 * (float) Math.PI), 0.12f, 1.0f), 0.65);
			float tip1 = (float) Math.pow(Mth.clamp(Mth.sin(t1 * (float) Math.PI), 0.12f, 1.0f), 0.65);
			float d0 = halfDepth * tip0;
			float d1 = halfDepth * tip1;

			addV(pose, consumer, x0, 0.0f, z0 - d0, u0, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, 0.0f, z1 - d1, u1, 1.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, 0.0f, z1 + d1, u1, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, 0.0f, z0 + d0, u0, 0.0f, 0.0f, 1.0f, 0.0f, r, g, b, a);

			addV(pose, consumer, x1, 0.0f, z1 - d1, u1, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, 0.0f, z0 - d0, u0, 1.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x0, 0.0f, z0 + d0, u0, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
			addV(pose, consumer, x1, 0.0f, z1 + d1, u1, 0.0f, 0.0f, -1.0f, 0.0f, r, g, b, a);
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
