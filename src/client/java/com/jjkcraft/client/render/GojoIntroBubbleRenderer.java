package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.combat.GojoIntroState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Bulle de dialogue 3D « Nah, I'd win. » integree directement dans le monde au-dessus de Gojo.
 * Positionnee dans l'espace 3D du personnage, respecte la perspective, la distance camera et la profondeur.
 */
public final class GojoIntroBubbleRenderer {
	private static final Identifier TEX_BUBBLE = JjkcraftMod.id("textures/entity/gojo_intro_bubble.png");
	private static final Identifier TEX_NAH = JjkcraftMod.id("textures/entity/gojo_intro_nah_clean.png");
	private static final Identifier TEX_WIN = JjkcraftMod.id("textures/entity/gojo_intro_win_clean.png");

	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	// Dimensions de la texture bulle (pixels) et du panneau en unites monde (blocs)
	private static final float TEX_W = 1024.0f;
	private static final float TEX_H = 512.0f;
	private static final float BUBBLE_W = 1.96f;
	private static final float BUBBLE_H = 0.98f;
	/** Hauteur du centre de la bulle au-dessus des pieds du joueur (pointe juste au-dessus de la tete). */
	private static final float BUBBLE_CENTER_Y = 2.52f;
	private static final float SPLIT_PY = 220.0f;

	// Placement des mots en pixels dans l'espace 1024x512 de la bulle
	private static final float NAH_PX = 185.0f;
	private static final float NAH_PY = 52.0f;
	private static final float NAH_PW = 224.0f;
	private static final float NAH_PH = 148.0f;

	private static final float WIN_PX = 295.0f;
	private static final float WIN_PY = 162.0f;
	private static final float WIN_PW = 540.0f;
	private static final float WIN_PH = 204.0f;

	// Timings en ticks (synchronises avec la descente 50% plus rapide)
	private static final float BUBBLE_IN = GojoIntroState.BUBBLE_START;
	private static final float BUBBLE_IN_TICKS = 8.0f;
	private static final float NAH_AT = 66.0f;
	private static final float NAH_TICKS = 4.0f;
	private static final float WIN_AT = 82.0f;
	private static final float WIN_TICKS = 5.0f;
	private static final float BUBBLE_OUT = 112.0f;
	private static final float BUBBLE_OUT_TICKS = GojoIntroState.BUBBLE_END - BUBBLE_OUT;

	private GojoIntroBubbleRenderer() {}

	public static void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState,
		float t
	) {
		if (t < BUBBLE_IN || t >= BUBBLE_OUT + BUBBLE_OUT_TICKS) {
			return;
		}

		float inP = Mth.clamp((t - BUBBLE_IN) / BUBBLE_IN_TICKS, 0.0f, 1.0f);
		float reveal = easeOutCubic(inP);
		float punch = 1.0f + 0.12f * (1.0f - easeOutCubic(inP));
		float slow = 1.0f + 0.035f * Mth.clamp((t - BUBBLE_IN) / (BUBBLE_OUT - BUBBLE_IN), 0.0f, 1.0f);
		float recoil = 0.035f * decay(t - WIN_AT, 7.0f);
		float zoom = punch * slow * (1.0f + recoil);

		float outP = Mth.clamp((t - BUBBLE_OUT) / BUBBLE_OUT_TICKS, 0.0f, 1.0f);
		float eOut = outP * outP * outP;
		float fadeAlpha = 1.0f - outP * outP;
		int alpha = Math.round(255.0f * Mth.clamp(inP * 2.5f, 0.0f, 1.0f) * fadeAlpha);
		if (alpha <= 2) {
			return;
		}

		float offTop = BUBBLE_W * 1.15f * eOut;
		float offBottom = -offTop;
		float splitY = pxToWorldY(SPLIT_PY);

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);
		// Normale monde (0, 1, 0) dans le repere de la camera pour garder un blanc/noir manga net sans ombre directionnelle
		float nx = camMat.m01();
		float ny = camMat.m11();
		float nz = camMat.m21();

		float bob = 0.015f * Mth.sin((t - BUBBLE_IN) * 0.16f);

		poseStack.pushPose();
		poseStack.translate(0.0f, BUBBLE_CENTER_Y + bob, 0.0f);
		poseStack.mulPose(camMat);
		poseStack.scale(zoom, zoom, 1.0f);

		// 1. Bulle de dialogue manga (fond blanc + contour encre + pointe vers Gojo)
		float bx0 = -BUBBLE_W * 0.5f;
		float bx1 = BUBBLE_W * 0.5f;
		float by0 = -BUBBLE_H * 0.5f;
		float by1 = BUBBLE_H * 0.5f;
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(TEX_BUBBLE),
			(pose, consumer) -> emitSplitQuad(
				pose, consumer, bx0, by0, bx1, by1, 0.0f,
				reveal, splitY, offTop, offBottom, alpha, nx, ny, nz
			)
		);

		// 2. Mot « NAH, » (face unique devant la bulle)
		float nahT = t - NAH_AT;
		if (nahT >= 0.0f) {
			submitWord(
				poseStack, collector, 1, TEX_NAH,
				NAH_PX, NAH_PY, NAH_PW, NAH_PH,
				0.015f, nahT, NAH_TICKS, 1.55f, 0.018f, 7.0f,
				splitY, offTop, offBottom, alpha, nx, ny, nz
			);
		}

		// 3. Mots « I'D WIN. » (face unique devant la bulle)
		float winT = t - WIN_AT;
		if (winT >= 0.0f) {
			submitWord(
				poseStack, collector, 2, TEX_WIN,
				WIN_PX, WIN_PY, WIN_PW, WIN_PH,
				0.025f, winT, WIN_TICKS, 1.85f, 0.036f, 9.0f,
				splitY, offTop, offBottom, alpha, nx, ny, nz
			);
		}

		// 4. Trait blanc de la coupe lorsque la bulle se fend a la fin
		if (outP > 0.0f && outP < 0.55f) {
			int la = Math.round(255.0f * (1.0f - outP / 0.55f));
			float cutHalfH = 0.008f;
			collector.order(3).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(TEX_BUBBLE),
				(pose, consumer) -> emitQuad(
					pose, consumer,
					bx0, splitY - cutHalfH, bx1, splitY + cutHalfH, 0.035f,
					0.5f, 0.25f, 0.5f, 0.25f,
					255, 255, 255, la, nx, ny, nz
				)
			);
		}

		poseStack.popPose();
	}

	private static void submitWord(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int order,
		Identifier tex,
		float px,
		float py,
		float pw,
		float ph,
		float z,
		float localT,
		float revealTicks,
		float startScale,
		float shakeAmp,
		float shakeTicks,
		float splitY,
		float offTop,
		float offBottom,
		int alpha,
		float nx,
		float ny,
		float nz
	) {
		float reveal = easeOutCubic(Mth.clamp(localT / revealTicks, 0.0f, 1.0f));
		float scale = Mth.lerp(easeOutBack(Mth.clamp(localT / (revealTicks + 1.0f), 0.0f, 1.0f)), startScale, 1.0f);
		float shake = shakeAmp * decay(localT, shakeTicks);
		float sx = shake * Mth.sin(localT * 7.3f + 1.0f);
		float sy = shake * 0.7f * Mth.cos(localT * 9.1f);

		float x0 = pxToWorldX(px);
		float x1 = pxToWorldX(px + pw);
		float y1 = pxToWorldY(py);
		float y0 = pxToWorldY(py + ph);
		float cx = (x0 + x1) * 0.5f;
		float cy = (y0 + y1) * 0.5f;

		poseStack.pushPose();
		poseStack.translate(cx + sx, cy + sy, 0.0f);
		poseStack.scale(scale, scale, 1.0f);
		poseStack.translate(-cx, -cy, 0.0f);
		collector.order(order).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(tex),
			(pose, consumer) -> emitSplitQuad(
				pose, consumer, x0, y0, x1, y1, z,
				reveal, splitY - sy, offTop, offBottom, alpha, nx, ny, nz
			)
		);
		poseStack.popPose();
	}

	private static void emitSplitQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x0,
		float y0,
		float x1,
		float y1,
		float z,
		float reveal,
		float splitY,
		float offTop,
		float offBottom,
		int alpha,
		float nx,
		float ny,
		float nz
	) {
		float r = Mth.clamp(reveal, 0.0f, 1.0f);
		if (r <= 0.002f) {
			return;
		}
		float rx1 = Mth.lerp(r, x0, x1);
		float u1 = r;

		if (Math.abs(offTop) < 1.0e-4f && Math.abs(offBottom) < 1.0e-4f) {
			emitQuad(pose, consumer, x0, y0, rx1, y1, z, 0.0f, 0.0f, u1, 1.0f, 255, 255, 255, alpha, nx, ny, nz);
			return;
		}

		float clampedSplit = Mth.clamp(splitY, y0, y1);
		float vSplit = (y1 - clampedSplit) / (y1 - y0);

		if (y1 > clampedSplit + 1.0e-4f) {
			emitQuad(
				pose, consumer,
				x0 + offTop, clampedSplit, rx1 + offTop, y1, z,
				0.0f, 0.0f, u1, vSplit,
				255, 255, 255, alpha, nx, ny, nz
			);
		}
		if (clampedSplit > y0 + 1.0e-4f) {
			emitQuad(
				pose, consumer,
				x0 + offBottom, y0, rx1 + offBottom, clampedSplit, z,
				0.0f, vSplit, u1, 1.0f,
				255, 255, 255, alpha, nx, ny, nz
			);
		}
	}

	private static void emitQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x0,
		float y0,
		float x1,
		float y1,
		float z,
		float u0,
		float vTop,
		float u1,
		float vBot,
		int r,
		int g,
		int b,
		int a,
		float nx,
		float ny,
		float nz
	) {
		addVertex(pose, consumer, x0, y0, z, u0, vBot, r, g, b, a, nx, ny, nz);
		addVertex(pose, consumer, x1, y0, z, u1, vBot, r, g, b, a, nx, ny, nz);
		addVertex(pose, consumer, x1, y1, z, u1, vTop, r, g, b, a, nx, ny, nz);
		addVertex(pose, consumer, x0, y1, z, u0, vTop, r, g, b, a, nx, ny, nz);
	}

	private static void addVertex(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x,
		float y,
		float z,
		float u,
		float v,
		int r,
		int g,
		int b,
		int a,
		float nx,
		float ny,
		float nz
	) {
		consumer.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT_LIGHT)
			.setNormal(pose, nx, ny, nz);
	}

	private static float pxToWorldX(float px) {
		return ((px / TEX_W) - 0.5f) * BUBBLE_W;
	}

	private static float pxToWorldY(float py) {
		return (0.5f - (py / TEX_H)) * BUBBLE_H;
	}

	private static float decay(float t, float ticks) {
		if (t < 0.0f || t >= ticks) {
			return 0.0f;
		}
		float k = 1.0f - t / ticks;
		return k * k;
	}

	private static float easeOutCubic(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		float inv = 1.0f - c;
		return 1.0f - inv * inv * inv;
	}

	private static float easeOutBack(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		float k1 = 1.2f;
		float k3 = k1 + 1.0f;
		float p = c - 1.0f;
		return 1.0f + k3 * p * p * p + k1 * p * p;
	}
}
