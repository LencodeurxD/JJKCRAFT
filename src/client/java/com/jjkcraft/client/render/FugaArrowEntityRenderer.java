package com.jjkcraft.client.render;

import com.jjkcraft.entity.FugaArrowEntity;
import com.jjkcraft.parameter.SukunaParameters;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static com.jjkcraft.client.render.EagleVfxKit.*;

/** Rendu texturé orange du projectile et de la colonne de Fuga. */
public class FugaArrowEntityRenderer extends EntityRenderer<FugaArrowEntity, FugaArrowRenderState> {
	private static final int[] ORANGE = {255, 112, 20};
	private static final int[] GOLD = {255, 190, 55};
	private static final int[] HOT = {255, 232, 145};
	private static final int FULL_ALPHA = 255;
	private static final float PILLAR_HEIGHT = (float) SukunaParameters.FUGA_PILLAR_HEIGHT;
	private static final float PILLAR_RADIUS = (float) SukunaParameters.FUGA_PILLAR_RADIUS;
	private static final int PILLAR_LIFETIME = SukunaParameters.FUGA_PILLAR_LIFETIME_TICKS;

	public FugaArrowEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(FugaArrowEntity entity) {
		return false;
	}

	@Override
	public FugaArrowRenderState createRenderState() {
		return new FugaArrowRenderState();
	}

	@Override
	public void extractRenderState(FugaArrowEntity entity, FugaArrowRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.exploding = entity.isExploding();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.yawDegrees = entity.getYawDegrees();
		state.pitchDegrees = entity.getPitchDegrees();
	}

	@Override
	public void submit(FugaArrowRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
		super.submit(state, poseStack, collector, cameraState);
		Cam cam = Cam.of(new Matrix4f().rotate(cameraState.orientation));
		poseStack.pushPose();
		if (state.exploding) submitPillar(state, poseStack, collector, cam);
		else submitProjectile(state, poseStack, collector, cam);
		poseStack.popPose();
	}

	private void submitProjectile(FugaArrowRenderState state, PoseStack poseStack, SubmitNodeCollector collector, Cam cam) {
		float yaw = (float) Math.toRadians(state.yawDegrees);
		float pitch = (float) Math.toRadians(state.pitchDegrees);
		float dx = -Mth.sin(yaw) * Mth.cos(pitch);
		float dy = -Mth.sin(pitch);
		float dz = Mth.cos(yaw) * Mth.cos(pitch);
		float screenX = dx * cam.rx() + dy * cam.ry() + dz * cam.rz();
		float screenY = dx * cam.ux() + dy * cam.uy() + dz * cam.uz();
		float angle = (float) Math.atan2(screenY, screenX);
		float pulse = 0.88f + 0.12f * Mth.sin(state.ageTicks * 1.8f);
		float back = 0.0f;

		// La traînée est orientée selon la visée et superpose trois stries chaudes.
		for (int i = 0; i < 4; i++) {
			final int index = i;
			final float offset = back;
			final float halfWidth = 0.22f - i * 0.035f;
			final float halfHeight = 0.72f - i * 0.10f;
			final float k = (0.72f - i * 0.13f) * pulse;
			final int[] color = i == 0 ? HOT : (i == 1 ? GOLD : ORANGE);
			addLayer(collector, poseStack, index, STREAK, (pose, c) ->
				bb(pose, c, cam, -dx * offset, -dy * offset, -dz * offset,
					halfWidth, halfHeight, angle, color[0], color[1], color[2], FULL_ALPHA, k, true));
			back += 0.19f;
		}

		addLayer(collector, poseStack, 10, GLOW, (pose, c) ->
			bb(pose, c, cam, 0, 0, 0, 0.52f, 0.52f, 0, ORANGE[0], ORANGE[1], ORANGE[2], FULL_ALPHA, pulse, true));
		addLayer(collector, poseStack, 11, FLARE, (pose, c) ->
			bb(pose, c, cam, 0, 0, 0, 0.34f, 0.34f, state.ageTicks * 0.08f,
				GOLD[0], GOLD[1], GOLD[2], FULL_ALPHA, 0.90f * pulse, true));
		addLayer(collector, poseStack, 12, SPARK, (pose, c) ->
			bb(pose, c, cam, 0, 0, 0, 0.22f, 0.22f, -state.ageTicks * 0.12f,
				HOT[0], HOT[1], HOT[2], FULL_ALPHA, 0.80f * pulse, true));
	}

	private void submitPillar(FugaArrowRenderState state, PoseStack poseStack, SubmitNodeCollector collector, Cam cam) {
		float age = state.ageTicks;
		float life = Mth.clamp(age / PILLAR_LIFETIME, 0.0f, 1.0f);
		float rise = Mth.clamp(age / 3.5f, 0.0f, 1.0f);
		float fade = 1.0f - Mth.clamp((life - 0.64f) / 0.36f, 0.0f, 1.0f);
		float envelope = Mth.clamp(rise * fade, 0.0f, 1.0f);
		float remaining = 1.0f - rise;
		float spread = 0.45f + (1.0f - remaining * remaining * remaining) * PILLAR_RADIUS;
		float spin = age * 0.12f;

		// Halo d'impact et deux anneaux qui s'ouvrent au sol.
		addLayer(collector, poseStack, 0, GLOW, (pose, c) ->
			flat(pose, c, 0, 0.06f, 0, spread * 1.12f, spin * 0.3f,
				ORANGE[0], ORANGE[1], ORANGE[2], FULL_ALPHA, 0.72f * envelope, true));
		addLayer(collector, poseStack, 1, RING, (pose, c) -> {
			float outer = 0.4f + rise * (PILLAR_RADIUS + 0.8f);
			ringFlat(pose, c, 0, 0.10f, 0, outer * 0.78f, outer, spin, 48, 3.0f, age * 0.04f,
				GOLD[0], GOLD[1], GOLD[2], FULL_ALPHA, envelope, true);
			ringFlat(pose, c, 0, 0.13f, 0, outer * 0.43f, outer * 0.61f, -spin * 1.4f, 40, 2.0f, -age * 0.03f,
				ORANGE[0], ORANGE[1], ORANGE[2], FULL_ALPHA, envelope * 0.82f, true);
		});

		// Une gaine de feu texturée et trois rubans spiralés donnent du volume à la colonne.
		addLayer(collector, poseStack, 2, WIND, (pose, c) -> {
			windTube(pose, c, 0.05f, PILLAR_HEIGHT, 0.34f, spread * 0.82f,
				3.5f, age * 0.09f, spin, 0.08f, 0.12f, 0.42f * envelope,
				ORANGE[0], ORANGE[1], ORANGE[2], FULL_ALPHA);
			windTube(pose, c, 0.08f, PILLAR_HEIGHT * 0.92f, 0.20f, spread * 0.57f,
				2.8f, -age * 0.12f, -spin * 1.3f, 0.06f, 0.16f, 0.54f * envelope,
				GOLD[0], GOLD[1], GOLD[2], FULL_ALPHA);
		});

		addLayer(collector, poseStack, 3, STREAK, (pose, c) -> {
			final int rows = 32;
			for (int lane = 0; lane < 3; lane++) {
				float[] px = new float[rows], py = new float[rows], pz = new float[rows];
				float[] widths = new float[rows], strength = new float[rows];
				for (int i = 0; i < rows; i++) {
					float t = i / (float) (rows - 1);
					float angle = t * (float) (Math.PI * 3.4) + spin * (lane % 2 == 0 ? 1.0f : -1.0f) + lane * (float) (Math.PI * 2.0 / 3.0);
					float radius = spread * (0.20f + 0.72f * t);
					px[i] = Mth.cos(angle) * radius;
					py[i] = 0.12f + t * (PILLAR_HEIGHT - 0.24f);
					pz[i] = Mth.sin(angle) * radius;
					widths[i] = (0.10f + 0.06f * Mth.sin(t * (float) Math.PI)) * (lane == 1 ? 0.82f : 1.0f);
					strength[i] = envelope * (0.58f + 0.42f * Mth.sin(t * (float) Math.PI));
				}
				int[] tint = lane == 1 ? GOLD : ORANGE;
				ribbon(pose, c, cam, px, py, pz, widths, strength, rows, 0.0f, 1.0f,
					tint[0], tint[1], tint[2], FULL_ALPHA, true);
			}
		});

		// Des gerbes texturées ponctuent la colonne; leur mouvement suit la rotation générale.
		addLayer(collector, poseStack, 4, FLARE, (pose, c) -> {
			for (int i = 0; i < 9; i++) {
				float angle = i * (float) (Math.PI * 2.0 / 9.0) + spin * 1.6f;
				float y = 0.35f + (i % 5) * (PILLAR_HEIGHT / 5.5f);
				float radius = spread * (0.38f + (i % 3) * 0.17f);
				float x = Mth.cos(angle) * radius;
				float z = Mth.sin(angle) * radius;
				bb(pose, c, cam, x, y, z, 0.48f, 0.72f, angle,
					ORANGE[0], ORANGE[1], ORANGE[2], FULL_ALPHA, 0.26f * envelope, true);
			}
		});
	}
}
