package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Couche de rendu 3D de Ryomen Sukuna (forme Heian) :
 * - Marques maudites progressives sur le visage, le torse et les 4 bras
 * - Deuxieme paire de bras identique aux bras de base Minecraft (blocs 4x12x4 sans doigts)
 *   utilisant directement le skin du joueur (avec repli sur sukuna_heian_fallback).
 */
public class SukunaHeianRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier MARKINGS_TEX = JjkcraftMod.id("textures/entity/sukuna_heian_markings.png");
	private static final Identifier FALLBACK_SKIN_TEX = JjkcraftMod.id("textures/entity/sukuna_heian_fallback.png");
	private static final float PX = 1.0f / 16.0f;

	public SukunaHeianRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		AvatarRenderState state,
		float yRot,
		float xRot
	) {
		if (!(state instanceof AvatarRenderStateDuck duck) || !duck.jjkcraft$isSukuna()) {
			return;
		}
		SukunaAnimationHelper.LayerState layer = SukunaAnimationHelper.getLayerState(duck.jjkcraft$getSukunaEntityId());
		if (layer == null) {
			return;
		}

		PlayerModel model = this.getParentModel();
		Identifier skinTex = duck.jjkcraft$getSukunaSkinTexture();
		if (skinTex == null) {
			skinTex = FALLBACK_SKIN_TEX;
		}

		if (layer.markingAlpha > 0.02f) {
			submitMarkings(poseStack, collector, model, packedLight, layer.markingAlpha);
		}

		if (layer.rightLower.emergence > 0.01f || layer.leftLower.emergence > 0.01f) {
			poseStack.pushPose();
			model.body.translateAndRotate(poseStack);

			if (layer.rightLower.emergence > 0.01f) {
				submitBlockyLowerArm(poseStack, collector, packedLight, skinTex, layer.markingAlpha, layer.rightLower, true);
			}
			if (layer.leftLower.emergence > 0.01f) {
				submitBlockyLowerArm(poseStack, collector, packedLight, skinTex, layer.markingAlpha, layer.leftLower, false);
			}

			poseStack.popPose();
		}
	}

	private static void submitMarkings(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		PlayerModel model,
		int packedLight,
		float markingAlpha
	) {
		int markA = Math.round(235.0f * Mth.clamp(markingAlpha, 0.0f, 1.0f));

		// Visage
		poseStack.pushPose();
		model.head.translateAndRotate(poseStack);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(MARKINGS_TEX),
			(pose, c) -> {
				quad(pose, c,
					-0.252f, -0.502f, -0.254f,
					0.252f, -0.502f, -0.254f,
					0.252f, -0.270f, -0.254f,
					-0.252f, -0.270f, -0.254f,
					0.0f, 0.0f, 0.5f, 0.23f,
					0.0f, 0.0f, -1.0f, packedLight, markA);
			}
		);
		poseStack.popPose();

		// Torse
		poseStack.pushPose();
		model.body.translateAndRotate(poseStack);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(MARKINGS_TEX),
			(pose, c) -> {
				quad(pose, c,
					-0.254f, -0.002f, -0.129f,
					0.254f, -0.002f, -0.129f,
					0.254f, 0.752f, -0.129f,
					-0.254f, 0.752f, -0.129f,
					0.5f, 0.0f, 1.0f, 0.5f,
					0.0f, 0.0f, -1.0f, packedLight, markA);
				quad(pose, c,
					0.254f, -0.002f, 0.129f,
					-0.254f, -0.002f, 0.129f,
					-0.254f, 0.752f, 0.129f,
					0.254f, 0.752f, 0.129f,
					0.5f, 0.0f, 1.0f, 0.5f,
					0.0f, 0.0f, 1.0f, packedLight, markA);
				quad(pose, c,
					-0.254f, 0.12f, 0.129f,
					-0.254f, 0.12f, -0.129f,
					-0.254f, 0.62f, -0.129f,
					-0.254f, 0.62f, 0.129f,
					0.50f, 0.15f, 0.60f, 0.48f,
					-1.0f, 0.0f, 0.0f, packedLight, markA);
				quad(pose, c,
					0.254f, 0.12f, -0.129f,
					0.254f, 0.12f, 0.129f,
					0.254f, 0.62f, 0.129f,
					0.254f, 0.62f, -0.129f,
					0.90f, 0.15f, 1.0f, 0.48f,
					1.0f, 0.0f, 0.0f, packedLight, markA);
			}
		);
		poseStack.popPose();

		submitUpperArmBands(poseStack, collector, model.rightArm, -1.0f * PX, packedLight, markA);
		submitUpperArmBands(poseStack, collector, model.leftArm, +1.0f * PX, packedLight, markA);
	}

	private static void submitUpperArmBands(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		ModelPart armPart,
		float centerX,
		int packedLight,
		int markA
	) {
		poseStack.pushPose();
		armPart.translateAndRotate(poseStack);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(MARKINGS_TEX),
			(pose, c) -> emitTattooSleeveBox(pose, c, centerX, 4.0f * PX, 0.0f, 4.16f * PX, 11.4f * PX, 4.16f * PX, 0.52f, 0.98f, packedLight, markA)
		);
		poseStack.popPose();
	}

	/**
	 * Deuxieme paire de bras identique aux bras de base Minecraft (blocs 4x12x4 sans doigts),
	 * coupee proprement au coude (6px haut + 6px avant-bras/poing) et texturée sur le skin du joueur.
	 */
	private static void submitBlockyLowerArm(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		Identifier skinTex,
		float markingAlpha,
		SukunaAnimationHelper.LowerArmPose arm,
		boolean rightSide
	) {
		float side = rightSide ? -1.0f : 1.0f;
		float emerg = Mth.clamp(arm.emergence, 0.0f, 1.0f);
		int markA = Math.round(235.0f * Mth.clamp(markingAlpha, 0.0f, 1.0f));

		float upperScale = Mth.clamp(emerg / 0.60f, 0.0f, 1.0f);
		float foreScale = Mth.clamp((emerg - 0.25f) / 0.75f, 0.0f, 1.0f);
		float w = 4.0f * PX * Mth.lerp(Mth.clamp(emerg / 0.35f, 0.0f, 1.0f), 0.35f, 1.0f);
		float d = w;

		poseStack.pushPose();
		// Ancree sur le flanc sous l'epaule superieure (4.2 px plus bas)
		poseStack.translate(side * (5.6f * PX), 6.2f * PX, 0.15f * PX);
		applyZYX(poseStack, arm.shX, arm.shY, arm.shZ);

		// Moitie haute du bras (identique a la moitie superieure d'un bras Minecraft 4x12x4)
		float upperH = 6.4f * PX * upperScale;
		if (upperH > 0.008f) {
			float upperCenterY = upperH * 0.5f - 0.8f * PX;
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(skinTex),
				(pose, c) -> emitBaseArmBox(pose, c, 0.0f, upperCenterY, 0.0f, w, upperH, d, rightSide, true, packedLight)
			);
			if (markA > 4) {
				collector.order(1).submitCustomGeometry(
					poseStack,
					RenderTypes.entityTranslucent(MARKINGS_TEX),
					(pose, c) -> emitTattooSleeveBox(pose, c, 0.0f, upperCenterY, 0.0f, w + 0.16f * PX, upperH * 0.94f, d + 0.16f * PX, 0.53f, 0.74f, packedLight, markA)
				);
			}
		}

		// Coude + avant-bras/main bloc Minecraft (aucun doigt)
		poseStack.translate(0.0f, Math.max(0.01f, 5.2f * PX * upperScale), 0.0f);
		applyZYX(poseStack, arm.elX, arm.elY, arm.elZ);

		float foreH = 6.4f * PX * foreScale;
		if (foreH > 0.008f) {
			float foreCenterY = foreH * 0.5f - 0.3f * PX;
			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(skinTex),
				(pose, c) -> emitBaseArmBox(pose, c, 0.0f, foreCenterY, 0.0f, w, foreH, d, rightSide, false, packedLight)
			);
			if (markA > 4) {
				collector.order(1).submitCustomGeometry(
					poseStack,
					RenderTypes.entityTranslucent(MARKINGS_TEX),
					(pose, c) -> emitTattooSleeveBox(pose, c, 0.0f, foreCenterY, 0.0f, w + 0.16f * PX, foreH * 0.88f, d + 0.16f * PX, 0.74f, 0.96f, packedLight, markA)
				);
			}
		}

		poseStack.popPose();
	}

	private static void applyZYX(PoseStack poseStack, float rx, float ry, float rz) {
		poseStack.mulPose(new Matrix4f().rotateZ(rz).rotateY(ry).rotateX(rx));
	}

	/**
	 * Mappe exactement les UVs du bras de base du skin joueur 64x64 (droit ou gauche)
	 * en restant dans la bande centrale opaque pour compatibilite Steve 4px et Alex 3px.
	 */
	private static void emitBaseArmBox(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		float sx, float sy, float sz,
		boolean rightSide,
		boolean upperHalf,
		int light
	) {
		float vStart = upperHalf ? (rightSide ? 20.0f : 52.0f) : (rightSide ? 26.0f : 58.0f);
		float vEnd = upperHalf ? (rightSide ? 26.2f : 58.2f) : (rightSide ? 32.0f : 64.0f);
		float v0 = vStart / 64.0f;
		float v1 = vEnd / 64.0f;

		float uFront0 = (rightSide ? 44.1f : 36.1f) / 64.0f;
		float uFront1 = (rightSide ? 46.9f : 38.9f) / 64.0f;
		float uOuter0 = (rightSide ? 40.1f : 40.1f) / 64.0f;
		float uOuter1 = (rightSide ? 43.8f : 42.9f) / 64.0f;
		float uInner0 = (rightSide ? 48.1f : 32.1f) / 64.0f;
		float uInner1 = (rightSide ? 50.9f : 35.8f) / 64.0f;
		float uBack0 = (rightSide ? 52.1f : 44.1f) / 64.0f;
		float uBack1 = (rightSide ? 54.9f : 46.9f) / 64.0f;

		float uTop0 = (rightSide ? 44.1f : 36.1f) / 64.0f;
		float uTop1 = (rightSide ? 46.9f : 38.9f) / 64.0f;
		float vTop0 = (rightSide ? 16.1f : 48.1f) / 64.0f;
		float vTop1 = (rightSide ? 19.9f : 51.9f) / 64.0f;

		float uBot0 = (rightSide ? 48.1f : 40.1f) / 64.0f;
		float uBot1 = (rightSide ? 50.9f : 42.9f) / 64.0f;
		float vBot0 = (rightSide ? 16.1f : 48.1f) / 64.0f;
		float vBot1 = (rightSide ? 19.9f : 51.9f) / 64.0f;

		emitUvBox(pose, c, cx, cy, cz, sx, sy, sz,
			uFront0, v0, uFront1, v1,
			uBack0, v0, uBack1, v1,
			rightSide ? uOuter0 : uInner0, v0, rightSide ? uOuter1 : uInner1, v1,
			rightSide ? uInner0 : uOuter0, v0, rightSide ? uInner1 : uOuter1, v1,
			upperHalf ? uTop0 : uBot0, upperHalf ? vTop0 : vBot0, upperHalf ? uTop1 : uBot1, upperHalf ? vTop1 : vBot1,
			light, 255);
	}

	private static void emitTattooSleeveBox(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		float sx, float sy, float sz,
		float v0, float v1,
		int light, int alpha
	) {
		float u0 = 0.02f;
		float u1 = 0.48f;
		emitUvBox(pose, c, cx, cy, cz, sx, sy, sz,
			u0, v0, u1, v1,
			u0, v0, u1, v1,
			u0, v0, u1, v1,
			u0, v0, u1, v1,
			u0, v0, u1, v0 + 0.01f,
			light, alpha);
	}

	private static void emitUvBox(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		float sx, float sy, float sz,
		float fu0, float fv0, float fu1, float fv1,
		float bu0, float bv0, float bu1, float bv1,
		float ru0, float rv0, float ru1, float rv1,
		float lu0, float lv0, float lu1, float lv1,
		float cu0, float cv0, float cu1, float cv1,
		int light, int a
	) {
		float x0 = cx - sx * 0.5f, x1 = cx + sx * 0.5f;
		float y0 = cy - sy * 0.5f, y1 = cy + sy * 0.5f;
		float z0 = cz - sz * 0.5f, z1 = cz + sz * 0.5f;

		quad(pose, c, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, cu0, cv0, cu1, cv1, 0, -1, 0, light, a);
		quad(pose, c, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, cu0, cv0, cu1, cv1, 0, 1, 0, light, a);
		quad(pose, c, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, fu0, fv0, fu1, fv1, 0, 0, -1, light, a);
		quad(pose, c, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, bu0, bv0, bu1, bv1, 0, 0, 1, light, a);
		quad(pose, c, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, ru0, rv0, ru1, rv1, -1, 0, 0, light, a);
		quad(pose, c, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, lu0, lv0, lu1, lv1, 1, 0, 0, light, a);
	}

	private static void quad(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float u0, float v0, float u1, float v1,
		float nx, float ny, float nz,
		int light, int a
	) {
		addV(pose, c, x0, y0, z0, u0, v0, nx, ny, nz, light, a);
		addV(pose, c, x1, y1, z1, u1, v0, nx, ny, nz, light, a);
		addV(pose, c, x2, y2, z2, u1, v1, nx, ny, nz, light, a);
		addV(pose, c, x3, y3, z3, u0, v1, nx, ny, nz, light, a);
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z,
		float u, float v,
		float nx, float ny, float nz,
		int light, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(255, 255, 255, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(light)
			.setNormal(pose, nx, ny, nz);
	}
}
