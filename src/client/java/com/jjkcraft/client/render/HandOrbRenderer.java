package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Rendu multi-couches de l'orbe bleue ou rouge tenue entre les mains du joueur
 * (compatible passe 1ère personne FirstPersonHandsAndItemsRenderer et 3ème personne RenderLayer).
 */
public final class HandOrbRenderer {
	private static final Identifier BLUE_ORB_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb.png");
	private static final Identifier BLUE_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_electric.png");
	private static final Identifier BLUE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_glow.png");

	private static final Identifier RED_ORB_TEXTURE = JjkcraftMod.id("textures/entity/red_orb.png");
	private static final Identifier RED_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_electric.png");
	private static final Identifier RED_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_glow.png");

	private static final int FRAME_COUNT = 5;
	private static final float ANIMATION_FPS = 10.0f;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	private HandOrbRenderer() {
	}

	public static void submitHandOrb(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		boolean redMode,
		float ageTicks,
		float blend,
		float baseScale
	) {
		if (blend <= 0.02f) {
			return;
		}

		float ageSeconds = ageTicks / 20.0f;
		int frame = Math.floorMod((int) Math.floor(ageSeconds * ANIMATION_FPS), FRAME_COUNT);
		float v0 = frame / (float) FRAME_COUNT;
		float v1 = (frame + 1) / (float) FRAME_COUNT;

		int altFrame = (frame + 2) % FRAME_COUNT;
		float altV0 = altFrame / (float) FRAME_COUNT;
		float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

		Identifier orbTex = redMode ? RED_ORB_TEXTURE : BLUE_ORB_TEXTURE;
		Identifier elecTex = redMode ? RED_ELECTRIC_TEXTURE : BLUE_ELECTRIC_TEXTURE;
		Identifier glowTex = redMode ? RED_GLOW_TEXTURE : BLUE_GLOW_TEXTURE;

		float pulse = 0.94f + 0.09f * Mth.sin(ageTicks * (redMode ? 0.55f : 0.34f));
		float scale = baseScale * Mth.clamp(blend, 0.0f, 1.0f);
		int alphaFull = Math.max(12, Math.min(255, (int) (255 * blend)));
		int alphaGlow = Math.max(8, Math.min(255, (int) (210 * blend)));

		poseStack.pushPose();
		poseStack.scale(scale, scale, scale);

		// Halo externe lumineux
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.04f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(glowTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.88f * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, alphaGlow)
		);
		poseStack.popPose();

		// Halo interne intense
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.02f);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(glowTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.48f * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, alphaFull)
		);
		poseStack.popPose();

		// Coeur principal de l'orbe (RenderTypes.entityTranslucent garanti en 1ère personne)
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(orbTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.32f * pulse, 0.0f, v0, v1, 255, 255, 255, alphaFull)
		);

		// Éclairs frontaux rotatifs
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, 0.02f);
		poseStack.mulPose(new Matrix4f().rotateZ(ageSeconds * (redMode ? 9.0f : -4.5f)));
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(elecTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.56f, 0.004f, v0, v1, 255, 255, 255, alphaFull)
		);
		poseStack.popPose();

		// Anneau orbital 3D incliné
		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * (redMode ? 4.8f : -3.1f))
				.rotateX((float) Math.toRadians(58.0))
				.rotateZ((float) Math.toRadians(24.0))
		);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(elecTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.60f, 0.0f, altV0, altV1, 235, 245, 255, alphaFull)
		);
		poseStack.popPose();

		// Second anneau croisé
		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateX(ageSeconds * (redMode ? -3.8f : 2.6f))
				.rotateY((float) Math.toRadians(45.0))
		);
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(elecTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.52f, 0.0f, v0, v1, 225, 240, 255, alphaFull)
		);
		poseStack.popPose();

		poseStack.popPose();
	}

	private static void renderDoubleQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float h,
		float z,
		float v0,
		float v1,
		int r,
		int g,
		int b,
		int a
	) {
		addVertex(pose, consumer, -h, -h, z, 0.0f, v1, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, h, -h, z, 1.0f, v1, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, h, h, z, 1.0f, v0, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, -h, h, z, 0.0f, v0, 0.0f, 0.0f, 1.0f, r, g, b, a);

		addVertex(pose, consumer, h, -h, -z, 1.0f, v1, 0.0f, 0.0f, -1.0f, r, g, b, a);
		addVertex(pose, consumer, -h, -h, -z, 0.0f, v1, 0.0f, 0.0f, -1.0f, r, g, b, a);
		addVertex(pose, consumer, -h, h, -z, 0.0f, v0, 0.0f, 0.0f, -1.0f, r, g, b, a);
		addVertex(pose, consumer, h, h, -z, 1.0f, v0, 0.0f, 0.0f, -1.0f, r, g, b, a);
	}

	private static void addVertex(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x, float y, float z,
		float u, float v,
		float nx, float ny, float nz,
		int r, int g, int b, int a
	) {
		consumer.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT_LIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
