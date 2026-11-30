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
 * Renderer 3D Pixel Art pour l'Extension du Territoire de Gojo (Muryōkūsho) :
 * - Dôme stellaire interne à faces inversées (défilement UV par paliers pixel-perfect)
 * - Trou Noir / Œil Blanc animé sur spritesheet 16 frames + halo tramé Bayer
 * - Rubans de flux d'information pixel art en parallaxe
 * - Anneau d'onde de choc à l'expansion & fissures blanches à l'effondrement
 * - Anneaux de surcharge autour des entités figées dans le territoire
 */
public class DomainExpansionEntityRenderer extends EntityRenderer<DomainExpansionEntity, DomainExpansionRenderState> {

	private static final Identifier SKY_STARS_TEX = JjkcraftMod.id("textures/entity/domain_sky_stars.png");
	private static final Identifier BLACK_HOLE_TEX = JjkcraftMod.id("textures/entity/domain_black_hole.png");
	private static final Identifier BLACK_HOLE_GLOW_TEX = JjkcraftMod.id("textures/entity/domain_black_hole_glow.png");
	private static final Identifier INFO_STREAM_TEX = JjkcraftMod.id("textures/entity/domain_info_stream.png");
	private static final Identifier CRACKS_TEX = JjkcraftMod.id("textures/entity/domain_cracks.png");

	private static final int BLACK_HOLE_FRAMES = 16;
	private static final int INFO_FRAMES = 4;
	private static final int CRACK_FRAMES = 4;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	public DomainExpansionEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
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

		// Phase 1 : cercle d'invocation pixel art sous le lanceur
		if (state.phase == DomainExpansionEntity.PHASE_HAND_SIGN) {
			float p = Mth.clamp(state.phaseTicks / 18.0f, 0.0f, 1.0f);
			renderGroundRing(poseStack, collector, 1.4f + p * 2.2f, Math.round(210 * p), 56, 189, 248);
			return;
		}

		// Phase 2 : onde de choc au sol + montée du ciel interne
		if (state.phase == DomainExpansionEntity.PHASE_EXPANDING) {
			float p = Mth.clamp(state.phaseTicks / 24.0f, 0.0f, 1.0f);
			float ringRadius = 1.5f + p * (r + 1.5f);
			int alpha = Math.round(230 * (1.0f - p * 0.45f));
			renderGroundRing(poseStack, collector, ringRadius, alpha, 56, 189, 248);
			renderGroundRing(poseStack, collector, ringRadius * 0.72f, Math.round(alpha * 0.8f), 255, 255, 255);
			renderInnerCosmicSky(poseStack, collector, r - 0.95f, ageSec, p * 0.85f);
			return;
		}

		// Phase 3 & 4 : Ciel étoilé interne + Trou Noir 16 frames + Flux d'information + Anneaux des cibles
		if (state.phase == DomainExpansionEntity.PHASE_IMPACT || state.phase == DomainExpansionEntity.PHASE_ACTIVE) {
			float skyAlpha = 0.96f;
			renderInnerCosmicSky(poseStack, collector, r - 0.95f, ageSec, skyAlpha);
			renderWhiteEyeBlackHole(poseStack, collector, camMat, r, state.facingYaw, ageSec, 1.0f);
			renderInfoStreams(poseStack, collector, r - 2.2f, ageSec, 1.0f);
			renderCapturedStasisRings(poseStack, collector, state, ageSec);
			return;
		}

		// Phase 5 : Fissuration blanche en 4 étapes & disparition
		if (state.phase == DomainExpansionEntity.PHASE_COLLAPSING) {
			float p = Mth.clamp(state.phaseTicks / 26.0f, 0.0f, 1.0f);
			float fade = 1.0f - p;
			renderInnerCosmicSky(poseStack, collector, r - 0.95f, ageSec, fade * 0.9f);
			renderWhiteEyeBlackHole(poseStack, collector, camMat, r, state.facingYaw, ageSec, fade);
			renderFractureShell(poseStack, collector, r - 0.65f, p);
		}
	}

	private static void renderInnerCosmicSky(
		PoseStack poseStack, SubmitNodeCollector collector,
		float radius, float ageSec, float alphaNorm
	) {
		int a = Math.round(255 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (a <= 4) return;

		// Défilement discret pixel-perfect (64px) pour conserver la netteté des étoiles
		float steppedU = (float) Math.floor(ageSec * 3.0f) / 64.0f;

		collector.order(0).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(SKY_STARS_TEX), (pose, c) -> {
			int lonSteps = 20;
			int latSteps = 12;
			for (int lat = 0; lat < latSteps; lat++) {
				float phi0 = (float) (-Math.PI * 0.5 + Math.PI * (lat / (float) latSteps));
				float phi1 = (float) (-Math.PI * 0.5 + Math.PI * ((lat + 1) / (float) latSteps));
				float v0 = (lat / (float) latSteps) * 3.0f;
				float v1 = ((lat + 1) / (float) latSteps) * 3.0f;

				for (int lon = 0; lon < lonSteps; lon++) {
					float theta0 = (float) (Math.PI * 2.0 * (lon / (float) lonSteps));
					float theta1 = (float) (Math.PI * 2.0 * ((lon + 1) / (float) lonSteps));
					float u0 = (lon / (float) lonSteps) * 4.0f + steppedU;
					float u1 = ((lon + 1) / (float) lonSteps) * 4.0f + steppedU;

					float x00 = radius * Mth.cos(phi0) * Mth.cos(theta0);
					float y00 = radius * Mth.sin(phi0);
					float z00 = radius * Mth.cos(phi0) * Mth.sin(theta0);

					float x10 = radius * Mth.cos(phi0) * Mth.cos(theta1);
					float y10 = radius * Mth.sin(phi0);
					float z10 = radius * Mth.cos(phi0) * Mth.sin(theta1);

					float x11 = radius * Mth.cos(phi1) * Mth.cos(theta1);
					float y11 = radius * Mth.sin(phi1);
					float z11 = radius * Mth.cos(phi1) * Mth.sin(theta1);

					float x01 = radius * Mth.cos(phi1) * Mth.cos(theta0);
					float y01 = radius * Mth.sin(phi1);
					float z01 = radius * Mth.cos(phi1) * Mth.sin(theta0);

					// Winding inversé : visible depuis l'intérieur du domaine
					c.addVertex(pose, x00, y00, z00).setColor(255, 255, 255, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
					c.addVertex(pose, x01, y01, z01).setColor(255, 255, 255, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
					c.addVertex(pose, x11, y11, z11).setColor(255, 255, 255, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
					c.addVertex(pose, x10, y10, z10).setColor(255, 255, 255, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, -1, 0);
				}
			}
		});
	}

	private static void renderWhiteEyeBlackHole(
		PoseStack poseStack, SubmitNodeCollector collector, Matrix4f camMat,
		float domainRadius, float facingYawDeg, float ageSec, float alphaNorm
	) {
		int a = Math.round(255 * Mth.clamp(alphaNorm, 0.0f, 1.0f));
		if (a <= 4) return;

		float yawRad = (facingYawDeg + 180.0f) * ((float) Math.PI / 180.0f);
		float dist = domainRadius * 0.72f;
		float bx = -Mth.sin(yawRad) * dist;
		float by = domainRadius * 0.42f;
		float bz = Mth.cos(yawRad) * dist;

		int frame = Math.floorMod((int) Math.floor(ageSec * 12.0f), BLACK_HOLE_FRAMES);
		float v0 = frame / (float) BLACK_HOLE_FRAMES;
		float v1 = (frame + 1) / (float) BLACK_HOLE_FRAMES;
		float halfSize = domainRadius * 0.34f;

		poseStack.pushPose();
		poseStack.translate(bx, by, bz);
		poseStack.mulPose(camMat);

		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(BLACK_HOLE_GLOW_TEX),
			(pose, c) -> renderQuad(pose, c, halfSize * 1.45f, -0.05f, 0.0f, 1.0f, 255, 255, 255, Math.round(a * 0.90f)));
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.eyes(BLACK_HOLE_TEX),
			(pose, c) -> renderQuad(pose, c, halfSize, 0.0f, v0, v1, 255, 255, 255, a));
		poseStack.popPose();
	}

	private static void renderInfoStreams(
		PoseStack poseStack, SubmitNodeCollector collector,
		float maxRadius, float ageSec, float alphaNorm
	) {
		int baseFrame = Math.floorMod((int) Math.floor(ageSec * 10.0f), INFO_FRAMES);
		collector.order(3).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(INFO_STREAM_TEX), (pose, c) -> {
			int bandCount = 12;
			for (int i = 0; i < bandCount; i++) {
				float cycle = ((ageSec * (0.45f + (i % 3) * 0.14f) + i * 0.27f) % 1.0f + 1.0f) % 1.0f;
				float y = -maxRadius * 0.25f + (i / (float) bandCount) * maxRadius * 0.95f;
				float bandR = maxRadius * (0.42f + (i % 4) * 0.13f);
				float angStart = cycle * (Mth.PI * 2.0f) + i * 1.1f;
				float arcLen = 1.15f;
				float halfH = 0.22f;
				int a = Math.round(215 * Mth.sin(cycle * Mth.PI) * alphaNorm);
				if (a < 10) continue;

				int f = Math.floorMod(baseFrame + i, INFO_FRAMES);
				float v0 = f / (float) INFO_FRAMES;
				float v1 = (f + 1) / (float) INFO_FRAMES;

				int segs = 6;
				for (int s = 0; s < segs; s++) {
					float t0 = s / (float) segs;
					float t1 = (s + 1) / (float) segs;
					float a0 = angStart + t0 * arcLen;
					float a1 = angStart + t1 * arcLen;
					float x0 = Mth.cos(a0) * bandR;
					float z0 = Mth.sin(a0) * bandR;
					float x1 = Mth.cos(a1) * bandR;
					float z1 = Mth.sin(a1) * bandR;

					c.addVertex(pose, x0, y - halfH, z0).setColor(255, 255, 255, a).setUv(t0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y - halfH, z1).setColor(255, 255, 255, a).setUv(t1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x1, y + halfH, z1).setColor(255, 255, 255, a).setUv(t1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
					c.addVertex(pose, x0, y + halfH, z0).setColor(255, 255, 255, a).setUv(t0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 1, 0);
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

		collector.order(4).submitCustomGeometry(poseStack, RenderTypes.eyes(INFO_STREAM_TEX), (pose, c) -> {
			for (DomainExpansionRenderState.CapturedVisual target : state.capturedOffsets) {
				float y = target.relY() + target.height() + 0.35f;
				float rx = target.relX();
				float rz = target.relZ();
				float ringR = 0.52f;
				float h = 0.14f;
				float rot = (float) Math.floor(ageSec * 6.0f) * 0.25f + target.seed();
				int segs = 8;
				for (int s = 0; s < segs; s++) {
					float u0 = s / (float) segs;
					float u1 = (s + 1) / (float) segs;
					float a0 = rot + u0 * (Mth.PI * 2.0f);
					float a1 = rot + u1 * (Mth.PI * 2.0f);
					float x0 = rx + Mth.cos(a0) * ringR;
					float z0 = rz + Mth.sin(a0) * ringR;
					float x1 = rx + Mth.cos(a1) * ringR;
					float z1 = rz + Mth.sin(a1) * ringR;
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

		collector.order(5).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(CRACKS_TEX), (pose, c) -> {
			int faces = 12;
			for (int i = 0; i < faces; i++) {
				float a0 = (i / (float) faces) * (Mth.PI * 2.0f);
				float a1 = ((i + 1) / (float) faces) * (Mth.PI * 2.0f);
				float x0 = Mth.cos(a0) * radius;
				float z0 = Mth.sin(a0) * radius;
				float x1 = Mth.cos(a1) * radius;
				float z1 = Mth.sin(a1) * radius;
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
