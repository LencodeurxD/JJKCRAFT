package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Couche de rendu cosmétique des ailes d'Eagle issues d'AileTemp :
 * - Attachée au torse (model.body), ne remplace jamais le plastron.
 * - Suit fidèlement les 3 articulations (épaule, coude, poignet) et les éventails de rémiges.
 * - Prend en charge les animations de repos, marche, vol stationnaire, avant, arrière et latérales.
 */
public class EagleWingsRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WINGS_TEX = JjkcraftMod.id("textures/entity/red_feathered_wings.png");
	private static final float PX = EagleWingMeshData.PX;

	public EagleWingsRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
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
		if (!(state instanceof AvatarRenderStateDuck duck) || !duck.jjkcraft$isEagle()) {
			return;
		}

		EagleWingKinematics.DualWingPose dualPose = EagleWingKinematics.evaluateForEntity(
			duck.jjkcraft$getEagleEntityId(),
			duck.jjkcraft$getEagleAgeTicks(),
			duck.jjkcraft$getEagleMoveSpeed(),
			duck.jjkcraft$isEagleFlying(),
			duck.jjkcraft$getEagleForward(),
			duck.jjkcraft$getEagleStrafe(),
			duck.jjkcraft$getEagleActionMode()
		);

		PlayerModel model = this.getParentModel();
		poseStack.pushPose();
		model.body.translateAndRotate(poseStack);

		// Ancrage sur le haut du dos (+Z en espace PlayerModel), dégagé du plastron
		poseStack.translate(0.0f, 0.16f, 0.155f);
		// Conversion exacte vers le repère Three.js d'AileTemp (+X gauche, +Y haut, +Z avant)
		poseStack.mulPose(new Matrix4f().rotateX((float) Math.PI));

		// Harnais dorsal reliant les deux ailes
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.03f, 0.02f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitQuads(pose, consumer, EagleWingMeshData.HARNESS, packedLight, 1.0f, 1.0f, 1.0f)
		);
		poseStack.popPose();

		// Aile gauche (+1) et aile droite (-1)
		submitSingleWing(poseStack, collector, packedLight, +1.0f, dualPose.left());
		submitSingleWing(poseStack, collector, packedLight, -1.0f, dualPose.right());

		poseStack.popPose();
	}

	private static void submitSingleWing(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		float side,
		EagleWingKinematics.SingleWingPose poseData
	) {
		float fan = Mth.clamp(poseData.featherFan(), 0.0f, 1.0f);

		// 1. Pivot Épaule
		poseStack.pushPose();
		poseStack.translate(side * 0.09f, 0.04f, -0.02f);
		applyZYX(poseStack, poseData.shoulder().rx(), side * poseData.shoulder().ry(), side * poseData.shoulder().rz());

		// Os interne épaule (8 x 2.5 x 2)
		poseStack.pushPose();
		poseStack.translate(side * (4.0f * PX), 0.02f, 0.0f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitOpaqueBox(pose, consumer, 8.0f, 2.5f, 2.0f, 0, 6, 7, 4, packedLight)
		);
		poseStack.popPose();

		// Lame de plumes interne (17x10)
		poseStack.pushPose();
		poseStack.translate(side * (-0.5f * PX), 0.03f, -0.015f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitQuads(pose, consumer, EagleWingMeshData.INNER_BLADE, packedLight, side, 1.0f, 1.0f)
		);
		poseStack.popPose();

		// 2. Pivot Coude
		poseStack.pushPose();
		poseStack.translate(side * (8.0f * PX), 0.01f, 0.0f);
		applyZYX(poseStack, poseData.elbow().rx(), side * poseData.elbow().ry(), side * poseData.elbow().rz());

		// Os supérieur du coude (10 x 2 x 2)
		poseStack.pushPose();
		poseStack.translate(side * (5.0f * PX), 0.02f, 0.0f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitOpaqueBox(pose, consumer, 10.0f, 2.0f, 2.0f, 39, 8, 18, 2, packedLight)
		);
		poseStack.popPose();

		// Rideau de plumes médian (13x20) avec éventail articulé
		poseStack.pushPose();
		poseStack.translate(side * (-0.5f * PX), 0.01f, -0.02f);
		applyZYX(
			poseStack,
			poseData.tipCurl() * 0.2f,
			side * Mth.lerp(fan, 0.03f, 0.0f),
			side * Mth.lerp(fan, 0.54f, -0.02f)
		);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitQuads(pose, consumer, EagleWingMeshData.MID_CURTAIN, packedLight, side, 1.0f, 1.0f)
		);
		poseStack.popPose();

		// 3. Pivot Poignet
		poseStack.pushPose();
		poseStack.translate(side * (10.0f * PX), -0.01f, 0.0f);
		applyZYX(poseStack, poseData.wrist().rx(), side * poseData.wrist().ry(), side * poseData.wrist().rz());

		// Renfort vertical au poignet (4x14)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.02f, 0.012f);
		poseStack.mulPose(new Matrix4f().rotateZ(side * 0.25f));
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitQuads(pose, consumer, EagleWingMeshData.STRUT_VERT, packedLight, side * 0.85f, 0.75f, 1.0f)
		);
		poseStack.popPose();

		// Éventail extérieur de rémiges primaires (16x14)
		poseStack.pushPose();
		poseStack.translate(side * (-1.5f * PX), 0.02f, -0.01f);
		applyZYX(
			poseStack,
			poseData.tipCurl() * 0.2f,
			side * Mth.lerp(fan, 0.04f, -0.02f),
			side * Mth.lerp(fan, -0.32f, 0.08f)
		);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WINGS_TEX),
			(pose, consumer) -> EagleWingMeshData.emitQuads(pose, consumer, EagleWingMeshData.OUTER_FAN, packedLight, side * 1.15f, 1.15f, 1.0f)
		);
		poseStack.popPose();

		poseStack.popPose(); // fin poignet
		poseStack.popPose(); // fin coude
		poseStack.popPose(); // fin épaule
	}

	private static void applyZYX(PoseStack poseStack, float rx, float ry, float rz) {
		if (rx != 0.0f || ry != 0.0f || rz != 0.0f) {
			poseStack.mulPose(new Matrix4f().rotateZ(rz).rotateY(ry).rotateX(rx));
		}
	}
}
