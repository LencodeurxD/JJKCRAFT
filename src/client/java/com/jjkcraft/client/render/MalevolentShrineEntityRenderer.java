package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.MalevolentShrineEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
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
	private static final int DOMAIN_SLASH_COUNT = 280;
	private static final int FLOOR_SCAR_COUNT = 160;
	private static final int RADIAL_RAY_COUNT = 22;

	public static class ShrineRenderState extends EntityRenderState {
		public float facingYaw;
		public float riseProgress;
		public float ageTicks;
		public int phase;
		public float partialTick;
		public double entityX;
		public double entityY;
		public double entityZ;
		public float playerOffsetX;
		public float playerOffsetY;
		public float playerOffsetZ;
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
		state.partialTick = partialTick;
		state.entityX = entity.getX();
		state.entityY = entity.getY();
		state.entityZ = entity.getZ();

		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			float ox = (float) (mc.player.getX() - state.entityX);
			float oy = (float) (mc.player.getY() - state.entityY);
			float oz = (float) (mc.player.getZ() - state.entityZ);
			float distSq = ox * ox + oz * oz;
			if (distSq > 185.0f * 185.0f) {
				float inv = 185.0f / Mth.sqrt(distSq);
				ox *= inv;
				oz *= inv;
			}
			state.playerOffsetX = ox;
			state.playerOffsetY = Mth.clamp(oy, -180.0f, 120.0f);
			state.playerOffsetZ = oz;
		} else {
			state.playerOffsetX = 0.0f;
			state.playerOffsetY = 0.0f;
			state.playerOffsetZ = 0.0f;
		}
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

		// 1. Temple solide et 100% opaque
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
			(pose, consumer) -> {
				buildEmissiveShrineGlow(pose, consumer, state.ageTicks);
				if (state.phase == MalevolentShrineEntity.PHASE_ACTIVE
						|| (state.phase == MalevolentShrineEntity.PHASE_EMERGING && rise > 0.30f)) {
					emitShrineRadialBeams(pose, consumer, state.ageTicks);
				}
			}
		);
		poseStack.popPose();

		// 2. Tempête de grands slashs dans TOUS les angles partout dans le domaine (200 blocs + autour du joueur)
		if (state.phase == MalevolentShrineEntity.PHASE_ACTIVE
				|| (state.phase == MalevolentShrineEntity.PHASE_EMERGING && rise > 0.20f)) {
			poseStack.pushPose();
			collector.order(2).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(WHITE_TEX),
				(pose, consumer) -> emitFloorSlashScars(
					pose, consumer, state.ageTicks,
					state.playerOffsetX, state.playerOffsetY, state.playerOffsetZ
				)
			);
			collector.order(3).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(WHITE_TEX),
				(pose, consumer) -> emitAllDomainSlashes(
					pose, consumer, state.ageTicks, true,
					state.playerOffsetX, state.playerOffsetY, state.playerOffsetZ
				)
			);
			collector.order(4).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(WHITE_TEX),
				(pose, consumer) -> emitAllDomainSlashes(
					pose, consumer, state.ageTicks, false,
					state.playerOffsetX, state.playerOffsetY, state.playerOffsetZ
				)
			);
			poseStack.popPose();
		}

		// 3. Blocs en chute libre tranchés 10 fois jusqu'à être réduits en miettes
		DomainSlicedBlockClient.tryRenderForFrame(
			state.entityX,
			state.entityY,
			state.entityZ,
			state.partialTick,
			poseStack,
			collector
		);
	}

	private static void emitShrineRadialBeams(PoseStack.Pose pose, VertexConsumer c, float ageTicks) {
		float pulse = 0.82f + 0.18f * Mth.sin(ageTicks * 0.14f);
		for (int i = 0; i < RADIAL_RAY_COUNT; i++) {
			float angle = (i / (float) RADIAL_RAY_COUNT) * (float) (Math.PI * 2.0) + Mth.sin(ageTicks * 0.03f + i) * 0.04f;
			float elev = (hash01(i * 41 + 7) - 0.15f) * 0.72f;
			float len = 28.0f + hash01(i * 73 + 19) * 32.0f;
			float w0 = 0.55f;
			float w1 = 2.8f + hash01(i * 19 + 5) * 2.4f;

			float dx = Mth.cos(angle) * Mth.cos(elev);
			float dy = Mth.sin(elev);
			float dz = Mth.sin(angle) * Mth.cos(elev);
			float px = -Mth.sin(angle);
			float pz = Mth.cos(angle);

			float sx = dx * 2.2f;
			float sy = 4.6f + dy * 2.2f;
			float sz = dz * 2.2f;
			float ex = dx * len;
			float ey = 4.6f + dy * len;
			float ez = dz * len;

			int r = (i % 4 == 0) ? 255 : 225;
			int g = (i % 4 == 0) ? 85 : 20;
			int b = (i % 4 == 0) ? 24 : 28;
			int a0 = Math.round(140.0f * pulse);

			addV(pose, c, sx - px * w0, sy, sz - pz * w0, 0f, 1f, 0, 1, 0, r, g, b, a0);
			addV(pose, c, sx + px * w0, sy, sz + pz * w0, 1f, 1f, 0, 1, 0, r, g, b, a0);
			addV(pose, c, ex + px * w1, ey, ez + pz * w1, 1f, 0f, 0, 1, 0, r, g, b, 0);
			addV(pose, c, ex - px * w1, ey, ez - pz * w1, 0f, 0f, 0, 1, 0, r, g, b, 0);

			addV(pose, c, sx + px * w0, sy, sz + pz * w0, 1f, 1f, 0, -1, 0, r, g, b, a0);
			addV(pose, c, sx - px * w0, sy, sz - pz * w0, 0f, 1f, 0, -1, 0, r, g, b, a0);
			addV(pose, c, ex - px * w1, ey, ez - pz * w1, 0f, 0f, 0, -1, 0, r, g, b, 0);
			addV(pose, c, ex + px * w1, ey, ez + pz * w1, 1f, 0f, 0, -1, 0, r, g, b, 0);
		}
	}

	private static void emitFloorSlashScars(
		PoseStack.Pose pose, VertexConsumer c, float ageTicks,
		float pox, float poy, float poz
	) {
		for (int i = 0; i < FLOOR_SCAR_COUNT; i++) {
			int seed = 5000 + i * 293;
			float angle = hash01(seed + 1) * (float) (Math.PI * 2.0);
			float dist = 4.5f + Mth.sqrt(hash01(seed + 2)) * 48.0f;
			boolean aroundPlayer = (i % 2 == 0);
			float anchorX = aroundPlayer ? pox : 0.0f;
			float anchorY = aroundPlayer ? poy : 0.0f;
			float anchorZ = aroundPlayer ? poz : 0.0f;

			float cx = anchorX + Mth.cos(angle) * dist;
			float cz = anchorZ + Mth.sin(angle) * dist;
			if (cx * cx + cz * cz > 196.0f * 196.0f) {
				continue;
			}
			float dirAng = hash01(seed + 3) * (float) (Math.PI * 2.0);
			float halfLen = 6.0f + hash01(seed + 4) * 18.0f;
			float halfW = 0.11f + hash01(seed + 5) * 0.16f;

			float dx = Mth.cos(dirAng);
			float dz = Mth.sin(dirAng);
			float px = -dz * halfW;
			float pz = dx * halfW;

			float pulse = 0.75f + 0.25f * Mth.sin(ageTicks * 0.2f + i);
			int a = Math.round(215.0f * pulse);
			float y = anchorY + 0.05f + (i % 5) * 0.005f;

			addV(pose, c, cx - dx * halfLen + px, y, cz - dz * halfLen + pz, 0f, 1f, 0, 1, 0, 8, 3, 6, a);
			addV(pose, c, cx + dx * halfLen + px, y, cz + dz * halfLen + pz, 1f, 1f, 0, 1, 0, 8, 3, 6, a);
			addV(pose, c, cx + dx * halfLen - px, y, cz + dz * halfLen - pz, 1f, 0f, 0, 1, 0, 8, 3, 6, a);
			addV(pose, c, cx - dx * halfLen - px, y, cz - dz * halfLen - pz, 0f, 0f, 0, 1, 0, 8, 3, 6, a);
		}
	}

	private static void emitAllDomainSlashes(
		PoseStack.Pose pose, VertexConsumer c, float ageTicks, boolean rimPass,
		float pox, float poy, float poz
	) {
		for (int i = 0; i < DOMAIN_SLASH_COUNT; i++) {
			float h0 = hash01(i * 17 + 3);
			float h1 = hash01(i * 31 + 11);
			// Durée lisible de 0.45s à 1.00s par coupure (9 à 20 ticks) pour voir chaque lame fendre l'écran comme dans l'image
			float cycleLen = 9.0f + h1 * 11.0f;
			float shifted = ageTicks + h0 * 137.0f;
			int cycleId = (int) Math.floor(shifted / cycleLen);
			float u = (shifted - cycleId * cycleLen) / cycleLen;

			float sweepHead = Mth.clamp(u * 3.8f, 0.22f, 1.0f);
			float sweepTail = Mth.clamp((u - 0.30f) * 1.42f, 0.0f, 0.90f);
			if (sweepHead <= sweepTail + 0.05f) {
				continue;
			}

			int seed = i * 193 + cycleId * 7919;
			float angle = hash01(seed + 1) * (float) (Math.PI * 2.0);
			float rNorm = hash01(seed + 2);

			float cx, cy, cz, baseLen, baseThick;
			if (i < 80) {
				// Couche A : Tempête dense de grands slashs partout autour du joueur
				float localR = 3.5f + Mth.sqrt(rNorm) * 38.0f;
				cx = pox + Mth.cos(angle) * localR;
				cz = poz + Mth.sin(angle) * localR;
				cy = poy - 8.0f + hash01(seed + 3) * 34.0f;
				baseLen = 18.0f + hash01(seed + 7) * 34.0f;
				baseThick = 0.28f + hash01(seed + 8) * 0.32f;
			} else if (i < 180) {
				// Couche B : Distribution uniforme sur TOUT le disque de 200 blocs + en dessous
				float arenaR = 6.0f + Mth.sqrt(rNorm) * 190.0f;
				cx = Mth.cos(angle) * arenaR;
				cz = Mth.sin(angle) * arenaR;
				cy = -22.0f + hash01(seed + 3) * 68.0f;
				baseLen = 28.0f + hash01(seed + 7) * 52.0f;
				baseThick = arenaR < 55.0f ? 0.38f : (arenaR < 125.0f ? 0.58f : 0.82f);
			} else {
				// Couche C : Grands méga-slashs monumentaux traversant le ciel et l'horizon à 360° (comme l'image)
				float skyR = 14.0f + Mth.sqrt(rNorm) * 182.0f;
				cx = Mth.cos(angle) * skyR;
				cz = Mth.sin(angle) * skyR;
				cy = 10.0f + hash01(seed + 3) * 78.0f;
				baseLen = 70.0f + hash01(seed + 7) * 90.0f;
				baseThick = 0.85f + hash01(seed + 8) * 0.85f;
			}

			// Clamper dans les 200 blocs du sanctuaire
			float distSq = cx * cx + cz * cz;
			if (distSq > 198.0f * 198.0f) {
				float inv = 198.0f / Mth.sqrt(distSq);
				cx *= inv;
				cz *= inv;
			}

			// TOUS les angles possibles en 3D (horizontaux, verticaux, diagonaux, obliques)
			float yaw = hash01(seed + 4) * (float) (Math.PI * 2.0);
			float pitch = (hash01(seed + 5) - 0.5f) * (float) Math.PI;
			float roll = hash01(seed + 6) * (float) (Math.PI * 2.0);

			float fade = Mth.clamp(1.0f - Math.max(0.0f, u - 0.55f) / 0.45f, 0.15f, 1.0f);
			float halfW = baseLen * 0.5f * (rimPass ? 1.05f : 1.0f);
			float halfH = baseThick * (0.72f + 0.28f * fade) * (rimPass ? 1.55f : 0.62f);
			float arcDepth = baseLen * 0.012f;

			float cyw = Mth.cos(yaw), syw = Mth.sin(yaw);
			float cp = Mth.cos(pitch), sp = Mth.sin(pitch);
			float cr = Mth.cos(roll), sr = Mth.sin(roll);

			int r, g, b, a;
			if (!rimPass) {
				r = 6;
				g = 4;
				b = 10;
				a = Math.round(255.0f * fade);
			} else {
				int style = (i + cycleId) % 7;
				if (style == 0 || style == 3) {
					r = 255; g = 246; b = 246;
					a = Math.round(235.0f * fade);
				} else if (style == 5) {
					r = 255; g = 118; b = 28;
					a = Math.round(220.0f * fade);
				} else {
					r = 238; g = 22; b = 40;
					a = Math.round(230.0f * fade);
				}
			}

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
				float h0v = halfH * Mth.clamp(Mth.sin(u0 * (float) Math.PI), 0.18f, 1.0f);
				float h1v = halfH * Mth.clamp(Mth.sin(u1 * (float) Math.PI), 0.18f, 1.0f);

				// Lame croisée en "+" (2 plans orthogonaux) pour rester visible sous tous les angles
				emitTransformedSlashQuad(pose, c, cx, cy, cz, cyw, syw, cp, sp, cr, sr,
					lx0, -h0v, lz0, lx1, -h1v, lz1, lx1, h1v, lz1, lx0, h0v, lz0, u0, u1, r, g, b, a);
				emitTransformedSlashQuad(pose, c, cx, cy, cz, cyw, syw, cp, sp, cr, sr,
					lx0, 0.0f, lz0 - h0v, lx1, 0.0f, lz1 - h1v, lx1, 0.0f, lz1 + h1v, lx0, 0.0f, lz0 + h0v, u0, u1, r, g, b, a);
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

		// Dents / crocs de la gueule du Sanctuaire (comme l'image de référence)
		for (int t = -3; t <= 3; t++) {
			float tx = t * 0.36f;
			emitBox(pose, c, tx, 5.25f, 2.28f, 0.24f, 0.46f, 0.22f, 226, 218, 206, 255);
			emitBox(pose, c, tx, 5.25f, -2.28f, 0.24f, 0.46f, 0.22f, 226, 218, 206, 255);
		}

		float[][] pillars = { {-3.1f, -3.1f}, {3.1f, -3.1f}, {-3.1f, 3.1f}, {3.1f, 3.1f} };
		for (float[] p : pillars) {
			emitBox(pose, c, p[0], 4.8f, p[1], 0.95f, 5.4f, 0.95f, 96, 18, 24, 255);
			emitBox(pose, c, p[0], 2.4f, p[1], 1.25f, 0.55f, 1.25f, 214, 204, 188, 255);
			emitBox(pose, c, p[0], 7.3f, p[1], 1.22f, 0.5f, 1.22f, 214, 204, 188, 255);
		}

		// Piques d'os autour de la base
		float[][] spikes = { {-4.8f, 3.6f}, {4.8f, 3.6f}, {-4.8f, -3.6f}, {4.8f, -3.6f}, {-5.4f, 0f}, {5.4f, 0f} };
		for (float[] sp : spikes) {
			emitBox(pose, c, sp[0], 2.2f, sp[1], 0.65f, 2.8f, 0.65f, 210, 200, 184, 255);
			emitBox(pose, c, sp[0], 3.9f, sp[1], 0.38f, 1.4f, 0.38f, 224, 214, 198, 255);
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
