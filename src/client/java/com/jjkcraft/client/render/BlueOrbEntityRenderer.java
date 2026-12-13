package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.BlueOrbEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class BlueOrbEntityRenderer extends EntityRenderer<BlueOrbEntity, BlueOrbRenderState> {
	private static final Identifier ORB_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb.png");
	private static final Identifier ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_electric.png");
	private static final Identifier WIND_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_wind.png");
	private static final Identifier DUST_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_dust.png");
	private static final Identifier GLOW_TEXTURE = JjkcraftMod.id("textures/entity/blue_orb_glow.png");

	private static final int FRAME_COUNT = 5;
	private static final float ANIMATION_FPS = 8.0f;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;
	private static final float PI = (float) Math.PI;
	private static final float GOLDEN_ANGLE = 2.3999632f;

	private static final float ORB_HALF_SIZE = 0.25f;
	private static final float ELECTRIC_HALF_SIZE = 0.65f;
	private static final int WIND_RIBBON_COUNT = 16;
	private static final int WIND_SEGMENTS = 14;
	private static final int DUST_VOXEL_COUNT = 60;

	public BlueOrbEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public BlueOrbRenderState createRenderState() {
		return new BlueOrbRenderState();
	}

	@Override
	public void extractRenderState(BlueOrbEntity entity, BlueOrbRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.orbAgeTicks = entity.tickCount + partialTick;
		state.spellMode = entity.isSpellMode();
		state.teleportMarker = entity.isTeleportMarker();
		state.giantMode = entity.isGiantMode();
		state.giantPhase = entity.getGiantPhase();

		state.singularityPulse = entity.isSingularityPulse();
		state.singularityImploding = entity.isSingularityImploding();
		state.singularityImplodeProgress = state.singularityImploding
			? Mth.clamp((entity.getSingularityImplodeTicks() + partialTick) / (float) Math.max(1, BlueOrbEntity.SINGULARITY_IMPLODE_TICKS), 0.0f, 1.0f)
			: 0.0f;

		if (state.giantMode) {
			int denom = switch (state.giantPhase) {
				case BlueOrbEntity.GIANT_PHASE_OPENING -> BlueOrbEntity.GIANT_OPEN_TICKS;
				case BlueOrbEntity.GIANT_PHASE_CLOSING -> BlueOrbEntity.GIANT_CLOSE_TICKS;
				default -> BlueOrbEntity.GIANT_MAX_HOLD_TICKS;
			};
			state.giantPhaseProgress = Mth.clamp((entity.getGiantPhaseTicks() + partialTick) / (float) Math.max(1, denom), 0.0f, 1.0f);
			state.lifeProgress = Mth.clamp((entity.getSpellAgeTicks() + partialTick) / (float) BlueOrbEntity.GIANT_MAX_HOLD_TICKS, 0.0f, 1.0f);
		} else if (state.singularityPulse) {
			state.lifeProgress = Mth.clamp((entity.getSpellAgeTicks() + partialTick) / (float) Math.max(1, BlueOrbEntity.SINGULARITY_DURATION_TICKS), 0.0f, 1.0f);
			state.giantPhaseProgress = 0.0f;
		} else {
			int maxTicks = state.teleportMarker ? BlueOrbEntity.TELEPORT_DELAY_TICKS : BlueOrbEntity.MAX_SPELL_LIFETIME_TICKS;
			state.lifeProgress = state.spellMode
				? Mth.clamp((entity.getSpellAgeTicks() + partialTick) / (float) maxTicks, 0.0f, 1.0f)
				: 0.0f;
			state.giantPhaseProgress = 0.0f;
		}
	}

	@Override
	public void submit(
		BlueOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);

		float ageSeconds = state.orbAgeTicks / 20.0f;
		int baseFrameIndex = Math.floorMod((int) Math.floor(ageSeconds * ANIMATION_FPS), FRAME_COUNT);
		float v0 = baseFrameIndex / (float) FRAME_COUNT;
		float v1 = (baseFrameIndex + 1) / (float) FRAME_COUNT;

		float scaleX = 1.0f;
		float scaleY = 1.0f;
		float scaleZ = 1.0f;
		float coreHalfSize = ORB_HALF_SIZE;

		if (state.singularityPulse) {
			coreHalfSize = 1.15f;
			if (state.singularityImploding) {
				float inv = Math.max(0.02f, 1.0f - state.singularityImplodeProgress);
				scaleX = inv * inv;
				scaleY = inv * (1.0f + 0.55f * Mth.sin(state.singularityImplodeProgress * PI));
				scaleZ = inv * inv;
			} else {
				float pop = Mth.clamp(state.lifeProgress / 0.14f, 0.35f, 1.0f);
				float pulseGrow = pop * (0.94f + 0.10f * Mth.sin(state.orbAgeTicks * 0.55f));
				scaleX = pulseGrow;
				scaleY = pulseGrow;
				scaleZ = pulseGrow;
			}
		} else if (state.giantMode) {
			coreHalfSize = 1.75f; // 3.5 x 3.5 blocs à échelle 1.0
			float openCurve = 1.0f;
			if (state.giantPhase == BlueOrbEntity.GIANT_PHASE_OPENING) {
				float t = state.giantPhaseProgress;
				float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
				openCurve = 0.14f + 0.86f * ease;
				scaleX = openCurve;
				scaleY = openCurve;
				scaleZ = openCurve;
			} else if (state.giantPhase == BlueOrbEntity.GIANT_PHASE_CLOSING) {
				// Fermeture façon portail : s'étire brièvement verticalement puis se referme en fente
				float t = state.giantPhaseProgress;
				float inv = Math.max(0.0f, 1.0f - t);
				scaleX = inv * inv;
				scaleY = inv * (1.0f + 0.35f * Mth.sin(t * PI));
				scaleZ = inv * inv;
			}
		} else if (state.teleportMarker) {
			float popIn = Mth.clamp(state.lifeProgress / 0.18f, 0.35f, 1.0f);
			float tighten = state.lifeProgress > 0.72f
				? Mth.clamp(1.0f - (state.lifeProgress - 0.72f) / 0.28f * 0.45f, 0.45f, 1.0f)
				: 1.0f;
			float s = 0.29f * popIn * tighten;
			scaleX = s;
			scaleY = s;
			scaleZ = s;
		} else if (state.spellMode) {
			float inScale = Mth.clamp(state.lifeProgress / 0.05f, 0.25f, 1.0f);
			float outScale = state.lifeProgress > 0.90f
				? Mth.clamp((1.0f - state.lifeProgress) / 0.10f, 0.0f, 1.0f)
				: 1.0f;
			float s = 0.68f * inScale * outScale;
			scaleX = s;
			scaleY = s;
			scaleZ = s;
		}

		float bobOffset = (state.giantMode || state.singularityPulse)
			? 0.0f
			: (state.teleportMarker
				? Mth.sin(state.orbAgeTicks * 0.42f) * 0.03f
				: (state.spellMode ? Mth.sin(state.orbAgeTicks * 0.18f) * 0.04f : Mth.sin(state.orbAgeTicks * 0.08f) * 0.12f));
		float centerY = ((state.giantMode || state.singularityPulse) ? 0.0f : (state.teleportMarker ? 0.25f : (state.spellMode ? 0.45f : 0.5f))) + bobOffset;
		float pulse = 0.96f + 0.08f * Mth.sin(state.orbAgeTicks * (state.spellMode ? 0.28f : 0.18f));

		float finalCoreHalf = coreHalfSize;
		float elecHalf = state.giantMode ? 2.25f : (state.singularityPulse ? 1.85f : ELECTRIC_HALF_SIZE);
		float glowOuter = state.giantMode ? 2.95f : (state.singularityPulse ? 2.45f : 0.96f);
		float glowInner = state.giantMode ? 2.05f : (state.singularityPulse ? 1.55f : 0.46f);

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);
		float camRx = camMat.m00(), camRy = camMat.m01(), camRz = camMat.m02();
		float camUx = camMat.m10(), camUy = camMat.m11(), camUz = camMat.m12();
		float camFx = camMat.m20(), camFy = camMat.m21(), camFz = camMat.m22();

		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scaleX, scaleY, scaleZ);
		poseStack.mulPose(camMat);

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.05f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, glowOuter * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, 210)
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.025f);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, glowInner * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, 235)
		);
		poseStack.popPose();

		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, finalCoreHalf, 0.0f, v0, v1, 255, 255, 255, 255)
		);
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, elecHalf, 0.003f, v0, v1, 255, 255, 255, 255)
		);
		poseStack.popPose();

		int altFrame = (baseFrameIndex + 2) % FRAME_COUNT;
		float altV0 = altFrame / (float) FRAME_COUNT;
		float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scaleX, scaleY, scaleZ);
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * (state.giantMode ? 3.8f : (state.teleportMarker ? 3.2f : (state.spellMode ? 1.8f : 0.65f))))
				.rotateX((float) Math.toRadians(62.0))
				.rotateZ((float) Math.toRadians(28.0))
		);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, elecHalf * 0.96f, 0.0f, altV0, altV1, 225, 245, 255, 255)
		);
		poseStack.popPose();

		float vortexScale = state.giantMode ? 2.4f : 1.0f;
		float vortexRate = state.giantMode ? 2.1f : (state.teleportMarker ? 2.4f : (state.spellMode ? 1.45f : 1.0f));
		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scaleX * vortexScale, scaleY * vortexScale, scaleZ * vortexScale);
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitInwardWindRibbons(
				pose, consumer, ageSeconds * vortexRate, baseFrameIndex, camFx, camFy, camFz
			)
		);
		collector.order(6).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(DUST_TEXTURE),
			(pose, consumer) -> emitVolumetricDustParticles(
				pose, consumer, ageSeconds * vortexRate, baseFrameIndex,
				camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz
			)
		);
		poseStack.popPose();
	}

	private static void emitInwardWindRibbons(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float ageSeconds,
		int baseFrameIndex,
		float camFx,
		float camFy,
		float camFz
	) {
		float[] px = new float[WIND_SEGMENTS + 1];
		float[] py = new float[WIND_SEGMENTS + 1];
		float[] pz = new float[WIND_SEGMENTS + 1];
		float[] sx = new float[WIND_SEGMENTS + 1];
		float[] sy = new float[WIND_SEGMENTS + 1];
		float[] sz = new float[WIND_SEGMENTS + 1];

		for (int i = 0; i < WIND_RIBBON_COUNT; i++) {
			float phaseOffset = (i * 0.37f) % 1.0f;
			float speed = 0.72f + (i % 4) * 0.11f;
			float cycle = (ageSeconds * speed + phaseOffset) % 1.0f;
			float accel = 0.35f * cycle + 0.65f * cycle * cycle;
			float fade = Mth.sin(cycle * PI);
			if (fade < 0.16f) {
				continue;
			}

			float ny = 1.0f - (2.0f * (i + 0.5f)) / WIND_RIBBON_COUNT;
			float radialHoriz = (float) Math.sqrt(Math.max(0.0f, 1.0f - ny * ny));
			float lon = i * GOLDEN_ANGLE;
			float nx = radialHoriz * Mth.cos(lon);
			float nz = radialHoriz * Mth.sin(lon);

			float refX = Math.abs(ny) < 0.9f ? 0.0f : 1.0f;
			float refY = Math.abs(ny) < 0.9f ? 1.0f : 0.0f;
			float refZ = 0.0f;
			float ux = refY * nz - refZ * ny;
			float uy = refZ * nx - refX * nz;
			float uz = refX * ny - refY * nx;
			float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
			if (uLen < 1.0e-5f) {
				continue;
			}
			ux /= uLen;
			uy /= uLen;
			uz /= uLen;

			float vx = ny * uz - nz * uy;
			float vy = nz * ux - nx * uz;
			float vz = nx * uy - ny * ux;

			float rHead = 1.48f - accel * 1.24f;
			float swirlSign = (i % 2 == 0) ? 1.0f : -1.0f;
			float baseAngle = lon + swirlSign * cycle * 2.55f;

			for (int s = 0; s <= WIND_SEGMENTS; s++) {
				float u = s / (float) WIND_SEGMENTS;
				float r = rHead + u * 0.68f;
				float theta = baseAngle - swirlSign * u * 1.25f;
				float cosT = Mth.cos(theta);
				float sinT = Mth.sin(theta);
				float funnelLift = Mth.sin(u * PI + cycle * 2.5f) * 0.14f * (1.0f - u * 0.4f);
				px[s] = (ux * cosT + vx * sinT) * r + nx * funnelLift;
				py[s] = (uy * cosT + vy * sinT) * r + ny * funnelLift;
				pz[s] = (uz * cosT + vz * sinT) * r + nz * funnelLift;
			}

			for (int s = 0; s <= WIND_SEGMENTS; s++) {
				int prev = Math.max(0, s - 1);
				int next = Math.min(WIND_SEGMENTS, s + 1);
				float tx = px[next] - px[prev];
				float ty = py[next] - py[prev];
				float tz = pz[next] - pz[prev];
				float sideX = ty * camFz - tz * camFy;
				float sideY = tz * camFx - tx * camFz;
				float sideZ = tx * camFy - ty * camFx;
				float sideLen = (float) Math.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
				if (sideLen < 1.0e-5f) {
					sideX = ty * nz - tz * ny;
					sideY = tz * nx - tx * nz;
					sideZ = tx * ny - ty * nx;
					sideLen = (float) Math.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
				}
				if (sideLen < 1.0e-5f) {
					sx[s] = 0.0f;
					sy[s] = 1.0f;
					sz[s] = 0.0f;
				} else {
					sx[s] = sideX / sideLen;
					sy[s] = sideY / sideLen;
					sz[s] = sideZ / sideLen;
				}
			}

			int frame = (baseFrameIndex + i) % FRAME_COUNT;
			float wv0 = frame / (float) FRAME_COUNT;
			float wv1 = (frame + 1) / (float) FRAME_COUNT;
			int cr = 230 + (i % 3) * 10;
			int cg = 246 + (i % 2) * 8;
			int cb = 255;

			for (int s = 0; s < WIND_SEGMENTS; s++) {
				float uA = s / (float) WIND_SEGMENTS;
				float uB = (s + 1) / (float) WIND_SEGMENTS;
				float halfWA = 0.0725f * (1.0f - uA * 0.45f) * fade;
				float halfWB = 0.0725f * (1.0f - uB * 0.45f) * fade;

				float a1x = px[s] - sx[s] * halfWA, a1y = py[s] - sy[s] * halfWA, a1z = pz[s] - sz[s] * halfWA;
				float a2x = px[s] + sx[s] * halfWA, a2y = py[s] + sy[s] * halfWA, a2z = pz[s] + sz[s] * halfWA;
				float b1x = px[s + 1] - sx[s + 1] * halfWB, b1y = py[s + 1] - sy[s + 1] * halfWB, b1z = pz[s + 1] - sz[s + 1] * halfWB;
				float b2x = px[s + 1] + sx[s + 1] * halfWB, b2y = py[s + 1] + sy[s + 1] * halfWB, b2z = pz[s + 1] + sz[s + 1] * halfWB;

				addVertex3D(pose, consumer, a1x, a1y, a1z, uA, wv0, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b1x, b1y, b1z, uB, wv0, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b2x, b2y, b2z, uB, wv1, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, a2x, a2y, a2z, uA, wv1, camFx, camFy, camFz, cr, cg, cb, 255);

				addVertex3D(pose, consumer, a2x, a2y, a2z, uA, wv1, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b2x, b2y, b2z, uB, wv1, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b1x, b1y, b1z, uB, wv0, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, a1x, a1y, a1z, uA, wv0, -camFx, -camFy, -camFz, cr, cg, cb, 255);
			}
		}
	}

	private static void emitVolumetricDustParticles(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float ageSeconds,
		int baseFrameIndex,
		float camRx, float camRy, float camRz,
		float camUx, float camUy, float camUz,
		float camFx, float camFy, float camFz
	) {
		for (int i = 0; i < DUST_VOXEL_COUNT; i++) {
			float phaseOffset = ((i * 0.618034f) % 1.0f);
			float speed = 0.56f + (i % 5) * 0.09f;
			float cycle = (ageSeconds * speed + phaseOffset) % 1.0f;
			float accel = 0.40f * cycle + 0.60f * cycle * cycle;
			float fade = Mth.sin(cycle * PI);
			if (fade < 0.16f) {
				continue;
			}

			float baseNy = 1.0f - (2.0f * (i + 0.5f)) / DUST_VOXEL_COUNT;
			float baseLat = (float) Math.asin(Math.max(-0.98f, Math.min(0.98f, baseNy)));
			float baseLon = i * GOLDEN_ANGLE;

			float rMax = 1.38f + (i % 4) * 0.16f;
			float r = rMax - accel * (rMax - 0.21f);
			float swirlSign = (i % 3 == 0) ? -1.0f : 1.0f;
			float lon = baseLon + swirlSign * accel * (2.6f + (i % 3) * 0.5f);
			float lat = baseLat * (1.0f - accel * 0.35f) + Mth.sin(ageSeconds * 1.6f + i) * 0.08f;

			float cosLat = Mth.cos(lat);
			float cx = r * cosLat * Mth.cos(lon);
			float cy = r * Mth.sin(lat);
			float cz = r * cosLat * Mth.sin(lon);

			float h = (0.022f + (i % 3) * 0.011f) * (1.0f - accel * 0.32f) * fade;
			int variant = i % 4;
			float u0 = variant * 0.25f;
			float u1 = u0 + 0.25f;

			int frame = (baseFrameIndex + i) % FRAME_COUNT;
			float dv0 = frame / (float) FRAME_COUNT;
			float dv1 = (frame + 1) / (float) FRAME_COUNT;

			int rCol = (variant == 2) ? 215 : 250;
			int gCol = (variant == 2) ? 242 : 252;
			int bCol = 255;

			float rx = camRx * h, ry = camRy * h, rz = camRz * h;
			float ux = camUx * h, uy = camUy * h, uz = camUz * h;

			float blx = cx - rx - ux, bly = cy - ry - uy, blz = cz - rz - uz;
			float brx = cx + rx - ux, bry = cy + ry - uy, brz = cz + rz - uz;
			float trx = cx + rx + ux, try_ = cy + ry + uy, trz = cz + rz + uz;
			float tlx = cx - rx + ux, tly = cy - ry + uy, tlz = cz - rz + uz;

			addVertex3D(pose, consumer, blx, bly, blz, u0, dv1, camFx, camFy, camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, brx, bry, brz, u1, dv1, camFx, camFy, camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, trx, try_, trz, u1, dv0, camFx, camFy, camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, tlx, tly, tlz, u0, dv0, camFx, camFy, camFz, rCol, gCol, bCol, 255);

			addVertex3D(pose, consumer, tlx, tly, tlz, u0, dv0, -camFx, -camFy, -camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, trx, try_, trz, u1, dv0, -camFx, -camFy, -camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, brx, bry, brz, u1, dv1, -camFx, -camFy, -camFz, rCol, gCol, bCol, 255);
			addVertex3D(pose, consumer, blx, bly, blz, u0, dv1, -camFx, -camFy, -camFz, rCol, gCol, bCol, 255);
		}
	}

	private static void renderDoubleSidedQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float halfSize,
		float zSeparation,
		float v0,
		float v1,
		int r,
		int g,
		int b,
		int a
	) {
		emitQuad(pose, consumer, halfSize, zSeparation, v0, v1, 1.0f, r, g, b, a);
		emitQuad(pose, consumer, halfSize, -zSeparation, v0, v1, -1.0f, r, g, b, a);
	}

	private static void emitQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float h,
		float z,
		float v0,
		float v1,
		float nz,
		int r,
		int g,
		int b,
		int a
	) {
		if (nz > 0.0f) {
			addVertex3D(pose, consumer, -h, -h, z, 0.0f, v1, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, h, -h, z, 1.0f, v1, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, h, h, z, 1.0f, v0, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, -h, h, z, 0.0f, v0, 0.0f, 0.0f, nz, r, g, b, a);
		} else {
			addVertex3D(pose, consumer, h, -h, z, 1.0f, v1, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, -h, -h, z, 0.0f, v1, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, -h, h, z, 0.0f, v0, 0.0f, 0.0f, nz, r, g, b, a);
			addVertex3D(pose, consumer, h, h, z, 1.0f, v0, 0.0f, 0.0f, nz, r, g, b, a);
		}
	}

	private static void addVertex3D(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float x,
		float y,
		float z,
		float u,
		float v,
		float nx,
		float ny,
		float nz,
		int r,
		int g,
		int b,
		int a
	) {
		consumer.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT_LIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
