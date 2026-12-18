package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.BlackKnifeStarEntity;
import com.jjkcraft.parameter.BlackKnifeParameters;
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

/**
 * Rendu fidele de chaque etoile :
 * - Les etoiles libres filent a travers et au-dela du cone en frames 0..11 ;
 * - Seules les etoiles attrapees (state.caught == true) passent en rouge (Frame 18) + croix X puis se brisent (Frames 12..17).
 */
public class BlackKnifeStarRenderer extends EntityRenderer<BlackKnifeStarEntity, BlackKnifeStarRenderState> {
	private static final Identifier STAR_SHEET = JjkcraftMod.id("textures/entity/knight_star_sheet.png");
	private static final Identifier STAR_GLOW = JjkcraftMod.id("textures/entity/knight_star_glow.png");
	private static final Identifier STAR_BEAM = JjkcraftMod.id("textures/entity/knight_star_beam.png");
	private static final int TOTAL_FRAMES = 19;
	private static final int FULL_BRIGHT = 0x00F000F0;

	public BlackKnifeStarRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(BlackKnifeStarEntity entity) {
		return false;
	}

	@Override
	public BlackKnifeStarRenderState createRenderState() {
		return new BlackKnifeStarRenderState();
	}

	@Override
	public void extractRenderState(BlackKnifeStarEntity entity, BlackKnifeStarRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.castAgeTicks = entity.getCastAge() + partialTick;
		state.starIndex = entity.getStarIndex();
		state.spawnCastTick = entity.getSpawnCastTick();
		state.caught = entity.isCaught();
		state.explodeTick = entity.getExplodeTick();
	}

	@Override
	public void submit(
		BlackKnifeStarRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float age = state.ageTicks;
		float castAge = state.castAgeTicks;
		float growthP = Mth.clamp(age / 24.0f, 0.0f, 1.0f);

		boolean caught = state.caught;
		int explodeTick = state.explodeTick;
		boolean isLock = caught && castAge >= BlackKnifeParameters.STAR_LOCK_START_TICK && castAge < explodeTick;
		boolean isRed = caught && castAge >= BlackKnifeParameters.STAR_RED_FLASH_TICK && castAge < explodeTick;
		boolean exploded = caught && castAge >= explodeTick;

		float swell = (exploded && castAge - explodeTick < 3.5f)
			? 1.0f + ((castAge - explodeTick) / 3.5f) * 0.42f
			: 1.0f;
		float scale = Mth.lerp(growthP, 0.30f, 1.12f + (state.starIndex % 3) * 0.08f) * swell;

		int frame;
		if (exploded) {
			int post = Math.min(2, (int) (castAge - explodeTick));
			frame = 12 + (state.starIndex % 2) * 3 + post;
		} else if (isRed) {
			frame = 18;
		} else {
			int cycle = ((int) (age * 0.90f) + state.starIndex) % 4;
			int tier = growthP < 0.32f ? 0 : (growthP < 0.65f ? 1 : 2);
			frame = cycle * 3 + tier;
		}

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);
		float rx = camMat.m00(), ry = camMat.m01(), rz = camMat.m02();
		float ux = camMat.m10(), uy = camMat.m11(), uz = camMat.m12();
		float nx = -camMat.m20(), ny = -camMat.m21(), nz = -camMat.m22();
		float spin = (state.starIndex % 2 == 0 ? 1.0f : -1.0f) * age * 0.02f;

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.eyes(STAR_GLOW),
			(pose, c) -> {
				int r = isRed ? 238 : 230;
				int g = isRed ? 28 : 235;
				int b = isRed ? 36 : 255;
				int a = isRed ? 190 : 95;
				emitBillboard(pose, c, rx, ry, rz, ux, uy, uz, nx, ny, nz,
					scale * (isRed ? 1.45f : 1.0f), scale * (isRed ? 1.45f : 1.0f), 0.0f,
					0.0f, 0.0f, 1.0f, 1.0f, r, g, b, a);
			}
		);

		if (isLock) {
			float beamEnv = isRed
				? Mth.clamp((castAge - BlackKnifeParameters.STAR_RED_FLASH_TICK) / 4.0f, 0.45f, 1.0f)
				: Mth.clamp((castAge - BlackKnifeParameters.STAR_LOCK_START_TICK) / 6.0f, 0.0f, 1.0f) * 0.45f;
			float beamLen = scale * (2.6f + 1.5f * beamEnv);
			float beamThick = scale * 0.14f;
			int ba = Math.round(240.0f * beamEnv);
			collector.order(1).submitCustomGeometry(
				poseStack,
				RenderTypes.eyes(STAR_BEAM),
				(pose, c) -> {
					emitBillboard(pose, c, rx, ry, rz, ux, uy, uz, nx, ny, nz,
						beamLen, beamThick, (float) (Math.PI * 0.25) + spin,
						0.0f, 0.0f, 1.0f, 1.0f, 255, 255, 255, ba);
					emitBillboard(pose, c, rx, ry, rz, ux, uy, uz, nx, ny, nz,
						beamLen, beamThick, (float) (-Math.PI * 0.25) + spin,
						0.0f, 0.0f, 1.0f, 1.0f, 255, 255, 255, ba);
				}
			);
		}

		float v0 = frame / (float) TOTAL_FRAMES;
		float v1 = (frame + 1) / (float) TOTAL_FRAMES;
		collector.order(2).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(STAR_SHEET),
			(pose, c) -> emitBillboard(
				pose, c, rx, ry, rz, ux, uy, uz, nx, ny, nz,
				scale * 0.85f, scale * 0.85f, spin,
				0.0f, v0, 1.0f, v1, 255, 255, 255, 255
			)
		);
	}

	private static void emitBillboard(
		PoseStack.Pose pose, VertexConsumer c,
		float rx, float ry, float rz,
		float ux, float uy, float uz,
		float nx, float ny, float nz,
		float halfW, float halfH, float rotRad,
		float u0, float v0, float u1, float v1,
		int r, int g, int b, int a
	) {
		float cos = Mth.cos(rotRad);
		float sin = Mth.sin(rotRad);
		float ax = (rx * cos + ux * sin) * halfW;
		float ay = (ry * cos + uy * sin) * halfW;
		float az = (rz * cos + uz * sin) * halfW;
		float bx = (-rx * sin + ux * cos) * halfH;
		float by = (-ry * sin + uy * cos) * halfH;
		float bz = (-rz * sin + uz * cos) * halfH;

		addV(pose, c, -ax - bx, -ay - by, -az - bz, u0, v1, nx, ny, nz, r, g, b, a);
		addV(pose, c,  ax - bx,  ay - by,  az - bz, u1, v1, nx, ny, nz, r, g, b, a);
		addV(pose, c,  ax + bx,  ay + by,  az + bz, u1, v0, nx, ny, nz, r, g, b, a);
		addV(pose, c, -ax + bx, -ay + by, -az + bz, u0, v0, nx, ny, nz, r, g, b, a);
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c, float x, float y, float z,
		float u, float vv, float nx, float ny, float nz, int r, int g, int b, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, vv)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
