package com.jjkcraft.client.render;

import com.jjkcraft.entity.EagleFeatherEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static com.jjkcraft.client.render.EagleVfxKit.*;

/**
 * Plume [Z] : comète à traînée multicouche (rouge large -> or -> blanc) sur encre sombre,
 * hélice de vent, étincelles, halo + flare, anneau et rayons au départ, flash d'impact sur bloc.
 */
public class EagleFeatherEntityRenderer extends EntityRenderer<EagleFeatherEntity, EagleFeatherRenderState> {
	private static final int[] RED = {240, 52, 46};
	private static final int[] ORANGE = {255, 138, 36};
	private static final int[] GOLD = {255, 200, 78};
	private static final int[] WHITE = {255, 246, 224};
	private static final int[] INK = {14, 10, 20};

	public EagleFeatherEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(EagleFeatherEntity entity) {
		return false;
	}

	@Override
	public EagleFeatherRenderState createRenderState() {
		return new EagleFeatherRenderState();
	}

	@Override
	public void extractRenderState(EagleFeatherEntity entity, EagleFeatherRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.baseYaw = entity.getBaseYaw();
		state.basePitch = entity.getBasePitch();
		state.roll = entity.getRoll();
		state.stuck = entity.isStuck();
		state.ageTicks = entity.getAgeTicks() + partialTick;
	}

	@Override
	public void submit(
		EagleFeatherRenderState state,
		PoseStack ps,
		SubmitNodeCollector col,
		CameraRenderState cameraState
	) {
		super.submit(state, ps, col, cameraState);
		final Cam cam = Cam.of(new Matrix4f().rotate(cameraState.orientation));
		final Matrix4f dm = new Matrix4f()
			.rotateY((float) Math.toRadians(-state.baseYaw))
			.rotateX((float) Math.toRadians(state.basePitch));
		final float fx = dm.m20(), fy = dm.m21(), fz = dm.m22();
		final float rx = dm.m00(), ry = dm.m01(), rz = dm.m02();
		final float ux = dm.m10(), uy = dm.m11(), uz = dm.m12();
		final float age = state.ageTicks;

		ps.pushPose();
		if (state.stuck) {
			renderStuck(state, ps, col, cam, fx, fy, fz, rx, ry, rz, ux, uy, uz, age);
		} else {
			renderFlying(state, ps, col, cam, fx, fy, fz, rx, ry, rz, ux, uy, uz, age);
		}
		ps.popPose();
	}

	private void renderFlying(EagleFeatherRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam,
							  float fx, float fy, float fz, float rx, float ry, float rz, float ux, float uy, float uz, float age) {
		final float trailLen = 5.4f;
		final float launchK = 1.0f - Mth.clamp(age / 24.0f, 0.0f, 0.3f);

		// Encre sombre sous la traînée
		alphaLayer(col, ps, 0, BEAM_A, (pose, c) ->
			trail(pose, c, cam, fx, fy, fz, trailLen, 0.24f, age, INK[0], INK[1], INK[2], 255, 0.85f, false));

		// Traînée : rouge large -> or -> blanc
		addLayer(col, ps, 1, STREAK, (pose, c) -> {
			trail(pose, c, cam, fx, fy, fz, trailLen, 0.40f, age, RED[0], RED[1], RED[2], 255, 0.9f, true);
			trail(pose, c, cam, fx, fy, fz, trailLen * 0.92f, 0.22f, age, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f, true);
			trail(pose, c, cam, fx, fy, fz, trailLen * 0.78f, 0.08f, age, WHITE[0], WHITE[1], WHITE[2], 255, 1.0f, true);
			// hélice de vent autour de la traînée
			for (int j = 0; j < 2; j++) {
				int n = 18;
				float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
				for (int i = 0; i < n; i++) {
					float t = i / (float) (n - 1);
					float back = -(1.0f - t) * trailLen * 0.8f;
					float ang = j * PI + t * TAU * 2.2f - age * 1.1f;
					float rr = 0.26f * (0.25f + 0.75f * t);
					float lx = Mth.cos(ang) * rr, ly = Mth.sin(ang) * rr;
					px[i] = fx * back + rx * lx + ux * ly;
					py[i] = fy * back + ry * lx + uy * ly;
					pz[i] = fz * back + rz * lx + uz * ly;
					hw[i] = 0.035f * (0.3f + 0.7f * t) + 0.003f;
					kk[i] = 0.9f * t;
				}
				ribbon(pose, c, cam, px, py, pz, hw, kk, n, 0.0f, 1.0f, GOLD[0], GOLD[1], GOLD[2], 255, true);
			}
		});

		// Étincelles dérivant derrière la plume
		addLayer(col, ps, 2, SPARK, (pose, c) -> {
			for (int i = 0; i < 9; i++) {
				float t = ((i * 0.113f + age * (0.16f + 0.03f * (i % 3))) % 1.0f);
				float back = -t * trailLen * 0.9f;
				float lx = (rnd(i, 1) - 0.5f) * 0.6f * t, ly = (rnd(i, 2) - 0.5f) * 0.6f * t;
				float s = 0.12f * (1.0f - t) + 0.03f;
				bb(pose, c, cam, fx * back + rx * lx + ux * ly, fy * back + ry * lx + uy * ly, fz * back + rz * lx + uz * ly,
					s * 2.0f, s * 2.0f, age + i, i % 2 == 0 ? GOLD[0] : WHITE[0], i % 2 == 0 ? GOLD[1] : WHITE[1], i % 2 == 0 ? GOLD[2] : WHITE[2], 255, 1.0f - t, true);
			}
		});

		// Halo + flare au niveau de la plume
		addLayer(col, ps, 3, GLOW, (pose, c) ->
			bb(pose, c, cam, 0.0f, 0.0f, 0.0f, 0.85f, 0.85f, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, 0.75f, true));
		addLayer(col, ps, 4, FLARE, (pose, c) ->
			bb(pose, c, cam, 0.0f, 0.0f, 0.0f, 0.62f, 0.62f, age * 0.5f, WHITE[0], WHITE[1], WHITE[2], 255, 1.0f, true));

		// Plume (modèle HD)
		alphaLayer(col, ps, 5, FEATHER, (pose, c) -> {
			float bob = state.roll + age * 0.28f;
			feather(pose, c, cam, -fx * 0.45f, -fy * 0.45f, -fz * 0.45f, fx, fy, fz, 0.95f, 0.26f + 0.02f * Mth.sin(bob * 3.0f), 255, 255, 255, 255);
		});

		// Départ : anneau, rayons, éclat
		if (age < 6.0f) {
			final float lp = age / 6.0f;
			addLayer(col, ps, 6, RING, (pose, c) -> {
				float ro = 0.35f + eo5(lp) * 1.4f;
				ring(pose, c, -fx * 0.3f, -fy * 0.3f, -fz * 0.3f, rx, ry, rz, ux, uy, uz, ro * 0.62f, ro, 0.0f, 28, 2.0f, 0.0f,
					GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - lp, true);
			});
			addLayer(col, ps, 7, BURST, (pose, c) -> {
				float s = 0.5f + eo5(lp) * 1.0f;
				bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, age, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - lp, true);
			});
		}
	}

	private void renderStuck(EagleFeatherRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam,
							 float fx, float fy, float fz, float rx, float ry, float rz, float ux, float uy, float uz, float age) {
		final float life = Mth.clamp(age / (float) EagleFeatherEntity.STUCK_LIFE_TICKS, 0.0f, 1.0f);
		final float fadeAll = 1.0f - life * life;
		final float ip = Mth.clamp(age / 7.0f, 0.0f, 1.0f);
		final float vib = Mth.sin(age * 4.5f) * (float) Math.exp(-age * 0.30) * 0.1f;

		// Plume plantée
		alphaLayer(col, ps, 0, FEATHER, (pose, c) ->
			feather(pose, c, cam, -fx * 0.5f + rx * vib, -fy * 0.5f + ry * vib, -fz * 0.5f + rz * vib, fx, fy, fz, 0.9f, 0.26f,
				255, 255, 255, ci(255.0f * fadeAll)));

		if (ip < 1.0f) {
			addLayer(col, ps, 1, GLOW, (pose, c) -> {
				float s = 0.9f + eo5(ip) * 0.7f;
				bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, (1.0f - ip) * 0.8f, true);
			});
			addLayer(col, ps, 2, FLARE, (pose, c) -> {
				float s = 0.5f + eo5(ip) * 0.8f;
				bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, age * 0.4f, WHITE[0], WHITE[1], WHITE[2], 255, 1.0f - ip, true);
			});
			addLayer(col, ps, 3, RING, (pose, c) -> {
				float ro = 0.2f + eo5(ip) * 0.95f;
				ring(pose, c, 0.0f, 0.0f, 0.0f, rx, ry, rz, ux, uy, uz, ro * 0.6f, ro, 0.0f, 28, 2.0f, 0.0f, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - ip, true);
			});
			addLayer(col, ps, 4, STREAK, (pose, c) -> {
				for (int s = 0; s < 8; s++) {
					float yaw = rnd(s, 3) * TAU, pit = (rnd(s, 4) - 0.2f) * 1.4f;
					// éclats projetés vers l'arrière (hors du bloc)
					float dx = Mth.cos(yaw) * Mth.cos(pit) * 0.7f - fx * 0.7f;
					float dy = Mth.sin(pit) * 0.7f - fy * 0.7f;
					float dz = Mth.sin(yaw) * Mth.cos(pit) * 0.7f - fz * 0.7f;
					float dist = 0.15f + eo5(ip) * (0.5f + rnd(s, 5) * 0.6f);
					float len = 0.12f + eo5(ip) * 0.25f;
					line(pose, c, cam, dx * (dist - len), dy * (dist - len), dz * (dist - len), dx * dist, dy * dist, dz * dist,
						0.006f, 0.03f, 0.0f, 1.0f - ip, GOLD[0], GOLD[1], GOLD[2], 255, true);
				}
			});
		}
	}

	/** Traînée droite derrière la plume (tête en 0, queue vers l'arrière). */
	private static void trail(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Cam cam,
							  float fx, float fy, float fz, float len, float halfW, float age,
							  int r, int g, int b, int a, float k, boolean add) {
		int n = 14;
		float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
		for (int i = 0; i < n; i++) {
			float t = i / (float) (n - 1);
			float back = -(1.0f - t) * len;
			px[i] = fx * back;
			py[i] = fy * back;
			pz[i] = fz * back;
			hw[i] = halfW * (0.12f + 0.88f * (float) Math.pow(t, 0.8)) * (1.0f - sstep(0.94f, 1.0f, t)) + 0.004f;
			kk[i] = k * (0.05f + 0.95f * (float) Math.pow(t, 0.9));
		}
		// léger défilement de la texture pour donner de la vitesse
		ribbon(pose, c, cam, px, py, pz, hw, kk, n, -age * 0.0f, 1.0f, r, g, b, a, add);
	}
}
