package com.jjkcraft.client.render;

import com.jjkcraft.entity.EagleVfxEntity;
import com.jjkcraft.spell.EagleMovementHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import static com.jjkcraft.client.render.EagleVfxKit.*;

/**
 * Moteur VFX Eagle, style Blox Fruits :
 * [X] Feather Storm  : tornade de vent doré, lames croissant multicouches, plumes en spirale, explosion finale.
 * [C] Bone Crusher   : griffes dégradées + onde de lame, hélice ascendante, impact au sol (anneaux, fissures, poussière).
 * [V] Soaring Talon  : traînée multicouche, hélices, anneaux soniques, cône de Mach, lignes de vitesse.
 * Impact (hit)       : flash, rayons, anneau et étincelles sur chaque cible touchée.
 *
 * Toutes les couches utilisent des textures en dégradé (aucun aplat) : l'éclat vient de la superposition
 * rouge large -> or -> blanc chaud en additif, posée sur une encre sombre alpha pour le contraste.
 */
public class EagleVfxEntityRenderer extends EntityRenderer<EagleVfxEntity, EagleVfxRenderState> {
	// Palette
	private static final int[] RED = {240, 52, 46};
	private static final int[] ORANGE = {255, 138, 36};
	private static final int[] GOLD = {255, 200, 78};
	private static final int[] WHITE = {255, 246, 224};
	private static final int[] INK = {14, 10, 20};
	private static final int[] SMOKE_DARK = {62, 54, 52};
	private static final int[] SMOKE_LIGHT = {206, 194, 180};

	public EagleVfxEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(EagleVfxEntity entity) {
		return false;
	}

	@Override
	public EagleVfxRenderState createRenderState() {
		return new EagleVfxRenderState();
	}

	@Override
	public void extractRenderState(EagleVfxEntity entity, EagleVfxRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.vfxMode = entity.getVfxMode();
		state.baseYaw = entity.getBaseYaw();
		state.basePitch = entity.getBasePitch();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.vfxScale = entity.getVfxScale();
	}

	@Override
	public void submit(
		EagleVfxRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		Cam cam = Cam.of(new Matrix4f().rotate(cameraState.orientation));

		switch (state.vfxMode) {
			case EagleVfxEntity.MODE_VORTEX_X -> submitVortex(state, poseStack, collector, cam);
			case EagleVfxEntity.MODE_CLAW_SLASH -> submitClawSlash(state, poseStack, collector, cam);
			case EagleVfxEntity.MODE_CLAW_ASCENT -> submitClawAscent(state, poseStack, collector, cam);
			case EagleVfxEntity.MODE_SLAM_SHOCK -> submitSlam(state, poseStack, collector, cam);
			case EagleVfxEntity.MODE_PIERCE_CONE -> submitPierce(state, poseStack, collector, cam);
			case EagleVfxEntity.MODE_HIT_SLASH -> submitHit(state, poseStack, collector, cam);
			default -> { }
		}
	}

	/** Base locale (droite, haut, avant) issue du yaw/pitch de l'attaque. */
	private record Bas(float rx, float ry, float rz, float ux, float uy, float uz, float fx, float fy, float fz) {
		static Bas of(float yawDeg, float pitchDeg) {
			Matrix4f m = new Matrix4f()
				.rotateY((float) Math.toRadians(-yawDeg))
				.rotateX((float) Math.toRadians(pitchDeg));
			return new Bas(m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22());
		}

		float x(float a, float b, float c) {
			return rx * a + ux * b + fx * c;
		}

		float y(float a, float b, float c) {
			return ry * a + uy * b + fy * c;
		}

		float z(float a, float b, float c) {
			return rz * a + uz * b + fz * c;
		}
	}

	// =====================================================================================================
	// [X] FEATHER STORM
	// =====================================================================================================

	private void submitVortex(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float life = Mth.clamp(age / (float) EagleVfxEntity.VORTEX_LIFE_TICKS, 0.0f, 1.0f);
		final float env = Mth.clamp(Math.min(age / 1.6f, (1.0f - life) * 6.0f), 0.0f, 1.0f);
		if (env <= 0.02f) {
			return;
		}
		final float R = (float) EagleMovementHelper.VORTEX_RADIUS;
		final float spin = age * EagleMovementHelper.VORTEX_ANGULAR_SPEED;
		final float scroll = age * 0.085f;
		final float pulse = 0.88f + 0.12f * Mth.sin(age * 1.7f);
		final boolean blast = age >= 28.0f;
		final float bp = Mth.clamp((age - 28.0f) / 12.0f, 0.0f, 1.0f);
		final float bE = eo5(bp);
		final float bFade = 1.0f - bp;
		final float rGlow = 1.0f - 0.45f * bp; // la tornade baisse pendant l'explosion

		ps.pushPose();

		// --- Encre sombre (contraste sous la lumière) : arcs au sol + lames
		alphaLayer(col, ps, 0, BEAM_A, (pose, c) -> {
			for (int a = 0; a < 3; a++) {
				float start = spin * 0.72f + a * (TAU / 3.0f);
				arc(pose, c, 0.0f, 0.05f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f,
					R * 0.92f, 0.30f, start, PI * 0.9f, 22, 0.7f, 0.0f, 1.0f, INK[0], INK[1], INK[2], 255, env * 0.92f, false);
			}
			for (int i = 0; i < 7; i++) {
				float[] bs = tiltBasis(((i % 3) - 1) * 0.42f, (i % 2 == 0 ? 1.0f : -1.0f) * 0.32f);
				float yC = 0.45f + (i % 4) * 0.55f;
				float rA = R * (0.76f + (i % 3) * 0.16f);
				float rot = spin * (1.0f + (i % 2) * 0.22f) + i * 1.15f;
				arc(pose, c, 0.0f, yC, 0.0f, bs[0], bs[1], bs[2], bs[3], bs[4], bs[5],
					rA + 0.05f, 0.40f, rot, PI * 0.88f, 18, 0.75f, 0.0f, 1.0f, INK[0], INK[1], INK[2], 255, env * 0.75f, false);
			}
		});

		// --- Lumière au sol : disque + anneaux
		addLayer(col, ps, 1, GLOW, (pose, c) ->
			flat(pose, c, 0.0f, 0.07f, 0.0f, R * 2.0f, spin * 0.2f, ORANGE[0], ORANGE[1], ORANGE[2], 255, env * 0.6f * pulse * rGlow, true));
		addLayer(col, ps, 2, RING, (pose, c) -> {
			ringFlat(pose, c, 0.0f, 0.09f, 0.0f, R * 0.55f, R * 1.12f, spin * 0.35f, 40, 3.0f, 0.0f, GOLD[0], GOLD[1], GOLD[2], 255, env * rGlow, true);
			ringFlat(pose, c, 0.0f, 0.10f, 0.0f, R * 0.95f, R * 1.55f, -spin * 0.2f, 44, 4.0f, 0.3f, RED[0], RED[1], RED[2], 255, env * 0.85f * rGlow, true);
			ringFlat(pose, c, 0.0f, 0.11f, 0.0f, R * 0.30f, R * 0.66f, spin * 0.6f, 32, 2.0f, 0.0f, WHITE[0], WHITE[1], WHITE[2], 255, env * 0.9f * rGlow, true);
		});

		// --- Tornade de vent (3 tubes imbriqués, filets qui défilent)
		addLayer(col, ps, 3, WIND, (pose, c) -> {
			windTube(pose, c, 0.02f, 3.4f, R * 0.55f, R * 0.95f, 2.0f, scroll * 1.4f, spin * 0.35f, 0.18f, 0.35f, env * pulse * rGlow, 255, 236, 170, 255);
			windTube(pose, c, 0.00f, 3.0f, R * 0.82f, R * 1.30f, 2.5f, -scroll * 1.1f, -spin * 0.2f, 0.15f, 0.40f, env * 0.9f * rGlow, ORANGE[0], ORANGE[1], ORANGE[2], 255);
			windTube(pose, c, 0.00f, 2.6f, R * 1.05f, R * 1.55f, 3.0f, scroll * 0.8f, spin * 0.12f, 0.12f, 0.50f, env * 0.75f * rGlow, RED[0], RED[1], RED[2], 255);
		});

		// --- Lames croissant (rouge large -> or -> blanc) + fantôme de traînée
		addLayer(col, ps, 4, BEAM, (pose, c) -> {
			for (int i = 0; i < 7; i++) {
				float[] bs = tiltBasis(((i % 3) - 1) * 0.42f, (i % 2 == 0 ? 1.0f : -1.0f) * 0.32f);
				float yC = 0.45f + (i % 4) * 0.55f;
				float rA = R * (0.76f + (i % 3) * 0.16f);
				float rot = spin * (1.0f + (i % 2) * 0.22f) + i * 1.15f;
				float kk = env * rGlow;
				arc(pose, c, 0.0f, yC, 0.0f, bs[0], bs[1], bs[2], bs[3], bs[4], bs[5], rA, 0.50f, rot - 0.6f, PI * 0.8f, 16, 0.8f, 0.0f, 1.0f, RED[0], RED[1], RED[2], 255, kk * 0.40f, true);
				arc(pose, c, 0.0f, yC, 0.0f, bs[0], bs[1], bs[2], bs[3], bs[4], bs[5], rA, 0.46f, rot, PI * 0.88f, 18, 0.75f, 0.0f, 1.0f, RED[0], RED[1], RED[2], 255, kk * 0.75f, true);
				arc(pose, c, 0.0f, yC, 0.0f, bs[0], bs[1], bs[2], bs[3], bs[4], bs[5], rA, 0.28f, rot, PI * 0.86f, 18, 0.75f, 0.0f, 1.0f, GOLD[0], GOLD[1], GOLD[2], 255, kk, true);
				arc(pose, c, 0.0f, yC, 0.0f, bs[0], bs[1], bs[2], bs[3], bs[4], bs[5], rA, 0.10f, rot, PI * 0.82f, 18, 0.75f, 0.0f, 1.0f, WHITE[0], WHITE[1], WHITE[2], 255, kk, true);
			}
		});

		// --- Pilier de lumière central + éclat
		addLayer(col, ps, 5, BEAM, (pose, c) -> {
			float h = 3.7f;
			float hw1 = (0.78f + 0.12f * Mth.sin(age * 2.3f)) * rGlow;
			float hw2 = 0.30f * rGlow;
			for (int p = 0; p < 2; p++) {
				float dx = p == 0 ? 1.0f : 0.0f, dz = p == 0 ? 0.0f : 1.0f;
				vertPlane(pose, c, 0.0f, 0.0f, dx, dz, hw1, h, ORANGE[0], ORANGE[1], ORANGE[2], env * 0.55f * pulse);
				vertPlane(pose, c, 0.0f, 0.0f, dx, dz, hw2, h * 0.95f, WHITE[0], WHITE[1], WHITE[2], env * 0.85f);
			}
		});
		addLayer(col, ps, 6, FLARE, (pose, c) -> {
			float s = (1.45f + 0.2f * Mth.sin(age * 2.1f)) * rGlow * (blast ? 1.0f + bE * 1.6f : 1.0f);
			bb(pose, c, cam, 0.0f, 1.15f, 0.0f, s, s, age * 0.12f, GOLD[0], GOLD[1], GOLD[2], 255, env * 0.85f * (blast ? bFade : 1.0f), true);
		});
		addLayer(col, ps, 7, GLOW, (pose, c) -> {
			float s = (2.6f + 0.3f * pulse) * (blast ? 1.0f + bE * 1.2f : 1.0f);
			bb(pose, c, cam, 0.0f, 1.15f, 0.0f, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, env * 0.45f * (blast ? bFade : 1.0f), true);
		});

		// --- Braises montantes
		addLayer(col, ps, 8, SPARK, (pose, c) -> {
			for (int e = 0; e < 32; e++) {
				float ang = rnd(e) * TAU + spin * (0.6f + rnd(e, 1) * 0.5f);
				float rad = R * (0.2f + rnd(e, 2) * 1.15f);
				float y = (rnd(e, 3) * 3.4f + age * (0.10f + rnd(e, 4) * 0.12f)) % 3.4f;
				float sz = 0.07f + rnd(e, 5) * 0.11f;
				float fl = 0.6f + 0.4f * Mth.sin(age * 1.9f + e);
				int[] col2 = (e % 3 == 0) ? WHITE : (e % 2 == 0 ? GOLD : ORANGE);
				bb(pose, c, cam, Mth.cos(ang) * rad, y, Mth.sin(ang) * rad, sz * 2.0f, sz * 2.0f, age * 0.3f + e, col2[0], col2[1], col2[2], 255, env * fl * rGlow, true);
			}
		});

		// --- Plumes en spirale (+ lueur derrière chaque plume)
		addLayer(col, ps, 9, GLOW, (pose, c) -> {
			for (int f = 0; f < 14; f++) {
				float ang = spin * (1.0f + 0.1f * (f % 3)) + f * 0.449f;
				float rr = R * (0.88f + 0.12f * (f % 4));
				float y = 0.3f + (((f * 0.23f + age * 0.075f) % 1.0f) * 2.9f);
				bb(pose, c, cam, Mth.cos(ang) * rr, y, Mth.sin(ang) * rr, 0.42f, 0.42f, 0.0f, GOLD[0], GOLD[1], GOLD[2], 255, env * 0.55f * rGlow, true);
			}
		});
		alphaLayer(col, ps, 10, FEATHER, (pose, c) -> {
			for (int f = 0; f < 14; f++) {
				float ang = spin * (1.0f + 0.1f * (f % 3)) + f * 0.449f;
				float rr = R * (0.88f + 0.12f * (f % 4));
				float y = 0.3f + (((f * 0.23f + age * 0.075f) % 1.0f) * 2.9f);
				float px = Mth.cos(ang) * rr, pz = Mth.sin(ang) * rr;
				feather(pose, c, cam, px, y, pz, -Mth.sin(ang), 0.35f, Mth.cos(ang), 0.78f, 0.22f, 255, 255, 255, ci(255.0f * env * rGlow));
			}
		});

		// --- Fumée (base) : sombre pour le contraste + clair pour le volume
		alphaLayer(col, ps, 11, SMOKE, (pose, c) -> {
			for (int i = 0; i < 9; i++) {
				float ang = spin * 0.35f + i * (TAU / 9.0f);
				float rr = R * (1.0f + 0.12f * Mth.sin(i * 3.0f));
				float sz = 0.8f + 0.2f * Mth.sin(age * 0.4f + i);
				bb(pose, c, cam, Mth.cos(ang) * rr, 0.30f, Mth.sin(ang) * rr, sz, sz, i * 1.3f, SMOKE_DARK[0], SMOKE_DARK[1], SMOKE_DARK[2], 255, env * 0.55f, false);
				bb(pose, c, cam, Mth.cos(ang + 0.2f) * rr * 0.96f, 0.46f, Mth.sin(ang + 0.2f) * rr * 0.96f, sz * 0.7f, sz * 0.7f, i * 2.1f, SMOKE_LIGHT[0], SMOKE_LIGHT[1], SMOKE_LIGHT[2], 255, env * 0.28f, false);
			}
		});

		// --- Explosion finale
		if (blast) {
			final float domeR = 1.0f + bE * 4.4f;
			addLayer(col, ps, 12, WIND, (pose, c) -> {
				windDome(pose, c, 0.05f, domeR, domeR * 0.9f, 3.0f, age * 0.32f, age * 0.2f, bFade * 0.95f, ORANGE[0], ORANGE[1], ORANGE[2], 255);
				windDome(pose, c, 0.05f, domeR * 0.66f, domeR * 0.62f, 2.0f, -age * 0.4f, 0.0f, bFade, 255, 240, 190, 255);
			});
			addLayer(col, ps, 13, RING, (pose, c) -> {
				float ro = 0.8f + bE * 5.2f;
				ringFlat(pose, c, 0.0f, 0.12f, 0.0f, ro * 0.58f, ro, bp * 1.2f, 48, 4.0f, 0.0f, WHITE[0], WHITE[1], WHITE[2], 255, bFade, true);
				float bp2 = Mth.clamp((age - 30.0f) / 12.0f, 0.0f, 1.0f);
				float ro2 = 0.6f + eo5(bp2) * 4.4f;
				ringFlat(pose, c, 0.0f, 0.14f, 0.0f, ro2 * 0.6f, ro2, -bp2, 48, 5.0f, 0.5f, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - bp2, true);
				ringFlat(pose, c, 0.0f, 0.16f, 0.0f, ro * 0.8f, ro * 1.28f, bp, 48, 3.0f, 0.2f, RED[0], RED[1], RED[2], 255, bFade * 0.7f, true);
			});
			addLayer(col, ps, 14, BURST, (pose, c) -> {
				flat(pose, c, 0.0f, 0.18f, 0.0f, 1.2f + bE * 5.2f, bp * 0.7f, GOLD[0], GOLD[1], GOLD[2], 255, bFade, true);
				float s = 2.4f + bE * 3.8f;
				bb(pose, c, cam, 0.0f, 1.15f, 0.0f, s, s, bp * 0.9f, WHITE[0], WHITE[1], WHITE[2], 255, bFade * 0.95f, true);
			});
			addLayer(col, ps, 15, FLARE, (pose, c) -> {
				float s = (3.0f + bE * 3.2f) * (1.0f - bp * 0.5f);
				bb(pose, c, cam, 0.0f, 1.15f, 0.0f, s, s, 0.0f, WHITE[0], WHITE[1], WHITE[2], 255, (float) Math.pow(bFade, 0.6), true);
			});
			alphaLayer(col, ps, 16, BEAM_A, (pose, c) -> {
				for (int s = 0; s < 14; s++) {
					float ang = s * (TAU / 14.0f) + 0.25f + rnd(s) * 0.2f;
					float r0 = 0.6f + bE * 1.0f, r1 = 1.4f + bE * (3.6f + rnd(s, 1) * 1.6f);
					groundStreak(pose, c, 0.2f, Mth.cos(ang) * r0, Mth.sin(ang) * r0, Mth.cos(ang) * r1, Mth.sin(ang) * r1,
						0.20f, 0.03f, 0.9f * bFade, 0.9f * bFade, INK[0], INK[1], INK[2], 255, false);
				}
			});
			addLayer(col, ps, 17, STREAK, (pose, c) -> {
				for (int s = 0; s < 36; s++) {
					float yaw = rnd(s, 7) * TAU, pit = (rnd(s, 8) - 0.35f) * 1.6f;
					float dx = Mth.cos(yaw) * Mth.cos(pit), dy = Mth.sin(pit) * 0.8f + 0.1f, dz = Mth.sin(yaw) * Mth.cos(pit);
					float dist = 0.8f + bE * (2.8f + rnd(s, 9) * 3.6f);
					float len = 0.5f + bE * (1.0f + rnd(s, 10) * 1.2f);
					int[] cc = (s % 3 == 0) ? WHITE : (s % 2 == 0 ? GOLD : ORANGE);
					line(pose, c, cam, dx * (dist - len), 1.0f + dy * (dist - len), dz * (dist - len), dx * dist, 1.0f + dy * dist, dz * dist,
						0.01f, 0.06f, 0.0f, (float) Math.pow(bFade, 0.7), cc[0], cc[1], cc[2], 255, true);
				}
			});
			alphaLayer(col, ps, 18, FEATHER, (pose, c) -> {
				for (int f = 0; f < 12; f++) {
					float ang = f * (TAU / 12.0f) + 0.2f;
					float dist = 0.9f + bE * (2.4f + rnd(f, 2) * 1.4f);
					float y = 0.5f + Mth.sin(bp * PI) * (1.0f + rnd(f, 3));
					feather(pose, c, cam, Mth.cos(ang) * dist, y, Mth.sin(ang) * dist, Mth.cos(ang), 0.5f - bp, Mth.sin(ang), 0.8f, 0.22f,
						255, 255, 255, ci(255.0f * (1.0f - bp * bp)));
				}
			});
			alphaLayer(col, ps, 19, SMOKE, (pose, c) -> {
				for (int i = 0; i < 10; i++) {
					float ang = i * (TAU / 10.0f) + 0.3f;
					float dist = 0.9f + bE * 3.2f;
					float sz = (0.6f + bE * 0.9f) * (0.9f + 0.2f * rnd(i));
					bb(pose, c, cam, Mth.cos(ang) * dist, 0.35f + bE * 0.9f, Mth.sin(ang) * dist, sz, sz, i * 1.7f + bp, SMOKE_DARK[0], SMOKE_DARK[1], SMOKE_DARK[2], 255, bFade * 0.7f, false);
				}
			});
		}

		// --- Halo à chaque tick de dégâts (toutes les 0,5 s)
		final float burstAge = age % 10.0f;
		if (burstAge < 4.5f && !blast) {
			final float hp = burstAge / 4.5f;
			addLayer(col, ps, 20, RING, (pose, c) -> {
				float ro = R * (0.75f + eo(hp) * 0.9f);
				ringFlat(pose, c, 0.0f, 0.2f, 0.0f, ro * 0.7f, ro, spin * 0.5f, 40, 4.0f, 0.0f, WHITE[0], WHITE[1], WHITE[2], 255, (1.0f - hp) * env, true);
			});
		}

		ps.popPose();
	}

	/** Plan vertical lumineux (pilier) : u le long de la hauteur, v en largeur. */
	private static void vertPlane(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c,
								  float cx, float cz, float dx, float dz, float hw, float h,
								  int r, int g, int b, float k) {
		// Version avec fondu vertical (bas dense, haut qui s'éteint)
		int segs = 6;
		for (int i = 0; i < segs; i++) {
			float t0 = i / (float) segs, t1 = (i + 1) / (float) segs;
			float k0 = k * (1.0f - t0 * t0 * 0.9f) * sstep(0.0f, 0.08f, t0 + 0.05f);
			float k1 = k * (1.0f - t1 * t1 * 0.9f);
			quad(pose, c,
				cx - dx * hw, h * t0, cz - dz * hw, t0, 0.0f, k0,
				cx + dx * hw, h * t0, cz + dz * hw, t0, 1.0f, k0,
				cx + dx * hw, h * t1, cz + dz * hw, t1, 1.0f, k1,
				cx - dx * hw, h * t1, cz - dz * hw, t1, 0.0f, k1,
				-dz, 0.0f, dx, r, g, b, 255, true);
		}
	}

	// =====================================================================================================
	// [C] BONE CRUSHER — phase 1 : ruée (griffes)
	// =====================================================================================================

	private void submitClawSlash(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float p = Mth.clamp(age / (float) EagleVfxEntity.CLAW_LIFE_TICKS, 0.0f, 1.0f);
		final float ease = eo(p);
		final float k = 1.0f - p * p;
		if (k <= 0.03f) {
			return;
		}
		final Bas B = Bas.of(state.baseYaw, state.basePitch);
		final float reach = 5.2f;
		final float zh = Mth.lerp(ease, 0.4f, reach + 0.8f);
		final float zt = Math.max(-0.2f, zh - 3.4f * (1.0f - p * 0.5f));

		ps.pushPose();

		// Encre sombre sous les griffes + sous l'onde
		alphaLayer(col, ps, 0, BEAM_A, (pose, c) -> {
			for (int ci = -1; ci <= 1; ci++) {
				clawRibbon(pose, c, cam, B, ci, zt, zh, 1.25f, INK[0], INK[1], INK[2], 255, k * 0.85f, false);
			}
		});

		// Lumière : rouge large -> or -> blanc
		addLayer(col, ps, 1, STREAK, (pose, c) -> {
			for (int ci = -1; ci <= 1; ci++) {
				clawRibbon(pose, c, cam, B, ci, zt, zh, 1.3f, RED[0], RED[1], RED[2], 255, k * 0.85f, true);
				clawRibbon(pose, c, cam, B, ci, zt, zh, 0.8f, GOLD[0], GOLD[1], GOLD[2], 255, k, true);
				clawRibbon(pose, c, cam, B, ci, zt, zh, 0.34f, WHITE[0], WHITE[1], WHITE[2], 255, k, true);
			}
		});

		// Onde de lame (croissant diagonal qui file vers l'avant)
		addLayer(col, ps, 2, BEAM, (pose, c) -> {
			float roll = 0.55f;
			float ax = B.rx() * Mth.cos(roll) + B.ux() * Mth.sin(roll);
			float ay = B.ry() * Mth.cos(roll) + B.uy() * Mth.sin(roll);
			float az = B.rz() * Mth.cos(roll) + B.uz() * Mth.sin(roll);
			float bx = -B.rx() * Mth.sin(roll) + B.ux() * Mth.cos(roll);
			float by = -B.ry() * Mth.sin(roll) + B.uy() * Mth.cos(roll);
			float bz = -B.rz() * Mth.sin(roll) + B.uz() * Mth.cos(roll);
			float cx = B.fx() * (zh - 0.3f), cy = B.fy() * (zh - 0.3f), cz = B.fz() * (zh - 0.3f);
			arc(pose, c, cx, cy, cz, ax, ay, az, bx, by, bz, 1.9f + ease * 0.6f, 0.62f, 0.10f * PI, 0.80f * PI, 22, 0.8f, 0.0f, 1.0f, RED[0], RED[1], RED[2], 255, k * 0.8f, true);
			arc(pose, c, cx, cy, cz, ax, ay, az, bx, by, bz, 1.9f + ease * 0.6f, 0.36f, 0.10f * PI, 0.80f * PI, 22, 0.8f, 0.0f, 1.0f, GOLD[0], GOLD[1], GOLD[2], 255, k, true);
			arc(pose, c, cx, cy, cz, ax, ay, az, bx, by, bz, 1.9f + ease * 0.6f, 0.12f, 0.10f * PI, 0.80f * PI, 22, 0.8f, 0.0f, 1.0f, WHITE[0], WHITE[1], WHITE[2], 255, k, true);
		});

		// Lignes de vitesse
		addLayer(col, ps, 3, STREAK, (pose, c) -> {
			for (int i = 0; i < 16; i++) {
				float ang = rnd(i) * TAU;
				float rad = 0.8f + rnd(i, 1) * 1.5f;
				float lx = Mth.cos(ang) * rad, ly = Mth.sin(ang) * rad * 0.7f;
				float len = 2.2f + rnd(i, 2) * 2.8f;
				float z1 = zh - 0.6f - rnd(i, 3) * 1.2f;
				float z0 = z1 - len;
				int[] cc = i % 3 == 0 ? WHITE : GOLD;
				line(pose, c, cam, B.x(lx, ly, z0), B.y(lx, ly, z0), B.z(lx, ly, z0), B.x(lx, ly, z1), B.y(lx, ly, z1), B.z(lx, ly, z1),
					0.01f, 0.035f, 0.0f, k * (0.4f + 0.6f * rnd(i, 4)), cc[0], cc[1], cc[2], 255, true);
			}
		});

		// Éclat à la pointe
		addLayer(col, ps, 4, FLARE, (pose, c) -> {
			float s = 1.1f + ease * 0.9f;
			bb(pose, c, cam, B.fx() * zh, B.fy() * zh, B.fz() * zh, s, s, age * 0.3f, WHITE[0], WHITE[1], WHITE[2], 255, k, true);
		});
		addLayer(col, ps, 5, GLOW, (pose, c) -> {
			float s = 2.0f + ease * 1.0f;
			bb(pose, c, cam, B.fx() * zh, B.fy() * zh, B.fz() * zh, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, k * 0.6f, true);
		});

		// Poussière de ruée (au sol)
		alphaLayer(col, ps, 6, SMOKE, (pose, c) -> {
			for (int d = 0; d < 7; d++) {
				float z = 0.3f + d * 0.8f * ease;
				float side = (d % 2 == 0 ? 1.0f : -1.0f) * (0.45f + d * 0.09f);
				float sz = (0.38f + d * 0.07f) * (1.0f + ease * 0.5f);
				float px = B.x(side, 0.0f, z), pz = B.z(side, 0.0f, z);
				bb(pose, c, cam, px, -0.78f + d * 0.02f, pz, sz, sz, d * 1.9f, SMOKE_LIGHT[0], SMOKE_LIGHT[1], SMOKE_LIGHT[2], 255, k * 0.5f, false);
				bb(pose, c, cam, px, -0.84f, pz, sz * 0.8f, sz * 0.8f, d * 0.7f, SMOKE_DARK[0], SMOKE_DARK[1], SMOKE_DARK[2], 255, k * 0.45f, false);
			}
		});

		ps.popPose();
	}

	/** Une griffe : ruban courbe tête pointue, largeur maximale proche de la pointe. */
	private static void clawRibbon(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Cam cam,
								   Bas B, int claw, float zt, float zh, float widthMul, int r, int g, int b, int a, float k, boolean add) {
		int n = 16;
		float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
		for (int j = 0; j < n; j++) {
			float t = j / (float) (n - 1);
			float z = Mth.lerp(t, zt, zh);
			float arcBow = (float) Math.sin(t * PI);
			float lx = claw * 0.52f + claw * arcBow * 0.28f;
			float ly = claw * 0.10f + arcBow * 0.34f - 0.10f;
			px[j] = B.x(lx, ly, z);
			py[j] = B.y(lx, ly, z);
			pz[j] = B.z(lx, ly, z);
			hw[j] = 0.50f * widthMul * (float) Math.pow(t, 0.6) * (1.0f - sstep(0.90f, 1.0f, t)) + 0.005f;
			kk[j] = k * (0.2f + 0.8f * t);
		}
		ribbon(pose, c, cam, px, py, pz, hw, kk, n, 0.0f, 1.0f, r, g, b, a, add);
	}

	// =====================================================================================================
	// [C] BONE CRUSHER — phase 2 : ascension
	// =====================================================================================================

	private void submitClawAscent(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float p = Mth.clamp(age / (float) EagleVfxEntity.ASCENT_LIFE_TICKS, 0.0f, 1.0f);
		final float env = Mth.clamp(Math.min(age / 1.5f, (1.0f - p) * 3.2f), 0.0f, 1.0f);
		if (env <= 0.02f) {
			return;
		}
		final float yTop = eo(Math.min(1.0f, age / 8.0f)) * 6.8f + 0.6f;
		final float spin = age * 0.95f;

		ps.pushPose();

		alphaLayer(col, ps, 0, BEAM_A, (pose, c) -> {
			for (int j = 0; j < 2; j++) {
				helix(pose, c, cam, yTop, spin, j * PI, 0.28f, 1.1f, env * 0.8f, INK[0], INK[1], INK[2], 255, false);
			}
		});

		addLayer(col, ps, 1, WIND, (pose, c) -> {
			windTube(pose, c, -0.2f, yTop + 1.0f, 1.0f, 1.35f, 2.0f, -age * 0.22f, spin * 0.3f, 0.12f, 0.28f, env * 0.95f, ORANGE[0], ORANGE[1], ORANGE[2], 255);
			windTube(pose, c, -0.2f, yTop + 0.8f, 0.62f, 0.85f, 1.5f, age * 0.3f, -spin * 0.2f, 0.12f, 0.30f, env * 0.85f, 255, 236, 170, 255);
		});

		addLayer(col, ps, 2, STREAK, (pose, c) -> {
			for (int j = 0; j < 2; j++) {
				helix(pose, c, cam, yTop, spin, j * PI, 0.42f, 1.0f, env * 0.8f, RED[0], RED[1], RED[2], 255, true);
				helix(pose, c, cam, yTop, spin, j * PI, 0.22f, 1.0f, env, GOLD[0], GOLD[1], GOLD[2], 255, true);
				helix(pose, c, cam, yTop, spin, j * PI, 0.08f, 1.0f, env, WHITE[0], WHITE[1], WHITE[2], 255, true);
			}
			// lignes de vitesse verticales
			for (int i = 0; i < 18; i++) {
				float ang = rnd(i) * TAU;
				float rad = 0.65f + rnd(i, 1) * 1.2f;
				float len = 2.0f + rnd(i, 2) * 2.6f;
				float yHead = (yTop + 0.6f) * (0.35f + 0.65f * rnd(i, 3)) + age * 0.2f * rnd(i, 4);
				yHead = Math.min(yHead, yTop + 0.8f);
				int[] cc = i % 3 == 0 ? WHITE : GOLD;
				line(pose, c, cam, Mth.cos(ang) * rad, yHead - len, Mth.sin(ang) * rad, Mth.cos(ang) * rad, yHead, Mth.sin(ang) * rad,
					0.01f, 0.035f, 0.0f, env * (0.4f + 0.6f * rnd(i, 5)), cc[0], cc[1], cc[2], 255, true);
			}
		});

		addLayer(col, ps, 3, RING, (pose, c) -> {
			for (int j = 0; j < 4; j++) {
				float t = (j + 0.3f) / 4.2f;
				float y = yTop * t;
				float rr = 1.0f + 0.12f * Mth.sin(age * 0.8f + j);
				ringFlat(pose, c, 0.0f, y, 0.0f, rr * 0.78f, rr * 1.25f, age * (0.5f + 0.1f * j) * (j % 2 == 0 ? 1.0f : -1.0f), 32, 3.0f, 0.0f,
					j % 2 == 0 ? GOLD[0] : WHITE[0], j % 2 == 0 ? GOLD[1] : WHITE[1], j % 2 == 0 ? GOLD[2] : WHITE[2], 255, env * (0.85f - 0.12f * j), true);
			}
			float gp = eo(Math.min(1.0f, age / 7.0f));
			float ro = 0.8f + gp * 2.4f;
			ringFlat(pose, c, 0.0f, 0.1f, 0.0f, ro * 0.6f, ro, 0.0f, 40, 4.0f, 0.0f, WHITE[0], WHITE[1], WHITE[2], 255, (1.0f - gp) * 0.9f, true);
		});

		addLayer(col, ps, 4, BEAM, (pose, c) -> {
			float h = yTop + 1.2f;
			for (int pl = 0; pl < 2; pl++) {
				vertPlane(pose, c, 0.0f, 0.0f, pl == 0 ? 1.0f : 0.0f, pl == 0 ? 0.0f : 1.0f, 0.55f, h, GOLD[0], GOLD[1], GOLD[2], env * 0.45f);
			}
		});

		addLayer(col, ps, 5, FLARE, (pose, c) -> {
			float s = 1.6f * (1.0f - Mth.clamp(age / 8.0f, 0.0f, 1.0f)) + 0.2f;
			bb(pose, c, cam, 0.0f, 0.5f, 0.0f, s, s, age * 0.2f, WHITE[0], WHITE[1], WHITE[2], 255, env, true);
		});

		alphaLayer(col, ps, 6, FEATHER, (pose, c) -> {
			for (int f = 0; f < 10; f++) {
				float t = ((f * 0.1f + age * 0.06f) % 1.0f);
				float ang = spin * 0.8f + f * 0.628f;
				float rr = 1.25f - t * 0.2f;
				feather(pose, c, cam, Mth.cos(ang) * rr, t * yTop, Mth.sin(ang) * rr, -Mth.sin(ang), 0.8f, Mth.cos(ang), 0.7f, 0.2f,
					255, 255, 255, ci(255.0f * env));
			}
		});

		alphaLayer(col, ps, 7, SMOKE, (pose, c) -> {
			for (int i = 0; i < 7; i++) {
				float ang = i * (TAU / 7.0f) + age * 0.15f;
				float dist = 0.7f + eo(Math.min(1.0f, age / 6.0f)) * 1.2f;
				float sz = 0.7f + 0.15f * (i % 3);
				bb(pose, c, cam, Mth.cos(ang) * dist, 0.25f + 0.1f * (i % 2), Mth.sin(ang) * dist, sz, sz, i * 1.4f, SMOKE_DARK[0], SMOKE_DARK[1], SMOKE_DARK[2], 255, env * 0.55f, false);
			}
		});

		ps.popPose();
	}

	private static void helix(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Cam cam, float yTop, float spin, float phase,
							  float halfW, float widthMul, float k, int r, int g, int b, int a, boolean add) {
		int n = 24;
		float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
		for (int j = 0; j < n; j++) {
			float t = j / (float) (n - 1);
			float ang = phase + t * TAU * 1.6f - spin;
			float rr = 1.3f - t * 0.25f;
			px[j] = Mth.cos(ang) * rr;
			py[j] = t * yTop;
			pz[j] = Mth.sin(ang) * rr;
			hw[j] = halfW * widthMul * (0.35f + 0.65f * t) * (1.0f - sstep(0.93f, 1.0f, t)) + 0.004f;
			kk[j] = k * (0.15f + 0.85f * (float) Math.pow(t, 0.7));
		}
		ribbon(pose, c, cam, px, py, pz, hw, kk, n, 0.0f, 1.0f, r, g, b, a, add);
	}

	// =====================================================================================================
	// [C] BONE CRUSHER — phase 3 : écrasement
	// =====================================================================================================

	private void submitSlam(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float p = Mth.clamp(age / (float) EagleVfxEntity.SLAM_LIFE_TICKS, 0.0f, 1.0f);
		final float ease = eo5(p);
		final float fade = 1.0f - p;
		if (fade <= 0.03f) {
			return;
		}

		ps.pushPose();

		// Encre : cratère + fissures
		alphaLayer(col, ps, 0, BEAM_A, (pose, c) -> {
			for (int s = 0; s < 14; s++) {
				float ang = s * (TAU / 14.0f) + rnd(s) * 0.25f;
				float r0 = 0.4f, r1 = 1.6f + ease * (2.4f + rnd(s, 1) * 1.8f);
				groundStreak(pose, c, 0.05f, Mth.cos(ang) * r0, Mth.sin(ang) * r0, Mth.cos(ang) * r1, Mth.sin(ang) * r1,
					0.16f, 0.03f, 0.95f * fade, 0.95f * fade, INK[0], INK[1], INK[2], 255, false);
			}
		});
		alphaLayer(col, ps, 1, GLOW, (pose, c) -> {
			float rr = 2.4f + ease * 1.4f;
			flat(pose, c, 0.0f, 0.04f, 0.0f, rr, p, 22, 16, 18, 255, 0.85f * fade, false);
		});

		// Lueur de lave dans les fissures
		addLayer(col, ps, 2, BEAM, (pose, c) -> {
			float kLava = Mth.clamp(1.0f - p / 0.75f, 0.0f, 1.0f);
			for (int s = 0; s < 14; s++) {
				float ang = s * (TAU / 14.0f) + rnd(s) * 0.25f;
				float r0 = 0.4f, r1 = 1.6f + ease * (2.4f + rnd(s, 1) * 1.8f);
				groundStreak(pose, c, 0.07f, Mth.cos(ang) * r0, Mth.sin(ang) * r0, Mth.cos(ang) * r1, Mth.sin(ang) * r1,
					0.08f, 0.02f, 0.9f * kLava, 0.9f * kLava, ORANGE[0], ORANGE[1], ORANGE[2], 255, true);
			}
		});

		// Flash au sol (rayons) + éclat
		addLayer(col, ps, 3, BURST, (pose, c) ->
			flat(pose, c, 0.0f, 0.12f, 0.0f, 1.2f + ease * 4.2f, p * 0.5f, GOLD[0], GOLD[1], GOLD[2], 255, fade, true));

		// Anneaux de choc décalés
		addLayer(col, ps, 4, RING, (pose, c) -> {
			for (int j = 0; j < 3; j++) {
				float pj = Mth.clamp((age - j * 1.8f) / 12.0f, 0.0f, 1.0f);
				if (pj <= 0.0f || pj >= 1.0f) {
					continue;
				}
				float ro = 0.7f + eo5(pj) * (4.0f + j * 0.9f);
				float kj = (float) Math.pow(1.0f - pj, 1.1);
				int[] cc = j == 0 ? WHITE : (j == 1 ? GOLD : RED);
				ringFlat(pose, c, 0.0f, 0.14f + j * 0.02f, 0.0f, ro * 0.55f, ro, p * (j + 1) * 0.5f, 48, 4.0f + j, j * 0.3f, cc[0], cc[1], cc[2], 255, kj, true);
			}
		});

		// Dôme de vent
		if (p < 0.8f) {
			final float dp = p / 0.8f;
			addLayer(col, ps, 5, WIND, (pose, c) -> {
				float rr = 0.9f + eo(dp) * 3.2f;
				windDome(pose, c, 0.05f, rr, rr * 0.9f, 3.0f, age * 0.3f, 0.0f, 1.0f - dp, ORANGE[0], ORANGE[1], ORANGE[2], 255);
				windDome(pose, c, 0.05f, rr * 0.66f, rr * 0.62f, 2.0f, -age * 0.4f, 0.0f, 1.0f - dp, 255, 238, 184, 255);
			});
		}

		// Pilier de lumière
		addLayer(col, ps, 6, BEAM, (pose, c) -> {
			float h = 6.0f;
			float kk = (float) Math.pow(fade, 1.5);
			for (int pl = 0; pl < 2; pl++) {
				float dx = pl == 0 ? 1.0f : 0.0f, dz = pl == 0 ? 0.0f : 1.0f;
				vertPlane(pose, c, 0.0f, 0.0f, dx, dz, 0.95f * (1.0f - p * 0.5f), h, GOLD[0], GOLD[1], GOLD[2], kk * 0.7f);
				vertPlane(pose, c, 0.0f, 0.0f, dx, dz, 0.32f, h, WHITE[0], WHITE[1], WHITE[2], kk);
			}
		});

		// Étincelles radiales + rafales rasantes
		addLayer(col, ps, 7, STREAK, (pose, c) -> {
			for (int s = 0; s < 26; s++) {
				float yaw = rnd(s, 7) * TAU, pit = rnd(s, 8) * 1.2f;
				float dx = Mth.cos(yaw) * Mth.cos(pit), dy = Mth.sin(pit), dz = Mth.sin(yaw) * Mth.cos(pit);
				float dist = 0.7f + ease * (2.4f + rnd(s, 9) * 3.2f);
				float len = 0.4f + ease * (0.8f + rnd(s, 10) * 1.0f);
				int[] cc = s % 3 == 0 ? WHITE : (s % 2 == 0 ? GOLD : ORANGE);
				line(pose, c, cam, dx * (dist - len), 0.3f + dy * (dist - len), dz * (dist - len), dx * dist, 0.3f + dy * dist, dz * dist,
					0.01f, 0.055f, 0.0f, (float) Math.pow(fade, 0.7), cc[0], cc[1], cc[2], 255, true);
			}
			for (int s = 0; s < 16; s++) {
				float ang = s * (TAU / 16.0f) + rnd(s) * 0.3f;
				float r1 = 1.0f + ease * (2.2f + rnd(s, 3) * 2.0f), r0 = Math.max(0.3f, r1 - (0.8f + rnd(s, 4) * 1.6f));
				groundStreak(pose, c, 0.16f, Mth.cos(ang) * r0, Mth.sin(ang) * r0, Mth.cos(ang) * r1, Mth.sin(ang) * r1,
					0.02f, 0.07f, 0.0f, 0.8f * fade, WHITE[0], WHITE[1], WHITE[2], 255, true);
			}
		});

		// Éclat d'impact
		addLayer(col, ps, 8, FLARE, (pose, c) -> {
			float s = 1.9f + ease * 2.6f;
			bb(pose, c, cam, 0.0f, 0.55f, 0.0f, s, s, p * 0.8f, WHITE[0], WHITE[1], WHITE[2], 255, (float) Math.pow(fade, 0.9), true);
		});
		addLayer(col, ps, 9, GLOW, (pose, c) -> {
			float s = 3.0f + ease * 3.0f;
			bb(pose, c, cam, 0.0f, 0.55f, 0.0f, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, fade * 0.6f, true);
		});

		// Poussière : sombre (contraste) + claire (volume)
		alphaLayer(col, ps, 10, SMOKE, (pose, c) -> {
			for (int i = 0; i < 14; i++) {
				float ang = i * (TAU / 14.0f) + 0.12f;
				float dist = 0.8f + ease * (2.8f + (i % 3) * 0.45f);
				float cy = 0.25f + ease * 0.55f + (i % 3) * 0.16f;
				float sz = (0.55f + (i % 2) * 0.2f) * (1.0f + ease * 0.6f);
				bb(pose, c, cam, Mth.cos(ang) * dist, cy, Mth.sin(ang) * dist, sz, sz, i * 1.3f + p, SMOKE_DARK[0], SMOKE_DARK[1], SMOKE_DARK[2], 255, 0.8f * fade, false);
				bb(pose, c, cam, Mth.cos(ang) * dist * 0.9f, cy + 0.25f, Mth.sin(ang) * dist * 0.9f, sz * 0.75f, sz * 0.75f, i * 2.3f, SMOKE_LIGHT[0], SMOKE_LIGHT[1], SMOKE_LIGHT[2], 255, 0.42f * fade, false);
			}
		});

		// Plumes projetées + débris
		alphaLayer(col, ps, 11, FEATHER, (pose, c) -> {
			for (int f = 0; f < 14; f++) {
				float ang = f * (TAU / 14.0f) + 0.15f;
				float dist = 0.65f + ease * (2.5f + (f % 3) * 0.6f);
				float fy = 0.25f + Mth.sin(p * PI) * (0.9f + (f % 4) * 0.32f);
				feather(pose, c, cam, Mth.cos(ang) * dist, fy, Mth.sin(ang) * dist, Mth.cos(ang), 0.45f, Mth.sin(ang), 0.75f, 0.21f,
					255, 255, 255, ci(255.0f * fade));
			}
		});
		alphaLayer(col, ps, 12, GLOW, (pose, c) -> {
			for (int r = 0; r < 10; r++) {
				float ang = r * (TAU / 10.0f) + 0.38f;
				float dist = 0.7f + ease * (2.4f + (r % 3) * 0.65f);
				float arcH = Mth.sin(p * PI) * (1.55f + (r % 3) * 0.55f);
				float dy = Math.max(0.14f, 0.22f + arcH);
				float sz = (0.16f + (r % 2) * 0.08f) * (1.0f - p * 0.35f);
				debris(pose, c, Mth.cos(ang) * dist, dy, Mth.sin(ang) * dist, sz, age * 0.35f + r, 96, 88, 84, ci(255.0f * fade));
			}
		});

		ps.popPose();
	}

	// =====================================================================================================
	// [V] SOARING TALON
	// =====================================================================================================

	private void submitPierce(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float life = Mth.clamp(age / (float) EagleVfxEntity.PIERCE_LIFE_TICKS, 0.0f, 1.0f);
		final float travel = Mth.clamp(age / (float) EagleMovementHelper.PIERCE_DURATION_TICKS, 0.0f, 1.0f)
			* (float) EagleMovementHelper.PIERCE_TOTAL_DISTANCE;
		final float K = 1.0f - Math.max(0.0f, (life - 0.50f) / 0.50f);
		if (K <= 0.03f) {
			return;
		}
		final Bas B = Bas.of(state.baseYaw, state.basePitch);
		final float tailZ = Math.max(0.0f, travel - 17.0f);
		final boolean flying = age <= EagleMovementHelper.PIERCE_DURATION_TICKS + 1.0f;

		ps.pushPose();

		// Encre : rails sombres le long des ailes
		alphaLayer(col, ps, 0, BEAM_A, (pose, c) -> {
			trail(pose, c, cam, B, tailZ, travel, -0.95f, 0.0f, 0.26f, age, INK[0], INK[1], INK[2], 255, K * 0.9f, false);
			trail(pose, c, cam, B, tailZ, travel, 0.95f, 0.0f, 0.26f, age, INK[0], INK[1], INK[2], 255, K * 0.9f, false);
		});

		// Traînée principale : rouge large -> or -> blanc
		addLayer(col, ps, 1, STREAK, (pose, c) -> {
			trail(pose, c, cam, B, tailZ, travel, 0.0f, 0.0f, 0.72f, age, RED[0], RED[1], RED[2], 255, K * 0.85f, true);
			trail(pose, c, cam, B, tailZ, travel, 0.0f, 0.0f, 0.40f, age, GOLD[0], GOLD[1], GOLD[2], 255, K, true);
			trail(pose, c, cam, B, tailZ, travel, 0.0f, 0.0f, 0.15f, age, WHITE[0], WHITE[1], WHITE[2], 255, K, true);
			// ailes
			for (int sgn = -1; sgn <= 1; sgn += 2) {
				trail(pose, c, cam, B, tailZ, travel, sgn * 0.95f, 0.0f, 0.22f, age, RED[0], RED[1], RED[2], 255, K * 0.9f, true);
				trail(pose, c, cam, B, tailZ, travel, sgn * 0.95f, 0.0f, 0.09f, age, GOLD[0], GOLD[1], GOLD[2], 255, K, true);
			}
			// hélices
			for (int j = 0; j < 2; j++) {
				helixAxis(pose, c, cam, B, tailZ, travel, age, j * PI, 0.11f, GOLD[0], GOLD[1], GOLD[2], K, true);
				helixAxis(pose, c, cam, B, tailZ, travel, age, j * PI, 0.04f, WHITE[0], WHITE[1], WHITE[2], K, true);
			}
		});

		// Anneaux soniques
		addLayer(col, ps, 2, RING, (pose, c) -> {
			for (int i = 0; i < 6; i++) {
				float rz = i * 3.6f;
				if (travel < rz) {
					continue;
				}
				float rAge = Mth.clamp((travel - rz) / 10.0f, 0.0f, 1.0f);
				float rad = 0.8f + rAge * 1.9f;
				float kr = K * (1.0f - rAge * 0.7f);
				float ox = B.fx() * rz, oy = B.fy() * rz, oz = B.fz() * rz;
				ring(pose, c, ox, oy, oz, B.rx(), B.ry(), B.rz(), B.ux(), B.uy(), B.uz(), rad * 0.80f, rad * 1.06f, age * 0.3f, 32, 3.0f, 0.0f,
					WHITE[0], WHITE[1], WHITE[2], 255, kr, true);
				ring(pose, c, ox, oy, oz, B.rx(), B.ry(), B.rz(), B.ux(), B.uy(), B.uz(), rad * 0.95f, rad * 1.38f, -age * 0.2f, 32, 4.0f, 0.4f,
					ORANGE[0], ORANGE[1], ORANGE[2], 255, kr * 0.6f, true);
			}
		});

		// Cône de Mach (vapeur) à la pointe
		if (flying) {
			addLayer(col, ps, 3, WIND, (pose, c) -> {
				float head = travel + 1.5f;
				int rows = 5;
				float[] rad = new float[rows], zz = new float[rows], kk = new float[rows];
				for (int i = 0; i < rows; i++) {
					float t = i / (float) (rows - 1);
					rad[i] = Mth.lerp(t, 1.6f, 0.0f);
					zz[i] = Mth.lerp(t, head - 3.6f, head);
					kk[i] = (0.2f + 0.8f * t) * K;
				}
				// l'axe du cône suit la direction : on convertit via une grille d'anneaux orientés
				coneAlongDir(pose, c, B, rad, zz, kk, rows, age, ORANGE[0], ORANGE[1], ORANGE[2], 0.9f);
				coneAlongDir(pose, c, B, scaleArr(rad, 0.6f), zz, kk, rows, -age, 255, 232, 170, 1.0f);
			});
		}

		// Lignes de vitesse
		addLayer(col, ps, 4, STREAK, (pose, c) -> {
			for (int j = 0; j < 36; j++) {
				float ang = rnd(j) * TAU;
				float rad = 1.1f + rnd(j, 1) * 2.4f;
				float z0 = rnd(j, 2) * (travel + 2.0f) - 1.0f;
				float len = 2.2f + rnd(j, 3) * 3.6f;
				float lx = Mth.cos(ang) * rad, ly = Mth.sin(ang) * rad;
				int[] cc = j % 3 == 0 ? WHITE : GOLD;
				line(pose, c, cam, B.x(lx, ly, z0), B.y(lx, ly, z0), B.z(lx, ly, z0), B.x(lx, ly, z0 + len), B.y(lx, ly, z0 + len), B.z(lx, ly, z0 + len),
					0.008f, 0.03f, 0.0f, K * (0.3f + 0.7f * rnd(j, 4)), cc[0], cc[1], cc[2], 255, true);
			}
		});

		// Départ : éclat, rayons, anneau
		if (age < 7.0f) {
			final float lp = age / 7.0f;
			addLayer(col, ps, 5, FLARE, (pose, c) -> {
				float s = 2.6f * (1.0f - lp) + 0.4f;
				bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, age * 0.4f, WHITE[0], WHITE[1], WHITE[2], 255, 1.0f - lp, true);
			});
			addLayer(col, ps, 6, BURST, (pose, c) -> {
				float s = 1.2f + eo5(lp) * 2.6f;
				bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, lp, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - lp, true);
			});
			addLayer(col, ps, 7, RING, (pose, c) -> {
				float ro = 0.6f + eo5(lp) * 3.0f;
				ring(pose, c, 0.0f, 0.0f, 0.0f, B.rx(), B.ry(), B.rz(), B.ux(), B.uy(), B.uz(), ro * 0.6f, ro, 0.0f, 36, 3.0f, 0.0f,
					GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - lp, true);
			});
		}

		// Tête : comète
		if (flying) {
			addLayer(col, ps, 8, FLARE, (pose, c) -> {
				float s = 1.9f;
				bb(pose, c, cam, B.fx() * travel, B.fy() * travel, B.fz() * travel, s, s, age * 0.5f, WHITE[0], WHITE[1], WHITE[2], 255, K, true);
			});
			addLayer(col, ps, 9, GLOW, (pose, c) -> {
				float s = 3.0f;
				bb(pose, c, cam, B.fx() * travel, B.fy() * travel, B.fz() * travel, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, K * 0.6f, true);
			});
		}

		// Arrivée : explosion au point d'arrivée
		if (age >= EagleMovementHelper.PIERCE_DURATION_TICKS - 0.5f) {
			final float ap = Mth.clamp((age - (EagleMovementHelper.PIERCE_DURATION_TICKS - 0.5f)) / 6.0f, 0.0f, 1.0f);
			final float ex = B.fx() * (float) EagleMovementHelper.PIERCE_TOTAL_DISTANCE;
			final float ey = B.fy() * (float) EagleMovementHelper.PIERCE_TOTAL_DISTANCE;
			final float ez = B.fz() * (float) EagleMovementHelper.PIERCE_TOTAL_DISTANCE;
			addLayer(col, ps, 10, FLARE, (pose, c) -> {
				float s = 1.4f + eo5(ap) * 1.6f;
				bb(pose, c, cam, ex, ey, ez, s, s, ap, WHITE[0], WHITE[1], WHITE[2], 255, 1.0f - ap, true);
			});
			addLayer(col, ps, 11, RING, (pose, c) -> {
				float ro = 0.5f + eo5(ap) * 2.8f;
				ring(pose, c, ex, ey, ez, B.rx(), B.ry(), B.rz(), B.ux(), B.uy(), B.uz(), ro * 0.6f, ro, 0.0f, 36, 3.0f, 0.0f, GOLD[0], GOLD[1], GOLD[2], 255, 1.0f - ap, true);
			});
			addLayer(col, ps, 12, STREAK, (pose, c) -> {
				for (int s = 0; s < 14; s++) {
					float yaw = rnd(s, 7) * TAU, pit = (rnd(s, 8) - 0.5f) * 2.6f;
					float dx = Mth.cos(yaw) * Mth.cos(pit), dy = Mth.sin(pit), dz = Mth.sin(yaw) * Mth.cos(pit);
					float dist = 0.4f + eo5(ap) * (1.6f + rnd(s, 9) * 1.8f);
					float len = 0.3f + eo5(ap) * 0.8f;
					line(pose, c, cam, ex + dx * (dist - len), ey + dy * (dist - len), ez + dz * (dist - len), ex + dx * dist, ey + dy * dist, ez + dz * dist,
						0.01f, 0.05f, 0.0f, 1.0f - ap, GOLD[0], GOLD[1], GOLD[2], 255, true);
				}
			});
		}

		ps.popPose();
	}

	private static float[] scaleArr(float[] a, float s) {
		float[] o = new float[a.length];
		for (int i = 0; i < a.length; i++) {
			o[i] = a[i] * s;
		}
		return o;
	}

	/** Surface de révolution dont l'axe est la direction du dash (cône de Mach). */
	private static void coneAlongDir(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Bas B,
									 float[] rad, float[] zz, float[] kk, int rows, float scrollAge,
									 int r, int g, int b, float intensity) {
		int segs = 20;
		for (int i = 0; i < rows - 1; i++) {
			float v0 = i / (float) (rows - 1), v1 = (i + 1) / (float) (rows - 1);
			for (int s = 0; s < segs; s++) {
				float t0 = s / (float) segs, t1 = (s + 1) / (float) segs;
				float a0 = t0 * TAU, a1 = t1 * TAU;
				float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
				float u0 = t0 * 2.0f + scrollAge * 0.3f, u1 = t1 * 2.0f + scrollAge * 0.3f;
				quad(pose, c,
					B.x(c0 * rad[i], s0 * rad[i], zz[i]), B.y(c0 * rad[i], s0 * rad[i], zz[i]), B.z(c0 * rad[i], s0 * rad[i], zz[i]), u0, v0, kk[i] * intensity,
					B.x(c1 * rad[i], s1 * rad[i], zz[i]), B.y(c1 * rad[i], s1 * rad[i], zz[i]), B.z(c1 * rad[i], s1 * rad[i], zz[i]), u1, v0, kk[i] * intensity,
					B.x(c1 * rad[i + 1], s1 * rad[i + 1], zz[i + 1]), B.y(c1 * rad[i + 1], s1 * rad[i + 1], zz[i + 1]), B.z(c1 * rad[i + 1], s1 * rad[i + 1], zz[i + 1]), u1, v1, kk[i + 1] * intensity,
					B.x(c0 * rad[i + 1], s0 * rad[i + 1], zz[i + 1]), B.y(c0 * rad[i + 1], s0 * rad[i + 1], zz[i + 1]), B.z(c0 * rad[i + 1], s0 * rad[i + 1], zz[i + 1]), u0, v1, kk[i + 1] * intensity,
					B.x(c0, s0, 0.0f), B.y(c0, s0, 0.0f), B.z(c0, s0, 0.0f), r, g, b, 255, true);
			}
		}
	}

	/** Ruban droit (ou légèrement ondulé) le long de l'axe du dash. */
	private static void trail(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Cam cam, Bas B,
							  float zTail, float zHead, float lateral, float vertical, float halfW, float age,
							  int r, int g, int b, int a, float k, boolean add) {
		int n = 26;
		float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
		for (int j = 0; j < n; j++) {
			float t = j / (float) (n - 1);
			float z = Mth.lerp(t, zTail, zHead);
			float wave = Mth.sin(t * 7.0f + age * 1.3f) * 0.07f * (lateral == 0.0f ? 0.0f : 1.0f);
			float lx = lateral, ly = vertical + wave;
			px[j] = B.x(lx, ly, z);
			py[j] = B.y(lx, ly, z);
			pz[j] = B.z(lx, ly, z);
			hw[j] = halfW * (0.18f + 0.82f * (float) Math.pow(t, 0.7)) * (1.0f - sstep(0.96f, 1.0f, t)) + 0.004f;
			kk[j] = k * (0.1f + 0.9f * t);
		}
		ribbon(pose, c, cam, px, py, pz, hw, kk, n, 0.0f, 1.0f, r, g, b, a, add);
	}

	private static void helixAxis(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer c, Cam cam, Bas B,
								  float zTail, float zHead, float age, float phase, float halfW,
								  int r, int g, int b, float k, boolean add) {
		int n = 40;
		float[] px = new float[n], py = new float[n], pz = new float[n], hw = new float[n], kk = new float[n];
		for (int j = 0; j < n; j++) {
			float t = j / (float) (n - 1);
			float z = Mth.lerp(t, zTail, zHead);
			float ang = phase + t * TAU * 2.4f + age * 1.3f;
			float rr = 0.75f * (0.4f + 0.6f * t);
			float lx = Mth.cos(ang) * rr, ly = Mth.sin(ang) * rr;
			px[j] = B.x(lx, ly, z);
			py[j] = B.y(lx, ly, z);
			pz[j] = B.z(lx, ly, z);
			hw[j] = halfW * (0.3f + 0.7f * t) + 0.003f;
			kk[j] = k * (float) Math.pow(t, 0.6);
		}
		ribbon(pose, c, cam, px, py, pz, hw, kk, n, 0.0f, 1.0f, r, g, b, 255, add);
	}

	// =====================================================================================================
	// IMPACT SUR UNE CIBLE TOUCHÉE
	// =====================================================================================================

	private void submitHit(EagleVfxRenderState state, PoseStack ps, SubmitNodeCollector col, Cam cam) {
		final float age = state.ageTicks;
		final float p = Mth.clamp(age / (float) EagleVfxEntity.HIT_LIFE_TICKS, 0.0f, 1.0f);
		final float fade = 1.0f - p;
		if (fade <= 0.04f) {
			return;
		}
		final float e5 = eo5(p);
		final int seed = (int) (state.baseYaw * 10.0f) + (int) (state.basePitch * 7.0f);

		ps.pushPose();

		addLayer(col, ps, 0, GLOW, (pose, c) -> {
			float s = 1.5f + e5 * 0.9f;
			bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, 0.0f, ORANGE[0], ORANGE[1], ORANGE[2], 255, fade * 0.7f, true);
		});
		addLayer(col, ps, 1, BURST, (pose, c) -> {
			float s = 0.7f + e5 * 1.3f;
			bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, age * 0.5f + seed, GOLD[0], GOLD[1], GOLD[2], 255, fade, true);
		});
		addLayer(col, ps, 2, FLARE, (pose, c) -> {
			float s = (0.9f + e5 * 0.9f) * fade + 0.2f;
			bb(pose, c, cam, 0.0f, 0.0f, 0.0f, s, s, age * 0.3f, WHITE[0], WHITE[1], WHITE[2], 255, (float) Math.pow(fade, 1.2), true);
		});
		addLayer(col, ps, 3, STREAK, (pose, c) -> {
			for (int j = 0; j < 5; j++) {
				float ang = j * 1.26f + rnd(seed + j) * 0.9f;
				float dx = (cam.rx() * Mth.cos(ang) + cam.ux() * Mth.sin(ang));
				float dy = (cam.ry() * Mth.cos(ang) + cam.uy() * Mth.sin(ang));
				float dz = (cam.rz() * Mth.cos(ang) + cam.uz() * Mth.sin(ang));
				float L = 0.35f + e5 * (1.1f + rnd(seed + j, 2) * 0.7f);
				int[] cc = j % 2 == 0 ? WHITE : GOLD;
				line(pose, c, cam, -dx * L * 0.35f, -dy * L * 0.35f, -dz * L * 0.35f, dx * L, dy * L, dz * L, 0.01f, 0.07f, 0.0f, fade, cc[0], cc[1], cc[2], 255, true);
			}
			for (int s = 0; s < 8; s++) {
				float yaw = rnd(seed + s, 5) * TAU, pit = (rnd(seed + s, 6) - 0.35f) * 1.8f;
				float dx = Mth.cos(yaw) * Mth.cos(pit), dy = Mth.sin(pit), dz = Mth.sin(yaw) * Mth.cos(pit);
				float dist = 0.25f + e5 * (0.9f + rnd(seed + s, 7) * 1.0f);
				float dyG = -p * p * 0.45f;
				float len = 0.2f + e5 * 0.4f;
				line(pose, c, cam, dx * (dist - len), dy * (dist - len) + dyG, dz * (dist - len), dx * dist, dy * dist + dyG, dz * dist,
					0.008f, 0.035f, 0.0f, fade, ORANGE[0], ORANGE[1], ORANGE[2], 255, true);
			}
		});
		addLayer(col, ps, 4, RING, (pose, c) -> {
			float ro = 0.25f + e5 * 1.25f;
			ring(pose, c, 0.0f, 0.0f, 0.0f, cam.rx(), cam.ry(), cam.rz(), cam.ux(), cam.uy(), cam.uz(), ro * 0.65f, ro, age, 28, 2.0f, 0.0f,
				GOLD[0], GOLD[1], GOLD[2], 255, fade, true);
		});

		ps.popPose();
	}
}
