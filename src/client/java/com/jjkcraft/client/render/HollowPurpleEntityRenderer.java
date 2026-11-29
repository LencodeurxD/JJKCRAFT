package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.HollowPurpleEntity;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class HollowPurpleEntityRenderer extends EntityRenderer<HollowPurpleEntity, HollowPurpleRenderState> {
	private static final Identifier PURPLE_ORB_TEX = JjkcraftMod.id("textures/entity/purple_orb.png");
	private static final Identifier PURPLE_ELEC_TEX = JjkcraftMod.id("textures/entity/purple_orb_electric.png");
	private static final Identifier PURPLE_WIND_TEX = JjkcraftMod.id("textures/entity/purple_orb_wind.png");
	private static final Identifier PURPLE_DUST_TEX = JjkcraftMod.id("textures/entity/purple_orb_dust.png");
	private static final Identifier PURPLE_GLOW_TEX = JjkcraftMod.id("textures/entity/purple_orb_glow.png");

	private static final Identifier RED_ORB_TEX = JjkcraftMod.id("textures/entity/red_orb.png");
	private static final Identifier RED_GLOW_TEX = JjkcraftMod.id("textures/entity/red_orb_glow.png");
	private static final Identifier BLUE_ORB_TEX = JjkcraftMod.id("textures/entity/blue_orb.png");
	private static final Identifier BLUE_GLOW_TEX = JjkcraftMod.id("textures/entity/blue_orb_glow.png");

	private static final int FRAME_COUNT = 5;
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;
	private static final float GOLDEN_ANGLE = 2.3999632f;

	public HollowPurpleEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public HollowPurpleRenderState createRenderState() {
		return new HollowPurpleRenderState();
	}

	@Override
	public void extractRenderState(HollowPurpleEntity entity, HollowPurpleRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.phase = entity.getPhase();
		boolean frozen = state.phase == HollowPurpleEntity.PHASE_IMPACT_FREEZE;
		// Horloge locale monotone sans à-coup réseau ; figée totalement pendant l'Impact Frame Freeze
		state.ageTicks = frozen ? entity.getClientVisualTicks() : (entity.getClientVisualTicks() + partialTick);
		state.phaseTicks = frozen ? entity.getClientPhaseTicks() : (entity.getClientPhaseTicks() + partialTick);

		if (state.phase == HollowPurpleEntity.PHASE_EMERGING) {
			float ep = Mth.clamp(state.phaseTicks / (float) HollowPurpleEntity.EMERGE_TICKS, 0.0f, 1.0f);
			state.purpleFormation = 1.0f - (float) Math.pow(1.0f - ep, 4);
		} else if (state.phase >= HollowPurpleEntity.PHASE_READY_HOLD) {
			state.purpleFormation = 1.0f;
		} else {
			state.purpleFormation = 0.0f;
		}

		state.smoothOffsetX = 0.0f;
		state.smoothOffsetY = 0.0f;
		state.smoothOffsetZ = 0.0f;
		if (state.phase < HollowPurpleEntity.PHASE_IMPACT_FREEZE) {
			int ownerId = entity.getOwnerEntityId();
			if (ownerId >= 0 && entity.level().getEntity(ownerId) instanceof Player owner) {
				Vec3 eye = owner.getEyePosition(partialTick);
				Vec3 look = owner.getViewVector(partialTick).normalize();
				Vec3 target = eye.add(look.scale(2.5)).subtract(0.0, 0.15, 0.0);
				Vec3 entPos = entity.getPosition(partialTick);
				state.smoothOffsetX = (float) (target.x - entPos.x);
				state.smoothOffsetY = (float) (target.y - entPos.y);
				state.smoothOffsetZ = (float) (target.z - entPos.z);
			}
		}
	}

	@Override
	public void submit(
		HollowPurpleRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float ageSec = state.ageTicks / 20.0f;
		int frame = Math.floorMod((int) Math.floor(ageSec * 8.0f), FRAME_COUNT);
		float v0 = frame / (float) FRAME_COUNT;
		float v1 = (frame + 1) / (float) FRAME_COUNT;

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);

		poseStack.pushPose();
		poseStack.translate(state.smoothOffsetX, state.smoothOffsetY, state.smoothOffsetZ);

		// 1. Sphères Rouge (gauche) & Bleue (droite) pendant maintien, convergence fluide ou début d'émergence
		if (state.phase == HollowPurpleEntity.PHASE_HOLD_RED
			|| state.phase == HollowPurpleEntity.PHASE_HOLD_BLUE
			|| state.phase == HollowPurpleEntity.PHASE_CONVERGING
			|| state.phase == HollowPurpleEntity.PHASE_EMERGING) {
			float sep = 1.55f;
			if (state.phase == HollowPurpleEntity.PHASE_CONVERGING) {
				float p = Mth.clamp(state.phaseTicks / (float) HollowPurpleEntity.CONVERGE_TICKS, 0.0f, 1.0f);
				float smoothP = p < 0.5f ? 4.0f * p * p * p : 1.0f - (float) Math.pow(-2.0f * p + 2.0f, 3) / 2.0f;
				sep = 1.55f * (1.0f - smoothP);
			} else if (state.phase == HollowPurpleEntity.PHASE_EMERGING) {
				sep = 0.0f;
			}
			float compFade = state.phase == HollowPurpleEntity.PHASE_EMERGING
				? Math.max(0.0f, 1.0f - state.purpleFormation * 1.15f)
				: 1.0f;

			if (state.phase != HollowPurpleEntity.PHASE_HOLD_BLUE && compFade > 0.02f) {
				renderSubOrb(poseStack, collector, camMat, -sep, HollowPurpleEntity.COMPONENT_SCALE * 0.5f * compFade, RED_ORB_TEX, RED_GLOW_TEX, v0, v1, compFade);
			}
			if (state.phase != HollowPurpleEntity.PHASE_HOLD_RED && compFade > 0.02f) {
				renderSubOrb(poseStack, collector, camMat, sep, HollowPurpleEntity.COMPONENT_SCALE * 0.5f * compFade, BLUE_ORB_TEX, BLUE_GLOW_TEX, v0, v1, compFade);
			}
		}

		// 2. Sphère Mauve Hollow Purple (style exact BlueOrbEntityRenderer + RedOrbEntityRenderer)
		if (state.phase >= HollowPurpleEntity.PHASE_EMERGING && state.purpleFormation > 0.02f) {
			float halfSize = HollowPurpleEntity.PURPLE_FINAL_SCALE * 0.5f * (0.15f + 0.85f * state.purpleFormation);
			float alphaNorm = Mth.clamp(state.purpleFormation * 1.2f, 0.0f, 1.0f);
			int alpha = Math.round(255 * alphaNorm);

			// Halos, cœur et éclairs face à la caméra
			poseStack.pushPose();
			poseStack.mulPose(camMat);

			collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(PURPLE_GLOW_TEX),
				(pose, c) -> renderQuad(pose, c, halfSize * 2.15f, -0.04f, 0.0f, 1.0f, 255, 255, 255, Math.round(alpha * 0.65f)));

			collector.order(2).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(PURPLE_GLOW_TEX),
				(pose, c) -> renderQuad(pose, c, halfSize * 1.45f, -0.02f, 0.0f, 1.0f, 255, 255, 255, Math.round(alpha * 0.85f)));

			collector.order(3).submitCustomGeometry(poseStack, RenderTypes.eyes(PURPLE_ORB_TEX),
				(pose, c) -> renderQuad(pose, c, halfSize, 0.0f, v0, v1, 255, 255, 255, alpha));

			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateZ(ageSec * 2.4f));
			collector.order(4).submitCustomGeometry(poseStack, RenderTypes.eyes(PURPLE_ELEC_TEX),
				(pose, c) -> renderQuad(pose, c, halfSize * 1.65f, 0.02f, v0, v1, 255, 255, 255, Math.round(alpha * 0.92f)));
			poseStack.popPose();

			poseStack.popPose();

			// Anneau électrique 3D incliné en orbite (comme BlueOrbEntityRenderer)
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateX(1.08f).rotateY(ageSec * 3.1f).rotateZ(0.48f));
			collector.order(4).submitCustomGeometry(poseStack, RenderTypes.eyes(PURPLE_ELEC_TEX),
				(pose, c) -> renderQuad(pose, c, halfSize * 1.68f, 0.0f, v0, v1, 255, 255, 255, Math.round(alpha * 0.82f)));
			poseStack.popPose();

			// Rubans de vent 3D courbés (aspirés ET repoussés simultanément)
			emitDualWindRibbons(poseStack, collector, halfSize, ageSec, alphaNorm, frame);

			// Poussière volumétrique fine (aspirée ET repoussée)
			emitVolumetricDustParticles(poseStack, collector, camMat, halfSize, ageSec, alphaNorm, frame);
		}

		poseStack.popPose();
	}

	private static void emitDualWindRibbons(
		PoseStack poseStack, SubmitNodeCollector collector,
		float halfD, float ageSec, float alphaNorm, int baseFrame
	) {
		collector.order(5).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(PURPLE_WIND_TEX), (pose, c) -> {
			int ribbonCount = 10;
			int segments = 8;
			float ribbonHalfW = 0.08f * halfD * 2.0f;

			for (int i = 0; i < ribbonCount; i++) {
				boolean inward = (i % 2 == 0);
				float cycle = ((ageSec * (0.62f + (i % 4) * 0.11f) + ((i * 0.618034f) % 1.0f)) % 1.0f + 1.0f) % 1.0f;
				float fade = Mth.sin(cycle * Mth.PI) * alphaNorm;
				if (fade < 0.05f) continue;

				int a = Math.round(215 * fade);
				int rCol = inward ? 195 : 246;
				int gCol = inward ? 182 : 120;
				int bCol = inward ? 255 : 242;

				float yNorm = 1.0f - (2.0f * (i + 0.5f)) / ribbonCount;
				float radXY = Mth.sqrt(Math.max(0.0f, 1.0f - yNorm * yNorm));
				float lon = i * GOLDEN_ANGLE;
				float nx = radXY * Mth.cos(lon);
				float ny = yNorm;
				float nz = radXY * Mth.sin(lon);

				float refX = Math.abs(ny) < 0.88f ? 0.0f : 1.0f;
				float refY = Math.abs(ny) < 0.88f ? 1.0f : 0.0f;
				float ux = refY * nz;
				float uy = -refX * nz;
				float uz = refX * ny - refY * nx;
				float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
				if (uLen < 1e-4f) continue;
				ux /= uLen; uy /= uLen; uz /= uLen;
				float vx = ny * uz - nz * uy;
				float vy = nz * ux - nx * uz;
				float vz = nx * uy - ny * ux;

				float rHead = inward
					? halfD * (2.6f - (float) Math.pow(cycle, 1.4) * 1.95f)
					: halfD * (0.65f + (float) Math.pow(cycle, 0.82) * 2.15f);
				float swirlSign = inward ? 1.0f : -1.0f;
				float baseAng = lon + swirlSign * cycle * 2.6f;

				int wFrame = Math.floorMod(baseFrame + i, FRAME_COUNT);
				float v0 = wFrame / (float) FRAME_COUNT;
				float v1 = (wFrame + 1) / (float) FRAME_COUNT;

				for (int s = 0; s < segments; s++) {
					float uA = s / (float) segments;
					float uB = (s + 1) / (float) segments;
					float rA = rHead + (inward ? 1.0f : -1.0f) * uA * halfD * 0.95f;
					float rB = rHead + (inward ? 1.0f : -1.0f) * uB * halfD * 0.95f;
					float tA = baseAng - swirlSign * uA * 1.25f;
					float tB = baseAng - swirlSign * uB * 1.25f;
					float wA = ribbonHalfW * (1.0f - uA * 0.45f) * fade;
					float wB = ribbonHalfW * (1.0f - uB * 0.45f) * fade;

					float cA = Mth.cos(tA), sA = Mth.sin(tA);
					float cB = Mth.cos(tB), sB = Mth.sin(tB);

					float pAx = (ux * cA + vx * sA) * rA;
					float pAy = (uy * cA + vy * sA) * rA;
					float pAz = (uz * cA + vz * sA) * rA;
					float pBx = (ux * cB + vx * sB) * rB;
					float pBy = (uy * cB + vy * sB) * rB;
					float pBz = (uz * cB + vz * sB) * rB;

					c.addVertex(pose, pAx - nx * wA, pAy - ny * wA, pAz - nz * wA).setColor(rCol, gCol, bCol, a).setUv(uA, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, nx, ny, nz);
					c.addVertex(pose, pBx - nx * wB, pBy - ny * wB, pBz - nz * wB).setColor(rCol, gCol, bCol, a).setUv(uB, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, nx, ny, nz);
					c.addVertex(pose, pBx + nx * wB, pBy + ny * wB, pBz + nz * wB).setColor(rCol, gCol, bCol, a).setUv(uB, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, nx, ny, nz);
					c.addVertex(pose, pAx + nx * wA, pAy + ny * wA, pAz + nz * wA).setColor(rCol, gCol, bCol, a).setUv(uA, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, nx, ny, nz);
				}
			}
		});
	}

	private static void emitVolumetricDustParticles(
		PoseStack poseStack, SubmitNodeCollector collector,
		Matrix4f camMat, float halfD, float ageSec, float alphaNorm, int baseFrame
	) {
		collector.order(5).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(PURPLE_DUST_TEX), (pose, c) -> {
			int count = 28;
			float v0 = baseFrame / (float) FRAME_COUNT;
			float v1 = (baseFrame + 1) / (float) FRAME_COUNT;
			float camRightX = camMat.m00(), camRightY = camMat.m01(), camRightZ = camMat.m02();
			float camUpX = camMat.m10(), camUpY = camMat.m11(), camUpZ = camMat.m12();

			for (int i = 0; i < count; i++) {
				boolean inward = (i % 2 == 0);
				float speed = 0.58f + (i % 5) * 0.1f;
				float cycle = ((ageSec * speed + ((i * 0.618034f) % 1.0f)) % 1.0f + 1.0f) % 1.0f;
				float fade = Mth.sin(cycle * Mth.PI) * alphaNorm;
				if (fade < 0.05f) continue;

				float rNorm = inward ? 1.0f - (float) Math.pow(cycle, 1.35) : (float) Math.pow(cycle, 0.85);
				float r = halfD * 2.0f * (0.35f + rNorm * 1.15f);
				float lon = i * GOLDEN_ANGLE + (inward ? 1.0f : -1.0f) * cycle * 3.0f;
				float lat = (float) Math.asin(Math.max(-0.92, Math.min(0.92, 1.0 - (2.0 * (i + 0.5)) / count)));
				float cosLat = Mth.cos(lat);
				float px = r * cosLat * Mth.cos(lon);
				float py = r * Mth.sin(lat);
				float pz = r * cosLat * Mth.sin(lon);

				float size = 0.055f * halfD * 2.0f * fade;
				int a = Math.round(230 * fade);
				int cr = inward ? 196 : 244;
				int cg = inward ? 181 : 120;
				int cb = inward ? 253 : 195;

				c.addVertex(pose, px - camRightX * size - camUpX * size, py - camRightY * size - camUpY * size, pz - camRightZ * size - camUpZ * size).setColor(cr, cg, cb, a).setUv(0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
				c.addVertex(pose, px + camRightX * size - camUpX * size, py + camRightY * size - camUpY * size, pz + camRightZ * size - camUpZ * size).setColor(cr, cg, cb, a).setUv(1f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
				c.addVertex(pose, px + camRightX * size + camUpX * size, py + camRightY * size + camUpY * size, pz + camRightZ * size + camUpZ * size).setColor(cr, cg, cb, a).setUv(1f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
				c.addVertex(pose, px - camRightX * size + camUpX * size, py - camRightY * size + camUpY * size, pz - camRightZ * size + camUpZ * size).setColor(cr, cg, cb, a).setUv(0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
			}
		});
	}

	private static void renderSubOrb(
		PoseStack poseStack, SubmitNodeCollector collector, Matrix4f camMat,
		float offsetX, float halfSize, Identifier orbTex, Identifier glowTex,
		float v0, float v1, float alphaNorm
	) {
		int a = Math.round(255 * alphaNorm);
		poseStack.pushPose();
		poseStack.mulPose(camMat);
		poseStack.translate(offsetX, 0.0f, 0.0f);
		collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(glowTex),
			(pose, c) -> renderQuad(pose, c, halfSize * 1.9f, -0.02f, 0.0f, 1.0f, 255, 255, 255, Math.round(a * 0.85f)));
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.eyes(orbTex),
			(pose, c) -> renderQuad(pose, c, halfSize, 0.0f, v0, v1, 255, 255, 255, a));
		poseStack.popPose();
	}

	private static void renderQuad(PoseStack.Pose pose, VertexConsumer c, float h, float z, float v0, float v1, int r, int g, int b, int a) {
		c.addVertex(pose, -h, -h, z).setColor(r, g, b, a).setUv(0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose,  h, -h, z).setColor(r, g, b, a).setUv(1f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose,  h,  h, z).setColor(r, g, b, a).setUv(1f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
		c.addVertex(pose, -h,  h, z).setColor(r, g, b, a).setUv(0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT_LIGHT).setNormal(pose, 0, 0, 1);
	}
}