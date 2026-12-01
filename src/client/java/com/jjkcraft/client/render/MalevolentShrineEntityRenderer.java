package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.MalevolentShrineEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class MalevolentShrineEntityRenderer extends EntityRenderer<MalevolentShrineEntity, MalevolentShrineEntityRenderer.ShrineRenderState> {
	private static final Identifier WHITE_TEX = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final int DOMAIN_SLASH_COUNT = 720;

	public static class ShrineRenderState extends EntityRenderState {
		public float facingYaw;
		public float riseProgress;
		public float ageTicks;
		public int phase;
	}

	public MalevolentShrineEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(MalevolentShrineEntity entity) {
		return false;
	}

	@Override
	public ShrineRenderState createRenderState() {
		return new ShrineRenderState();
	}

	@Override
	public void extractRenderState(MalevolentShrineEntity entity, ShrineRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.facingYaw = entity.getFacingYaw();
		state.riseProgress = entity.getRiseProgress();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.phase = entity.getPhase();
	}

	@Override
	public void submit(
		ShrineRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float rise = state.riseProgress;
		if (rise <= 0.005f) {
			return;
		}

		float sinkY = -16.8f * (1.0f - rise);
		float shake = (state.phase == MalevolentShrineEntity.PHASE_EMERGING && rise < 0.99f)
			? Mth.sin(state.ageTicks * 2.4f) * 0.16f * (1.0f - rise)
			: 0.0f;

		// 1. Temple solide et 100% opaque (depth-write activé via entityTranslucent)
		poseStack.pushPose();
		poseStack.translate(shake, sinkY, -shake * 0.6f);
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.facingYaw)));

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WHITE_TEX),
			(pose, consumer) -> buildOpaqueShrineGeometry(pose, consumer)
		);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(WHITE_TEX),
			(pose, consumer) -> buildEmissiveShrineGlow(pose, consumer, state.ageTicks)
		);
		poseStack.popPose();

		// 2. Tempête de 720 slashs noirs 3D à perte de vue (rayon 200 blocs) en 2 draw calls côté client
		if (state.phase == MalevolentShrineEntity.PHASE_ACTIVE
				|| (state.phase == MalevolentShrineEntity.PHASE_EMERGING && rise > 0.30f)) {
			poseStack.pushPose();
			collector.order(2).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(WHITE_TEX),
				(pose, consumer) -> emitAllDomainSlashes(pose, consumer, state.ageTicks, true)
			);
			collector.order(3).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(WHITE_TEX),
				(pose, consumer) -> emitAllDomainSlashes(pose, consumer, state.ageTicks, false)
			);
			poseStack.popPose();
		}
	}

	private static void emitAllDomainSlashes(PoseStack.Pose pose, VertexConsumer c, float ageTicks, boolean rimPass) {
		for (int i = 0; i < DOMAIN_SLASH_COUNT; i++) {
			float h0 = hash01(i * 17 + 3);
			float h1 = hash01(i * 31 + 11);
			float cycleLen = 4.6f + h1 * 4.2f;
			float shifted = ageTicks + h0 * 47.0f;
			int cycleId = (int) Math.floor(shifted / cycleLen);
			float u = (shifted - cycleId * cycleLen) / cycleLen;

			float sweepHead = Mth.clamp(u * 2.5f, 0.14f, 1.0f);
			float sweepTail = Mth.clamp((u - 0.34f) * 1.55f, 0.0f, 0.92f);
			if (sweepHead <= sweepTail + 0.03f) {
				continue;
			}

			int seed = i * 193 + cycleId * 7919;
			float angle = hash01(seed + 1) * (float) (Math.PI * 2.0);
			float rNorm = hash01(seed + 2);
			float radius;
			if (i < 240) {
				radius = 7.5f + rNorm * 38.0f;
			} else if (i < 480) {
				radius = 42.0f + rNorm * 72.0f;
			} else {
				radius = 105.0f + rNorm * 91.0f;
			}

			float cx = Mth.cos(angle) * radius;
			float cz = Mth.sin(angle) * radius;
			float maxH = radius < 45.0f ? 15.0f : (radius < 115.0f ? 32.0f : 48.0f);
			float cy = 0.7f + hash01(seed + 3) * maxH;

			float yaw = hash01(seed + 4) * (float) (Math.PI * 2.0);
			float pitch = (hash01(seed + 5) - 0.5f) * 1.35f;
			float roll = (hash01(seed + 6) - 0.5f) * 2.4f;

			float baseLen = radius < 45.0f
				? 4.2f + hash01(seed + 7) * 5.2f
				: (radius < 115.0f ? 7.5f + hash01(seed + 7) * 8.5f : 12.0f + hash01(seed + 7) * 13.0f);
			float fade = 1.0f - u * 0.35f;
			float halfW = baseLen * 0.5f * (rimPass ? 1.07f : 1.0f);
			float baseThick = radius < 45.0f ? 0.20f : (radius < 115.0f ? 0.34f : 0.54f);
			float halfH = baseThick * fade * (rimPass ? 1.65f : 1.0f);
			float arcDepth = baseLen * (rimPass ? 0.095f : 0.08f);

			float cyw = Mth.cos(yaw), syw = Mth.sin(yaw);
			float cp = Mth.cos(pitch), sp = Mth.sin(pitch);
			float cr = Mth.cos(roll), sr = Mth.sin(roll);

			int r = rimPass ? 185 : 6;
			int g = rimPass ? 16 : 6;
			int b = rimPass ? 26 : 10;
			int a = rimPass ? Math.round(170.0f * fade) : 255;

			int segs = 2;
			for (int s = 0; s < segs; s++) {
				float t0 = s / (float) segs;
				float t1 = (s + 1) / (float) segs;
				float u0 = Mth.lerp(t0, sweepTail, sweepHead);
				float u1 = Mth.lerp(t1, sweepTail, sweepHead);
				float n0 = u0 * 2.0f - 1.0f;
				float n1 = u1 * 2.0f - 1.0f;
				float lx0 = n0 * halfW;
				float lx1 = n1 * halfW;
				float lz0 = (1.0f - n0 * n0) * arcDepth;
				float lz1 = (1.0f - n1 * n1) * arcDepth;
				float h0v = halfH * Mth.clamp(Mth.sin(u0 * (float) Math.PI), 0.14f, 1.0f);
				float h1v = halfH * Mth.clamp(Mth.sin(u1 * (float) Math.PI), 0.14f, 1.0f);

				emitTransformedSlashQuad(pose, c, cx, cy, cz, cyw, syw, cp, sp, cr, sr,
					lx0, -h0v, lz0, lx1, -h1v, lz1, lx1, h1v, lz1, lx0, h0v, lz0, u0, u1, r, g, b, a);
			}
		}
	}

	private static void emitTransformedSlashQuad(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		float cyw, float syw, float cp, float sp, float cr, float sr,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float u0, float u1, int r, int g, int b, int a
	) {
		float[] p0 = rotSlashPt(x0, y0, z0, cyw, syw, cp, sp, cr, sr);
		float[] p1 = rotSlashPt(x1, y1, z1, cyw, syw, cp, sp, cr, sr);
		float[] p2 = rotSlashPt(x2, y2, z2, cyw, syw, cp, sp, cr, sr);
		float[] p3 = rotSlashPt(x3, y3, z3, cyw, syw, cp, sp, cr, sr);
		addV(pose, c, cx + p0[0], cy + p0[1], cz + p0[2], u0, 1f, 0, 1, 0, r, g, b, a);
		addV(pose, c, cx + p1[0], cy + p1[1], cz + p1[2], u1, 1f, 0, 1, 0, r, g, b, a);
		addV(pose, c, cx + p2[0], cy + p2[1], cz + p2[2], u1, 0f, 0, 1, 0, r, g, b, a);
		addV(pose, c, cx + p3[0], cy + p3[1], cz + p3[2], u0, 0f, 0, 1, 0, r, g, b, a);

		addV(pose, c, cx + p1[0], cy + p1[1], cz + p1[2], u1, 1f, 0, -1, 0, r, g, b, a);
		addV(pose, c, cx + p0[0], cy + p0[1], cz + p0[2], u0, 1f, 0, -1, 0, r, g, b, a);
		addV(pose, c, cx + p3[0], cy + p3[1], cz + p3[2], u0, 0f, 0, -1, 0, r, g, b, a);
		addV(pose, c, cx + p2[0], cy + p2[1], cz + p2[2], u1, 0f, 0, -1, 0, r, g, b, a);
	}

	private static float[] rotSlashPt(float x, float y, float z, float cyw, float syw, float cp, float sp, float cr, float sr) {
		float rx = x * cr - y * sr;
		float ry = x * sr + y * cr;
		float py = ry * cp - z * sp;
		float pz = ry * sp + z * cp;
		float wx = rx * cyw + pz * syw;
		float wz = -rx * syw + pz * cyw;
		return new float[] { wx, py, wz };
	}

	private static float hash01(int n) {
		int x = n ^ (n << 13);
		x ^= (x >>> 17);
		x ^= (x << 5);
		return (x & 0x7FFFFFFF) / (float) 0x80000000;
	}

	private static void buildOpaqueShrineGeometry(PoseStack.Pose pose, VertexConsumer c) {
		emitBox(pose, c, 0, 0.5f, 0, 11.2f, 1.0f, 11.2f, 28, 22, 28, 255);
		emitBox(pose, c, 0, 1.4f, 0, 9.6f, 0.8f, 9.6f, 40, 28, 36, 255);
		emitBox(pose, c, 0, 2.0f, 0, 8.2f, 0.45f, 8.2f, 56, 22, 28, 255);

		for (int step = 0; step < 3; step++) {
			float y = 0.35f + step * 0.55f;
			float zOff = 5.9f - step * 0.65f;
			emitBox(pose, c, 0, y, zOff, 4.4f, 0.55f, 0.8f, 44, 34, 40, 255);
			emitBox(pose, c, 0, y, -zOff, 4.4f, 0.55f, 0.8f, 44, 34, 40, 255);
		}

		emitBox(pose, c, 0, 4.6f, 0, 4.4f, 4.8f, 4.4f, 14, 10, 14, 255);

		float[][] pillars = { {-3.1f, -3.1f}, {3.1f, -3.1f}, {-3.1f, 3.1f}, {3.1f, 3.1f} };
		for (float[] p : pillars) {
			emitBox(pose, c, p[0], 4.8f, p[1], 0.95f, 5.4f, 0.95f, 96, 18, 24, 255);
			emitBox(pose, c, p[0], 2.4f, p[1], 1.25f, 0.55f, 1.25f, 214, 204, 188, 255);
			emitBox(pose, c, p[0], 7.3f, p[1], 1.22f, 0.5f, 1.22f, 214, 204, 188, 255);
		}

		emitHornedSkullOpaque(pose, c, 0, 5.8f, 3.4f, 0.0f);
		emitHornedSkullOpaque(pose, c, 0, 5.8f, -3.4f, (float) Math.PI);
		emitHornedSkullOpaque(pose, c, 3.4f, 5.8f, 0, (float) (Math.PI * 0.5));
		emitHornedSkullOpaque(pose, c, -3.4f, 5.8f, 0, (float) (-Math.PI * 0.5));

		emitPagodaRoof(pose, c, 7.8f, 10.8f, 2.2f, 66, 16, 22);
		for (int i = -3; i <= 3; i++) {
			float x = i * 1.35f;
			emitBox(pose, c, x, 7.25f, 4.95f, 0.24f, 0.65f, 0.24f, 225, 218, 202, 255);
			emitBox(pose, c, x, 7.25f, -4.95f, 0.24f, 0.65f, 0.24f, 225, 218, 202, 255);
		}

		emitBox(pose, c, 0, 9.9f, 0, 5.4f, 1.9f, 5.4f, 30, 16, 22, 255);
		emitPagodaRoof(pose, c, 10.9f, 8.6f, 2.5f, 50, 14, 18);

		emitBox(pose, c, 0, 13.7f, 0, 1.3f, 0.55f, 1.3f, 198, 152, 54, 255);
		emitBox(pose, c, 0, 14.9f, 0, 0.42f, 2.2f, 0.42f, 216, 174, 72, 255);
		emitBox(pose, c, 0, 16.2f, 0, 0.72f, 0.48f, 0.72f, 232, 194, 88, 255);
	}

	private static void buildEmissiveShrineGlow(PoseStack.Pose pose, VertexConsumer c, float ageTicks) {
		float pulse = 0.85f + 0.15f * Mth.sin(ageTicks * 0.18f);
		int glowR = Math.round(215 * pulse);
		emitBox(pose, c, 0, 4.2f, 2.27f, 2.35f, 3.15f, 0.10f, glowR, 14, 24, 235);
		emitBox(pose, c, 0, 4.2f, -2.27f, 2.35f, 3.15f, 0.10f, glowR, 14, 24, 235);

		emitSkullEyesGlow(pose, c, 0, 5.8f, 3.4f, 0.0f, glowR);
		emitSkullEyesGlow(pose, c, 0, 5.8f, -3.4f, (float) Math.PI, glowR);
		emitSkullEyesGlow(pose, c, 3.4f, 5.8f, 0, (float) (Math.PI * 0.5), glowR);
		emitSkullEyesGlow(pose, c, -3.4f, 5.8f, 0, (float) (-Math.PI * 0.5), glowR);
	}

	private static void emitHornedSkullOpaque(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float rotY) {
		float cos = Mth.cos(rotY);
		float sin = Mth.sin(rotY);
		emitBox(pose, c, x, y, z, 1.45f, 1.35f, 1.1f, 218, 208, 192, 255);
		emitBox(pose, c, x - cos * 0.95f, y + 0.55f, z + sin * 0.95f, 0.58f, 0.34f, 0.34f, 198, 188, 170, 255);
		emitBox(pose, c, x + cos * 0.95f, y + 0.55f, z - sin * 0.95f, 0.58f, 0.34f, 0.34f, 198, 188, 170, 255);
		emitBox(pose, c, x - cos * 1.25f, y + 1.05f, z + sin * 1.25f, 0.32f, 0.85f, 0.32f, 228, 218, 200, 255);
		emitBox(pose, c, x + cos * 1.25f, y + 1.05f, z - sin * 1.25f, 0.32f, 0.85f, 0.32f, 228, 218, 200, 255);
	}

	private static void emitSkullEyesGlow(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float rotY, int eyeR) {
		float cos = Mth.cos(rotY);
		float sin = Mth.sin(rotY);
		emitBox(pose, c, x + cos * -0.35f + sin * 0.58f, y + 0.12f, z - sin * -0.35f + cos * 0.58f, 0.34f, 0.34f, 0.12f, eyeR, 18, 24, 245);
		emitBox(pose, c, x + cos * 0.35f + sin * 0.58f, y + 0.12f, z - sin * 0.35f + cos * 0.58f, 0.34f, 0.34f, 0.12f, eyeR, 18, 24, 245);
	}

	private static void emitPagodaRoof(PoseStack.Pose pose, VertexConsumer c, float baseY, float span, float height, int r, int g, int b) {
		int tiers = 5;
		for (int t = 0; t < tiers; t++) {
			float k = t / (float) (tiers - 1);
			float w = Mth.lerp(k, span, span * 0.28f);
			float y = baseY + k * height;
			float h = height / tiers + 0.16f;
			emitBox(pose, c, 0, y, 0, w, h, w, r + t * 5, g + t * 2, b + t * 3, 255);
		}
		float cOff = span * 0.49f;
		float[][] corners = { {-cOff, -cOff}, {cOff, -cOff}, {-cOff, cOff}, {cOff, cOff} };
		for (float[] cn : corners) {
			emitBox(pose, c, cn[0], baseY + 0.42f, cn[1], 1.15f, 0.55f, 1.15f, 182, 134, 48, 255);
		}
	}

	private static void emitBox(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		float sx, float sy, float sz,
		int r, int g, int b, int a
	) {
		float x0 = cx - sx * 0.5f, x1 = cx + sx * 0.5f;
		float y0 = cy - sy * 0.5f, y1 = cy + sy * 0.5f;
		float z0 = cz - sz * 0.5f, z1 = cz + sz * 0.5f;
		quad(pose, c, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, a);
		quad(pose, c, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, Math.max(0, r - 18), Math.max(0, g - 12), Math.max(0, b - 12), a);
		quad(pose, c, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, a);
		quad(pose, c, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, Math.max(0, r - 10), Math.max(0, g - 8), Math.max(0, b - 8), a);
		quad(pose, c, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, Math.max(0, r - 14), Math.max(0, g - 10), Math.max(0, b - 10), a);
		quad(pose, c, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, Math.max(0, r - 14), Math.max(0, g - 10), Math.max(0, b - 10), a);
	}

	private static void quad(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float nx, float ny, float nz,
		int r, int g, int b, int a
	) {
		addV(pose, c, x0, y0, z0, 0f, 1f, nx, ny, nz, r, g, b, a);
		addV(pose, c, x1, y1, z1, 1f, 1f, nx, ny, nz, r, g, b, a);
		addV(pose, c, x2, y2, z2, 1f, 0f, nx, ny, nz, r, g, b, a);
		addV(pose, c, x3, y3, z3, 0f, 0f, nx, ny, nz, r, g, b, a);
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
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
