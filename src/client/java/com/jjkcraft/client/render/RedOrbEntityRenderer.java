package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.RedOrbEntity;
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

public class RedOrbEntityRenderer extends EntityRenderer<RedOrbEntity, RedOrbRenderState> {
	private static final Identifier ORB_TEXTURE = JjkcraftMod.id("textures/entity/red_orb.png");
	private static final Identifier ELECTRIC_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_electric.png");
	private static final Identifier WIND_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_wind.png");
	private static final Identifier DUST_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_dust.png");
	private static final Identifier GLOW_TEXTURE = JjkcraftMod.id("textures/entity/red_orb_glow.png");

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

	public RedOrbEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public RedOrbRenderState createRenderState() {
		return new RedOrbRenderState();
	}

	@Override
	public void extractRenderState(RedOrbEntity entity, RedOrbRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.orbAgeTicks = entity.tickCount + partialTick;
		state.spellMode = entity.isSpellMode();
		state.freezing = entity.isFreezing();
		state.freezeProgress = state.freezing
			? Mth.clamp((entity.getFreezeTicks() + partialTick) / (float) RedOrbEntity.FREEZE_HOLD_TICKS, 0.0f, 1.0f)
			: 0.0f;
		state.exploded = entity.isExploded();
		int expDur = entity.isDashBurst()
			? RedOrbEntity.DASH_BURST_TICKS
			: (entity.isDetonationMode() ? 10 : RedOrbEntity.EXPLOSION_ANIM_TICKS);
		state.explosionProgress = state.exploded
			? Mth.clamp((entity.getExplosionTicks() + partialTick) / (float) expDur, 0.0f, 1.0f)
			: 0.0f;
		state.giantRed = entity.isGiantRed();
		state.giantPhase = entity.getGiantPhase();
		int giantDur = switch (state.giantPhase) {
			case RedOrbEntity.GIANT_PHASE_RISING -> RedOrbEntity.GIANT_RISE_TICKS;
			case RedOrbEntity.GIANT_PHASE_CLOSING -> RedOrbEntity.GIANT_CLOSE_TICKS;
			default -> RedOrbEntity.GIANT_ACTIVE_TICKS;
		};
		state.giantPhaseProgress = state.giantRed
			? Mth.clamp((entity.getGiantPhaseTicks() + partialTick) / (float) Math.max(1, giantDur), 0.0f, 1.0f)
			: 0.0f;
		state.detonationMode = entity.isDetonationMode();
		state.crimsonOrbit = entity.isCrimsonOrbit();
		state.crimsonOrbitTicks = state.crimsonOrbit ? (entity.getCrimsonOrbitTicks() + partialTick) : 0.0f;
	}

	@Override
	public void submit(
		RedOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);

		float ageSeconds = state.orbAgeTicks / 20.0f;
		int baseFrameIndex = Math.floorMod((int) Math.floor(ageSeconds * ANIMATION_FPS), FRAME_COUNT);
		float v0 = baseFrameIndex / (float) FRAME_COUNT;
		float v1 = (baseFrameIndex + 1) / (float) FRAME_COUNT;

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);
		float camRx = camMat.m00(), camRy = camMat.m01(), camRz = camMat.m02();
		float camUx = camMat.m10(), camUy = camMat.m11(), camUz = camMat.m12();
		float camFx = camMat.m20(), camFy = camMat.m21(), camFz = camMat.m22();

		if (state.spellMode && state.crimsonOrbit) {
			submitCrimsonOrbitVfx(state, poseStack, collector, camMat, ageSeconds, baseFrameIndex, v0, v1, camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz);
			return;
		}

		if (state.spellMode && state.giantRed) {
			submitGiantRedGale(state, poseStack, collector, camMat, ageSeconds, baseFrameIndex, v0, v1, camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz);
			return;
		}

		if (state.spellMode && state.exploded) {
			submitExplosionAnimation(state, poseStack, collector, camMat, ageSeconds, baseFrameIndex, v0, v1, camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz);
			return;
		}

		// Pendant le mini-freeze ("KA ... BOOM"), l'orbe se comprime violemment sur place avant la libération
		if (state.spellMode && state.freezing) {
			float compress = 1.0f - 0.58f * Mth.clamp(state.freezeProgress * 1.4f, 0.0f, 1.0f);
			poseStack.pushPose();
			poseStack.translate(0.0f, 0.35f, 0.0f);
			poseStack.scale(compress, compress, compress);
			poseStack.mulPose(camMat);

			collector.order(0).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
				(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, 0.65f, -0.02f, 0.0f, 1.0f, 255, 255, 255, 250)
			);
			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.eyes(ORB_TEXTURE),
				(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ORB_HALF_SIZE * 1.25f, 0.0f, v0, v1, 255, 255, 255, 255)
			);
			poseStack.popPose();
			return;
		}

		float scale = state.spellMode ? (state.detonationMode ? 0.88f : 0.58f) : 1.0f;
		float bobOffset = state.spellMode ? 0.0f : Mth.sin(state.orbAgeTicks * 0.08f) * 0.12f;
		float centerY = (state.spellMode ? (state.detonationMode ? 0.25f : 0.35f) : 0.5f) + bobOffset;
		float pulse = 0.96f + 0.08f * Mth.sin(state.orbAgeTicks * (state.spellMode ? 0.45f : 0.18f));
		float spinZ = state.spellMode ? ageSeconds * (state.detonationMode ? 15.0f : 11.0f) : 0.0f;

		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scale, scale, scale);
		poseStack.mulPose(camMat);
		if (spinZ != 0.0f) {
			poseStack.mulPose(new Matrix4f().rotateZ(spinZ));
		}

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.05f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, 0.96f * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, 210)
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.025f);
		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, 0.46f * pulse, 0.0f, 0.0f, 1.0f, 255, 255, 255, 235)
		);
		poseStack.popPose();

		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ORB_HALF_SIZE, 0.0f, v0, v1, 255, 255, 255, 255)
		);
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ELECTRIC_HALF_SIZE, 0.003f, v0, v1, 255, 255, 255, 255)
		);
		poseStack.popPose();

		int altFrame = (baseFrameIndex + 2) % FRAME_COUNT;
		float altV0 = altFrame / (float) FRAME_COUNT;
		float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scale, scale, scale);
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * (state.spellMode ? 4.2f : 0.65f))
				.rotateX((float) Math.toRadians(62.0))
				.rotateZ((float) Math.toRadians(28.0))
		);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, ELECTRIC_HALF_SIZE * 0.96f, 0.0f, altV0, altV1, 255, 225, 225, 255)
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(0.0f, centerY, 0.0f);
		poseStack.scale(scale, scale, scale);
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitOutwardWindRibbons(
				pose, consumer, ageSeconds, baseFrameIndex, camFx, camFy, camFz, 1.0f, 1.0f
			)
		);
		collector.order(6).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(DUST_TEXTURE),
			(pose, consumer) -> emitOutwardDustParticles(
				pose, consumer, ageSeconds, baseFrameIndex,
				camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz, 1.0f, 1.0f
			)
		);
		poseStack.popPose();
	}

	private void submitExplosionAnimation(
		RedOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		Matrix4f camMat,
		float ageSeconds,
		int baseFrameIndex,
		float v0,
		float v1,
		float camRx, float camRy, float camRz,
		float camUx, float camUy, float camUz,
		float camFx, float camFy, float camFz
	) {
		float p = state.explosionProgress;
		float easeOut = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
		float fade = Mth.clamp(1.0f - p, 0.0f, 1.0f);
		int alpha = (int) (fade * 255.0f);
		float shockScale = state.detonationMode ? (0.55f + easeOut * 2.85f) : (0.65f + easeOut * 3.85f);
		float glowBaseHalf = state.detonationMode ? 1.05f : 1.15f;
		float coreScale = Math.max(0.05f, (1.0f - p) * (state.detonationMode ? 0.72f : 0.85f));

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.35f, 0.0f);
		poseStack.mulPose(camMat);

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.04f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, glowBaseHalf * shockScale, 0.0f, 0.0f, 1.0f,
				255, (int) (180 * fade + 60), (int) (180 * fade + 60), Math.max(8, (int) (220 * fade))
			)
		);
		poseStack.popPose();

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, ORB_HALF_SIZE * coreScale * 1.8f, 0.0f, v0, v1, 255, 255, 255, Math.max(10, alpha)
			)
		);

		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, ELECTRIC_HALF_SIZE * shockScale, 0.003f, v0, v1, 255, 210, 210, Math.max(10, alpha)
			)
		);
		poseStack.popPose();

		// Double anneau d'onde de choc rotatif
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.35f, 0.0f);
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(p * 4.5f)
				.rotateX((float) Math.toRadians(76.0))
		);
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, ELECTRIC_HALF_SIZE * shockScale * 1.18f, 0.0f, v0, v1, 255, 235, 235, Math.max(10, alpha)
			)
		);
		poseStack.popPose();

		// Rafale de rubans et particules explosives vers l'extérieur (calibrée à 4.5 blocs pour Detonation)
		float windRadiusScale = state.detonationMode ? (0.80f + easeOut * 1.65f) : (1.0f + easeOut * 2.1f);
		float dustRadiusScale = state.detonationMode ? (0.75f + easeOut * 1.45f) : (1.0f + easeOut * 2.4f);
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.35f, 0.0f);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitOutwardWindRibbons(
				pose, consumer, ageSeconds * 2.4f, baseFrameIndex, camFx, camFy, camFz,
				windRadiusScale, fade
			)
		);
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(DUST_TEXTURE),
			(pose, consumer) -> emitOutwardDustParticles(
				pose, consumer, ageSeconds * 2.2f, baseFrameIndex,
				camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz,
				dustRadiusScale, fade
			)
		);
		poseStack.popPose();
	}

	private void submitGiantRedGale(
		RedOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		Matrix4f camMat,
		float ageSeconds,
		int baseFrameIndex,
		float v0,
		float v1,
		float camRx, float camRy, float camRz,
		float camUx, float camUy, float camUz,
		float camFx, float camFy, float camFz
	) {
		float rawScale = 1.0f;
		float rawGale = 1.0f;
		if (state.giantPhase == RedOrbEntity.GIANT_PHASE_RISING) {
			float p = state.giantPhaseProgress;
			rawScale = 0.45f + 0.55f * (1.0f - (1.0f - p) * (1.0f - p));
			rawGale = 0.45f + 0.55f * p;
		} else if (state.giantPhase == RedOrbEntity.GIANT_PHASE_CLOSING) {
			float p = state.giantPhaseProgress;
			rawScale = Math.max(0.05f, 1.0f - p);
			rawGale = Math.max(0.1f, 1.0f - p);
		}
		final float scaleFactor = rawScale;
		final float galeStrength = rawGale;

		// Cœur immense de 3.5 x 3.5 blocs (demi-taille = 1.75 blocs)
		float coreHalfSize = 1.75f * scaleFactor;
		float electricHalfSize = 2.95f * scaleFactor;
		float glowHalfSize = 4.35f * scaleFactor;
		float pulse = 0.95f + 0.08f * Mth.sin(state.orbAgeTicks * 0.5f);

		poseStack.pushPose();
		poseStack.mulPose(camMat);

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.06f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, glowHalfSize * pulse, 0.0f, 0.0f, 1.0f,
				255, 210, 215, (int) (235 * galeStrength)
			)
		);
		poseStack.popPose();

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, coreHalfSize * pulse, 0.0f, v0, v1,
				255, 255, 255, 255
			)
		);
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, electricHalfSize * pulse, 0.005f, v0, v1,
				255, 235, 235, 255
			)
		);
		poseStack.popPose();

		// Double anneau d'onde de choc rotatif autour de la sphère 3.5x3.5
		int altFrame = (baseFrameIndex + 2) % FRAME_COUNT;
		float altV0 = altFrame / (float) FRAME_COUNT;
		float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * 5.2f)
				.rotateX((float) Math.toRadians(72.0))
				.rotateZ((float) Math.toRadians(18.0))
		);
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(
				pose, consumer, electricHalfSize * 1.65f, 0.0f, altV0, altV1,
				255, 220, 225, (int) (240 * galeStrength)
			)
		);
		poseStack.popPose();

		// Triple couche de rubans de vent géants + poussière projetée vers l'extérieur (rayon 20 blocs)
		float windSpeed = state.giantPhase == RedOrbEntity.GIANT_PHASE_ACTIVE ? ageSeconds * 2.15f : ageSeconds * 1.3f;
		poseStack.pushPose();
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitOutwardWindRibbons(
				pose, consumer, windSpeed, baseFrameIndex, camFx, camFy, camFz,
				2.35f * scaleFactor, galeStrength
			)
		);
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitOutwardWindRibbons(
				pose, consumer, windSpeed + 0.42f, altFrame, camFx, camFy, camFz,
				4.45f * scaleFactor, galeStrength * 0.85f
			)
		);
		collector.order(6).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(DUST_TEXTURE),
			(pose, consumer) -> emitOutwardDustParticles(
				pose, consumer, windSpeed, baseFrameIndex,
				camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz,
				4.8f * scaleFactor, galeStrength
			)
		);
		poseStack.popPose();
	}

	private void submitCrimsonOrbitVfx(
		RedOrbRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		Matrix4f camMat,
		float ageSeconds,
		int baseFrameIndex,
		float v0,
		float v1,
		float camRx, float camRy, float camRz,
		float camUx, float camUy, float camUz,
		float camFx, float camFy, float camFz
	) {
		float totalDur = (float) RedOrbEntity.CRIMSON_ORBIT_DURATION_TICKS;
		float riseFrac = Mth.clamp(state.crimsonOrbitTicks / (float) RedOrbEntity.CRIMSON_ORBIT_RISE_TICKS, 0.25f, 1.0f);
		float closeFrac = state.crimsonOrbitTicks > totalDur - 8.0f
			? Mth.clamp((totalDur - state.crimsonOrbitTicks) / 8.0f, 0.0f, 1.0f)
			: 1.0f;
		final float scaleFactor = riseFrac * closeFrac;
		float pulse = 0.94f + 0.09f * Mth.sin(state.orbAgeTicks * 0.48f);

		float coreHalf = 1.45f * scaleFactor;
		float elecHalf = 2.45f * scaleFactor;
		float glowHalf = 3.65f * scaleFactor;
		int alpha = Math.max(12, Math.min(255, Math.round(240.0f * closeFrac)));

		poseStack.pushPose();
		poseStack.mulPose(camMat);
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.0f, -0.05f);
		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(GLOW_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, glowHalf * pulse, 0.0f, 0.0f, 1.0f, 255, 195, 205, alpha)
		);
		poseStack.popPose();

		collector.order(1).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ORB_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, coreHalf * pulse, 0.0f, v0, v1, 255, 255, 255, 255)
		);
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, elecHalf * pulse, 0.004f, v0, v1, 255, 220, 225, alpha)
		);
		poseStack.popPose();

		int altFrame = (baseFrameIndex + 2) % FRAME_COUNT;
		float altV0 = altFrame / (float) FRAME_COUNT;
		float altV1 = (altFrame + 1) / (float) FRAME_COUNT;

		// Double anneau orbital inclinable (marqueur visuel de l'orbite cramoisie)
		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(ageSeconds * 4.6f)
				.rotateX((float) Math.toRadians(68.0))
				.rotateZ((float) Math.toRadians(22.0))
		);
		collector.order(3).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, elecHalf * 1.65f, 0.0f, altV0, altV1, 255, 210, 215, alpha)
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY(-ageSeconds * 3.4f)
				.rotateX((float) Math.toRadians(86.0))
		);
		collector.order(4).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(ELECTRIC_TEXTURE),
			(pose, consumer) -> renderDoubleSidedQuad(pose, consumer, elecHalf * 2.45f, 0.0f, v0, v1, 255, 185, 195, Math.round(alpha * 0.8f))
		);
		poseStack.popPose();

		// Rubans cramoisis & poussière rayonnante dans le champ d'orbite
		poseStack.pushPose();
		collector.order(5).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(WIND_TEXTURE),
			(pose, consumer) -> emitOutwardWindRibbons(
				pose, consumer, ageSeconds * 1.9f, baseFrameIndex, camFx, camFy, camFz,
				2.85f * scaleFactor, closeFrac
			)
		);
		collector.order(6).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(DUST_TEXTURE),
			(pose, consumer) -> emitOutwardDustParticles(
				pose, consumer, ageSeconds * 1.8f, baseFrameIndex,
				camRx, camRy, camRz, camUx, camUy, camUz, camFx, camFy, camFz,
				3.45f * scaleFactor, closeFrac
			)
		);
		poseStack.popPose();
	}

	private static void emitOutwardWindRibbons(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float ageSeconds,
		int baseFrameIndex,
		float camFx,
		float camFy,
		float camFz,
		float radiusMultiplier,
		float globalFade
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
			float push = 1.0f - (1.0f - cycle) * (1.0f - cycle);
			float fade = Mth.sin(cycle * PI) * globalFade;
			if (fade < 0.12f) {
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

			float rHead = (0.24f + push * 1.28f) * radiusMultiplier;
			float swirlSign = (i % 2 == 0) ? 1.0f : -1.0f;
			float baseAngle = lon + swirlSign * cycle * 2.55f;

			for (int s = 0; s <= WIND_SEGMENTS; s++) {
				float u = s / (float) WIND_SEGMENTS;
				float r = Math.max(0.18f, rHead - u * 0.68f * (0.35f + 0.65f * push) * radiusMultiplier);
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
			float rv0 = frame / (float) FRAME_COUNT;
			float rv1 = (frame + 1) / (float) FRAME_COUNT;
			int cr = 255;
			int cg = 225 + (i % 2) * 20;
			int cb = 230 + (i % 3) * 8;

			for (int s = 0; s < WIND_SEGMENTS; s++) {
				float uA = s / (float) WIND_SEGMENTS;
				float uB = (s + 1) / (float) WIND_SEGMENTS;
				float halfWA = 0.0725f * (1.0f - uA * 0.45f) * fade;
				float halfWB = 0.0725f * (1.0f - uB * 0.45f) * fade;

				float a1x = px[s] - sx[s] * halfWA, a1y = py[s] - sy[s] * halfWA, a1z = pz[s] - sz[s] * halfWA;
				float a2x = px[s] + sx[s] * halfWA, a2y = py[s] + sy[s] * halfWA, a2z = pz[s] + sz[s] * halfWA;
				float b1x = px[s + 1] - sx[s + 1] * halfWB, b1y = py[s + 1] - sy[s + 1] * halfWB, b1z = pz[s + 1] - sz[s + 1] * halfWB;
				float b2x = px[s + 1] + sx[s + 1] * halfWB, b2y = py[s + 1] + sy[s + 1] * halfWB, b2z = pz[s + 1] + sz[s + 1] * halfWB;

				addVertex3D(pose, consumer, a1x, a1y, a1z, uA, rv0, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b1x, b1y, b1z, uB, rv0, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b2x, b2y, b2z, uB, rv1, camFx, camFy, camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, a2x, a2y, a2z, uA, rv1, camFx, camFy, camFz, cr, cg, cb, 255);

				addVertex3D(pose, consumer, a2x, a2y, a2z, uA, rv1, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b2x, b2y, b2z, uB, rv1, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, b1x, b1y, b1z, uB, rv0, -camFx, -camFy, -camFz, cr, cg, cb, 255);
				addVertex3D(pose, consumer, a1x, a1y, a1z, uA, rv0, -camFx, -camFy, -camFz, cr, cg, cb, 255);
			}
		}
	}

	private static void emitOutwardDustParticles(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		float ageSeconds,
		int baseFrameIndex,
		float camRx, float camRy, float camRz,
		float camUx, float camUy, float camUz,
		float camFx, float camFy, float camFz,
		float radiusMultiplier,
		float globalFade
	) {
		for (int i = 0; i < DUST_VOXEL_COUNT; i++) {
			float phaseOffset = ((i * 0.618034f) % 1.0f);
			float speed = 0.56f + (i % 5) * 0.09f;
			float cycle = (ageSeconds * speed + phaseOffset) % 1.0f;
			float accel = 1.0f - (1.0f - cycle) * (1.0f - cycle);
			float fade = Mth.sin(cycle * PI) * globalFade;
			if (fade < 0.12f) {
				continue;
			}

			float baseNy = 1.0f - (2.0f * (i + 0.5f)) / DUST_VOXEL_COUNT;
			float baseLat = (float) Math.asin(Math.max(-0.98f, Math.min(0.98f, baseNy)));
			float baseLon = i * GOLDEN_ANGLE;

			float rMax = (1.38f + (i % 4) * 0.16f) * radiusMultiplier;
			float r = (0.21f + accel * (rMax - 0.21f));
			float swirlSign = (i % 3 == 0) ? -1.0f : 1.0f;
			float lon = baseLon + swirlSign * accel * (2.6f + (i % 3) * 0.5f);
			float lat = baseLat * (1.0f - accel * 0.28f) + Mth.sin(ageSeconds * 1.6f + i) * 0.08f;

			float cosLat = Mth.cos(lat);
			float cx = r * cosLat * Mth.cos(lon);
			float cy = r * Mth.sin(lat);
			float cz = r * cosLat * Mth.sin(lon);
			float h = (0.025f + (i % 3) * 0.012f) * (1.0f - accel * 0.28f) * fade;

			int variant = i % 4;
			float u0 = variant * 0.25f;
			float u1 = u0 + 0.25f;
			int frame = (baseFrameIndex + i) % FRAME_COUNT;
			float dv0 = frame / (float) FRAME_COUNT;
			float dv1 = (frame + 1) / (float) FRAME_COUNT;

			int rCol = 255;
			int gCol = (variant == 2) ? 215 : 242;
			int bCol = (variant == 2) ? 220 : 248;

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
