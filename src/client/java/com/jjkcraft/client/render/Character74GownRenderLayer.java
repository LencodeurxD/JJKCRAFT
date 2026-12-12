package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.cloth.Gown74ClothSimulation;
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

/**
 * Couche de rendu complete pour le personnage Anime "74" :
 * - Couronne d'os a cornes + voile de cheveux (tete)
 * - Corset obsidienne lace + col en dentelle + tournure doree (torse)
 * - Manches en gaze ivoire dechiree + calice en fer noir et or (bras)
 * - Mega-robe a 3 volants, pans fendus et 6 rubans simules en Verlet
 *   avec un vent constant du Nord au Sud (+Z monde) de 38%.
 */
public class Character74GownRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier BODICE_TEX = JjkcraftMod.id("textures/entity/gown74_bodice.png");
	private static final Identifier TRAIN_TEX = JjkcraftMod.id("textures/entity/gown74_train.png");
	private static final Identifier RUFFLE_TEX = JjkcraftMod.id("textures/entity/gown74_ruffle.png");

	public Character74GownRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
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
		if (!(state instanceof AvatarRenderStateDuck duck) || !duck.jjkcraft$isCharacter74()) {
			return;
		}

		PlayerModel model = this.getParentModel();
		Gown74ClothSimulation.EntityDressInstance dress = Gown74ClothSimulation.stepAndGet(
			duck.jjkcraft$getEntityId74(),
			duck.jjkcraft$getBodyYawDeg74(),
			duck.jjkcraft$getAgeTicks74(),
			duck.jjkcraft$getMoveSpeed74()
		);

		// 1. Tete : Couronne d'os a cornes + cheveux voile pale
		poseStack.pushPose();
		model.head.translateAndRotate(poseStack);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(BODICE_TEX),
			(pose, consumer) -> emitHeadPieces(pose, consumer, packedLight)
		);
		poseStack.popPose();

		// 2. Torse : Corset obsidienne lace, col en dentelle et tournure doree
		poseStack.pushPose();
		model.body.translateAndRotate(poseStack);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(BODICE_TEX),
			(pose, consumer) -> emitBodicePieces(pose, consumer, packedLight)
		);
		poseStack.popPose();

		// 3. Bras droit : manche dechiree + calice gothique en fer noir et or
		poseStack.pushPose();
		model.rightArm.translateAndRotate(poseStack);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(BODICE_TEX),
			(pose, consumer) -> {
				emitSleevePieces(pose, consumer, packedLight, -0.0625f);
				emitChalice(pose, consumer, packedLight);
			}
		);
		poseStack.popPose();

		// 4. Bras gauche : manche dechiree en gaze ivoire
		poseStack.pushPose();
		model.leftArm.translateAndRotate(poseStack);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(BODICE_TEX),
			(pose, consumer) -> emitSleevePieces(pose, consumer, packedLight, +0.0625f)
		);
		poseStack.popPose();

		// 5. Jupe fluide, grande traine, panneaux avant, rubans et 3 etages de volants
		ModelPart body = model.body;
		poseStack.pushPose();
		poseStack.translate(body.x / 16.0f, body.y / 16.0f, body.z / 16.0f);

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(TRAIN_TEX),
			(pose, consumer) -> {
				emitClothMesh(pose, consumer, dress.mainTrain, packedLight, 255, 255, 255, 255);
				emitClothMesh(pose, consumer, dress.frontLeft, packedLight, 250, 246, 240, 255);
				emitClothMesh(pose, consumer, dress.frontRight, packedLight, 250, 246, 240, 255);
				for (int i = 0; i < dress.ribbons.length; i++) {
					emitClothMesh(pose, consumer, dress.ribbons[i], packedLight, 242, 236, 230, 235);
				}
			}
		);

		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(RUFFLE_TEX),
			(pose, consumer) -> {
				for (Gown74ClothSimulation.ClothMesh ruffle : dress.ruffles) {
					emitClothMesh(pose, consumer, ruffle, packedLight, 255, 255, 255, 250);
				}
			}
		);

		poseStack.popPose();
	}

	private static void emitHeadPieces(PoseStack.Pose pose, VertexConsumer c, int light) {
		// Bandeau de couronne d'os (quadrant BL: u 0..0.5, v 0.5..1)
		emitAtlasBox(pose, c, 0.0f, -0.45f, 0.0f, 0.54f, 0.07f, 0.54f, 0.02f, 0.52f, 0.48f, 0.96f, light, 255);
		// Pointe frontale gothique
		emitAtlasBox(pose, c, 0.0f, -0.54f, -0.26f, 0.09f, 0.14f, 0.06f, 0.05f, 0.55f, 0.45f, 0.95f, light, 255);
		// Cornes symetriques evasees vers l'arriere et le haut
		for (int side = -1; side <= 1; side += 2) {
			emitAtlasBox(pose, c, side * 0.27f, -0.51f, -0.05f, 0.11f, 0.07f, 0.13f, 0.05f, 0.55f, 0.45f, 0.90f, light, 255);
			emitAtlasBox(pose, c, side * 0.35f, -0.57f, +0.07f, 0.09f, 0.06f, 0.16f, 0.05f, 0.55f, 0.45f, 0.90f, light, 255);
			emitAtlasBox(pose, c, side * 0.41f, -0.63f, +0.20f, 0.06f, 0.05f, 0.15f, 0.05f, 0.55f, 0.45f, 0.90f, light, 255);
		}
		// Cheveux pale et voile arriere (quadrant TR: u 0.5..1, v 0..0.5)
		emitAtlasBox(pose, c, 0.0f, -0.10f, +0.27f, 0.56f, 0.72f, 0.07f, 0.52f, 0.02f, 0.98f, 0.48f, light, 245);
		emitAtlasBox(pose, c, -0.27f, -0.14f, +0.02f, 0.06f, 0.62f, 0.46f, 0.52f, 0.02f, 0.98f, 0.48f, light, 240);
		emitAtlasBox(pose, c, +0.27f, -0.14f, +0.02f, 0.06f, 0.62f, 0.46f, 0.52f, 0.02f, 0.98f, 0.48f, light, 240);
		// Meches arriere flottantes
		emitAtlasBox(pose, c, -0.14f, +0.26f, +0.29f, 0.16f, 0.24f, 0.05f, 0.52f, 0.02f, 0.98f, 0.48f, light, 225);
		emitAtlasBox(pose, c, +0.14f, +0.28f, +0.29f, 0.16f, 0.24f, 0.05f, 0.52f, 0.02f, 0.98f, 0.48f, light, 225);
	}

	private static void emitBodicePieces(PoseStack.Pose pose, VertexConsumer c, int light) {
		// Corset obsidienne lace (quadrant TL: u 0..0.5, v 0..0.5)
		emitAtlasBox(pose, c, 0.0f, 0.43f, 0.0f, 0.54f, 0.65f, 0.29f, 0.02f, 0.02f, 0.48f, 0.48f, light, 255);
		// Collerette en dentelle ivoire sur les epaules (quadrant BL)
		emitAtlasBox(pose, c, 0.0f, 0.07f, 0.0f, 0.66f, 0.15f, 0.34f, 0.02f, 0.52f, 0.48f, 0.98f, light, 250);
		// Ceinture et boucle doree
		emitAtlasBox(pose, c, 0.0f, 0.72f, 0.0f, 0.58f, 0.09f, 0.33f, 0.02f, 0.88f, 0.48f, 0.98f, light, 255);
		// Tournure / coussin de hanche arriere ancrant la mega-robe
		emitAtlasBox(pose, c, 0.0f, 0.77f, 0.21f, 0.64f, 0.20f, 0.24f, 0.02f, 0.52f, 0.48f, 0.94f, light, 255);
		// Panneaux lateraux de hanches (panniers)
		emitAtlasBox(pose, c, -0.34f, 0.79f, 0.07f, 0.14f, 0.24f, 0.34f, 0.02f, 0.52f, 0.48f, 0.94f, light, 250);
		emitAtlasBox(pose, c, +0.34f, 0.79f, 0.07f, 0.14f, 0.24f, 0.34f, 0.02f, 0.52f, 0.48f, 0.94f, light, 250);
	}

	private static void emitSleevePieces(PoseStack.Pose pose, VertexConsumer c, int light, float xCenter) {
		// Manche haute ajustee sombre + poignet en gaze ivoire dechiree (quadrant TR)
		emitAtlasBox(pose, c, xCenter, 0.08f, 0.0f, 0.27f, 0.24f, 0.27f, 0.02f, 0.02f, 0.48f, 0.48f, light, 255);
		emitAtlasBox(pose, c, xCenter, 0.34f, 0.0f, 0.29f, 0.28f, 0.29f, 0.52f, 0.02f, 0.98f, 0.48f, light, 245);
		// Lambeaux tombants au poignet
		emitAtlasBox(pose, c, xCenter, 0.52f, 0.08f, 0.24f, 0.20f, 0.14f, 0.52f, 0.02f, 0.98f, 0.48f, light, 225);
	}

	private static void emitChalice(PoseStack.Pose pose, VertexConsumer c, int light) {
		// Calice gothique sombre tenu dans la main droite (quadrant BR: u 0.5..1, v 0.5..1)
		float cx = -0.07f;
		float cy = 0.62f;
		float cz = -0.17f;
		// Coupe principale
		emitAtlasBox(pose, c, cx, cy - 0.04f, cz, 0.16f, 0.14f, 0.16f, 0.52f, 0.62f, 0.98f, 0.90f, light, 255);
		// Bordure doree superieure
		emitAtlasBox(pose, c, cx, cy - 0.11f, cz, 0.18f, 0.04f, 0.18f, 0.52f, 0.52f, 0.98f, 0.60f, light, 255);
		// Tige et pied du calice
		emitAtlasBox(pose, c, cx, cy + 0.06f, cz, 0.06f, 0.10f, 0.06f, 0.52f, 0.64f, 0.98f, 0.88f, light, 255);
		emitAtlasBox(pose, c, cx, cy + 0.12f, cz, 0.13f, 0.04f, 0.13f, 0.52f, 0.88f, 0.98f, 0.98f, light, 255);
	}

	private static void emitClothMesh(
		PoseStack.Pose pose,
		VertexConsumer c,
		Gown74ClothSimulation.ClothMesh mesh,
		int light,
		int r,
		int g,
		int b,
		int a
	) {
		int cols = mesh.cols;
		int rows = mesh.rows;
		float[] pos = mesh.pos;
		float[] nrm = mesh.normals;
		float denomC = Math.max(1.0f, cols - 1.0f);
		float denomR = Math.max(1.0f, rows - 1.0f);

		for (int row = 0; row < rows - 1; row++) {
			float v0 = row / denomR;
			float v1 = (row + 1) / denomR;
			for (int col = 0; col < cols - 1; col++) {
				float u0 = col / denomC;
				float u1 = (col + 1) / denomC;

				int i00 = (row * cols + col) * 3;
				int i10 = (row * cols + col + 1) * 3;
				int i01 = ((row + 1) * cols + col) * 3;
				int i11 = ((row + 1) * cols + col + 1) * 3;

				// Face avant
				addV(pose, c, pos[i00], pos[i00 + 1], pos[i00 + 2], u0, v0, nrm[i00], nrm[i00 + 1], nrm[i00 + 2], light, r, g, b, a);
				addV(pose, c, pos[i10], pos[i10 + 1], pos[i10 + 2], u1, v0, nrm[i10], nrm[i10 + 1], nrm[i10 + 2], light, r, g, b, a);
				addV(pose, c, pos[i11], pos[i11 + 1], pos[i11 + 2], u1, v1, nrm[i11], nrm[i11 + 1], nrm[i11 + 2], light, r, g, b, a);
				addV(pose, c, pos[i01], pos[i01 + 1], pos[i01 + 2], u0, v1, nrm[i01], nrm[i01 + 1], nrm[i01 + 2], light, r, g, b, a);

				// Face arriere (double-sided)
				int br = Math.max(0, r - 12);
				int bg = Math.max(0, g - 12);
				int bb = Math.max(0, b - 8);
				addV(pose, c, pos[i10], pos[i10 + 1], pos[i10 + 2], u1, v0, -nrm[i10], -nrm[i10 + 1], -nrm[i10 + 2], light, br, bg, bb, a);
				addV(pose, c, pos[i00], pos[i00 + 1], pos[i00 + 2], u0, v0, -nrm[i00], -nrm[i00 + 1], -nrm[i00 + 2], light, br, bg, bb, a);
				addV(pose, c, pos[i01], pos[i01 + 1], pos[i01 + 2], u0, v1, -nrm[i01], -nrm[i01 + 1], -nrm[i01 + 2], light, br, bg, bb, a);
				addV(pose, c, pos[i11], pos[i11 + 1], pos[i11 + 2], u1, v1, -nrm[i11], -nrm[i11 + 1], -nrm[i11 + 2], light, br, bg, bb, a);
			}
		}
	}

	private static void emitAtlasBox(
		PoseStack.Pose pose,
		VertexConsumer c,
		float cx, float cy, float cz,
		float sx, float sy, float sz,
		float u0, float v0, float u1, float v1,
		int light,
		int a
	) {
		float x0 = cx - sx * 0.5f, x1 = cx + sx * 0.5f;
		float y0 = cy - sy * 0.5f, y1 = cy + sy * 0.5f;
		float z0 = cz - sz * 0.5f, z1 = cz + sz * 0.5f;

		// Top (-Y in PlayerModel space) & Bottom (+Y)
		quad(pose, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, -1, 0, light, 255, 255, 255, a);
		quad(pose, c, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, 0, 1, 0, light, 225, 222, 228, a);
		// Back (+Z) & Front (-Z)
		quad(pose, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 0, 1, light, 245, 242, 245, a);
		quad(pose, c, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v0, u1, v1, 0, 0, -1, light, 255, 255, 255, a);
		// Right (-X) & Left (+X)
		quad(pose, c, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, u0, v0, u1, v1, 1, 0, 0, light, 238, 235, 240, a);
		quad(pose, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, u0, v0, u1, v1, -1, 0, 0, light, 238, 235, 240, a);
	}

	private static void quad(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float u0, float v0, float u1, float v1,
		float nx, float ny, float nz,
		int light, int r, int g, int b, int a
	) {
		addV(pose, c, x0, y0, z0, u0, v0, nx, ny, nz, light, r, g, b, a);
		addV(pose, c, x1, y1, z1, u1, v0, nx, ny, nz, light, r, g, b, a);
		addV(pose, c, x2, y2, z2, u1, v1, nx, ny, nz, light, r, g, b, a);
		addV(pose, c, x3, y3, z3, u0, v1, nx, ny, nz, light, r, g, b, a);
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z,
		float u, float v,
		float nx, float ny, float nz,
		int light, int r, int g, int b, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(light)
			.setNormal(pose, nx, ny, nz);
	}
}
