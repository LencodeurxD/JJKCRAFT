package com.jjkcraft.client.render;

import com.jjkcraft.combat.CuttingDashTiming;
import com.jjkcraft.entity.CuttingDashFxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static com.jjkcraft.client.render.EagleVfxKit.*;

/**
 * Cutting Dash de Sukuna :
 * - pendant le dash : les deux mains laissent des traces de griffes (3 griffes par main) de chaque cote du trajet ;
 * - a 0,5 s : les griffures tranchent la realite. Les traces s'elargissent en fentes blanches bordees d'encre,
 *   des nappes verticales de lumiere se deploient, et des ondes de choc a franges rouge/cyan
 *   (decalage de couleurs) se propagent le long du trajet, comme un espace qui se deforme sous la coupure.
 */
public class CuttingDashFxEntityRenderer extends EntityRenderer<CuttingDashFxEntity, CuttingDashFxRenderState> {
	private static final int[] CRIMSON = {255, 58, 70};
	private static final int[] CORE = {255, 240, 236};
	private static final int[] INK = {10, 6, 14};
	private static final int[] CHROMA_RED = {255, 40, 70};
	private static final int[] CHROMA_CYAN = {40, 225, 255};
	private static final int[] WHITE = {255, 255, 255};

	private static final float HAND_HEIGHT = 1.35f;
	private static final float HAND_LATERAL = 0.75f;

	public CuttingDashFxEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(CuttingDashFxEntity entity) {
		return false;
	}

	@Override
	public CuttingDashFxRenderState createRenderState() {
		return new CuttingDashFxRenderState();
	}

	@Override
	public void extractRenderState(CuttingDashFxEntity entity, CuttingDashFxRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.yawDeg = entity.getDashYaw();
		Vec3 end = entity.getEndOffset();
		state.dx = (float) end.x;
		state.dy = (float) end.y;
		state.dz = (float) end.z;
	}

	@Override
	public void submit(
		CuttingDashFxRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		final float len = (float) Math.sqrt(state.dx * state.dx + state.dy * state.dy + state.dz * state.dz);
		if (len < 0.15f) {
			return;
		}
		final Cam cam = Cam.of(new Matrix4f().rotate(cameraState.orientation));

		// Direction horizontale du dash et axe lateral
		float hl = (float) Math.sqrt(state.dx * state.dx + state.dz * state.dz);
		final float hx;
		final float hz;
		if (hl > 1.0e-3f) {
			hx = state.dx / hl;
			hz = state.dz / hl;
		} else {
			float yawRad = (float) Math.toRadians(state.yawDeg);
			hx = -Mth.sin(yawRad);
			hz = Mth.cos(yawRad);
		}
		final float latX = -hz;
		final float latZ = hx;

		final float age = state.ageTicks;
		final float slashAge = age - CuttingDashTiming.SLASH_TICK;
		final boolean cut = slashAge >= 0.0f;
		final float q = cut ? Mth.clamp(slashAge / (float) (CuttingDashTiming.FX_LIFE_TICKS - CuttingDashTiming.SLASH_TICK), 0.0f, 1.0f) : 0.0f;
		final float env = cut ? 1.0f - sstep(0.55f, 1.0f, q) : Mth.clamp(age / 2.0f, 0.0f, 1.0f);
		if (env <= 0.01f) {
			return;
		}

		poseStack.pushPose();

		// ---------- Traces de griffes des deux mains (3 griffes par main)
		final int n = Mth.clamp((int) Math.ceil(len * 2.0f) + 2, 4, 40);
		final float charge = cut ? 1.0f : 0.55f + 0.45f * sstep(0.0f, (float) CuttingDashTiming.SLASH_TICK, age);
		final float widen = cut ? 1.0f + 5.5f * eo5(Mth.clamp(q * 4.0f, 0.0f, 1.0f)) : 1.0f + 0.35f * Mth.sin(age * 2.1f);
		final float thin = cut ? (1.0f - q * 0.85f) : 1.0f;

		for (int side = -1; side <= 1; side += 2) {
			for (int claw = -1; claw <= 1; claw++) {
				final int fs = side;
				final int fc = claw;
				final float[] px = new float[n];
				final float[] py = new float[n];
				final float[] pz = new float[n];
				final float[] hwInk = new float[n];
				final float[] hwOuter = new float[n];
				final float[] hwCore = new float[n];
				final float[] kk = new float[n];
				for (int i = 0; i < n; i++) {
					float s = i / (float) (n - 1);
					float sway = 0.16f * Mth.sin(s * len * 0.9f + fs * 1.7f + fc * 0.5f);
					float lateral = fs * (HAND_LATERAL + 0.04f * fc);
					px[i] = state.dx * s + latX * lateral;
					py[i] = state.dy * s + HAND_HEIGHT + fc * 0.22f + sway;
					pz[i] = state.dz * s + latZ * lateral;
					float taper = Mth.clamp(Math.min(s, 1.0f - s) * 5.0f, 0.12f, 1.0f);
					float base = taper * widen * thin;
					hwInk[i] = 0.17f * base;
					hwOuter[i] = 0.10f * base;
					hwCore[i] = 0.035f * base * (cut ? 1.4f : 1.0f);
					kk[i] = env * charge * (0.40f + 0.60f * s);
				}
				final int order = 2 + (side + 1) * 2 + claw + 1;
				alphaLayer(collector, poseStack, order, BEAM_A, (pose, c) ->
					ribbon(pose, c, cam, px, py, pz, hwInk, kk, n, 0.0f, 1.0f, INK[0], INK[1], INK[2], 255, false));
				addLayer(collector, poseStack, 20 + order, STREAK, (pose, c) ->
					ribbon(pose, c, cam, px, py, pz, hwOuter, kk, n, 0.0f, 1.0f, CRIMSON[0], CRIMSON[1], CRIMSON[2], 255, true));
				addLayer(collector, poseStack, 40 + order, STREAK, (pose, c) ->
					ribbon(pose, c, cam, px, py, pz, hwCore, kk, n, 0.0f, 1.0f, CORE[0], CORE[1], CORE[2], 255, true));
			}
		}

		if (cut) {
			// ---------- Nappes verticales : la coupe dans l'espace
			final float sheetH = 0.2f + 2.5f * eo5(Mth.clamp(q * 3.0f, 0.0f, 1.0f));
			final float sheetK = env * (1.0f - 0.55f * q);
			for (int side = -1; side <= 1; side += 2) {
				final int fs = side;
				addLayer(collector, poseStack, 60 + side, BEAM, (pose, c) ->
					verticalSheet(pose, c, state, n, len, latX, latZ, fs * HAND_LATERAL, sheetH * 1.35f, sheetK * 0.55f,
						CRIMSON[0], CRIMSON[1], CRIMSON[2]));
				addLayer(collector, poseStack, 64 + side, BEAM, (pose, c) ->
					verticalSheet(pose, c, state, n, len, latX, latZ, fs * HAND_LATERAL, sheetH * 0.8f, sheetK,
						WHITE[0], WHITE[1], WHITE[2]));
			}

			// ---------- Ondes de choc a franges rouge / cyan (decalage de couleurs) le long du trajet
			final int rings = Math.max(2, (int) Math.ceil(len / 3.0f) + 1);
			for (int j = 0; j < rings; j++) {
				final float s = rings == 1 ? 0.5f : j / (float) (rings - 1);
				float qj = Mth.clamp((slashAge - j * 0.45f) / 9.0f, 0.0f, 1.0f);
				if (qj <= 0.0f || qj >= 1.0f) {
					continue;
				}
				final float radius = 0.45f + 5.2f * eo(qj);
				final float band = 0.10f + 0.42f * (1.0f - qj);
				final float k = (float) Math.pow(1.0f - qj, 1.15);
				final float cx = state.dx * s;
				final float cy = state.dy * s + HAND_HEIGHT;
				final float cz = state.dz * s;
				addLayer(collector, poseStack, 70 + j * 3, RING, (pose, c) ->
					ringBillboard(pose, c, cam, cx, cy, cz, radius * 1.08f, band, k * 0.85f,
						CHROMA_RED[0], CHROMA_RED[1], CHROMA_RED[2]));
				addLayer(collector, poseStack, 71 + j * 3, RING, (pose, c) ->
					ringBillboard(pose, c, cam, cx, cy, cz, radius, band * 0.8f, k * 0.65f,
						WHITE[0], WHITE[1], WHITE[2]));
				addLayer(collector, poseStack, 72 + j * 3, RING, (pose, c) ->
					ringBillboard(pose, c, cam, cx, cy, cz, radius * 0.92f, band, k * 0.85f,
						CHROMA_CYAN[0], CHROMA_CYAN[1], CHROMA_CYAN[2]));
			}

			// ---------- Eclat blanc au moment du tranchage
			if (q < 0.30f) {
				final float fl = 1.0f - q / 0.30f;
				final float mx = state.dx * 0.5f;
				final float my = state.dy * 0.5f + HAND_HEIGHT;
				final float mz = state.dz * 0.5f;
				final float size = 1.8f + len * 0.35f + 3.0f * (1.0f - fl);
				addLayer(collector, poseStack, 100, GLOW, (pose, c) ->
					bb(pose, c, cam, mx, my, mz, size, size * 0.6f, 0.0f, 255, 255, 255, 255, fl, true));
			}
		}

		poseStack.popPose();
	}

	/** Nappe verticale le long du trajet (u le long, v de bas en haut ; centre lumineux). */
	private static void verticalSheet(
		PoseStack.Pose pose, VertexConsumer c, CuttingDashFxRenderState state, int n, float len,
		float latX, float latZ, float lateral, float halfH, float k, int r, int g, int b
	) {
		for (int i = 0; i < n - 1; i++) {
			float s0 = i / (float) (n - 1);
			float s1 = (i + 1) / (float) (n - 1);
			float x0 = state.dx * s0 + latX * lateral;
			float y0 = state.dy * s0 + HAND_HEIGHT;
			float z0 = state.dz * s0 + latZ * lateral;
			float x1 = state.dx * s1 + latX * lateral;
			float y1 = state.dy * s1 + HAND_HEIGHT;
			float z1 = state.dz * s1 + latZ * lateral;
			float e0 = Mth.clamp(Math.min(s0, 1.0f - s0) * 6.0f, 0.15f, 1.0f);
			float e1 = Mth.clamp(Math.min(s1, 1.0f - s1) * 6.0f, 0.15f, 1.0f);
			float nx = -(z1 - z0);
			float nz = x1 - x0;
			quad(pose, c,
				x0, y0 - halfH * e0, z0, s0, 0.0f, k * e0,
				x1, y1 - halfH * e1, z1, s1, 0.0f, k * e1,
				x1, y1 + halfH * e1, z1, s1, 1.0f, k * e1,
				x0, y0 + halfH * e0, z0, s0, 1.0f, k * e0,
				nx, 0.0f, nz, r, g, b, 255, true);
		}
	}

	/**
	 * Anneau face camera (onde de choc) : v = 0 interieur -> 1 bord exterieur lumineux (convention de la texture RING).
	 * radius = rayon du bord exterieur, band = epaisseur de l'anneau.
	 */
	private static void ringBillboard(
		PoseStack.Pose pose, VertexConsumer c, Cam cam,
		float cx, float cy, float cz, float radius, float band, float k, int r, int g, int b
	) {
		final int segs = 28;
		final float rIn = Math.max(0.0f, radius - band);
		for (int i = 0; i < segs; i++) {
			float a0 = i * TAU / segs;
			float a1 = (i + 1) * TAU / segs;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			float u0 = i * 4.0f / segs;
			float u1 = (i + 1) * 4.0f / segs;
			quad(pose, c,
				cx + (cam.rx() * c0 + cam.ux() * s0) * rIn, cy + (cam.ry() * c0 + cam.uy() * s0) * rIn, cz + (cam.rz() * c0 + cam.uz() * s0) * rIn, u0, 0.0f, k,
				cx + (cam.rx() * c1 + cam.ux() * s1) * rIn, cy + (cam.ry() * c1 + cam.uy() * s1) * rIn, cz + (cam.rz() * c1 + cam.uz() * s1) * rIn, u1, 0.0f, k,
				cx + (cam.rx() * c1 + cam.ux() * s1) * radius, cy + (cam.ry() * c1 + cam.uy() * s1) * radius, cz + (cam.rz() * c1 + cam.uz() * s1) * radius, u1, 1.0f, k,
				cx + (cam.rx() * c0 + cam.ux() * s0) * radius, cy + (cam.ry() * c0 + cam.uy() * s0) * radius, cz + (cam.rz() * c0 + cam.uz() * s0) * radius, u0, 1.0f, k,
				cam.fx(), cam.fy(), cam.fz(), r, g, b, 255, true);
		}
	}
}
