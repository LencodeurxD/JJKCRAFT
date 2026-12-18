package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.BlackKnifeShardEntity;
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
 * Rendu des éclats ailés (4 frames de knight_star_shard_sheet.png) en rotation rapide.
 */
public class BlackKnifeShardRenderer extends EntityRenderer<BlackKnifeShardEntity, BlackKnifeShardRenderState> {
	private static final Identifier SHARD_SHEET = JjkcraftMod.id("textures/entity/knight_star_shard_sheet.png");
	private static final int TOTAL_FRAMES = 4;
	private static final int FULL_BRIGHT = 0x00F000F0;

	public BlackKnifeShardRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(BlackKnifeShardEntity entity) {
		return false;
	}

	@Override
	public BlackKnifeShardRenderState createRenderState() {
		return new BlackKnifeShardRenderState();
	}

	@Override
	public void extractRenderState(BlackKnifeShardEntity entity, BlackKnifeShardRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.seed = entity.getSeed();
	}

	@Override
	public void submit(
		BlackKnifeShardRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float life = Mth.clamp(state.ageTicks / (float) BlackKnifeParameters.STAR_SHARD_LIFE_TICKS, 0.0f, 1.0f);
		float fade = life < 0.7f ? 1.0f : Math.max(0.0f, 1.0f - (life - 0.7f) / 0.3f);
		int alpha = Math.round(255.0f * fade);
		if (alpha <= 4) {
			return;
		}

		int frame = ((int) (state.ageTicks * 1.2f) + state.seed) % TOTAL_FRAMES;
		float v0 = frame / (float) TOTAL_FRAMES;
		float v1 = (frame + 1) / (float) TOTAL_FRAMES;
		float rot = state.seed * 0.7f + state.ageTicks * 0.28f;

		Matrix4f camMat = new Matrix4f().rotate(cameraState.orientation);
		float rx = camMat.m00(), ry = camMat.m01(), rz = camMat.m02();
		float ux = camMat.m10(), uy = camMat.m11(), uz = camMat.m12();
		float nx = -camMat.m20(), ny = -camMat.m21(), nz = -camMat.m22();

		float halfSize = 0.34f;
		float cos = Mth.cos(rot);
		float sin = Mth.sin(rot);
		float ax = (rx * cos + ux * sin) * halfSize;
		float ay = (ry * cos + uy * sin) * halfSize;
		float az = (rz * cos + uz * sin) * halfSize;
		float bx = (-rx * sin + ux * cos) * halfSize;
		float by = (-ry * sin + uy * cos) * halfSize;
		float bz = (-rz * sin + uz * cos) * halfSize;

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SHARD_SHEET),
			(pose, c) -> {
				addV(pose, c, -ax - bx, -ay - by, -az - bz, 0.0f, v1, nx, ny, nz, alpha);
				addV(pose, c,  ax - bx,  ay - by,  az - bz, 1.0f, v1, nx, ny, nz, alpha);
				addV(pose, c,  ax + bx,  ay + by,  az + bz, 1.0f, v0, nx, ny, nz, alpha);
				addV(pose, c, -ax + bx, -ay + by, -az + bz, 0.0f, v0, nx, ny, nz, alpha);
			}
		);
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c, float x, float y, float z,
		float u, float vv, float nx, float ny, float nz, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(255, 255, 255, a)
			.setUv(u, vv)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
