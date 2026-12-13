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
 * Rendu multi-couches des orbes (Bleu, Rouge, Pourpre), faisceaux d'attraction et rémanences spatiales
 * (compatible 1ère personne FirstPersonHandsAndItemsRenderer et 3ème personne RenderLayer).
 */
public final class HandOrbRenderer {
	public enum OrbColor {
		BLUE,
		RED,
		PURPLE
	}

	private static final Identifier BLUE_ORB_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb.png");
	private static final Identifier BLUE_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_electric.png");
	private static final Identifier BLUE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_glow.png");

	private static final Identifier RED_ORB_TEXTURE = JjkcraftMod.id("textures/entity/red_orb.png");
	private static final Identifier RED_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_electric.png");
	private static final Identifier RED_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_glow.png");

	private static final Identifier PURPLE_ORB_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb.png");
	private static final Identifier PURPLE_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb_electric.png");
	private static final Identifier PURPLE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb_glow.png");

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
		submitOrb(poseStack, collector, redMode ? OrbColor.RED : OrbColor.BLUE, ageTicks, blend, baseScale);
	}

	public static void submitOrb(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		OrbColor color,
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

		Identifier orbTex = switch (color) {
			case RED -> RED_ORB_TEXTURE;
			case PURPLE -> PURPLE_ORB_TEXTURE;
			default -> BLUE_ORB_TEXTURE;
		};
		Identifier elecTex = switch (color) {
			case RED -> RED_ELECTRIC_TEXTURE;
			case PURPLE -> PURPLE_ELECTRIC_TEXTURE;
			default -> BLUE_ELECTRIC_TEXTURE;
		};
		Identifier glowTex = switch (color) {
			case RED -> RED_GLOW_TEXTURE;
			case PURPLE -> PURPLE_GLOW_TEXTURE;
			default -> BLUE_GLOW_TEXTURE;
		};

		boolean fastSpin = color != OrbColor.BLUE;
		float pulse = 0.94f + 0.09f * Mth.sin(ageTicks * (fastSpin ? 0.55f : 0.34f));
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

		// Coeur principal
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(orbTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.32f * pulse, 0.0f, v0, v1, 255, 255, 255, alphaFull)
		);

		// Éclairs frontaux rotatifs
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, 0.02f);
		poseStack.mulPose(new Matrix4f().rotateZ(ageSeconds * (color == OrbColor.RED ? 9.0f : (color == OrbColor.PURPLE ? -7.2f : -4.5f))));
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
				.rotateY(ageSeconds * (fastSpin ? 4.8f : -3.1f))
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
				.rotateX(ageSeconds * (fastSpin ? -3.8f : 2.6f))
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

	/**
	 * Faisceau gravitationnel bleu reliant la paume de Gojo à la cible lors de Blue: Grasp.
	 */
	public static void submitTetherBeam(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		float sx, float sy, float sz,
		float tx, float ty, float tz,
		float ageTicks,
		float alphaNorm
	) {
		if (alphaNorm <= 0.04f) {
			return;
		}
		float dx = tx - sx;
		float dy = ty - sy;
		float dz = tz - sz;
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 0.08f) {
			return;
		}
		float ndx = dx / len, ndy = dy / len, ndz = dz / len;
		float rawRx = Math.abs(ndy) < 0.9f ? -ndz : 0.0f;
		float rawRy = Math.abs(ndy) < 0.9f ? 0.0f : 1.0f;
		float rawRz = Math.abs(ndy) < 0.9f ? ndx : 0.0f;
		float rLen = Mth.sqrt(rawRx * rawRx + rawRy * rawRy + rawRz * rawRz);
		final float rx = rLen < 1e-4f ? 1.0f : rawRx / rLen;
		final float ry = rLen < 1e-4f ? 0.0f : rawRy / rLen;
		final float rz = rLen < 1e-4f ? 0.0f : rawRz / rLen;
		final float ux = ndy * rz - ndz * ry;
		final float uy = ndz * rx - ndx * rz;
		final float uz = ndx * ry - ndy * rx;

		float ageSec = ageTicks / 20.0f;
		int frame = Math.floorMod((int) Math.floor(ageSec * 12.0f), FRAME_COUNT);
		final float v0 = frame / (float) FRAME_COUNT;
		final float v1 = (frame + 1) / (float) FRAME_COUNT;
		final int a = Math.max(12, Math.min(245, Math.round(230.0f * alphaNorm)));
		final float halfW = 0.075f + 0.025f * Mth.sin(ageTicks * 0.9f);
		final float rwx = rx * halfW;
		final float rwy = ry * halfW;
		final float rwz = rz * halfW;
		final float uwx = ux * halfW;
		final float uwy = uy * halfW;
		final float uwz = uz * halfW;

		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLUE_ELECTRIC_TEXTURE), (pose, consumer) -> {
			emitBeamRibbon(pose, consumer, sx, sy, sz, tx, ty, tz, rwx, rwy, rwz, v0, v1, 140, 225, 255, a);
			emitBeamRibbon(pose, consumer, sx, sy, sz, tx, ty, tz, uwx, uwy, uwz, v0, v1, 200, 242, 255, a);
		});
	}

	/**
	 * Traînée d'images rémanentes cyan/blanches pour Infinity: Flash (sans altérer l'apparence du joueur).
	 */
	public static void submitAfterimageGhost(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		float ox, float oy, float oz,
		float ageTicks,
		float alphaNorm
	) {
		float dist = Mth.sqrt(ox * ox + oy * oy + oz * oz);
		if (alphaNorm <= 0.03f || dist < 0.15f) {
			return;
		}
		int ghosts = 3;
		for (int i = 0; i < ghosts; i++) {
			float frac = (i + 1) / (float) ghosts;
			float gx = ox * frac;
			float gy = oy * frac + 0.72f;
			float gz = oz * frac;
			float fade = alphaNorm * (1.0f - frac * 0.45f);
			int a = Math.max(10, Math.min(185, Math.round(165.0f * fade)));

			poseStack.pushPose();
			poseStack.translate(gx, gy, gz);
			poseStack.scale(0.55f, 1.35f, 0.55f);
			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLUE_GLOW_TEXTURE), (pose, consumer) -> {
				renderDoubleQuad(pose, consumer, 0.65f, 0.0f, 0.0f, 1.0f, 175, 238, 255, a);
			});
			poseStack.popPose();
		}
	}

	private static void emitBeamRibbon(
		PoseStack.Pose pose,
		VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float wx, float wy, float wz,
		float v0, float v1,
		int r, int g, int b, int a
	) {
		addVertex(pose, c, x0 - wx, y0 - wy, z0 - wz, 0.0f, v1, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x1 - wx, y1 - wy, z1 - wz, 1.0f, v1, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x1 + wx, y1 + wy, z1 + wz, 1.0f, v0, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x0 + wx, y0 + wy, z0 + wz, 0.0f, v0, 0.0f, 1.0f, 0.0f, r, g, b, a);

		addVertex(pose, c, x0 + wx, y0 + wy, z0 + wz, 0.0f, v0, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x1 + wx, y1 + wy, z1 + wz, 1.0f, v0, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x1 - wx, y1 - wy, z1 - wz, 1.0f, v1, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, c, x0 - wx, y0 - wy, z0 - wz, 0.0f, v1, 0.0f, -1.0f, 0.0f, r, g, b, a);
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
