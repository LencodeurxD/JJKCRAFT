package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.entity.DomainExpansionEntity;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renderer 3D du Domaine Expansion de Gojo :
 * - affectedByCulling() = false pour que les textures NE disparaissent JAMAIS en marchant.
 * - PHASE_WARP_TRANSITION (5s) : sphère de néant noir + tunnel de lignes mauves & rouges filant dans une seule direction.
 * - PHASE_ACTIVE : dôme à r - 1.35f (strictement à l'intérieur de la coque étanche) + nébuleuses + étoiles + Trou Noir géant.
 */
public class DomainExpansionEntityRenderer extends EntityRenderer<DomainExpansionEntity, DomainExpansionRenderState> {
	private static final Identifier SKY_STARS_TEX = JjkcraftMod.id("textures/entity/domain_sky_stars.png");
	private static final Identifier NEBULA_TEX = JjkcraftMod.id("textures/entity/domain_nebula.png");
	private static final Identifier WARP_STREAKS_TEX = JjkcraftMod.id("textures/entity/domain_warp_streaks.png");
	private static final Identifier BLACK_HOLE_TEX = JjkcraftMod.id("textures/entity/domain_black_hole.png");
	private static final Identifier BLACK_HOLE_GLOW_TEX = JjkcraftMod.id("textures/entity/domain_black_hole_glow.png");
	private static final Identifier INFO_STREAM_TEX = JjkcraftMod.id("textures/entity/domain_info_stream.png");
	private static final Identifier CRACKS_TEX = JjkcraftMod.id("textures/entity/domain_cracks.png");

	private static final int BLACK_HOLE_FRAMES = 16;
	private static final int WARP_FRAMES = 4;
	private static final int INFO_FRAMES = 4;
	private static final int CRACK_FRAMES = 4;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;
	// Teintes douces des flux d'information (blanc, bleu glace, rose, menthe, doré) : l'info « de toutes les couleurs » de Gojo
	private static final int[][] INFO_TINTS = {
		{255, 255, 255}, {190, 235, 255}, {255, 205, 255}, {200, 255, 245}, {255, 235, 200}
	};

	public DomainExpansionEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(DomainExpansionEntity entity) {
		return false;
	}

	@Override
	public DomainExpansionRenderState createRenderState() {
		return new DomainExpansionRenderState();
	}

	@Override
	public void extractRenderState(DomainExpansionEntity entity, DomainExpansionRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.phase = entity.getPhase();
		boolean frozen = state.phase == DomainExpansionEntity.PHASE_IMPACT;
		state.ageTicks = frozen ? entity.getClientVisualTicks() : (entity.getClientVisualTicks() + partialTick);
		state.phaseTicks = frozen ? entity.getClientPhaseTicks() : (entity.getClientPhaseTicks() + partialTick);
		state.radius = entity.getDomainRadius();
		state.facingYaw = entity.getFacingYaw();
		state.capturedOffsets.clear();

		if (state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
			Vec3 domainPos = entity.getPosition(partialTick);
			for (int entityId : DomainClientState.getCapturedEntityIds()) {
				Entity target = entity.level().getEntity(entityId);
				if (target != null && target.isAlive()) {
					Vec3 tp = target.getPosition(partialTick);
					state.capturedOffsets.add(new DomainExpansionRenderState.CapturedVisual(
						(float) (tp.x - domainPos.x),
						(float) (tp.y - domainPos.y),
						(float) (tp.z - domainPos.z),
						target.getBbHeight(),
						entityId
					));
				}
			}
		}
	}

	@Override
	public void submit(
		DomainExpansionRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float r = state.radius;
		float ageSec = state.ageTicks / 20.0f;
		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);

		if (state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
			float p = Mth.clamp(state.phaseTicks / 60.0f, 0.0f, 1.0f);
			renderGroundRing(poseStack, collector, 1.4f + p * 2.8f, Math.round(220 * p), 56, 189, 248);
			return;
		}

		if (state.phase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
			float p = Mth.clamp(state.phaseTicks / 100.0f, 0.0f, 1.0f);
			renderWarpLightTunnel(poseStack, collector, r, state.facingYaw, ageSec, p);
			return;
		}

		if (state.phase == DomainExpansionEntity.PHASE_IMPACT || state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
			renderInnerCosmicSky(poseStack, collector, r - 1.35f, ageSec, 1.0f);
			renderNebulaLayers(poseStack, collector, r - 1.85f, ageSec, 0.92f);
			renderVoidFloor(poseStack, collector, r - 1.5f, ageSec, 1.0f);
			renderWhiteEyeBlackHole(poseStack, collector, camMat, r, state.facingYaw, ageSec, 1.0f);
			renderInfoStreams(poseStack, collector, r - 2.6f, ageSec, 1.0f);
			renderCapturedStasisRings(poseStack, collector, state, ageSec);
			return;
		}

		if (state.phase == DomainExpansionEntity.PHASE_COLLAPSING) {
			float p = Mth.clamp(state.phaseTicks / 30.0f, 0.0f, 1.0f);
			float fade = 1.0f - p;
			renderInnerCosmicSky(poseStack, collector, r - 1.35f, ageSec, fade * 0.94f);
			renderNebulaLayers(poseStack, collector, r - 1.85f, ageSec, fade * 0.80f);
			renderVoidFloor(poseStack, collector, r - 1.5f, ageSec, fade);
			renderWhiteEyeBlackHole(poseStack, collector, camMat, r, state.facingYaw, ageSec, fade);
			renderFractureShell(poseStack, collector, r - 1.25f, p);
		}
	}

	private static void renderWarpLightTunnel(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float facingYawDeg, float ageSec, float progress
	) {
		float envelope = Mth.sin(Math.min(1.0f, progress * 1.15f) * Mth.PI * 0.5f);
		int alphaInner = Math.round(240 * envelope);
		int alphaOuter = Math.round(205 * envelope);
		int frame = Math.floorMod((int) Math.floor(ageSec * 20.0f), WARP_FRAMES);
		float vBase0 = frame / (float) WARP_FRAMES;
		float vBase1 = (frame + 1) / (float) WARP_FRAMES;
		float scrollOffset = (ageSec * 5.2f) % 1.0f;

		// Sphère de néant noir opaque en arrière-plan pour les vues externes / 3ème personne
		collector.order(0).submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(SKY_STARS_TEX), (pose, c) -> {
			renderInnerSphere(pose, c, radius * 0.88f, 0.0f, 1.0f, 1.0f, 2, 1, 6, 255);
		});

		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f()
			.rotateY(-facingYawDeg * ((float) Math.PI / 180.0f))
			.rotateX((float) (Math.PI * 0.5)));

		float[] radii = new float[] { radius * 0.36f, radius * 0.68f };
		int[] alphas = new int[] { alphaInner, alphaOuter };

		for (int layer = 0; layer < 2; layer++) {
			final float cylR = radii[layer];
			final int a = alphas[layer];
			final float vScroll = (scrollOffset + layer * 0.37f) % 1.0f;
			collector.order(layer + 1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(WARP_STREAKS_TEX), (pose, c) -> {
				int segs = 24;
				float halfLen = radius * 1.35f;
				float spanV = (vBase1 - vBase0);
				float v0 = vBase0 + vScroll * spanV * 0.25f;
				float v1 = vBase1;
				for (int i = 0; i < segs; i++) {
					float a0 = (i / (float) segs) * (Mth.PI * 2.0f);
					float a1 = ((i + 1) / (float) segs) * (Mth.PI * 2.0f);
					float u0 = (i / (float) segs) * 2.0f;
					float u1 = ((i + 1) / (float) segs) * 2.0f;

					float x0 = Mth.cos(a0) * cylR, z0 = Mth.sin(a0) * cylR;
					float x1 = Mth.cos(a1) * cylR, z1 = Mth.sin(a1) * cylR;

					c.addVertex(pose, x0, -halfLen, z0).setColor(255, 255, 255, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x0,  halfLen, z0).setColor(255, 255, 255, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1,  halfLen, z1).setColor(255, 255, 255, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, -halfLen, z1).setColor(255, 255, 255, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				}
			});
		}
		poseStack.popPose();
	}

	private static void renderInnerCosmicSky(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float ageSec, float alphaNorm
	) {
		int a = Math.round(255 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (a <= 4) return;
		float steppedU = (float) Math.floor(ageSec * 2.0f) / 256.0f;

		collector.order(0).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(SKY_STARS_TEX), (pose, c) -> {
			renderInnerSphere(pose, c, radius, steppedU, 4.0f, 3.0f, 185, 210, 255, a);
		});
	}

	private static void renderNebulaLayers(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float ageSec, float alphaNorm
	) {
		int a = Math.round(220 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (a <= 4) return;
		float drift1 = (ageSec * 0.018f) % 1.0f;
		float drift2 = (-ageSec * 0.011f) % 1.0f;

		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(NEBULA_TEX), (pose, c) -> {
			renderInnerSphere(pose, c, radius, drift1, 3.0f, 2.0f, 180, 225, 255, a);
		});
		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(NEBULA_TEX), (pose, c) -> {
			renderInnerSphere(pose, c, radius - 0.55f, drift2, 2.0f, 2.0f, 210, 195, 255, Math.round(a * 0.55f));
		});
	}

	private static void renderInnerSphere(
		PoseStack.Pose pose, VertexConsumer c, float radius,
		float uOffset, float uTile, float vTile,
		int rCol, int gCol, int bCol, int alpha
	) {
		int lonSteps = 24;
		int latSteps = 14;
		for (int lat = 0; lat < latSteps; lat++) {
			float phi0 = (float) (-Math.PI * 0.5 + Math.PI * (lat / (float) latSteps));
			float phi1 = (float) (-Math.PI * 0.5 + Math.PI * ((lat + 1) / (float) latSteps));
			float v0 = (lat / (float) latSteps) * vTile;
			float v1 = ((lat + 1) / (float) latSteps) * vTile;

			for (int lon = 0; lon < lonSteps; lon++) {
				float theta0 = (float) (Math.PI * 2.0 * (lon / (float) lonSteps));
				float theta1 = (float) (Math.PI * 2.0 * ((lon + 1) / (float) lonSteps));
				float u0 = (lon / (float) lonSteps) * uTile + uOffset;
				float u1 = ((lon + 1) / (float) lonSteps) * uTile + uOffset;

				float x00 = radius * Mth.cos(phi0) * Mth.cos(theta0), y00 = radius * Mth.sin(phi0), z00 = radius * Mth.cos(phi0) * Mth.sin(theta0);
				float x10 = radius * Mth.cos(phi0) * Mth.cos(theta1), y10 = radius * Mth.sin(phi0), z10 = radius * Mth.cos(phi0) * Mth.sin(theta1);
				float x11 = radius * Mth.cos(phi1) * Mth.cos(theta1), y11 = radius * Mth.sin(phi1), z11 = radius * Mth.cos(phi1) * Mth.sin(theta1);
				float x01 = radius * Mth.cos(phi1) * Mth.cos(theta0), y01 = radius * Mth.sin(phi1), z01 = radius * Mth.cos(phi1) * Mth.sin(theta0);

				c.addVertex(pose, x00, y00, z00).setColor(rCol, gCol, bCol, alpha).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
				c.addVertex(pose, x01, y01, z01).setColor(rCol, gCol, bCol, alpha).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
				c.addVertex(pose, x11, y11, z11).setColor(rCol, gCol, bCol, alpha).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
				c.addVertex(pose, x10, y10, z10).setColor(rCol, gCol, bCol, alpha).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
			}
		}
	}

	private static void renderWhiteEyeBlackHole(
		PoseStack poseStack, SubmitNodeCollector collector, Matrix4f camMat,
		float domainRadius, float facingYawDeg, float ageSec, float alphaNorm
	) {
		int a = Math.round(255 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (a <= 4) return;

		float yawRad = (facingYawDeg + 180.0f) * ((float) Math.PI / 180.0f);
		float dist = domainRadius * 0.68f;
		float bx = -Mth.sin(yawRad) * dist;
		float by = domainRadius * 0.32f;
		float bz = Mth.cos(yawRad) * dist;

		int frame = Math.floorMod((int) Math.floor(ageSec * 12.0f), BLACK_HOLE_FRAMES);
		float v0 = frame / (float) BLACK_HOLE_FRAMES;
		float v1 = (frame + 1) / (float) BLACK_HOLE_FRAMES;
		float halfSize = domainRadius * 0.50f * (1.0f + 0.025f * Mth.sin(ageSec * 2.2f));

		poseStack.pushPose();
		poseStack.translate(bx, by, bz);
		poseStack.mulPose(camMat);

		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLACK_HOLE_GLOW_TEX),
			(pose, c) -> renderQuad(pose, c, halfSize * 1.48f, -0.06f, 0.0f, 1.0f, 255, 255, 255, Math.round(a * 0.92f)));
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLACK_HOLE_TEX),
			(pose, c) -> renderQuad(pose, c, halfSize, 0.0f, v0, v1, 255, 255, 255, a));
		poseStack.popPose();
	}

	private static void renderInfoStreams(
		PoseStack poseStack, SubmitNodeCollector collector,
		float maxRadius, float ageSec, float alphaNorm
	) {
		int baseFrame = Math.floorMod((int) Math.floor(ageSec * 10.0f), INFO_FRAMES);
		collector.order(4).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(INFO_STREAM_TEX), (pose, c) -> {
			int bandCount = 22;
			for (int i = 0; i < bandCount; i++) {
				float cycle = ((ageSec * (0.45f + (i % 3) * 0.14f) + i * 0.27f) % 1.0f + 1.0f) % 1.0f;
				float y = -maxRadius * 0.20f + (i / (float) bandCount) * maxRadius * 0.85f;
				float bandR = maxRadius * (0.42f + (i % 4) * 0.13f);
				float angStart = cycle * (Mth.PI * 2.0f) + i * 1.1f;
				float arcLen = 1.15f;
				float halfH = 0.24f;
				int a = Math.round(215 * Mth.sin(cycle * Mth.PI) * alphaNorm);
				if (a < 10) continue;

				int f = Math.floorMod(baseFrame + i, INFO_FRAMES);
				float v0 = f / (float) INFO_FRAMES;
				float v1 = (f + 1) / (float) INFO_FRAMES;

				int[] tint = INFO_TINTS[i % INFO_TINTS.length];
				int tr = tint[0], tg = tint[1], tb = tint[2];
				int segs = 6;
				for (int s = 0; s < segs; s++) {
					float t0 = s / (float) segs;
					float t1 = (s + 1) / (float) segs;
					float a0 = angStart + t0 * arcLen;
					float a1 = angStart + t1 * arcLen;
					float x0 = Mth.cos(a0) * bandR, z0 = Mth.sin(a0) * bandR;
					float x1 = Mth.cos(a1) * bandR, z1 = Mth.sin(a1) * bandR;

					c.addVertex(pose, x0, y - halfH, z0).setColor(tr, tg, tb, a).setUv(t0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y - halfH, z1).setColor(tr, tg, tb, a).setUv(t1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y + halfH, z1).setColor(tr, tg, tb, a).setUv(t1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x0, y + halfH, z0).setColor(tr, tg, tb, a).setUv(t0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});
	}

	/** Sol du Vide : disque d'étoiles qui dérive doucement + ondes lumineuses qui partent du centre. */
	private static void renderVoidFloor(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float ageSec, float alphaNorm
	) {
		int discAlpha = Math.round(120 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (discAlpha <= 4) return;
		final float y = -0.47f;
		float driftU = (ageSec * 0.015f) % 1.0f;
		float driftV = (-ageSec * 0.010f) % 1.0f;

		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(SKY_STARS_TEX), (pose, c) -> {
			int rings = 8;
			int segs = 36;
			for (int ri = 0; ri < rings; ri++) {
				float r0 = radius * (ri / (float) rings);
				float r1 = radius * ((ri + 1) / (float) rings);
				for (int i = 0; i < segs; i++) {
					float a0 = (i / (float) segs) * (Mth.PI * 2.0f);
					float a1 = ((i + 1) / (float) segs) * (Mth.PI * 2.0f);
					float x00 = Mth.cos(a0) * r0, z00 = Mth.sin(a0) * r0;
					float x01 = Mth.cos(a0) * r1, z01 = Mth.sin(a0) * r1;
					float x11 = Mth.cos(a1) * r1, z11 = Mth.sin(a1) * r1;
					float x10 = Mth.cos(a1) * r0, z10 = Mth.sin(a1) * r0;
					c.addVertex(pose, x00, y, z00).setColor(150, 200, 255, discAlpha).setUv(x00 * 0.07f + driftU, z00 * 0.07f + driftV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x01, y, z01).setColor(150, 200, 255, discAlpha).setUv(x01 * 0.07f + driftU, z01 * 0.07f + driftV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x11, y, z11).setColor(150, 200, 255, discAlpha).setUv(x11 * 0.07f + driftU, z11 * 0.07f + driftV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x10, y, z10).setColor(150, 200, 255, discAlpha).setUv(x10 * 0.07f + driftU, z10 * 0.07f + driftV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});

		int frame = Math.floorMod((int) Math.floor(ageSec * 8.0f), INFO_FRAMES);
		float fv0 = frame / (float) INFO_FRAMES;
		float fv1 = (frame + 1) / (float) INFO_FRAMES;
		collector.order(4).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(INFO_STREAM_TEX), (pose, c) -> {
			int segs = 48;
			for (int k = 0; k < 3; k++) {
				float cycle = (ageSec * 0.28f + k / 3.0f) % 1.0f;
				float ringR = 1.0f + cycle * (radius - 1.0f);
				float inner = Math.max(0.1f, ringR - 0.45f);
				int a = Math.round(210 * (1.0f - cycle) * Mth.clamp(alphaNorm, 0.0f, 1.0f));
				if (a < 8) continue;
				for (int i = 0; i < segs; i++) {
					float a0 = (i / (float) segs) * (Mth.PI * 2.0f);
					float a1 = ((i + 1) / (float) segs) * (Mth.PI * 2.0f);
					float u0 = (i / (float) segs) * 6.0f;
					float u1 = ((i + 1) / (float) segs) * 6.0f;
					c.addVertex(pose, Mth.cos(a0) * inner, y + 0.012f, Mth.sin(a0) * inner).setColor(190, 235, 255, a).setUv(u0, fv1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, Mth.cos(a0) * ringR, y + 0.012f, Mth.sin(a0) * ringR).setColor(255, 255, 255, a).setUv(u0, fv0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, Mth.cos(a1) * ringR, y + 0.012f, Mth.sin(a1) * ringR).setColor(255, 255, 255, a).setUv(u1, fv0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, Mth.cos(a1) * inner, y + 0.012f, Mth.sin(a1) * inner).setColor(190, 235, 255, a).setUv(u1, fv1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});
	}

	private static void renderCapturedStasisRings(
		PoseStack poseStack, SubmitNodeCollector collector,
		DomainExpansionRenderState state, float ageSec
	) {
		if (state.capturedOffsets.isEmpty()) return;
		int frame = Math.floorMod((int) Math.floor(ageSec * 8.0f), INFO_FRAMES);
		float v0 = frame / (float) INFO_FRAMES;
		float v1 = (frame + 1) / (float) INFO_FRAMES;

		collector.order(5).submitCustomGeometry(poseStack, RenderTypes.eyes(INFO_STREAM_TEX), (pose, c) -> {
			for (DomainExpansionRenderState.CapturedVisual target : state.capturedOffsets) {
				float y = target.relY() + target.height() + 0.35f;
				float rx = target.relX();
				float rz = target.relZ();
				float ringR = 0.56f;
				float h = 0.16f;
				float rot = (float) Math.floor(ageSec * 6.0f) * 0.25f + target.seed();
				int segs = 10;
				for (int s = 0; s < segs; s++) {
					float u0 = s / (float) segs;
					float u1 = (s + 1) / (float) segs;
					float a0 = rot + u0 * (Mth.PI * 2.0f);
					float a1 = rot + u1 * (Mth.PI * 2.0f);
					float x0 = rx + Mth.cos(a0) * ringR, z0 = rz + Mth.sin(a0) * ringR;
					float x1 = rx + Mth.cos(a1) * ringR, z1 = rz + Mth.sin(a1) * ringR;
					c.addVertex(pose, x0, y - h, z0).setColor(56, 189, 248, 240).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y - h, z1).setColor(56, 189, 248, 240).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y + h, z1).setColor(255, 255, 255, 240).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x0, y + h, z0).setColor(255, 255, 255, 240).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});
	}

	private static void renderFractureShell(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float progress
	) {
		int crackFrame = Math.min(CRACK_FRAMES - 1, (int) Math.floor(progress * CRACK_FRAMES));
		float v0 = crackFrame / (float) CRACK_FRAMES;
		float v1 = (crackFrame + 1) / (float) CRACK_FRAMES;
		int alpha = Math.round(255 * (1.0f - Math.max(0.0f, progress - 0.55f) / 0.45f));

		collector.order(6).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(CRACKS_TEX), (pose, c) -> {
			int faces = 12;
			for (int i = 0; i < faces; i++) {
				float a0 = (i / (float) faces) * (Mth.PI * 2.0f);
				float a1 = ((i + 1) / (float) faces) * (Mth.PI * 2.0f);
				float x0 = Mth.cos(a0) * radius, z0 = Mth.sin(a0) * radius;
				float x1 = Mth.cos(a1) * radius, z1 = Mth.sin(a1) * radius;
				float yLow = -radius * 0.45f;
				float yHigh = radius * 0.75f;
				c.addVertex(pose, x0, yLow, z0).setColor(255, 255, 255, alpha).setUv(0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, x1, yLow, z1).setColor(255, 255, 255, alpha).setUv(1f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, x1, yHigh, z1).setColor(56, 189, 248, alpha).setUv(1f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, x0, yHigh, z0).setColor(56, 189, 248, alpha).setUv(0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
			}
		});
	}

	private static void renderGroundRing(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, int alpha, int rCol, int gCol, int bCol
	) {
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(INFO_STREAM_TEX), (pose, c) -> {
			int segs = 24;
			float inner = Math.max(0.2f, radius - 0.55f);
			for (int i = 0; i < segs; i++) {
				float a0 = (i / (float) segs) * (Mth.PI * 2.0f);
				float a1 = ((i + 1) / (float) segs) * (Mth.PI * 2.0f);
				float ix0 = Mth.cos(a0) * inner, iz0 = Mth.sin(a0) * inner;
				float ox0 = Mth.cos(a0) * radius, oz0 = Mth.sin(a0) * radius;
				float ox1 = Mth.cos(a1) * radius, oz1 = Mth.sin(a1) * radius;
				float ix1 = Mth.cos(a1) * inner, iz1 = Mth.sin(a1) * inner;
				c.addVertex(pose, ix0, 0.08f, iz0).setColor(rCol, gCol, bCol, alpha).setUv(0f, 0.25f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, ox0, 0.08f, oz0).setColor(rCol, gCol, bCol, alpha).setUv(0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, ox1, 0.08f, oz1).setColor(rCol, gCol, bCol, alpha).setUv(1f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
				c.addVertex(pose, ix1, 0.08f, iz1).setColor(rCol, gCol, bCol, alpha).setUv(1f, 0.25f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
			}
		});
	}

	private static void renderQuad(
		PoseStack.Pose pose, VertexConsumer c,
		float h, float z, float v0, float v1,
		int r, int g, int b, int a
	) {
		c.addVertex(pose, -h, -h, z).setColor(r, g, b, a).setUv(0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose,  h, -h, z).setColor(r, g, b, a).setUv(1f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose,  h,  h, z).setColor(r, g, b, a).setUv(1f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose, -h,  h, z).setColor(r, g, b, a).setUv(0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
	}
}
