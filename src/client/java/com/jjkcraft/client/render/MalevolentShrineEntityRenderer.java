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
	private static final Identifier ATLAS_TEX = JjkcraftMod.id("textures/entity/shrine_atlas.png");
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
		/** Ticks depuis le début réel de l'émergence (animation : mâchoire, cornes, lanternes, onde de choc). */
		public float emergeTicks;
		public float collapseTicks;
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
		state.emergeTicks = entity.getEmergeTicks(partialTick);
		state.collapseTicks = entity.getCollapseTicks(partialTick);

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
		float dying = state.phase == MalevolentShrineEntity.PHASE_COLLAPSING ? Mth.clamp(1.0f - rise, 0.0f, 1.0f) : 0.0f;
		float shakeX = shake + Mth.sin(state.ageTicks * 3.3f) * 0.14f * dying;
		float shakeZ = shake + Mth.cos(state.ageTicks * 2.9f) * 0.10f * dying;

		// Respiration lente + rebond d'atterrissage juste après l'émergence
		float breath = 0.5f + 0.5f * Mth.sin(state.ageTicks * 0.11f);
		float scaleY = 1.0f + 0.010f * breath * (1.0f - dying);
		float scaleXZ = 1.0f - 0.004f * breath * (1.0f - dying);
		float e = state.emergeTicks;
		if (e > 8.0f && e < 80.0f) {
			float x = e - 8.0f;
			float settle = (float) Math.exp(-0.20f * x) * Mth.sin(0.75f * x);
			scaleY += 0.045f * settle;
			scaleXZ -= 0.022f * settle;
		}

		// 1. Temple (textures atlas) : opaque + couche émissive
		poseStack.pushPose();
		poseStack.translate(shakeX, sinkY, -shakeZ * 0.6f);
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.facingYaw)));
		poseStack.scale(scaleXZ, scaleY, scaleXZ);

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(ATLAS_TEX),
			(pose, consumer) -> {
				setupAnim(state);
				atlasOn = true;
				try {
					buildOpaqueShrineGeometry(pose, consumer);
				} finally {
					atlasOn = false;
				}
			}
		);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(ATLAS_TEX),
			(pose, consumer) -> {
				setupAnim(state);
				atlasOn = true;
				curTile = T_WHITE;
				try {
					buildEmissiveShrineGlow(pose, consumer);
					if (state.phase == MalevolentShrineEntity.PHASE_ACTIVE
							|| (state.phase == MalevolentShrineEntity.PHASE_EMERGING && rise > 0.30f)) {
						emitShrineRadialBeams(pose, consumer, state.ageTicks);
					}
				} finally {
					atlasOn = false;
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
			float elev = (hash01(i * 41 + 7) - 0.12f) * 0.70f;
			float len = 26.0f + hash01(i * 73 + 19) * 30.0f;
			float w0 = 0.45f;
			float w1 = 2.6f + hash01(i * 19 + 5) * 2.2f;

			float dx = Mth.cos(angle) * Mth.cos(elev);
			float dy = Mth.sin(elev);
			float dz = Mth.sin(angle) * Mth.cos(elev);
			float px = -Mth.sin(angle);
			float pz = Mth.cos(angle);

			float sx = dx * 2.5f;
			float sy = 4.05f + dy * 2.5f;
			float sz = dz * 2.5f;
			float ex = dx * len;
			float ey = 4.05f + dy * len;
			float ez = dz * len;

			int r = (i % 4 == 0) ? 255 : 220;
			int g = (i % 4 == 0) ? 72 : 16;
			int b = (i % 4 == 0) ? 26 : 30;
			int a0 = Math.round(112.0f * pulse);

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
			// Durée lisible de 0.45s à 1.00s par coupure (9 à 20 ticks) pour voir chaque lame fendre l'écran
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
				float localR = 3.5f + Mth.sqrt(rNorm) * 38.0f;
				cx = pox + Mth.cos(angle) * localR;
				cz = poz + Mth.sin(angle) * localR;
				cy = poy - 8.0f + hash01(seed + 3) * 34.0f;
				baseLen = 18.0f + hash01(seed + 7) * 34.0f;
				baseThick = 0.28f + hash01(seed + 8) * 0.32f;
			} else if (i < 180) {
				float arenaR = 6.0f + Mth.sqrt(rNorm) * 190.0f;
				cx = Mth.cos(angle) * arenaR;
				cz = Mth.sin(angle) * arenaR;
				cy = -22.0f + hash01(seed + 3) * 68.0f;
				baseLen = 28.0f + hash01(seed + 7) * 52.0f;
				baseThick = arenaR < 55.0f ? 0.38f : (arenaR < 125.0f ? 0.58f : 0.82f);
			} else {
				float skyR = 14.0f + Mth.sqrt(rNorm) * 182.0f;
				cx = Mth.cos(angle) * skyR;
				cz = Mth.sin(angle) * skyR;
				cy = 10.0f + hash01(seed + 3) * 78.0f;
				baseLen = 70.0f + hash01(seed + 7) * 90.0f;
				baseThick = 0.85f + hash01(seed + 8) * 0.85f;
			}

			float distSq = cx * cx + cz * cz;
			if (distSq > 198.0f * 198.0f) {
				float inv = 198.0f / Mth.sqrt(distSq);
				cx *= inv;
				cz *= inv;
			}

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

	// =========================================================================
	// TEMPLE v2 — Sanctuaire des Malveillances (réf. : temple rouge sang, gueule béante, cornes, lanternes bleues)
	//   Textures : atlas shrine_atlas.png (4x4 tuiles de 128 px, multiplié par la couleur des sommets)
	//   Animation : émergence en 4 temps, respiration, mâchoire, langue, lanternes, arbres, cloches, braises
	// =========================================================================

	private static final float TAU = (float) (Math.PI * 2.0);

	private static final int T_WHITE = 0;
	private static final int T_LACQUER = 1;
	private static final int T_ROOF = 2;
	private static final int T_ROCK = 3;
	private static final int T_BONE = 4;
	private static final int T_FLESH = 5;
	private static final int T_GOLD = 6;
	private static final int T_BARK = 7;
	private static final int T_HORN = 8;

	// Contexte d'animation : renseigné au début de chaque lambda de rendu (thread de rendu uniquement)
	private static boolean atlasOn;
	private static int curTile;
	private static float aT;
	private static float aE;
	private static float aDying;
	private static float aAlive = 1.0f;
	private static float aJaw = 1.0f;
	private static float aBeat;
	private static int aLod;

	private static void tile(int t) {
		curTile = t;
	}

	private static int cl(float v) {
		return Math.max(0, Math.min(255, Math.round(v)));
	}

	private static int lerpI(int a, int b, float t) {
		return Math.round(Mth.lerp(t, (float) a, (float) b));
	}

	private static float lowerShift() {
		return Math.max(-0.45f, (1.0f - aJaw) * 2.4f);
	}

	private static float hornGrow(float stagger) {
		float g = Mth.clamp((aE - 8.0f - stagger) / 18.0f, 0.0f, 1.0f);
		g = g * g * (3.0f - 2.0f * g);
		return g * (1.0f - aDying * 0.35f);
	}

	private static void setupAnim(ShrineRenderState s) {
		aT = s.ageTicks;
		aE = s.emergeTicks;
		aDying = s.phase == MalevolentShrineEntity.PHASE_COLLAPSING ? Mth.clamp(1.0f - s.riseProgress, 0.0f, 1.0f) : 0.0f;
		aAlive = 1.0f - aDying;

		float horiz = Mth.sqrt(s.playerOffsetX * s.playerOffsetX + s.playerOffsetZ * s.playerOffsetZ);
		aLod = horiz < 48.0f ? 0 : (horiz < 110.0f ? 1 : 2);

		// Mâchoire : fermée -> « rugissement » avec dépassement, puis respiration lente + mastication discrète
		float open;
		if (aE < 3.0f) {
			open = 0.0f;
		} else {
			float x = Mth.clamp((aE - 3.0f) / 16.0f, 0.0f, 1.0f) - 1.0f;
			open = 1.0f + 2.70158f * x * x * x + 1.70158f * x * x;
		}
		float idle = 0.5f + 0.5f * Mth.sin(aT * 0.075f);
		float chew = aE > 22.0f ? Mth.sin(aT * 0.31f) * 0.012f : 0.0f;
		aJaw = Math.max(0.0f, open * (0.92f + 0.08f * idle) + chew);
		aJaw *= 1.0f - aDying * 0.92f;

		// Battement de coeur (double pulsation toutes les 1,3 s)
		float p = (aT % 26.0f) / 26.0f;
		float d1 = (p - 0.05f) / 0.045f;
		float d2 = (p - 0.24f) / 0.055f;
		aBeat = Math.min(1.0f, (float) (Math.exp(-d1 * d1) + 0.6 * Math.exp(-d2 * d2)));
	}

	private static void buildOpaqueShrineGeometry(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_WHITE);
		emitDarkWaterMirrorBase(pose, c);
		emitSkullMoundPlinth(pose, c);
		emitBlackHornClusters(pose, c);
		emitThornPetals(pose, c);
		emitSkullCrown(pose, c);
		emitPillarsAndBrackets(pose, c);
		emitMainSanctuaryMaws(pose, c);
		emitLateralSideJaws(pose, c);
		emitAtticAndGablePediment(pose, c);
		emitCurvedPagodaRoof(pose, c, 7.30f, 12.60f, 3.05f, 1.38f, 11, true, 5, 0.0f);
		emitCurvedPagodaRoof(pose, c, 10.95f, 9.60f, 2.95f, 1.12f, 7, false, 4, 9.0f);
		emitEaveBells(pose, c);
		emitRoofFinial(pose, c);
		emitGnarledTreeWithLanternFrames(pose, c, -1.0f);
		emitGnarledTreeWithLanternFrames(pose, c, 1.0f);
	}

	private static void buildEmissiveShrineGlow(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_WHITE);
		float pulse = (0.80f + 0.14f * Mth.sin(aT * 0.16f) + 0.34f * aBeat) * (0.20f + 0.80f * aAlive);

		emitMawEmissiveInterior(pose, c, 1.0f, pulse);
		emitMawEmissiveInterior(pose, c, -1.0f, pulse);

		// Fente rouge des mâchoires latérales & petite bouche du pignon
		int sideR = cl(175.0f * pulse);
		float ls = lowerShift() * 0.55f;
		emitBox(pose, c, -3.55f, 4.45f + ls * 0.5f, 0.0f, 0.30f, 0.72f, 2.35f, sideR, 14, 28, 225);
		emitBox(pose, c, 3.55f, 4.45f + ls * 0.5f, 0.0f, 0.30f, 0.72f, 2.35f, sideR, 14, 28, 225);
		int gableR = cl(165.0f * pulse);
		emitBox(pose, c, 0.0f, 8.26f, 2.52f, 1.55f, 0.42f, 0.14f, gableR, 12, 24, 215);
		emitBox(pose, c, 0.0f, 8.26f, -2.52f, 1.55f, 0.42f, 0.14f, gableR, 12, 24, 215);

		emitSkullCrownEyesGlow(pose, c, pulse);
		emitTreeLanternsGlow(pose, c, -1.0f);
		emitTreeLanternsGlow(pose, c, 1.0f);
		emitWaterReflectionsAndRipples(pose, c, pulse);
		emitEmergenceShock(pose, c, pulse);
		emitEmbers(pose, c);
	}

	// --- PARTIE 1 : NAPPE D'EAU SOMBRE ---
	private static void emitDarkWaterMirrorBase(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_WHITE);
		emitDiscSlice(pose, c, 0.0f, 0.042f, 0.0f, 9.6f, 20, 6, 5, 10, 226);
		emitDiscSlice(pose, c, 0.0f, 0.048f, 0.0f, 7.1f, 20, 12, 8, 14, 244);
		emitDiscSlice(pose, c, 0.0f, 0.052f, 0.0f, 4.6f, 20, 20, 8, 14, 250);
	}

	// --- PARTIE 2 : SOCLE ROCAILLEUX, GRADINS, CORNES NOIRES, ÉPINES-PÉTALES ---
	private static void emitSkullMoundPlinth(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_ROCK);
		emitTaperedSegment(pose, c, 0.0f, 0.0f, 0.0f, 6.20f, 5.15f, 0.0f, 0.58f, 0.0f, 5.75f, 4.75f,
			8, 30, 20, 24, 44, 28, 32, false, true);
		emitTaperedSegment(pose, c, 0.0f, 0.58f, 0.0f, 5.35f, 4.35f, 0.0f, 1.24f, 0.0f, 4.85f, 4.05f,
			8, 40, 24, 30, 58, 28, 36, false, true);
		emitBox(pose, c, 0.0f, 1.54f, 0.0f, 8.20f, 0.58f, 7.10f, 58, 22, 28, 255);
		emitBox(pose, c, 0.0f, 1.84f, 0.0f, 7.60f, 0.14f, 6.60f, 84, 24, 32, 255);

		for (int step = 0; step < 3; step++) {
			float y = 0.24f + step * 0.48f;
			float zOff = 4.95f - step * 0.62f;
			int shade = 34 + step * 10;
			emitBox(pose, c, 0.0f, y, zOff, 3.60f, 0.46f, 0.72f, shade + 14, shade, shade + 6, 255);
			emitBox(pose, c, 0.0f, y, -zOff, 3.60f, 0.46f, 0.72f, shade + 14, shade, shade + 6, 255);
		}

		float[][] rockButtresses = {
			{ -5.1f, 2.8f, 0.95f, 1.55f }, { 5.1f, 2.8f, 0.95f, 1.55f },
			{ -5.4f, 0.2f, 1.05f, 1.65f }, { 5.4f, 0.2f, 1.05f, 1.65f },
			{ -5.0f, -2.6f, 0.95f, 1.45f }, { 5.0f, -2.6f, 0.95f, 1.45f },
			{ -3.8f, 4.4f, 0.80f, 1.25f }, { 3.8f, 4.4f, 0.80f, 1.25f },
			{ -3.8f, -4.4f, 0.80f, 1.25f }, { 3.8f, -4.4f, 0.80f, 1.25f }
		};
		int bi = 0;
		for (float[] rb : rockButtresses) {
			float bx = rb[0];
			float bz = rb[1];
			float rad = rb[2];
			float h = rb[3];
			int j = Math.round((hash01(bi * 19 + 3) - 0.5f) * 16.0f);
			bi++;
			emitTaperedSegment(pose, c,
				bx * 1.04f, 0.05f, bz * 1.04f, rad, rad * 0.85f,
				bx * 0.90f, h, bz * 0.90f, rad * 0.42f, rad * 0.36f,
				5, 34 + j, 20, 26, 58 + j, 34, 40, false, true);
		}
	}

	private static void emitBezierHorn(
		PoseStack.Pose pose, VertexConsumer c,
		float p0x, float p0y, float p0z,
		float p1x, float p1y, float p1z,
		float p2x, float p2y, float p2z,
		float rad, int segs,
		int r0, int g0, int b0, int r1, int g1, int b1, boolean tipCap
	) {
		float prevX = p0x, prevY = p0y, prevZ = p0z, prevR = rad;
		for (int i = 1; i <= segs; i++) {
			float t = i / (float) segs;
			float inv = 1.0f - t;
			float nx = inv * inv * p0x + 2.0f * inv * t * p1x + t * t * p2x;
			float ny = inv * inv * p0y + 2.0f * inv * t * p1y + t * t * p2y;
			float nz = inv * inv * p0z + 2.0f * inv * t * p1z + t * t * p2z;
			float nr = Math.max(0.012f, rad * (1.0f - t * 0.94f));
			float f0 = (i - 1) / (float) segs;
			emitTaperedSegment(pose, c,
				prevX, prevY, prevZ, prevR, prevR,
				nx, ny, nz, nr, nr,
				5, lerpI(r0, r1, f0), lerpI(g0, g1, f0), lerpI(b0, b1, f0),
				lerpI(r0, r1, t), lerpI(g0, g1, t), lerpI(b0, b1, t),
				false, tipCap && i == segs);
			prevX = nx;
			prevY = ny;
			prevZ = nz;
			prevR = nr;
		}
	}

	/** Grappes de cornes noires dressées aux flancs du monticule (comme sur l'image de référence). */
	private static void emitBlackHornClusters(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_HORN);
		// x, z, hauteur, dirX, dirZ, rayon  (quart +X/+Z, symétrisé sur les 4 quarts)
		float[][] base = {
			{ 5.9f, 3.4f, 2.6f, 0.7f, 0.5f, 0.30f },
			{ 6.6f, 1.6f, 3.5f, 0.9f, 0.1f, 0.34f },
			{ 5.2f, 4.5f, 1.7f, 0.3f, 0.9f, 0.24f },
			{ 6.1f, -0.6f, 2.2f, 0.8f, -0.4f, 0.27f }
		};
		int idx = 0;
		for (float sx : new float[] { -1.0f, 1.0f }) {
			for (float sz : new float[] { -1.0f, 1.0f }) {
				for (float[] b : base) {
					if (aLod >= 2 && (idx & 1) == 1) {
						idx++;
						continue;
					}
					float g = hornGrow(2.0f + idx * 1.1f);
					idx++;
					if (g <= 0.02f) {
						continue;
					}
					float x = b[0] * sx;
					float z = b[1] * sz;
					float h = b[2] * g;
					float dx = b[3] * sx;
					float dz = b[4] * sz;
					float sway = Mth.sin(aT * 0.07f + idx) * 0.06f * h;
					emitBezierHorn(pose, c,
						x, 0.55f, z,
						x + dx * h * 0.30f, 0.55f + h * 0.78f, z + dz * h * 0.30f,
						x + dx * h * 0.60f + sway, 0.55f + h, z + dz * h * 0.60f,
						b[5], 4, 16, 9, 13, 78, 30, 36, true);
				}
			}
		}
	}

	/** Éventail d'épines-pétales rouge sombre devant les deux gueules (respire doucement). */
	private static void emitThornPetals(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_FLESH);
		int n = aLod >= 2 ? 5 : 9;
		for (float zs : new float[] { 1.0f, -1.0f }) {
			for (int i = 0; i < n; i++) {
				float t = (i + 0.5f) / n * 2.0f - 1.0f;
				if (Math.abs(t) < 0.18f) {
					continue;
				}
				int seed = i * 37 + (zs > 0.0f ? 101 : 202);
				float grow = hornGrow(4.0f + i * 0.8f);
				if (grow <= 0.02f) {
					continue;
				}
				float h = (1.5f + hash01(seed) * 1.1f) * grow;
				float lean = 0.5f + hash01(seed + 5) * 0.5f;
				float sway = Mth.sin(aT * 0.06f + i * 0.9f) * 0.10f;
				float bx = t * 4.1f;
				float bz = zs * (5.05f + (1.0f - t * t) * 0.55f);
				float outX = t * 0.55f;
				float mx = bx + outX * 0.5f + sway * 0.5f;
				float my = 0.60f + h * 0.55f;
				float mz = bz + zs * lean * 0.55f;
				float ex = bx + outX + sway;
				float ey = 0.60f + h;
				float ez = bz + zs * lean * 1.15f;
				emitTaperedSegment(pose, c, bx, 0.55f, bz, 0.30f, 0.07f, mx, my, mz, 0.20f, 0.06f,
					4, 56, 8, 16, 96, 16, 28, false, false);
				emitTaperedSegment(pose, c, mx, my, mz, 0.20f, 0.06f, ex, ey, ez, 0.02f, 0.015f,
					4, 96, 16, 28, 200, 80, 94, false, true);
			}
		}
	}

	private static final float[][] SKULL_PLACEMENTS = {
		{ -1.48f, 1.02f, 4.65f, -0.18f, 0.88f },
		{  1.48f, 1.02f, 4.65f,  0.18f, 0.88f },
		{ -2.95f, 1.32f, 4.18f, -0.45f, 1.02f },
		{  2.95f, 1.32f, 4.18f,  0.45f, 1.02f },
		{ -4.35f, 1.26f, 3.05f, -0.92f, 0.98f },
		{  4.35f, 1.26f, 3.05f,  0.92f, 0.98f },
		{ -4.85f, 1.15f, 0.65f, -1.45f, 0.94f },
		{  4.85f, 1.15f, 0.65f,  1.45f, 0.94f },
		{ -4.40f, 1.22f, -2.45f, -2.25f, 0.95f },
		{  4.40f, 1.22f, -2.45f,  2.25f, 0.95f },
		{ -2.45f, 1.28f, -4.25f, -2.85f, 0.96f },
		{  2.45f, 1.28f, -4.25f,  2.85f, 0.96f }
	};

	private static void emitSkullCrown(PoseStack.Pose pose, VertexConsumer c) {
		for (int i = 0; i < SKULL_PLACEMENTS.length; i++) {
			float[] s = SKULL_PLACEMENTS[i];
			emitSculptedDemonSkull(pose, c, s[0], s[1], s[2], s[3], s[4]);
		}
	}

	private static void emitSculptedDemonSkull(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz, float yawRad, float scale
	) {
		float sin = Mth.sin(yawRad);
		float cos = Mth.cos(yawRad);
		tile(T_BONE);

		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			0.0f, 0.08f * scale, -0.35f * scale, 0.56f * scale, 0.44f * scale,
			0.0f, 0.14f * scale, 0.22f * scale, 0.48f * scale, 0.36f * scale,
			6, 168, 148, 140, 196, 178, 168);
		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			0.0f, 0.06f * scale, 0.15f * scale, 0.40f * scale, 0.28f * scale,
			0.0f, -0.22f * scale, 0.84f * scale, 0.19f * scale, 0.14f * scale,
			6, 192, 174, 164, 152, 134, 128);
		// Mâchoire inférieure entrouverte
		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			0.0f, -0.10f * scale, 0.10f * scale, 0.30f * scale, 0.20f * scale,
			0.0f, -0.34f * scale, 0.66f * scale, 0.14f * scale, 0.10f * scale,
			5, 150, 132, 124, 176, 158, 150);

		tile(T_WHITE);
		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			-0.23f * scale, 0.06f * scale, 0.26f * scale, 0.13f * scale, 0.11f * scale,
			-0.26f * scale, 0.04f * scale, 0.42f * scale, 0.10f * scale, 0.08f * scale,
			4, 14, 10, 14, 10, 8, 10);
		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			0.23f * scale, 0.06f * scale, 0.26f * scale, 0.13f * scale, 0.11f * scale,
			0.26f * scale, 0.04f * scale, 0.42f * scale, 0.10f * scale, 0.08f * scale,
			4, 14, 10, 14, 10, 8, 10);
		emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
			0.0f, -0.13f * scale, 0.68f * scale, 0.07f * scale, 0.06f * scale,
			0.0f, -0.18f * scale, 0.83f * scale, 0.05f * scale, 0.04f * scale,
			4, 16, 10, 14, 12, 8, 10);

		tile(T_HORN);
		for (float side : new float[] { -1.0f, 1.0f }) {
			float[][] pts = {
				{ side * 0.42f * scale, 0.24f * scale, -0.04f * scale, 0.16f * scale },
				{ side * 0.84f * scale, 0.22f * scale, 0.12f * scale, 0.13f * scale },
				{ side * 1.12f * scale, 0.48f * scale, 0.34f * scale, 0.09f * scale },
				{ side * 1.06f * scale, 0.86f * scale, 0.42f * scale, 0.05f * scale },
				{ side * 0.86f * scale, 1.18f * scale, 0.34f * scale, 0.014f * scale }
			};
			for (int k = 0; k < pts.length - 1; k++) {
				int r0 = 76 + k * 28;
				int g0 = 64 + k * 26;
				int b0 = 62 + k * 24;
				int r1 = 76 + (k + 1) * 28;
				int g1 = 64 + (k + 1) * 26;
				int b1 = 62 + (k + 1) * 24;
				emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
					pts[k][0], pts[k][1], pts[k][2], pts[k][3], pts[k][3],
					pts[k + 1][0], pts[k + 1][1], pts[k + 1][2], pts[k + 1][3], pts[k + 1][3],
					5, r0, g0, b0, r1, g1, b1);
			}
		}
	}

	private static void emitSkullCrownEyesGlow(PoseStack.Pose pose, VertexConsumer c, float pulse) {
		for (int i = 0; i < SKULL_PLACEMENTS.length; i++) {
			float[] s = SKULL_PLACEMENTS[i];
			float flick = 0.72f + 0.28f * Mth.sin(aT * 0.37f + i * 1.9f) * Mth.sin(aT * 0.13f + i);
			int eyeR = cl(190.0f * pulse * flick);
			float cx = s[0];
			float cy = s[1];
			float cz = s[2];
			float sin = Mth.sin(s[3]);
			float cos = Mth.cos(s[3]);
			float sc = s[4];
			emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
				-0.25f * sc, 0.05f * sc, 0.36f * sc, 0.06f * sc, 0.05f * sc,
				-0.26f * sc, 0.05f * sc, 0.43f * sc, 0.04f * sc, 0.035f * sc,
				4, eyeR, 18, 26, eyeR, 14, 22);
			emitOrientedTapered(pose, c, cx, cy, cz, sin, cos,
				0.25f * sc, 0.05f * sc, 0.36f * sc, 0.06f * sc, 0.05f * sc,
				0.26f * sc, 0.05f * sc, 0.43f * sc, 0.04f * sc, 0.035f * sc,
				4, eyeR, 18, 26, eyeR, 14, 22);
		}
	}

	// --- PARTIE 3 : PILIERS LAQUÉS, CONSOLES, NEZ DE DRAGON & LINTEAU OR ---
	private static void emitPillarsAndBrackets(PoseStack.Pose pose, VertexConsumer c) {
		float[][] cornerPillars = { { -3.35f, -3.05f }, { 3.35f, -3.05f }, { -3.35f, 3.05f }, { 3.35f, 3.05f } };
		for (float[] p : cornerPillars) {
			float px = p[0];
			float pz = p[1];
			tile(T_ROCK);
			emitTaperedSegment(pose, c, px, 1.85f, pz, 0.62f, 0.62f, px, 2.30f, pz, 0.50f, 0.50f,
				8, 30, 20, 24, 44, 28, 34, false, true);
			tile(T_LACQUER);
			emitTaperedSegment(pose, c, px, 2.28f, pz, 0.44f, 0.44f, px, 6.62f, pz, 0.40f, 0.40f,
				8, 84, 10, 16, 150, 22, 30, false, false);
			tile(T_GOLD);
			emitTaperedSegment(pose, c, px, 6.46f, pz, 0.46f, 0.46f, px, 6.64f, pz, 0.46f, 0.46f,
				8, 198, 150, 48, 224, 174, 62, true, true);

			tile(T_LACQUER);
			emitBox(pose, c, px, 6.72f, pz, 1.06f, 0.22f, 1.06f, 44, 14, 20, 255);
			emitBox(pose, c, px, 6.95f, pz, 1.48f, 0.22f, 0.72f, 104, 16, 24, 255);
			emitBox(pose, c, px, 6.95f, pz, 0.72f, 0.22f, 1.48f, 104, 16, 24, 255);
			emitBox(pose, c, px, 7.18f, pz, 1.92f, 0.24f, 1.92f, 84, 14, 20, 255);

			// Nez de dragon (kibana) : poutre qui s'enroule vers le ciel sous l'angle du toit
			float ox = Math.signum(px);
			float oz = Math.signum(pz);
			tile(T_GOLD);
			emitBezierHorn(pose, c,
				px + ox * 0.55f, 6.95f, pz + oz * 0.55f,
				px + ox * 1.75f, 6.70f, pz + oz * 1.75f,
				px + ox * 2.35f, 7.65f, pz + oz * 2.35f,
				0.20f, 4, 74, 14, 20, 222, 172, 60, true);
		}

		tile(T_LACQUER);
		for (float sx : new float[] { -3.55f, 3.55f }) {
			emitTaperedSegment(pose, c, sx, 1.85f, 0.0f, 0.42f, 0.42f, sx, 6.75f, 0.0f, 0.34f, 0.34f,
				8, 72, 10, 16, 118, 20, 28, false, false);
			emitBox(pose, c, sx, 7.00f, 0.0f, 1.15f, 0.42f, 1.35f, 80, 14, 20, 255);
		}

		emitBox(pose, c, -3.45f, 6.55f, 0.0f, 0.56f, 0.50f, 6.20f, 108, 16, 24, 255);
		emitBox(pose, c, 3.45f, 6.55f, 0.0f, 0.56f, 0.50f, 6.20f, 108, 16, 24, 255);

		for (float sz : new float[] { 3.05f, -3.05f }) {
			float outDir = sz > 0.0f ? 1.0f : -1.0f;
			tile(T_LACQUER);
			emitBox(pose, c, 0.0f, 6.50f, sz, 6.95f, 0.52f, 0.58f, 116, 16, 24, 255);
			emitBox(pose, c, 0.0f, 7.06f, sz, 7.35f, 0.34f, 0.72f, 70, 12, 18, 255);
			float fz = sz + outDir * 0.31f;
			emitBox(pose, c, 0.0f, 6.50f, fz, 2.55f, 0.36f, 0.10f, 22, 10, 14, 255);
			tile(T_GOLD);
			emitBox(pose, c, 0.0f, 6.50f, fz + outDir * 0.04f, 2.38f, 0.14f, 0.08f, 218, 168, 52, 255);
			emitBox(pose, c, 0.0f, 6.62f, fz + outDir * 0.04f, 1.65f, 0.08f, 0.08f, 242, 198, 78, 255);
			emitBox(pose, c, 0.0f, 6.38f, fz + outDir * 0.04f, 1.65f, 0.08f, 0.08f, 242, 198, 78, 255);
			emitBox(pose, c, 0.0f, 6.50f, fz + outDir * 0.07f, 0.44f, 0.32f, 0.08f, 248, 212, 98, 255);
		}
	}

	// --- PARTIE 4 : GUEULES (dents, gencives, lèvres) ---
	private static void emitMainSanctuaryMaws(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_WHITE);
		emitBox(pose, c, 0.0f, 4.05f, 0.0f, 5.85f, 4.45f, 2.75f, 8, 5, 8, 255);
		emitBox(pose, c, -2.78f, 4.05f, 0.0f, 0.48f, 4.45f, 5.15f, 22, 10, 14, 255);
		emitBox(pose, c, 2.78f, 4.05f, 0.0f, 0.48f, 4.45f, 5.15f, 22, 10, 14, 255);

		emitSingleFaceJaw(pose, c, 1.0f);
		emitSingleFaceJaw(pose, c, -1.0f);
		emitLips(pose, c, 1.0f);
		emitLips(pose, c, -1.0f);
	}

	private static void emitSingleFaceJaw(PoseStack.Pose pose, VertexConsumer c, float zSign) {
		float ls = lowerShift();
		int archSteps = 10;
		float maxHalfW = 2.68f;
		tile(T_FLESH);
		for (int i = 0; i < archSteps; i++) {
			float t0 = (i / (float) archSteps) * 2.0f - 1.0f;
			float t1 = ((i + 1) / (float) archSteps) * 2.0f - 1.0f;
			float x0 = t0 * maxHalfW;
			float x1 = t1 * maxHalfW;
			float upY0 = 5.88f - t0 * t0 * 1.48f;
			float upY1 = 5.88f - t1 * t1 * 1.48f;
			float upZ0 = zSign * (2.68f - t0 * t0 * 0.92f);
			float upZ1 = zSign * (2.68f - t1 * t1 * 0.92f);
			emitTaperedSegment(pose, c,
				x0, upY0 + 0.14f, upZ0, 0.34f, 0.30f,
				x1, upY1 + 0.14f, upZ1, 0.34f, 0.30f,
				5, 78, 12, 22, 98, 16, 28, true, true);

			float loY0 = 2.04f + t0 * t0 * 0.62f + ls;
			float loY1 = 2.04f + t1 * t1 * 0.62f + ls;
			float loZ0 = zSign * (2.62f - t0 * t0 * 0.85f);
			float loZ1 = zSign * (2.62f - t1 * t1 * 0.85f);
			emitTaperedSegment(pose, c,
				x0, loY0 - 0.10f, loZ0, 0.32f, 0.28f,
				x1, loY1 - 0.10f, loZ1, 0.32f, 0.28f,
				5, 70, 12, 20, 90, 16, 26, true, true);
		}

		tile(T_BONE);
		int toothCount = 12;
		for (int k = 0; k < toothCount; k++) {
			float u = (k + 0.5f) / toothCount;
			float t = u * 2.0f - 1.0f;
			float absT = Math.abs(t);
			float tx = t * maxHalfW * 0.94f;
			boolean isCanine = (k == 2 || k == 9);
			boolean isIncisor = (k >= 4 && k <= 7);
			int seed = k * 31 + (zSign > 0.0f ? 5 : 9);
			float jit = hash01(seed);
			float tilt = (hash01(seed + 3) - 0.5f) * 0.10f;

			float upGumY = 5.82f - t * t * 1.44f;
			float upZ = zSign * (2.66f - t * t * 0.90f);
			float upLen = (isIncisor ? 0.72f : (isCanine ? 0.94f : 0.62f)) * (0.90f + 0.22f * jit);
			float upRootW = isIncisor ? 0.23f : (isCanine ? 0.20f : 0.20f);
			float upTipW = isCanine ? 0.050f : (isIncisor ? 0.17f : 0.13f);
			int rootC = Math.round(176.0f - absT * 28.0f);
			int tipC = Math.round(240.0f - absT * 24.0f);
			emitTaperedSegment(pose, c,
				tx, upGumY + 0.04f, upZ, upRootW, 0.17f,
				tx * 0.985f + tilt, upGumY - upLen, upZ - zSign * 0.06f, upTipW, 0.08f,
				4, rootC, rootC - 22, rootC - 24, tipC, tipC - 8, tipC - 12, false, true);

			float loGumY = 2.08f + t * t * 0.60f + ls;
			float loZ = zSign * (2.60f - t * t * 0.84f);
			float loLen = (isIncisor ? 0.56f : (isCanine ? 0.74f : 0.50f)) * (0.90f + 0.22f * hash01(seed + 7));
			float loRootW = isIncisor ? 0.21f : 0.18f;
			float loTipW = isCanine ? 0.045f : 0.15f;
			emitTaperedSegment(pose, c,
				tx, loGumY - 0.04f, loZ, loRootW, 0.16f,
				tx * 0.985f - tilt, loGumY + loLen, loZ - zSign * 0.05f, loTipW, 0.07f,
				4, rootC - 6, rootC - 26, rootC - 28, tipC - 4, tipC - 12, tipC - 16, false, true);
		}
	}

	/** Lèvres charnues autour des gueules + commissures qui suivent la mâchoire. */
	private static void emitLips(PoseStack.Pose pose, VertexConsumer c, float zSign) {
		tile(T_FLESH);
		float ls = lowerShift();
		int steps = aLod >= 2 ? 5 : 8;
		float maxHalfW = 2.68f;
		for (int i = 0; i < steps; i++) {
			float t0 = (i / (float) steps) * 2.0f - 1.0f;
			float t1 = ((i + 1) / (float) steps) * 2.0f - 1.0f;
			float x0 = t0 * maxHalfW;
			float x1 = t1 * maxHalfW;
			float uy0 = 5.88f - t0 * t0 * 1.48f + 0.42f;
			float uy1 = 5.88f - t1 * t1 * 1.48f + 0.42f;
			float uz0 = zSign * (2.68f - t0 * t0 * 0.92f + 0.24f);
			float uz1 = zSign * (2.68f - t1 * t1 * 0.92f + 0.24f);
			emitTaperedSegment(pose, c, x0, uy0, uz0, 0.30f, 0.26f, x1, uy1, uz1, 0.30f, 0.26f,
				6, 168, 92, 100, 198, 120, 126, false, false);

			float ly0 = 2.04f + t0 * t0 * 0.62f - 0.34f + ls;
			float ly1 = 2.04f + t1 * t1 * 0.62f - 0.34f + ls;
			float lz0 = zSign * (2.62f - t0 * t0 * 0.85f + 0.22f);
			float lz1 = zSign * (2.62f - t1 * t1 * 0.85f + 0.22f);
			emitTaperedSegment(pose, c, x0, ly0, lz0, 0.28f, 0.25f, x1, ly1, lz1, 0.28f, 0.25f,
				6, 156, 84, 92, 188, 110, 116, false, false);
		}
		for (float xs : new float[] { -1.0f, 1.0f }) {
			float topY = 4.82f;
			float botY = 2.32f + ls;
			float midY = (topY + botY) * 0.5f;
			emitTaperedSegment(pose, c, xs * 2.70f, topY, zSign * 2.00f, 0.30f, 0.26f,
				xs * 3.12f, midY, zSign * 2.12f, 0.44f, 0.40f,
				6, 170, 94, 100, 206, 128, 132, true, true);
			emitTaperedSegment(pose, c, xs * 3.12f, midY, zSign * 2.12f, 0.44f, 0.40f,
				xs * 2.70f, botY, zSign * 2.00f, 0.28f, 0.24f,
				6, 206, 128, 132, 158, 86, 94, true, true);
		}
	}

	private static void emitMawEmissiveInterior(PoseStack.Pose pose, VertexConsumer c, float zSign, float pulse) {
		if (aJaw < 0.04f) {
			return;
		}
		float ls = lowerShift();
		int palR = cl(145.0f * pulse);
		emitBox(pose, c, 0.0f, 4.15f, zSign * 1.48f, 4.10f, 3.05f, 0.18f, palR, 8, 22, 220);

		// Anneaux de gorge : une onde rouge qui s'enfonce dans la gueule (effet « avale »)
		for (int k = 0; k < 3; k++) {
			float sc = 1.0f - k * 0.24f;
			float wave = 0.5f + 0.5f * Mth.sin(aT * 0.20f - k * 1.25f);
			int a = cl((60.0f + 130.0f * wave) * pulse * (1.0f - k * 0.18f) * Mth.clamp(aJaw, 0.0f, 1.0f));
			float w = 4.5f * sc;
			float h = 3.7f * sc;
			float z = zSign * (1.60f + 0.012f * k);
			float th = 0.16f;
			int rr = cl(235.0f * pulse);
			emitBox(pose, c, 0.0f, 4.15f + h * 0.5f, z, w, th, 0.05f, rr, 16, 34, a);
			emitBox(pose, c, 0.0f, 4.15f - h * 0.5f, z, w, th, 0.05f, rr, 16, 34, a);
			emitBox(pose, c, -w * 0.5f, 4.15f, z, th, h, 0.05f, rr, 16, 34, a);
			emitBox(pose, c, w * 0.5f, 4.15f, z, th, h, 0.05f, rr, 16, 34, a);
		}

		// Langue ondulante rouge -> magenta
		int n = aLod >= 2 ? 3 : 6;
		float baseY = 2.32f + ls * 0.85f + 0.06f * Mth.sin(aT * 0.05f);
		int rimR = cl(215.0f * pulse);
		int coreR = cl(252.0f * pulse);
		for (int i = 0; i < n; i++) {
			float f0 = i / (float) n;
			float f1 = (i + 1) / (float) n;
			float y0 = baseY + 0.80f * f0 + 0.11f * f0 * Mth.sin(aT * 0.16f - f0 * 3.4f);
			float y1 = baseY + 0.80f * f1 + 0.11f * f1 * Mth.sin(aT * 0.16f - f1 * 3.4f);
			float z0 = zSign * Mth.lerp(f0, 1.52f, 2.22f);
			float z1 = zSign * Mth.lerp(f1, 1.52f, 2.22f);
			float rx0 = Mth.lerp(f0, 2.05f, 1.30f);
			float rx1 = Mth.lerp(f1, 2.05f, 1.30f);
			float rz0 = Mth.lerp(f0, 0.55f, 0.30f);
			float rz1 = Mth.lerp(f1, 0.55f, 0.30f);
			emitTaperedSegment(pose, c, 0.0f, y0, z0, rx0, rz0, 0.0f, y1, z1, rx1, rz1,
				8, lerpI(rimR, coreR, f0), lerpI(14, 48, f0), lerpI(38, 86, f0),
				lerpI(rimR, coreR, f1), lerpI(14, 48, f1), lerpI(38, 86, f1), false, i == n - 1);
		}
		emitBox(pose, c, 0.0f, 3.45f + ls * 0.6f, zSign * 1.62f, 2.85f, 0.65f, 0.22f, cl(236.0f * pulse), 26, 62, 165);

		// Luette qui se balance
		float sw = Mth.sin(aT * 0.09f) * 0.16f;
		emitTaperedSegment(pose, c, 0.0f, 5.30f, zSign * 1.70f, 0.20f, 0.20f,
			sw * 0.5f, 4.78f, zSign * (1.74f + sw * 0.3f), 0.15f, 0.15f,
			6, cl(190.0f * pulse), 30, 60, cl(220.0f * pulse), 44, 78, false, false);
		emitTaperedSegment(pose, c, sw * 0.5f, 4.78f, zSign * (1.74f + sw * 0.3f), 0.15f, 0.15f,
			sw, 4.32f, zSign * (1.78f + sw * 0.5f), 0.06f, 0.06f,
			6, cl(220.0f * pulse), 44, 78, cl(250.0f * pulse), 70, 100, false, true);
	}

	private static void emitLateralSideJaws(PoseStack.Pose pose, VertexConsumer c) {
		float ls = lowerShift() * 0.55f;
		for (float xSign : new float[] { -1.0f, 1.0f }) {
			float innerX = xSign * 3.15f;
			tile(T_WHITE);
			emitBox(pose, c, xSign * 3.50f, 4.45f, 0.0f, 0.55f, 1.75f, 2.85f, 10, 6, 10, 255);

			int sideTeeth = aLod >= 2 ? 3 : 6;
			for (int i = 0; i < sideTeeth; i++) {
				float t = ((i + 0.5f) / sideTeeth) * 2.0f - 1.0f;
				float tz = t * 1.28f;
				float arcX = xSign * (4.38f - t * t * 0.92f);
				float upY = 5.42f - t * t * 0.38f;
				float loY = 3.48f + t * t * 0.36f + ls;

				tile(T_FLESH);
				emitTaperedSegment(pose, c,
					innerX, upY + 0.16f, tz, 0.24f, 0.26f,
					arcX, upY + 0.06f, tz, 0.20f, 0.22f,
					4, 70, 12, 20, 92, 16, 26, false, true);
				emitTaperedSegment(pose, c,
					innerX, loY - 0.16f, tz, 0.24f, 0.26f,
					arcX, loY - 0.06f, tz, 0.20f, 0.22f,
					4, 66, 12, 18, 86, 16, 24, false, true);
				tile(T_BONE);
				emitTaperedSegment(pose, c,
					arcX, upY, tz, 0.14f, 0.18f,
					arcX + xSign * 0.10f, upY - 0.58f, tz, 0.08f, 0.12f,
					4, 178, 160, 152, 232, 220, 212, false, true);
				emitTaperedSegment(pose, c,
					arcX, loY, tz, 0.13f, 0.17f,
					arcX + xSign * 0.08f, loY + 0.52f, tz, 0.07f, 0.11f,
					4, 172, 154, 146, 226, 214, 204, false, true);
			}
		}
	}

	// --- PARTIE 4B : SECOND ÉTAGE, PETITE BOUCHE DU PIGNON & FRONTON DORÉ ---
	private static void emitAtticAndGablePediment(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_LACQUER);
		emitBox(pose, c, 0.0f, 9.55f, 0.0f, 5.45f, 3.05f, 5.15f, 34, 12, 18, 255);
		for (float zSign : new float[] { 1.0f, -1.0f }) {
			float wallZ = zSign * 2.58f;
			if (aLod < 2) {
				for (int lx = -3; lx <= 3; lx++) {
					emitBox(pose, c, lx * 0.62f, 9.45f, wallZ, 0.08f, 2.25f, 0.10f, 56, 16, 20, 255);
				}
				for (int ly = 0; ly < 4; ly++) {
					emitBox(pose, c, 0.0f, 8.85f + ly * 0.52f, wallZ, 4.30f, 0.08f, 0.10f, 56, 16, 20, 255);
				}
			}

			float gz = zSign * 2.66f;
			tile(T_WHITE);
			emitBox(pose, c, 0.0f, 8.26f, gz - zSign * 0.10f, 1.85f, 0.72f, 0.24f, 10, 6, 10, 255);
			tile(T_BONE);
			int atticTeeth = 6;
			float atticLs = lowerShift() * 0.18f;
			for (int k = 0; k < atticTeeth; k++) {
				float t = ((k + 0.5f) / atticTeeth) * 2.0f - 1.0f;
				float tx = t * 0.78f;
				float upY = 8.60f - t * t * 0.10f;
				float loY = 7.92f + t * t * 0.08f + atticLs;
				emitTaperedSegment(pose, c,
					tx, upY, gz, 0.10f, 0.08f,
					tx, upY - 0.26f, gz, 0.07f, 0.05f,
					4, 180, 165, 158, 228, 218, 208, false, true);
				emitTaperedSegment(pose, c,
					tx, loY, gz, 0.09f, 0.08f,
					tx, loY + 0.24f, gz, 0.06f, 0.05f,
					4, 176, 160, 152, 224, 212, 202, false, true);
			}

			float apexY = 11.45f;
			float eaveY = 8.75f;
			float eaveHalfW = 2.85f;
			float gabZ = zSign * 2.82f;

			tile(T_LACQUER);
			quadDouble(pose, c,
				-eaveHalfW * 0.92f, eaveY + 0.08f, gabZ - zSign * 0.10f,
				eaveHalfW * 0.92f, eaveY + 0.08f, gabZ - zSign * 0.10f,
				0.0f, apexY - 0.12f, gabZ - zSign * 0.10f,
				0.0f, apexY - 0.12f, gabZ - zSign * 0.10f,
				34, 10, 14, 255, 34, 10, 14, 255);

			tile(T_GOLD);
			for (float xSide : new float[] { -1.0f, 1.0f }) {
				int gSegs = 4;
				for (int s = 0; s < gSegs; s++) {
					float f0 = s / (float) gSegs;
					float f1 = (s + 1) / (float) gSegs;
					float gx0 = xSide * eaveHalfW * (1.0f - f0);
					float gx1 = xSide * eaveHalfW * (1.0f - f1);
					float gy0 = eaveY + (apexY - eaveY) * (float) Math.pow(f0, 0.85);
					float gy1 = eaveY + (apexY - eaveY) * (float) Math.pow(f1, 0.85);
					emitTaperedSegment(pose, c,
						gx0, gy0, gabZ, 0.24f, 0.18f,
						gx1, gy1, gabZ, 0.24f, 0.18f,
						4, 208, 156, 46, 236, 186, 62, true, true);
					emitTaperedSegment(pose, c,
						gx0 * 0.84f, gy0 - 0.18f, gabZ + zSign * 0.06f, 0.08f, 0.08f,
						gx1 * 0.84f, gy1 - 0.18f, gabZ + zSign * 0.06f, 0.08f, 0.08f,
						4, 238, 194, 72, 250, 214, 96, true, true);
				}
			}
			emitBox(pose, c, 0.0f, apexY - 0.42f, gabZ + zSign * 0.06f, 0.62f, 0.62f, 0.18f, 246, 204, 82, 255);
			emitBox(pose, c, 0.0f, 8.85f, gabZ + zSign * 0.02f, 3.85f, 0.16f, 0.14f, 212, 162, 52, 255);
		}
	}

	// --- PARTIE 5 : TOITS PAGODE COURBÉS, ARÊTIERS, CORNES, CLOCHES ---
	private static void emitCurvedPagodaRoof(
		PoseStack.Pose pose, VertexConsumer c,
		float baseY, float span, float height, float cornerLift,
		int raftersPerSide, boolean goldFascia, int hornCountPerHip, float hornStagger
	) {
		float halfTop = span * 0.21f;
		float halfBot = span * 0.50f;
		int segsU = aLod >= 2 ? 3 : 5;
		int segsV = aLod >= 2 ? 4 : 6;

		for (int side = 0; side < 4; side++) {
			float rotY = side * (float) (Math.PI * 0.5);
			float sin = Mth.sin(rotY);
			float cos = Mth.cos(rotY);

			tile(T_ROOF);
			for (int iu = 0; iu < segsU; iu++) {
				float u0 = iu / (float) segsU;
				float u1 = (iu + 1) / (float) segsU;
				for (int iv = 0; iv < segsV; iv++) {
					float v0 = (iv / (float) segsV) * 2.0f - 1.0f;
					float v1 = ((iv + 1) / (float) segsV) * 2.0f - 1.0f;

					float[] p00 = roofSlopePt(u0, v0, baseY, halfTop, halfBot, height, cornerLift, sin, cos);
					float[] p10 = roofSlopePt(u0, v1, baseY, halfTop, halfBot, height, cornerLift, sin, cos);
					float[] p11 = roofSlopePt(u1, v1, baseY, halfTop, halfBot, height, cornerLift, sin, cos);
					float[] p01 = roofSlopePt(u1, v0, baseY, halfTop, halfBot, height, cornerLift, sin, cos);

					int topR = Math.round(Mth.lerp(u0, 40.0f, 74.0f));
					int topG = Math.round(Mth.lerp(u0, 14.0f, 20.0f));
					int topB = Math.round(Mth.lerp(u0, 20.0f, 28.0f));
					int botR = Math.round(Mth.lerp(u0, 56.0f, 112.0f));
					int botG = Math.round(Mth.lerp(u0, 12.0f, 20.0f));
					int botB = Math.round(Mth.lerp(u0, 18.0f, 28.0f));

					quadDouble(pose, c,
						p00[0], p00[1], p00[2],
						p01[0], p01[1], p01[2],
						p11[0], p11[1], p11[2],
						p10[0], p10[1], p10[2],
						topR, topG, topB, 255,
						botR, botG, botB, 255);
				}
			}

			if (aLod < 2) {
				tile(T_LACQUER);
				for (int r = 0; r < raftersPerSide; r++) {
					float v = ((r + 0.5f) / raftersPerSide) * 2.0f - 1.0f;
					float[] inner = roofSlopePt(0.32f, v * 0.90f, baseY - 0.14f, halfTop, halfBot, height, cornerLift, sin, cos);
					float[] outer = roofSlopePt(0.98f, v * 0.94f, baseY - 0.16f, halfTop, halfBot, height, cornerLift, sin, cos);
					emitTaperedSegment(pose, c,
						inner[0], inner[1], inner[2], 0.11f, 0.12f,
						outer[0], outer[1], outer[2], 0.09f, 0.10f,
						4, 84, 14, 20, 106, 18, 26, false, true);
				}
			}

			tile(T_GOLD);
			for (int iv = 0; iv < segsV; iv++) {
				float v0 = (iv / (float) segsV) * 2.0f - 1.0f;
				float v1 = ((iv + 1) / (float) segsV) * 2.0f - 1.0f;
				float[] e0 = roofSlopePt(1.0f, v0, baseY - 0.06f, halfTop, halfBot, height, cornerLift, sin, cos);
				float[] e1 = roofSlopePt(1.0f, v1, baseY - 0.06f, halfTop, halfBot, height, cornerLift, sin, cos);
				if (goldFascia) {
					emitTaperedSegment(pose, c,
						e0[0], e0[1], e0[2], 0.13f, 0.14f,
						e1[0], e1[1], e1[2], 0.13f, 0.14f,
						4, 208, 158, 50, 232, 182, 64, true, true);
				} else {
					emitTaperedSegment(pose, c,
						e0[0], e0[1] + 0.02f, e0[2], 0.10f, 0.11f,
						e1[0], e1[1] + 0.02f, e1[2], 0.10f, 0.11f,
						4, 178, 134, 44, 198, 154, 56, true, true);
				}
			}
		}

		float[][] diagDirs = { { -1.0f, -1.0f }, { 1.0f, -1.0f }, { -1.0f, 1.0f }, { 1.0f, 1.0f } };
		int hip = 0;
		for (float[] d : diagDirs) {
			float dx = d[0];
			float dz = d[1];
			tile(T_LACQUER);
			for (int s = 0; s < segsU; s++) {
				float u0 = s / (float) segsU;
				float u1 = (s + 1) / (float) segsU;
				float r0 = Mth.lerp(u0, halfTop, halfBot);
				float r1 = Mth.lerp(u1, halfTop, halfBot);
				float y0 = roofDiagY(u0, baseY, height, cornerLift);
				float y1 = roofDiagY(u1, baseY, height, cornerLift);
				emitTaperedSegment(pose, c,
					dx * r0, y0 + 0.06f, dz * r0, 0.15f, 0.15f,
					dx * r1, y1 + 0.06f, dz * r1, 0.17f, 0.17f,
					4, 30, 14, 18, 52, 20, 26, true, true);
			}

			// Boss doré (onigawara) au bout de chaque arête
			float tipY = roofDiagY(1.0f, baseY, height, cornerLift);
			tile(T_GOLD);
			emitTaperedSegment(pose, c,
				dx * (halfBot - 0.10f), tipY - 0.02f, dz * (halfBot - 0.10f), 0.30f, 0.30f,
				dx * (halfBot + 0.30f), tipY + 0.10f, dz * (halfBot + 0.30f), 0.36f, 0.36f,
				8, 190, 140, 44, 238, 190, 68, true, true);

			for (int h = 0; h < hornCountPerHip; h++) {
				float frac = (h + 1.0f) / hornCountPerHip;
				float uPos = Mth.lerp(frac, 0.22f, 0.99f);
				float rad = Mth.lerp(uPos, halfTop, halfBot);
				float hy = roofDiagY(uPos, baseY, height, cornerLift);
				float spikeScale = Mth.lerp(frac, 0.70f, 1.45f) * (hornCountPerHip >= 5 ? 1.0f : 0.86f);
				emitRoofHornSpike(pose, c, dx * rad, hy + 0.02f, dz * rad, dx, dz, spikeScale,
					hornStagger + hip * 1.6f + h * 1.1f);
			}
			hip++;
		}

		// Couvercle du sommet : ferme le trou carré laissé au haut de chaque toit
		emitRoofTopCap(pose, c, baseY + height, halfTop);
	}

	/**
	 * Ferme le sommet d'un toit en pagode : 4 triangles très peu inclinés (le haut du toit est presque plat)
	 * qui partent des 4 coins de l'ouverture carrée et se rejoignent au centre.
	 */
	private static void emitRoofTopCap(PoseStack.Pose pose, VertexConsumer c, float topY, float halfTop) {
		tile(T_ROOF);
		float apexY = topY + 0.12f;
		float[][] corners = {
			{ -halfTop, halfTop },
			{ halfTop, halfTop },
			{ halfTop, -halfTop },
			{ -halfTop, -halfTop }
		};
		for (int i = 0; i < 4; i++) {
			float[] a = corners[i];
			float[] b = corners[(i + 1) % 4];
			quadDouble(pose, c,
				a[0], topY, a[1],
				b[0], topY, b[1],
				0.0f, apexY, 0.0f,
				0.0f, apexY, 0.0f,
				40, 14, 20, 255,
				56, 12, 18, 255);
		}
	}

	private static float[] roofSlopePt(
		float u, float v, float baseY,
		float halfTop, float halfBot, float height, float cornerLift,
		float sin, float cos
	) {
		float dist = Mth.lerp(u, halfTop, halfBot);
		float localX = v * dist;
		float localZ = dist;
		float slopeDrop = height * (1.0f - (float) Math.pow(u, 1.38));
		float edgeCurve = cornerLift * (float) Math.pow(Math.abs(v), 2.35) * (float) Math.pow(u, 1.15);
		float y = baseY + slopeDrop + edgeCurve;

		float wx = localX * cos + localZ * sin;
		float wz = -localX * sin + localZ * cos;
		return new float[] { wx, y, wz };
	}

	private static float roofDiagY(float u, float baseY, float height, float cornerLift) {
		return baseY + height * (1.0f - (float) Math.pow(u, 1.38)) + cornerLift * (float) Math.pow(u, 1.15);
	}

	private static void emitRoofHornSpike(
		PoseStack.Pose pose, VertexConsumer c,
		float sx, float sy, float sz,
		float dirX, float dirZ, float scale, float stagger
	) {
		float g = hornGrow(stagger);
		if (g <= 0.02f) {
			return;
		}
		float s = scale * g;
		float norm = 0.70710677f;
		float ux = dirX * norm;
		float uz = dirZ * norm;
		float sway = Mth.sin(aT * 0.09f + stagger) * 0.10f * s;
		tile(T_HORN);
		emitBezierHorn(pose, c,
			sx, sy, sz,
			sx + ux * 1.15f * s, sy + 0.45f * s, sz + uz * 1.15f * s,
			sx + ux * (1.38f * s + sway), sy + 2.15f * s, sz + uz * (1.38f * s + sway),
			0.23f * s, aLod >= 2 ? 3 : 5,
			26, 16, 20, 96, 38, 46, true);
	}

	/** Cloches dorées suspendues aux 4 coins du grand toit : elles se balancent. */
	private static void emitEaveBells(PoseStack.Pose pose, VertexConsumer c) {
		if (aE < 20.0f || aLod >= 2) {
			return;
		}
		tile(T_GOLD);
		float tipR = 12.60f * 0.5f + 0.55f;
		float attachY = roofDiagY(1.0f, 7.30f, 3.05f, 1.38f) - 0.30f;
		int idx = 0;
		for (float sx : new float[] { -1.0f, 1.0f }) {
			for (float sz : new float[] { -1.0f, 1.0f }) {
				float ax = sx * tipR;
				float az = sz * tipR;
				float ang = 0.20f * Mth.sin(aT * 0.10f + idx * 1.7f) * (1.0f + aDying);
				float ang2 = 0.12f * Mth.sin(aT * 0.083f + idx * 0.9f);
				float bx = ax + ang * 1.1f;
				float bz = az + ang2 * 1.1f;
				float by = attachY - 1.0f;
				emitTaperedSegment(pose, c, ax, attachY, az, 0.03f, 0.03f, bx, by + 0.02f, bz, 0.03f, 0.03f,
					4, 70, 50, 24, 120, 90, 40, false, false);
				emitTaperedSegment(pose, c, bx, by, bz, 0.10f, 0.10f, bx, by - 0.50f, bz, 0.30f, 0.30f,
					8, 200, 150, 46, 236, 188, 66, true, true);
				emitBox(pose, c, bx, by - 0.50f, bz, 0.12f, 0.12f, 0.12f, 120, 70, 30, 255);
				idx++;
			}
		}
	}

	private static void emitRoofFinial(PoseStack.Pose pose, VertexConsumer c) {
		tile(T_LACQUER);
		emitBox(pose, c, 0.0f, 13.86f, 0.0f, 1.55f, 0.42f, 1.55f, 54, 18, 22, 255);
		tile(T_GOLD);
		emitTaperedSegment(pose, c, 0.0f, 14.07f, 0.0f, 0.62f, 0.62f, 0.0f, 14.48f, 0.0f, 0.36f, 0.36f,
			8, 198, 150, 48, 232, 184, 64, false, true);
		emitTaperedSegment(pose, c, 0.0f, 14.48f, 0.0f, 0.16f, 0.16f, 0.0f, 16.45f, 0.0f, 0.08f, 0.08f,
			6, 206, 158, 52, 240, 196, 72, false, false);
		for (int ring = 0; ring < 3; ring++) {
			float ry = 14.88f + ring * 0.42f;
			float rr = 0.40f - ring * 0.07f;
			emitTaperedSegment(pose, c, 0.0f, ry - 0.05f, 0.0f, rr, rr, 0.0f, ry + 0.05f, 0.0f, rr * 0.92f, rr * 0.92f,
				8, 224, 178, 58, 244, 202, 82, true, true);
		}
		emitTaperedSegment(pose, c, 0.0f, 16.42f, 0.0f, 0.20f, 0.20f, 0.0f, 16.92f, 0.0f, 0.02f, 0.02f,
			6, 248, 212, 92, 255, 234, 142, true, true);
	}

	// --- PARTIE 6 : ARBRES MORTS, RAMEAUX, LANTERNES GLACÉES ---
	private static float swayAt(float y, float phase) {
		float h = Mth.clamp(y / 7.0f, 0.0f, 1.2f);
		return (0.05f * Mth.sin(aT * 0.043f + phase) + 0.025f * Mth.sin(aT * 0.11f + phase * 2.3f)) * h * h * 2.2f;
	}

	private static float[][] swayChain(float[][] pts, float phase) {
		float[][] out = new float[pts.length][];
		for (int i = 0; i < pts.length; i++) {
			float[] p = pts[i];
			out[i] = new float[] { p[0] + swayAt(p[1], phase), p[1], p[2], p[3] };
		}
		return out;
	}

	private static float[] pointOnChain(float[][] pts, float f) {
		float scaled = Mth.clamp(f, 0.0f, 0.999f) * (pts.length - 1);
		int i = (int) scaled;
		float t = scaled - i;
		float[] a = pts[i];
		float[] b = pts[i + 1];
		return new float[] {
			Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]), Mth.lerp(t, a[3], b[3])
		};
	}

	private static void emitGnarledTreeWithLanternFrames(PoseStack.Pose pose, VertexConsumer c, float sideSign) {
		float phase = sideSign * 1.3f;
		float bx = sideSign * 6.35f;
		float bz = 2.55f;
		tile(T_BARK);

		float[][] trunk = swayChain(new float[][] {
			{ bx, 0.45f, bz, 0.34f },
			{ bx + sideSign * 0.40f, 2.15f, bz + 0.12f, 0.27f },
			{ bx + sideSign * 0.28f, 4.00f, bz - 0.08f, 0.20f },
			{ bx + sideSign * 0.68f, 5.55f, bz + 0.08f, 0.12f },
			{ bx + sideSign * 0.92f, 6.95f, bz + 0.20f, 0.025f }
		}, phase);
		emitBranchChain(pose, c, trunk);
		float[] p1 = trunk[1];
		float[] p2 = trunk[2];
		float[] p3 = trunk[3];

		emitBranchChain(pose, c, swayChainWith(p2, new float[][] {
			{ sideSign * 5.72f, 4.48f, 2.86f, 0.12f },
			{ sideSign * 5.22f, 5.05f, 3.05f, 0.07f },
			{ sideSign * 4.92f, 5.75f, 3.18f, 0.02f }
		}, phase));
		emitBranchChain(pose, c, swayChainWith(p2, new float[][] {
			{ sideSign * 7.45f, 5.15f, 2.52f, 0.12f },
			{ sideSign * 8.05f, 5.88f, 2.60f, 0.06f },
			{ sideSign * 8.55f, 6.65f, 2.68f, 0.02f }
		}, phase));
		emitBranchChain(pose, c, swayChainWith(p3, new float[][] {
			{ bx + sideSign * 0.15f, 6.22f, bz - 0.45f, 0.075f },
			{ bx - sideSign * 0.15f, 6.98f, bz - 0.68f, 0.02f }
		}, phase));
		emitBranchChain(pose, c, swayChainWith(p1, new float[][] {
			{ bx + sideSign * 1.15f, 2.95f, bz + 0.55f, 0.095f },
			{ bx + sideSign * 1.65f, 3.85f, bz + 0.80f, 0.02f }
		}, phase));

		if (aLod < 2) {
			emitDeadTwigs(pose, c, sideSign, trunk);
		}

		tile(T_WHITE);
		emitHangingLanternFrame(pose, c, sideSign, 0);
		emitHangingLanternFrame(pose, c, sideSign, 1);
	}

	private static float[][] swayChainWith(float[] start, float[][] rest, float phase) {
		float[][] pts = new float[rest.length + 1][];
		pts[0] = start;
		for (int i = 0; i < rest.length; i++) {
			float[] p = rest[i];
			pts[i + 1] = new float[] { p[0] + swayAt(p[1], phase), p[1], p[2], p[3] };
		}
		return pts;
	}

	/** Rameaux secs fins : silhouette déchirée dense comme sur l'image de référence. */
	private static void emitDeadTwigs(PoseStack.Pose pose, VertexConsumer c, float side, float[][] trunk) {
		int count = aLod == 0 ? 16 : 7;
		for (int i = 0; i < count; i++) {
			int seed = 700 + i * 61 + (side > 0.0f ? 3 : 11);
			float f = 0.18f + 0.80f * hash01(seed);
			float[] a = pointOnChain(trunk, f);
			float ang = hash01(seed + 1) * TAU;
			float up = 0.35f + hash01(seed + 2) * 0.9f;
			float len = (0.9f + hash01(seed + 3) * 1.5f) * (1.2f - f * 0.5f);
			float dx = Mth.cos(ang) * len * 0.8f;
			float dz = Mth.sin(ang) * len * 0.8f;
			float dy = up * len * 0.7f;
			float w0 = 0.07f * (1.1f - f * 0.6f);
			float mx = a[0] + dx;
			float my = a[1] + dy;
			float mz = a[2] + dz;
			emitTaperedSegment(pose, c, a[0], a[1], a[2], w0, w0, mx, my, mz, w0 * 0.55f, w0 * 0.55f,
				4, 34, 16, 22, 58, 20, 28, false, false);

			float ang2 = ang + (hash01(seed + 4) - 0.5f) * 1.6f;
			float len2 = len * 0.7f;
			float ex = mx + Mth.cos(ang2) * len2 * 0.7f;
			float ey = my + len2 * 0.55f;
			float ez = mz + Mth.sin(ang2) * len2 * 0.7f;
			emitTaperedSegment(pose, c, mx, my, mz, w0 * 0.55f, w0 * 0.55f, ex, ey, ez, 0.01f, 0.01f,
				4, 58, 20, 28, 176, 52, 70, false, true);

			if (aLod == 0 && (i & 1) == 0) {
				float ang3 = ang2 + (hash01(seed + 5) - 0.5f) * 2.2f;
				float fx = mx + Mth.cos(ang3) * len2 * 0.6f;
				float fy = my + len2 * 0.35f;
				float fz = mz + Mth.sin(ang3) * len2 * 0.6f;
				emitTaperedSegment(pose, c, mx, my, mz, w0 * 0.45f, w0 * 0.45f, fx, fy, fz, 0.01f, 0.01f,
					4, 54, 18, 26, 160, 46, 64, false, true);
			}
		}
	}

	private static void emitBranchChain(PoseStack.Pose pose, VertexConsumer c, float[][] pts) {
		for (int i = 0; i < pts.length - 1; i++) {
			float[] a = pts[i];
			float[] b = pts[i + 1];
			emitTaperedSegment(pose, c,
				a[0], a[1], a[2], a[3], a[3],
				b[0], b[1], b[2], b[3], b[3],
				5, 34, 16, 22, 56, 22, 30, false, i == pts.length - 2);
		}
	}

	/** Position d'une lanterne (centre) et du point d'accroche, avec balancement pendulaire. */
	private static float[] lanternPos(float side, int idx) {
		float ax = side * (idx == 0 ? 5.35f : 7.65f);
		float topY = idx == 0 ? 4.78f : 5.32f;
		float az = idx == 0 ? 2.98f : 2.55f;
		float len = 0.86f;
		float k = 1.0f + aDying * 2.0f;
		float ang = 0.10f * Mth.sin(aT * 0.062f + idx * 1.9f + side) * k;
		float ang2 = 0.07f * Mth.sin(aT * 0.047f + idx * 0.7f) * k;
		float sw = swayAt(topY, side * 1.3f);
		return new float[] { ax + sw + ang * len, topY - len, az + ang2 * len, ax + sw, topY, az };
	}

	private static void emitHangingLanternFrame(PoseStack.Pose pose, VertexConsumer c, float side, int idx) {
		float[] p = lanternPos(side, idx);
		float lx = p[0];
		float ly = p[1];
		float lz = p[2];
		emitTaperedSegment(pose, c, p[3], p[4], p[5], 0.022f, 0.022f, lx, ly + 0.44f, lz, 0.022f, 0.022f,
			4, 24, 18, 22, 24, 18, 22, false, false);
		emitTaperedSegment(pose, c, lx, ly + 0.32f, lz, 0.32f, 0.32f, lx, ly + 0.44f, lz, 0.14f, 0.14f,
			4, 22, 16, 24, 32, 22, 30, true, true);
		emitBox(pose, c, lx, ly - 0.32f, lz, 0.56f, 0.10f, 0.56f, 26, 18, 26, 255);
		for (float ox : new float[] { -0.23f, 0.23f }) {
			for (float oz : new float[] { -0.23f, 0.23f }) {
				emitBox(pose, c, lx + ox, ly, lz + oz, 0.06f, 0.58f, 0.06f, 22, 16, 24, 255);
			}
		}
	}

	private static void emitTreeLanternsGlow(PoseStack.Pose pose, VertexConsumer c, float side) {
		for (int idx = 0; idx < 2; idx++) {
			float ign = Mth.clamp((aE - 14.0f - idx * 6.0f - (side > 0.0f ? 3.0f : 0.0f)) / 10.0f, 0.0f, 1.0f) * aAlive;
			float flick = 0.86f + 0.14f * Mth.sin(aT * 0.53f + idx * 3.0f + side) * Mth.sin(aT * 0.19f + side);
			float k = ign * flick;
			if (k < 0.02f) {
				continue;
			}
			float[] p = lanternPos(side, idx);
			emitBox(pose, c, p[0], p[1], p[2], 0.40f, 0.50f, 0.40f, cl(218.0f * k), cl(240.0f * k), cl(255.0f * k), 245);
			emitBox(pose, c, p[0], p[1], p[2], 0.62f, 0.68f, 0.62f, 145, 205, 255, cl(62.0f * k));
			if (aLod == 0) {
				emitBox(pose, c, p[0], p[1], p[2], 1.20f, 1.28f, 1.20f, 120, 180, 255, cl(18.0f * k));
			}
		}
	}

	// --- EFFETS ÉMISSIFS : reflets, ondulations, onde de choc, fissures, braises ---
	private static void quadGrad(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0, int a0,
		float x1, float y1, float z1, int a1,
		float x2, float y2, float z2, int a2,
		float x3, float y3, float z3, int a3,
		int r, int g, int b
	) {
		addV(pose, c, x0, y0, z0, 0f, 1f, 0, 1, 0, r, g, b, a0);
		addV(pose, c, x1, y1, z1, 1f, 1f, 0, 1, 0, r, g, b, a1);
		addV(pose, c, x2, y2, z2, 1f, 0f, 0, 1, 0, r, g, b, a2);
		addV(pose, c, x3, y3, z3, 0f, 0f, 0, 1, 0, r, g, b, a3);
		addV(pose, c, x1, y1, z1, 1f, 1f, 0, -1, 0, r, g, b, a1);
		addV(pose, c, x0, y0, z0, 0f, 1f, 0, -1, 0, r, g, b, a0);
		addV(pose, c, x3, y3, z3, 0f, 0f, 0, -1, 0, r, g, b, a3);
		addV(pose, c, x2, y2, z2, 1f, 0f, 0, -1, 0, r, g, b, a2);
	}

	/** Anneau plat au sol : alpha max au centre du ruban, nul sur les bords. */
	private static void emitRing(
		PoseStack.Pose pose, VertexConsumer c,
		float y, float radius, float halfWidth, int segs, int r, int g, int b, int a
	) {
		if (a <= 2) {
			return;
		}
		float ri = Math.max(0.1f, radius - halfWidth);
		float ro = radius + halfWidth;
		for (int i = 0; i < segs; i++) {
			float a0 = (i / (float) segs) * TAU;
			float a1 = ((i + 1) / (float) segs) * TAU;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quadGrad(pose, c,
				c0 * ri, y, s0 * ri, 0,
				c1 * ri, y, s1 * ri, 0,
				c1 * radius, y, s1 * radius, a,
				c0 * radius, y, s0 * radius, a, r, g, b);
			quadGrad(pose, c,
				c0 * radius, y, s0 * radius, a,
				c1 * radius, y, s1 * radius, a,
				c1 * ro, y, s1 * ro, 0,
				c0 * ro, y, s0 * ro, 0, r, g, b);
		}
	}

	private static void emitWaterReflectionsAndRipples(PoseStack.Pose pose, VertexConsumer c, float pulse) {
		// Reflet rouge des gueules sur l'eau noire (devant l'autel, +Z / -Z)
		int mirR = cl(115.0f * pulse);
		quadDouble(pose, c,
			-2.20f, 0.055f, 5.10f, 2.20f, 0.055f, 5.10f,
			1.70f, 0.055f, 7.75f, -1.70f, 0.055f, 7.75f,
			mirR, 12, 24, 62, mirR, 12, 24, 62);
		quadDouble(pose, c,
			-2.20f, 0.055f, -7.75f, 2.20f, 0.055f, -7.75f,
			1.70f, 0.055f, -5.10f, -1.70f, 0.055f, -5.10f,
			mirR, 12, 24, 62, mirR, 12, 24, 62);

		// Reflets des lanternes (suivent leur balancement)
		for (float side : new float[] { -1.0f, 1.0f }) {
			for (int idx = 0; idx < 2; idx++) {
				float ign = Mth.clamp((aE - 14.0f - idx * 6.0f) / 10.0f, 0.0f, 1.0f) * aAlive;
				if (ign < 0.02f) {
					continue;
				}
				float[] p = lanternPos(side, idx);
				float rad = idx == 0 ? 0.65f : 0.72f;
				emitDiscSlice(pose, c, p[0], 0.056f, p[2], rad, 10, 145, 200, cl(235.0f * ign), 58);
			}
		}

		if (aLod >= 2 || aE < 10.0f) {
			return;
		}
		// Ondulations lentes qui s'étendent depuis le monticule
		for (int i = 0; i < 3; i++) {
			float ph = (aT * 0.018f + i / 3.0f) % 1.0f;
			float r = 5.4f + 3.8f * ph;
			float w = 0.30f + 0.40f * ph;
			float fade = Mth.sin(ph * (float) Math.PI) * aAlive;
			if ((i & 1) == 0) {
				emitRing(pose, c, 0.062f, r, w, 28, 150, 175, 225, cl(60.0f * fade));
			} else {
				emitRing(pose, c, 0.062f, r, w, 28, 210, 60, 76, cl(50.0f * fade * (0.6f + 0.6f * aBeat)));
			}
		}
	}

	/** Onde de choc + fissures incandescentes au sol lors de l'émergence ; fissures qui restent et pulsent ensuite. */
	private static void emitEmergenceShock(PoseStack.Pose pose, VertexConsumer c, float pulse) {
		if (aE < 34.0f) {
			float u = aE / 34.0f;
			float r = 4.0f + 60.0f * (1.0f - (1.0f - u) * (1.0f - u));
			float w = 1.2f + 3.0f * u;
			emitRing(pose, c, 0.10f, r, w, 36, 255, 120, 60, cl(210.0f * (1.0f - u) * (1.0f - u)));
			float u2 = Mth.clamp((aE - 5.0f) / 34.0f, 0.0f, 1.0f);
			if (u2 > 0.0f && u2 < 1.0f) {
				float r2 = 3.0f + 46.0f * (1.0f - (1.0f - u2) * (1.0f - u2));
				emitRing(pose, c, 0.11f, r2, 0.8f + 1.6f * u2, 32, 255, 70, 50, cl(150.0f * (1.0f - u2)));
			}
		}

		float grow = Mth.clamp(aE / 26.0f, 0.0f, 1.0f);
		grow = 1.0f - (1.0f - grow) * (1.0f - grow) * (1.0f - grow);
		if (grow <= 0.01f) {
			return;
		}
		float fade = (0.30f + 0.70f * Mth.clamp(1.0f - (aE - 26.0f) / 60.0f, 0.0f, 1.0f)) * aAlive;
		int n = aLod >= 2 ? 8 : 14;
		for (int i = 0; i < n; i++) {
			float ang = (i / (float) n) * TAU + hash01(i * 13 + 1) * 0.3f;
			float reach = (9.0f + hash01(i * 29 + 3) * 30.0f) * grow;
			float x = Mth.cos(ang) * 5.2f;
			float z = Mth.sin(ang) * 5.2f;
			int steps = 4;
			float step = reach / steps;
			for (int s = 0; s < steps; s++) {
				ang += (hash01(i * 7 + s * 5 + 2) - 0.5f) * 0.7f;
				float nx = x + Mth.cos(ang) * step;
				float nz = z + Mth.sin(ang) * step;
				float width = 0.16f * (1.0f - s * 0.18f);
				float px = -Mth.sin(ang) * width;
				float pz = Mth.cos(ang) * width;
				int a = cl(220.0f * fade * (0.75f + 0.25f * aBeat) * (1.0f - s * 0.15f));
				int g = 70 + s * 22;
				quadDouble(pose, c,
					x - px, 0.09f, z - pz, x + px, 0.09f, z + pz,
					nx + px * 0.7f, 0.09f, nz + pz * 0.7f, nx - px * 0.7f, 0.09f, nz - pz * 0.7f,
					255, g, 28, a, 255, g, 28, a);
				x = nx;
				z = nz;
			}
		}
	}

	/** Braises qui s'échappent des gueules et montent vers le ciel rouge. */
	private static void emitEmbers(PoseStack.Pose pose, VertexConsumer c) {
		if (aLod >= 1 || aE < 14.0f) {
			return;
		}
		int n = 18;
		for (int i = 0; i < n; i++) {
			float h0 = hash01(i * 47 + 5);
			float h1 = hash01(i * 83 + 9);
			float h2 = hash01(i * 19 + 2);
			float life = 70.0f + h2 * 50.0f;
			float u = ((aT * (0.8f + h0 * 0.5f) + h1 * life) % life) / life;
			float zs = (i & 1) == 0 ? 1.0f : -1.0f;
			float x = (h0 - 0.5f) * 5.0f + Mth.sin(aT * 0.07f + i) * 0.5f;
			float y = 2.5f + u * 13.0f;
			float z = zs * (2.4f + h1 * 2.2f + u * 2.0f);
			float s = 0.10f * (1.0f - u * 0.7f);
			int a = cl(230.0f * (1.0f - u) * aAlive);
			emitBox(pose, c, x, y, z, s, s * 1.6f, s, 255, cl(90.0f + 120.0f * (1.0f - u)), 30, a);
		}
	}

	// =========================================================================
	// UTILITAIRES GÉOMÉTRIQUES 3D (PRISMES EFFILÉS, ORIENTÉS, QUADS AUTO-NORMAUX)
	// =========================================================================

	private static void emitOrientedTapered(
		PoseStack.Pose pose, VertexConsumer c,
		float ox, float oy, float oz, float sinY, float cosY,
		float lx0, float ly0, float lz0, float rx0, float rz0,
		float lx1, float ly1, float lz1, float rx1, float rz1,
		int sides, int r0, int g0, int b0, int r1, int g1, int b1
	) {
		float wx0 = ox + lx0 * cosY + lz0 * sinY;
		float wz0 = oz - lx0 * sinY + lz0 * cosY;
		float wx1 = ox + lx1 * cosY + lz1 * sinY;
		float wz1 = oz - lx1 * sinY + lz1 * cosY;
		emitTaperedSegment(pose, c,
			wx0, oy + ly0, wz0, rx0, rz0,
			wx1, oy + ly1, wz1, rx1, rz1,
			sides, r0, g0, b0, r1, g1, b1, true, true);
	}

	private static void emitTaperedSegment(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0, float rx0, float rz0,
		float x1, float y1, float z1, float rx1, float rz1,
		int sides,
		int r0, int g0, int b0,
		int r1, int g1, int b1,
		boolean capStart, boolean capEnd
	) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float dz = z1 - z0;
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0e-5f) {
			return;
		}
		float dirX = dx / len;
		float dirY = dy / len;
		float dirZ = dz / len;

		// Base orthonormée droite (u, v, dir) : cross(u, v) = dir
		float refX = 0.0f;
		float refY = Math.abs(dirY) > 0.92f ? 0.0f : 1.0f;
		float refZ = Math.abs(dirY) > 0.92f ? 1.0f : 0.0f;

		float ux = refY * dirZ - refZ * dirY;
		float uy = refZ * dirX - refX * dirZ;
		float uz = refX * dirY - refY * dirX;
		float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
		if (uLen < 1.0e-5f) {
			return;
		}
		ux /= uLen;
		uy /= uLen;
		uz /= uLen;

		float vx = dirY * uz - dirZ * uy;
		float vy = dirZ * ux - dirX * uz;
		float vz = dirX * uy - dirY * ux;

		float phase = (sides == 4) ? (float) (Math.PI * 0.25) : 0.0f;
		for (int i = 0; i < sides; i++) {
			float a0 = phase + (i / (float) sides) * (float) (Math.PI * 2.0);
			float a1 = phase + ((i + 1) / (float) sides) * (float) (Math.PI * 2.0);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

			float ax0 = x0 + ux * c0 * rx0 + vx * s0 * rz0;
			float ay0 = y0 + uy * c0 * rx0 + vy * s0 * rz0;
			float az0 = z0 + uz * c0 * rx0 + vz * s0 * rz0;

			float ax1 = x0 + ux * c1 * rx0 + vx * s1 * rz0;
			float ay1 = y0 + uy * c1 * rx0 + vy * s1 * rz0;
			float az1 = z0 + uz * c1 * rx0 + vz * s1 * rz0;

			float bx1 = x1 + ux * c1 * rx1 + vx * s1 * rz1;
			float by1 = y1 + uy * c1 * rx1 + vy * s1 * rz1;
			float bz1 = z1 + uz * c1 * rx1 + vz * s1 * rz1;

			float bx0 = x1 + ux * c0 * rx1 + vx * s0 * rz1;
			float by0 = y1 + uy * c0 * rx1 + vy * s0 * rz1;
			float bz0 = z1 + uz * c0 * rx1 + vz * s0 * rz1;

			quadAutoColor(pose, c,
				ax0, ay0, az0, ax1, ay1, az1, bx1, by1, bz1, bx0, by0, bz0,
				r0, g0, b0, 255, r1, g1, b1, 255);

			if (capStart) {
				addV(pose, c, x0, y0, z0, 0.5f, 0.5f, -dirX, -dirY, -dirZ, r0, g0, b0, 255);
				addV(pose, c, ax1, ay1, az1, 1f, 0f, -dirX, -dirY, -dirZ, r0, g0, b0, 255);
				addV(pose, c, ax0, ay0, az0, 0f, 0f, -dirX, -dirY, -dirZ, r0, g0, b0, 255);
				addV(pose, c, x0, y0, z0, 0.5f, 0.5f, -dirX, -dirY, -dirZ, r0, g0, b0, 255);
			}
			if (capEnd) {
				addV(pose, c, x1, y1, z1, 0.5f, 0.5f, dirX, dirY, dirZ, r1, g1, b1, 255);
				addV(pose, c, bx0, by0, bz0, 0f, 1f, dirX, dirY, dirZ, r1, g1, b1, 255);
				addV(pose, c, bx1, by1, bz1, 1f, 1f, dirX, dirY, dirZ, r1, g1, b1, 255);
				addV(pose, c, x1, y1, z1, 0.5f, 0.5f, dirX, dirY, dirZ, r1, g1, b1, 255);
			}
		}
	}

	private static void emitDiscSlice(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float y, float cz, float radius, int segs,
		int r, int g, int b, int a
	) {
		for (int i = 0; i < segs; i++) {
			float a0 = (i / (float) segs) * (float) (Math.PI * 2.0);
			float a1 = ((i + 1) / (float) segs) * (float) (Math.PI * 2.0);
			float x0 = cx + Mth.cos(a0) * radius;
			float z0 = cz + Mth.sin(a0) * radius;
			float x1 = cx + Mth.cos(a1) * radius;
			float z1 = cz + Mth.sin(a1) * radius;
			addV(pose, c, cx, y, cz, 0.5f, 0.5f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x1, y, z1, 1f, 0f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x0, y, z0, 0f, 0f, 0, 1, 0, r, g, b, a);
			addV(pose, c, cx, y, cz, 0.5f, 0.5f, 0, 1, 0, r, g, b, a);
		}
	}

	private static void quadAutoColor(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int r0, int g0, int b0, int a0,
		int r1, int g1, int b1, int a1
	) {
		float ex = x1 - x0, ey = y1 - y0, ez = z1 - z0;
		float fx = x3 - x0, fy = y3 - y0, fz = z3 - z0;
		float nx = ey * fz - ez * fy;
		float ny = ez * fx - ex * fz;
		float nz = ex * fy - ey * fx;
		float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
		if (nLen < 1.0e-6f) {
			return;
		}
		nx /= nLen;
		ny /= nLen;
		nz /= nLen;
		addV(pose, c, x0, y0, z0, 0f, 1f, nx, ny, nz, r0, g0, b0, a0);
		addV(pose, c, x1, y1, z1, 1f, 1f, nx, ny, nz, r0, g0, b0, a0);
		addV(pose, c, x2, y2, z2, 1f, 0f, nx, ny, nz, r1, g1, b1, a1);
		addV(pose, c, x3, y3, z3, 0f, 0f, nx, ny, nz, r1, g1, b1, a1);
	}

	private static void quadDouble(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int fr, int fg, int fb, int fa,
		int br, int bg, int bb, int ba
	) {
		float ex = x1 - x0, ey = y1 - y0, ez = z1 - z0;
		float fx = x3 - x0, fy = y3 - y0, fz = z3 - z0;
		float nx = ey * fz - ez * fy;
		float ny = ez * fx - ex * fz;
		float nz = ex * fy - ey * fx;
		float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
		if (nLen < 1.0e-6f) {
			return;
		}
		nx /= nLen;
		ny /= nLen;
		nz /= nLen;
		quad(pose, c, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz, fr, fg, fb, fa);
		quad(pose, c, x1, y1, z1, x0, y0, z0, x3, y3, z3, x2, y2, z2, -nx, -ny, -nz, br, bg, bb, ba);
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
		float uu = u;
		float vv = v;
		if (atlasOn) {
			// Atlas 4x4 : chaque quad est ramené dans sa tuile (marge de 3 % contre les débordements)
			int tx = curTile & 3;
			int ty = curTile >> 2;
			uu = (tx + 0.03f + Mth.clamp(u, 0.0f, 1.0f) * 0.94f) * 0.25f;
			vv = (ty + 0.03f + Mth.clamp(v, 0.0f, 1.0f) * 0.94f) * 0.25f;
		}
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(uu, vv)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
