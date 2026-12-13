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
	private static final Identifier BLUE_DUST_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_dust.png");

	private static final Identifier RED_ORB_TEXTURE = JjkcraftMod.id("textures/entity/red_orb.png");
	private static final Identifier RED_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_electric.png");
	private static final Identifier RED_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_glow.png");
	private static final Identifier RED_DUST_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_dust.png");

	private static final Identifier PURPLE_ORB_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb.png");
	private static final Identifier PURPLE_ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb_electric.png");
	private static final Identifier PURPLE_GLOW_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb_glow.png");
	private static final Identifier PURPLE_DUST_TEXTURE = JjkcraftMod.id("textures/entity/purple_orb_dust.png");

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
	 * Orbe volumétrique multi-axes (visible sous tous les angles en 1ère et 3ème personne)
	 * avec cœur lumineux, aura énergétique, arcs électriques et particules orbitales.
	 */
	public static void submitVolumetricHandOrb(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		OrbColor color,
		float ageTicks,
		float blend,
		float baseScale
	) {
		if (blend <= 0.02f || baseScale <= 0.01f) {
			return;
		}

		float ageSeconds = ageTicks / 20.0f;
		int frame = Math.floorMod((int) Math.floor(ageSeconds * ANIMATION_FPS), FRAME_COUNT);
		final float v0 = frame / (float) FRAME_COUNT;
		final float v1 = (frame + 1) / (float) FRAME_COUNT;
		int altFrame = (frame + 2) % FRAME_COUNT;
		final float altV0 = altFrame / (float) FRAME_COUNT;
		final float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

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
		Identifier dustTex = switch (color) {
			case RED -> RED_DUST_TEXTURE;
			case PURPLE -> PURPLE_DUST_TEXTURE;
			default -> BLUE_DUST_TEXTURE;
		};

		final float b = Mth.clamp(blend, 0.0f, 1.0f);
		final float pulse = 0.94f + 0.09f * Mth.sin(ageTicks * 0.58f);
		final float scale = baseScale * (0.40f + 0.60f * b);
		final int alphaFull = Math.max(24, Math.min(255, Math.round(255.0f * b)));
		final int alphaGlow = Math.max(18, Math.min(235, Math.round(220.0f * b)));

		poseStack.pushPose();
		poseStack.scale(scale, scale, scale);

		// Aura externe (3 plans orthogonaux pour volume 3D sous tous les angles)
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(glowTex),
			(pose, consumer) -> renderTriAxisQuads(pose, consumer, 0.92f * pulse, 0.0f, 1.0f, 255, 255, 255, alphaGlow)
		);

		// Cœur incandescent blanc/coloré
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(glowTex),
			(pose, consumer) -> renderTriAxisQuads(pose, consumer, 0.48f * pulse, 0.0f, 1.0f, 255, 255, 255, alphaFull)
		);

		// Sphère énergétique pleine luminosité (RenderTypes.eyes)
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(orbTex),
			(pose, consumer) -> renderTriAxisQuads(pose, consumer, 0.34f * pulse, v0, v1, 255, 255, 255, alphaFull)
		);

		// Filaments électriques rotatifs sur 3 axes inclinés
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateZ(ageSeconds * 7.8f).rotateY(ageSeconds * 2.4f));
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(elecTex),
			(pose, consumer) -> renderTriAxisQuads(pose, consumer, 0.62f, v0, v1, 255, 255, 255, alphaFull)
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * -5.2f)
				.rotateX((float) Math.toRadians(58.0))
				.rotateZ((float) Math.toRadians(28.0))
		);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(elecTex),
			(pose, consumer) -> renderDoubleQuad(pose, consumer, 0.68f, 0.0f, altV0, altV1, 240, 248, 255, alphaFull)
		);
		poseStack.popPose();

		// Particules d'énergie en orbite autour de la sphère
		final int particleAlpha = Math.max(16, Math.min(255, Math.round(235.0f * b)));
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(dustTex),
			(pose, consumer) -> {
				for (int i = 0; i < 12; i++) {
					float lon = ageSeconds * (2.8f + (i % 3) * 0.9f) + i * 2.3999632f;
					float lat = Mth.sin(ageSeconds * 1.9f + i * 1.15f) * 0.85f;
					float orbitR = 0.44f + 0.18f * Mth.sin(ageSeconds * 3.1f + i);
					float px = orbitR * Mth.cos(lat) * Mth.cos(lon);
					float py = orbitR * Mth.sin(lat);
					float pz = orbitR * Mth.cos(lat) * Mth.sin(lon);
					int variant = i % 4;
					float u0 = variant * 0.25f;
					float u1 = u0 + 0.25f;
					int pf = (frame + i) % FRAME_COUNT;
					float pv0 = pf / (float) FRAME_COUNT;
					float pv1 = (pf + 1) / (float) FRAME_COUNT;
					float h = 0.065f;
					emitOffsetDustCross(pose, consumer, px, py, pz, h, u0, u1, pv0, pv1, 255, 255, 255, particleAlpha);
				}
			}
		);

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
	 * Traînée d'images rémanentes cyan/blanches et lignes de vitesse pour Infinity: Flash
	 * (sans altérer l'apparence du joueur).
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
		float len = Math.max(0.15f, dist);
		float ndx = ox / len, ndy = oy / len, ndz = oz / len;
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
		int frame = Math.floorMod((int) Math.floor(ageSec * 14.0f), FRAME_COUNT);
		final float v0 = frame / (float) FRAME_COUNT;
		final float v1 = (frame + 1) / (float) FRAME_COUNT;
		final int streakAlpha = Math.max(18, Math.min(235, Math.round(210.0f * alphaNorm)));

		// Lignes de vitesse et traînée lumineuse bleu pâle / blanche entre l'origine et le joueur
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLUE_ELECTRIC_TEXTURE), (pose, consumer) -> {
			emitBeamRibbon(pose, consumer, ox, oy + 0.85f, oz, 0.0f, 0.85f, 0.0f, rx * 0.14f, ry * 0.14f, rz * 0.14f, v0, v1, 170, 238, 255, streakAlpha);
			emitBeamRibbon(pose, consumer, ox, oy + 0.85f, oz, 0.0f, 0.85f, 0.0f, ux * 0.12f, uy * 0.12f, uz * 0.12f, v0, v1, 240, 250, 255, streakAlpha);
			emitBeamRibbon(pose, consumer, ox + rx * 0.36f, oy + 1.20f, oz + rz * 0.36f, rx * 0.22f, 1.15f, rz * 0.22f, rx * 0.045f, ry * 0.045f, rz * 0.045f, v0, v1, 210, 246, 255, streakAlpha / 2);
			emitBeamRibbon(pose, consumer, ox - rx * 0.36f, oy + 0.55f, oz - rz * 0.36f, -rx * 0.22f, 0.55f, -rz * 0.22f, rx * 0.045f, ry * 0.045f, rz * 0.045f, v0, v1, 210, 246, 255, streakAlpha / 2);
		});

		// 5 silhouettes rémanentes décroissantes depuis le point d'origine jusqu'au joueur
		int ghosts = 5;
		for (int i = 0; i < ghosts; i++) {
			float frac = (ghosts - i) / (float) ghosts; // 1.0 (origine) -> 0.2 (proche du joueur)
			float gx = ox * frac;
			float gy = oy * frac;
			float gz = oz * frac;
			float fade = alphaNorm * (0.38f + 0.62f * (1.0f - i / (float) ghosts));
			final int aBody = Math.max(14, Math.min(195, Math.round(160.0f * fade)));
			final int aCore = Math.max(12, Math.min(220, Math.round(180.0f * fade)));

			// Halo de corps rémanent
			poseStack.pushPose();
			poseStack.translate(gx, gy + 0.78f, gz);
			poseStack.scale(0.54f, 1.38f, 0.54f);
			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLUE_GLOW_TEXTURE), (pose, consumer) -> {
				renderTriAxisQuads(pose, consumer, 0.68f, 0.0f, 1.0f, 155, 230, 255, aBody);
			});
			poseStack.popPose();

			// Tête/épaule rémanente claire
			poseStack.pushPose();
			poseStack.translate(gx, gy + 1.48f, gz);
			poseStack.scale(0.36f, 0.38f, 0.36f);
			collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLUE_GLOW_TEXTURE), (pose, consumer) -> {
				renderTriAxisQuads(pose, consumer, 0.55f, 0.0f, 1.0f, 235, 248, 255, aCore);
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

	private static void renderTriAxisQuads(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float h,
		float v0,
		float v1,
		int r, int g, int b, int a
	) {
		// Plan XY
		renderDoubleQuad(pose, consumer, h, 0.0f, v0, v1, r, g, b, a);

		// Plan YZ
		addVertex(pose, consumer, 0.0f, -h, -h, 0.0f, v1, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, -h, h, 1.0f, v1, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, h, h, 1.0f, v0, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, h, -h, 0.0f, v0, 1.0f, 0.0f, 0.0f, r, g, b, a);

		addVertex(pose, consumer, 0.0f, -h, h, 1.0f, v1, -1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, -h, -h, 0.0f, v1, -1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, h, -h, 0.0f, v0, -1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, 0.0f, h, h, 1.0f, v0, -1.0f, 0.0f, 0.0f, r, g, b, a);

		// Plan XZ
		addVertex(pose, consumer, -h, 0.0f, -h, 0.0f, v1, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, h, 0.0f, -h, 1.0f, v1, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, h, 0.0f, h, 1.0f, v0, 0.0f, 1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, -h, 0.0f, h, 0.0f, v0, 0.0f, 1.0f, 0.0f, r, g, b, a);

		addVertex(pose, consumer, h, 0.0f, -h, 1.0f, v1, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, -h, 0.0f, -h, 0.0f, v1, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, -h, 0.0f, h, 0.0f, v0, 0.0f, -1.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, h, 0.0f, h, 1.0f, v0, 0.0f, -1.0f, 0.0f, r, g, b, a);
	}

	private static void emitOffsetDustCross(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float cx, float cy, float cz,
		float h,
		float u0, float u1,
		float v0, float v1,
		int r, int g, int b, int a
	) {
		addVertex(pose, consumer, cx - h, cy - h, cz, u0, v1, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, cx + h, cy - h, cz, u1, v1, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, cx + h, cy + h, cz, u1, v0, 0.0f, 0.0f, 1.0f, r, g, b, a);
		addVertex(pose, consumer, cx - h, cy + h, cz, u0, v0, 0.0f, 0.0f, 1.0f, r, g, b, a);

		addVertex(pose, consumer, cx, cy - h, cz - h, u0, v1, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, cx, cy - h, cz + h, u1, v1, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, cx, cy + h, cz + h, u1, v0, 1.0f, 0.0f, 0.0f, r, g, b, a);
		addVertex(pose, consumer, cx, cy + h, cz - h, u0, v0, 1.0f, 0.0f, 0.0f, r, g, b, a);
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
