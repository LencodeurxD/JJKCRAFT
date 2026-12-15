package com.jjkcraft.client.render;

import com.jjkcraft.parameter.BlackKnifeParameters;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Look du Roaring Knight (Deltarune) avec de vrais shaders (voir BlackKnifePipelines) :
 * - le corps est redessine avec le skin du joueur, passe dans un shader qui le rend presque noir
 *   et trace ses contours interieurs (yeux, vetements...) en blanc ;
 * - une copie un peu plus grosse, blanche et repoussee vers l'arriere, forme le contour exterieur.
 */
public class BlackKnifeRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final float SKIN_SIZE = 64.0f;
	/** Couche interne du skin : juste au-dessus du modele de base. */
	private static final float INNER_INFLATE = 0.10f;
	/** Couche externe du skin (chapeau, veste, manches, pantalon) : au-dessus de celle du jeu. */
	private static final float OUTER_INFLATE = 0.15f;

	public BlackKnifeRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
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
		if (!Boolean.TRUE.equals(state.getData(BlackKnifeRender.ACTIVE_KEY))) {
			return;
		}
		Identifier skin = state.getData(BlackKnifeRender.SKIN_KEY);
		if (skin == null) {
			return;
		}
		PlayerModel model = this.getParentModel();
		RenderType body = BlackKnifePipelines.bodyType(skin);
		RenderType hull = BlackKnifePipelines.HULL_TYPE;

		// 1. Contour blanc exterieur (copie un peu plus grosse, blanche, repoussee vers l'arriere)
		float o = BlackKnifeParameters.OUTLINE_THICKNESS_PX;
		box(poseStack, collector, hull, model.head, 1, -4, -8, -4, 8, 8, 8, 0, 0, 0.5f + o);
		box(poseStack, collector, hull, model.body, 1, -4, 0, -2, 8, 12, 4, 0, 0, 0.25f + o);
		box(poseStack, collector, hull, model.rightArm, 1, -3, -2, -2, 4, 12, 4, 0, 0, 0.25f + o);
		box(poseStack, collector, hull, model.leftArm, 1, -1, -2, -2, 4, 12, 4, 0, 0, 0.25f + o);
		box(poseStack, collector, hull, model.rightLeg, 1, -2, 0, -2, 4, 12, 4, 0, 0, 0.25f + o);
		box(poseStack, collector, hull, model.leftLeg, 1, -2, 0, -2, 4, 12, 4, 0, 0, 0.25f + o);

		// 2. Peau (couche interne du skin)
		box(poseStack, collector, body, model.head, 2, -4, -8, -4, 8, 8, 8, 0, 0, INNER_INFLATE);
		box(poseStack, collector, body, model.body, 2, -4, 0, -2, 8, 12, 4, 16, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.rightArm, 2, -3, -2, -2, 4, 12, 4, 40, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.leftArm, 2, -1, -2, -2, 4, 12, 4, 32, 48, INNER_INFLATE);
		box(poseStack, collector, body, model.rightLeg, 2, -2, 0, -2, 4, 12, 4, 0, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.leftLeg, 2, -2, 0, -2, 4, 12, 4, 16, 48, INNER_INFLATE);

		// 3. Vetements (couche externe du skin : chapeau, veste, manches, pantalon)
		box(poseStack, collector, body, model.head, 3, -4, -8, -4, 8, 8, 8, 32, 0, 0.5f + OUTER_INFLATE);
		box(poseStack, collector, body, model.body, 3, -4, 0, -2, 8, 12, 4, 16, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.rightArm, 3, -3, -2, -2, 4, 12, 4, 40, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.leftArm, 3, -1, -2, -2, 4, 12, 4, 48, 48, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.rightLeg, 3, -2, 0, -2, 4, 12, 4, 0, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.leftLeg, 3, -2, 0, -2, 4, 12, 4, 0, 48, 0.25f + OUTER_INFLATE);
	}

	/** Dessine un bloc du modele du joueur (dimensions en pixels de skin). */
	private static void box(
		PoseStack poseStack, SubmitNodeCollector collector, RenderType type, ModelPart part, int order,
		float x, float y, float z, float w, float h, float d,
		float u, float v, float inflate
	) {
		poseStack.pushPose();
		part.translateAndRotate(poseStack);
		collector.order(order).submitCustomGeometry(
			poseStack,
			type,
			(pose, c) -> emitBox(pose, c, x, y, z, w, h, d, u, v, inflate)
		);
		poseStack.popPose();
	}

	private static void emitBox(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z, float w, float h, float d,
		float u, float v, float inflate
	) {
		float px = 1.0f / 16.0f;
		float x0 = (x - inflate) * px;
		float x1 = (x + w + inflate) * px;
		float y0 = (y - inflate) * px;
		float y1 = (y + h + inflate) * px;
		float z0 = (z - inflate) * px;
		float z1 = (z + d + inflate) * px;

		// Avant (z minimal)
		quad(pose, c,
			x0, y0, z0, u + d, v + d,
			x1, y0, z0, u + d + w, v + d,
			x1, y1, z0, u + d + w, v + d + h,
			x0, y1, z0, u + d, v + d + h);
		// Arriere (z maximal)
		quad(pose, c,
			x1, y0, z1, u + d + w + d, v + d,
			x0, y0, z1, u + d + w + d + w, v + d,
			x0, y1, z1, u + d + w + d + w, v + d + h,
			x1, y1, z1, u + d + w + d, v + d + h);
		// Cote droit du personnage (x minimal)
		quad(pose, c,
			x0, y0, z1, u, v + d,
			x0, y0, z0, u + d, v + d,
			x0, y1, z0, u + d, v + d + h,
			x0, y1, z1, u, v + d + h);
		// Cote gauche du personnage (x maximal)
		quad(pose, c,
			x1, y0, z0, u + d + w, v + d,
			x1, y0, z1, u + d + w + d, v + d,
			x1, y1, z1, u + d + w + d, v + d + h,
			x1, y1, z0, u + d + w, v + d + h);
		// Dessus
		quad(pose, c,
			x0, y0, z1, u + d, v,
			x1, y0, z1, u + d + w, v,
			x1, y0, z0, u + d + w, v + d,
			x0, y0, z0, u + d, v + d);
		// Dessous
		quad(pose, c,
			x0, y1, z0, u + d + w, v,
			x1, y1, z0, u + d + w + w, v,
			x1, y1, z1, u + d + w + w, v + d,
			x0, y1, z1, u + d + w, v + d);
	}

	/** Le pipeline desactive le culling : le sens des sommets n'a pas d'importance. */
	private static void quad(
		PoseStack.Pose pose, VertexConsumer c,
		float ax, float ay, float az, float au, float av,
		float bx, float by, float bz, float bu, float bv,
		float cx, float cy, float cz, float cu, float cv,
		float dx, float dy, float dz, float du, float dv
	) {
		vertex(pose, c, ax, ay, az, au, av);
		vertex(pose, c, bx, by, bz, bu, bv);
		vertex(pose, c, cx, cy, cz, cu, cv);
		vertex(pose, c, dx, dy, dz, du, dv);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v) {
		c.addVertex(pose, x, y, z)
			.setUv(u / SKIN_SIZE, v / SKIN_SIZE)
			.setColor(255, 255, 255, 255);
	}
}
