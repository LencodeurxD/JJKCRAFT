package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * Effets de l'intro de Black Knife (video "The Roaring Knight's Roar") dessines comme de VRAIS objets 3D
 * dans le monde, autour du joueur. Aucun effet n'est colle a l'ecran. Tout est emissif et translucide.
 *
 * Refonte "jeu d'anime" :
 * - spheres a 18x36 facettes avec degrade par sommet (eclairage de bord / halo) au lieu de boules plates a 8 facettes ;
 * - domes de couleur avec degrade vertical (rose clair en bas, rouge sombre en haut) et rayon 64 (avant : 22, on voyait le
 *   bord du dome et le ciel non teinte derriere) ;
 * - faisceaux, anneaux et eclats a bords doux (texture gaussienne) au lieu de rubans a bord franc ;
 * - flash en billboard (halo + etoile) au gros coup ;
 * - ZERO hasard re-tire a chaque tick : chaque eclat a sa propre graine fixe et son mouvement est calcule a partir du temps
 *   continu (partialTick compris) -> aucune scintillement saccade, aucun "saut" de position d'une image a l'autre ;
 * - les courbes passent par des splines C1 : la vitesse ne retombe plus a zero a chaque image cle.
 *
 * Appele depuis LivingEntityRendererCaptureMixin avec la pose de l'entite (origine = pieds du joueur,
 * axes alignes sur le monde). Les temps sont en ticks depuis le debut de l'intro (voir BlackKnifeIntroState).
 */
public final class BlackKnifeIntroFx {
	/** Aplat blanc 4x4 (couleur/alpha uniquement portes par les sommets). */
	private static final Identifier FX_TEX = JjkcraftMod.id("textures/entity/black_knife_fx.png");
	/** Profil gaussien doux en u (0..1) : bords de faisceaux et d'anneaux sans arete. u = 0.5 -> opaque. */
	private static final Identifier GLOW_TEX = JjkcraftMod.id("textures/entity/black_knife_glow.png");
	/** Halo radial + etoile a 4 branches (billboard du flash). */
	private static final Identifier FLARE_TEX = JjkcraftMod.id("textures/entity/black_knife_flare.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	private static final int PURPLE = 0x3A1A55;
	private static final int BLUE = 0x2A3A9A;
	private static final int CREAM = 0xF6E8E6;
	private static final int DEEP_RED = 0x8A0006;
	private static final int PINK = 0xFF9AA0;
	private static final int FLASH = 0xFFE4E8;

	private static final float BODY_Y = 1.0f;
	/** Les quads de faisceau sont 2.4x plus larges que leur largeur "visible" (le profil gaussien occupe ~40 % du quad). */
	private static final float SOFT = 2.4f;

	private static final Grid SPH = new Grid(18, 36);
	private static final Grid DOME = new Grid(14, 28);

	// Grosse sphere (2,0 s -> 3,4 s) : rayon et couleur par splines (plus d'arret a chaque point).
	private static final float SPHERE_START = 38.0f;
	private static final float[] SPHERE_T = {38.0f, 40.0f, 50.0f, 60.0f, 68.0f};
	private static final float[] SPHERE_R = {4.4f, 4.0f, 1.8f, 1.0f, 0.4f};
	private static final float[] SPHERE_COL_T = {38.0f, 44.0f, 50.0f, 56.0f, 62.0f, 68.0f};
	private static final int[] SPHERE_COL = {0x1A2050, 0x343E80, 0x8D98CC, 0xBDBBD6, 0xDCCDBD, 0xF4EEE8};

	private BlackKnifeIntroFx() {}

	/** Direction de la camera (monde) et ses axes droite/haut pour les billboards. */
	private record View(float fx, float fy, float fz, float rx, float ry, float rz, float ux, float uy, float uz) {}

	public static void submit(PoseStack poseStack, SubmitNodeCollector collector, LivingEntityRenderState state, Quaternionfc cameraOrientation) {
		Integer entityId = state.getData(BlackKnifeRender.ENTITY_ID_KEY);
		Float bodyYaw = state.getData(BlackKnifeRender.BODY_YAW_KEY);
		if (entityId == null || bodyYaw == null) {
			return;
		}
		float t = BlackKnifeIntroState.getEntityElapsed(entityId, state.ageInTicks);
		if (t < 0.0f) {
			return;
		}
		// Le joueur flotte un peu : le sol est sous l'origine de la pose.
		float groundY = -BlackKnifeAnimationHelper.computeHoverLift(state.ageInTicks);
		float yawRad = bodyYaw * Mth.DEG_TO_RAD;
		// Main gauche du Knight (il tient l'epee a gauche) : gauche = (cos, sin), avant = (-sin, cos)
		float handX = Mth.cos(yawRad) * 0.45f - Mth.sin(yawRad) * 0.10f;
		float handZ = Mth.sin(yawRad) * 0.45f + Mth.cos(yawRad) * 0.10f;
		float handY = 0.90f;

		Vector3f fwd = new Vector3f(0.0f, 0.0f, -1.0f);
		Vector3f right = new Vector3f(1.0f, 0.0f, 0.0f);
		Vector3f up = new Vector3f(0.0f, 1.0f, 0.0f);
		if (cameraOrientation != null) {
			fwd.rotate(cameraOrientation);
			right.rotate(cameraOrientation);
			up.rotate(cameraOrientation);
		}
		final View view = new View(fwd.x, fwd.y, fwd.z, right.x, right.y, right.z, up.x, up.y, up.z);

		// 1) Domes de couleur autour du joueur (le monde qui s'assombrit puis qui devient rouge)
		collector.order(5).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(FX_TEX),
				(pose, c) -> emitDomes(pose, c, t));
		// 2) Spheres, halos, ondes de choc
		collector.order(6).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(FX_TEX),
				(pose, c) -> emitSpheres(pose, c, t, view));
		// 3) Anneaux et disque au sol (bords doux)
		collector.order(7).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(GLOW_TEX),
				(pose, c) -> emitGround(pose, c, t, groundY));
		// 4) Eclats, rayons, braises, fil de l'epee, pilier rouge (bords doux)
		collector.order(8).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(GLOW_TEX),
				(pose, c) -> emitBeams(pose, c, t, groundY, handX, handY, handZ));
		// 5) Flashs en billboard (toujours face a la camera)
		collector.order(9).submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(FLARE_TEX),
				(pose, c) -> emitFlares(pose, c, t, view, handX, handY, handZ));
	}

	// ================================================================ domes (monde sombre / flash / monde rouge)

	private static void emitDomes(PoseStack.Pose pose, VertexConsumer c, float t) {
		float radius = BlackKnifeParameters.INTRO_WORLD_DOME_RADIUS;
		float redOut = 1.0f - smoother(ramp(t, BlackKnifeIntroState.RED_FADE_START, BlackKnifeIntroState.RED_FADE_END));
		float redIn = ramp(t, BlackKnifeIntroState.HIT_TICK, BlackKnifeIntroState.HIT_TICK + 2.0f);
		float redW = redIn * redOut;

		// monde sombre : la video est presque noire (luminosite moyenne ~5 %), legerement bleutee
		float dark = 0.74f * smoother(ramp(t, 0.0f, 10.0f)) * (1.0f - redW) * (1.0f - smoother(ramp(t, 196.0f, 218.0f)));
		if (dark > 0.01f) {
			dome(pose, c, radius, 0x020208, 0x0A0A18, dark, dark * 0.92f);
		}

		// flash rose-blanc au gros coup, qui se refroidit en rouge profond (la video : ecran quasi blanc-rose a 4,8 s, rouge a 5,4 s)
		if (redW > 0.01f) {
			float heat = 1.0f - smoother(ramp(t, BlackKnifeIntroState.HIT_TICK + 2.0f, BlackKnifeIntroState.HIT_TICK + 22.0f));
			float pulse = 0.97f + 0.03f * Mth.sin(t * 0.45f);
			int top = lerpColor(DEEP_RED, FLASH, heat);
			int bottom = lerpColor(0xE04658, 0xFFFFFF, heat);
			float aTop = Mth.lerp(heat, 0.74f, 0.95f) * redW * pulse;
			float aBottom = Mth.lerp(heat, 0.60f, 0.92f) * redW * pulse;
			dome(pose, c, radius - 0.5f, top, bottom, aTop, aBottom);
		}
	}

	/** Dome a degrade vertical : couleur/alpha du bas (sol) vers le haut (ciel). */
	private static void dome(PoseStack.Pose pose, VertexConsumer c, float radius, int topRgb, int bottomRgb, float aTop, float aBottom) {
		Grid g = DOME;
		int[] col = new int[(g.lat + 1) * (g.lon + 1)];
		for (int i = 0; i <= g.lat; i++) {
			float k = smooth(0.5f + 0.5f * g.sinP[i]);
			int rgb = lerpColor(bottomRgb, topRgb, k);
			int argb = (alphaByte(Mth.lerp(k, aBottom, aTop)) << 24) | rgb;
			for (int j = 0; j <= g.lon; j++) {
				col[i * (g.lon + 1) + j] = argb;
			}
		}
		emitGrid(pose, c, g, 0.0f, BODY_Y, 0.0f, radius, col);
	}

	// ================================================================ spheres, halos et ondes de choc

	private static void emitSpheres(PoseStack.Pose pose, VertexConsumer c, float t, View v) {
		// vecteur vers la camera
		float vx = -v.fx(), vy = -v.fy(), vz = -v.fz();

		// bulle violette puis bleue autour du Knight (1,5 s - 2,2 s) : bord lumineux, centre presque transparent
		float veil = smoother(ramp(t, 30.0f, 37.0f)) * (1.0f - smoother(ramp(t, 41.0f, 47.0f)));
		if (veil > 0.01f) {
			float mix = smoother(ramp(t, 33.0f, 41.0f));
			shell(pose, c, 0.0f, BODY_Y, 0.0f, 2.6f, SPH, lerpColor(PURPLE, BLUE, mix),
					0.10f * veil, (0.55f + 0.25f * mix) * veil, 2, 0.0f, vx, vy, vz);
		}

		// grosse sphere : bleu nuit enorme a 2,0 s, qui se contracte en bleu clair (2,5 s) puis en creme (3,0 s) jusqu'a 3,4 s
		if (t >= SPHERE_START && t < 70.0f) {
			float alpha = 0.93f * smoother(ramp(t, SPHERE_START, SPHERE_START + 2.5f)) * (1.0f - smoother(ramp(t, 65.0f, 70.0f)));
			float r = BlackKnifeIntroState.spline(t, SPHERE_T, SPHERE_R);
			int col = sphereColor(t);
			// corps solide, un peu plus sombre vers le bord (volume)
			shell(pose, c, 0.0f, BODY_Y, 0.0f, r, SPH, col, alpha, alpha, 1, 0.42f, vx, vy, vz);
			// halo lumineux autour
			shell(pose, c, 0.0f, BODY_Y, 0.0f, r + 0.25f + 0.10f * Mth.sin(t * 0.9f), SPH, lerpColor(col, 0xFFFFFF, 0.35f),
					0.0f, 0.50f * alpha, 2, 0.0f, vx, vy, vz);
		}

		// aura blanche pendant que le Knight devient une silhouette pleine (3,5 s - 4,5 s) : le monde se "charge"
		if (t >= 62.0f && t < 92.0f) {
			float a = smoother(ramp(t, 62.0f, 74.0f)) * (1.0f - smoother(ramp(t, 87.0f, 92.0f)));
			float swell = 1.0f + 0.06f * Mth.sin(t * 1.3f) + 0.35f * smoother(ramp(t, 74.0f, 90.0f));
			shell(pose, c, 0.0f, BODY_Y, 0.0f, 1.35f * swell, SPH, 0xFFFFFF, 0.0f, 0.55f * a, 2, 0.0f, vx, vy, vz);
			shell(pose, c, 0.0f, BODY_Y, 0.0f, 0.95f * swell, SPH, 0xFFF4EE, 0.06f * a, 0.45f * a, 1, 0.0f, vx, vy, vz);
		}

		// gros coup (4,5 s) : onde blanche qui part tres vite (decelere), puis vague rose qui devient rouge
		float hit = BlackKnifeIntroState.HIT_TICK;
		float u1 = ramp(t, hit, hit + 16.0f);
		if (u1 > 0.0f && u1 < 1.0f) {
			float r = 0.5f + 34.0f * easeOutExpo(u1);
			float a = (1.0f - u1) * (1.0f - u1);
			shell(pose, c, 0.0f, BODY_Y, 0.0f, r, SPH, lerpColor(CREAM, PINK, u1), 0.0f, 0.95f * a, 2, 0.0f, vx, vy, vz);
		}
		float u2 = ramp(t, BlackKnifeIntroState.RED_START, BlackKnifeIntroState.RED_START + 20.0f);
		if (u2 > 0.0f && u2 < 1.0f) {
			float r = 0.5f + 52.0f * easeOutExpo(u2);
			float a = (1.0f - u2);
			shell(pose, c, 0.0f, BODY_Y, 0.0f, r, SPH, lerpColor(PINK, DEEP_RED, u2), 0.0f, 0.70f * a, 2, 0.0f, vx, vy, vz);
		}
	}

	private static int sphereColor(float t) {
		for (int i = 1; i < SPHERE_COL_T.length; i++) {
			if (t <= SPHERE_COL_T[i]) {
				return lerpColor(SPHERE_COL[i - 1], SPHERE_COL[i], smooth(ramp(t, SPHERE_COL_T[i - 1], SPHERE_COL_T[i])));
			}
		}
		return SPHERE_COL[SPHERE_COL.length - 1];
	}

	// ================================================================ sol : ombre, anneaux de rugissement

	private static void emitGround(PoseStack.Pose pose, VertexConsumer c, float t, float groundY) {
		float y = groundY + 0.03f;

		// ombre noire sous le Knight + liseré blanc doux (comme son contour)
		float shadow = smoother(ramp(t, 0.0f, 12.0f)) * (1.0f - smoother(ramp(t, 200.0f, 216.0f)));
		if (shadow > 0.01f) {
			ring(pose, c, y, 0.0f, 1.60f, 40, 0x000000, 0.62f * shadow, true);
			float flicker = 0.82f + 0.18f * BlackKnifeIntroState.noise(t * 0.22f, 5);
			ring(pose, c, y + 0.01f, 1.05f, 1.75f, 40, 0xFFFFFF, 0.42f * shadow * flicker, false);
		}

		// anneaux de rugissement : un a 4,5 s puis un toutes les 1 s pendant la phase rouge
		for (int i = 0; i < 5; i++) {
			float start = BlackKnifeIntroState.HIT_TICK + i * 20.0f;
			float u = ramp(t, start, start + 22.0f);
			if (u <= 0.0f || u >= 1.0f || t > BlackKnifeIntroState.RED_FADE_START + 8.0f) {
				continue;
			}
			float e = easeOutCubic(u);
			float r0 = e * 15.0f;
			float width = 0.35f + e * 1.6f;
			int col = i == 0 ? lerpColor(CREAM, PINK, u) : lerpColor(0xFF8A90, 0xE01018, u);
			float a = (i == 0 ? 0.95f : 0.80f) * (1.0f - u) * smooth(ramp(u, 0.0f, 0.06f));
			ring(pose, c, y + 0.02f, Math.max(0.0f, r0 - width * 0.5f), r0 + width * 0.5f, 56, col, a, false);
		}
	}

	// ================================================================ faisceaux, eclats, braises, fil de l'epee

	private static void emitBeams(PoseStack.Pose pose, VertexConsumer c, float t, float groundY, float hx, float hy, float hz) {
		float hit = BlackKnifeIntroState.HIT_TICK;

		// --- tirets blancs autour de la grosse sphere (2,0 s - 3,4 s) : leur scintillement est un bruit lisse, plus de "clignotement" a 10 Hz
		dashes(pose, c, t);

		// --- lignes de vitesse qui convergent vers le Knight pendant la charge (3,4 s -> 4,5 s)
		if (t >= 66.0f && t < hit + 1.0f) {
			float grow = ramp(t, 66.0f, hit);
			for (int i = 0; i < 30; i++) {
				float[] d = dir(i, 4400);
				float phase = fract(grow * 1.6f + hash01(i, 11));
				float r = Mth.lerp(easeInCubic(phase), 3.6f + 1.8f * hash01(i, 12), 0.55f);
				float len = 0.55f + 1.10f * hash01(i, 13);
				float a = Mth.sin(phase * Mth.PI) * 0.85f * smoother(ramp(t, 66.0f, 74.0f)) * (1.0f - ramp(t, hit - 1.5f, hit + 1.0f));
				softBeam(pose, c,
						d[0] * (r + len), BODY_Y + d[1] * (r + len), d[2] * (r + len),
						d[0] * r, BODY_Y + d[1] * r, d[2] * r,
						0.030f, 0.004f, 0xFFFFFF, a);
			}
		}

		// --- gros coup : rayons longs qui jaillissent puis se retirent, etincelles balistiques
		float hitU = ramp(t, hit, hit + 20.0f);
		if (hitU > 0.0f && hitU < 1.0f) {
			float reach = easeOutExpo(ramp(t, hit, hit + 8.0f));
			float fade = (1.0f - smooth(ramp(hitU, 0.25f, 1.0f)));
			for (int i = 0; i < 36; i++) {
				float[] d = dir(i, 31337);
				float lenMax = 6.0f + 18.0f * hash01(i, 21);
				float start = 0.5f + 0.8f * hash01(i, 22);
				float head = start + lenMax * reach;
				float tail = start + (lenMax * 0.8f) * smooth(ramp(hitU, 0.12f, 0.9f));
				if (head - tail < 0.05f) {
					continue;
				}
				softBeam(pose, c,
						d[0] * tail, BODY_Y + d[1] * tail, d[2] * tail,
						d[0] * head, BODY_Y + d[1] * head, d[2] * head,
						0.0f, 0.07f + 0.05f * hash01(i, 23), lerpColor(CREAM, PINK, hitU), 0.95f * fade);
			}
			sparks(pose, c, 70, 9001, 0.0f, BODY_Y, 0.0f, t, hit, 34.0f, 2.5f, 11.0f, 0.55f, 0.025f, CREAM, 0.95f, 2.2f);
		}

		// --- pilier rouge pendant le rugissement (3 couches douces)
		float pillar = smoother(ramp(t, BlackKnifeIntroState.RED_START, BlackKnifeIntroState.RED_START + 6.0f))
				* (1.0f - smoother(ramp(t, BlackKnifeIntroState.RED_FADE_START, BlackKnifeIntroState.RED_FADE_END)));
		if (pillar > 0.01f) {
			float pulse = 0.86f + 0.14f * Mth.sin(t * 0.6f) + 0.05f * BlackKnifeIntroState.noise(t * 0.5f, 77);
			beamVertical(pose, c, 0.0f, groundY, 0.0f, groundY + 36.0f, 0.0f, 1.25f, 0xC0000A, 0.20f * pillar * pulse);
			beamVertical(pose, c, 0.0f, groundY, 0.0f, groundY + 36.0f, 0.0f, 0.45f, 0xFF3A44, 0.38f * pillar * pulse);
			beamVertical(pose, c, 0.0f, groundY, 0.0f, groundY + 36.0f, 0.0f, 0.12f, 0xFFE0E0, 0.70f * pillar * pulse);
			embers(pose, c, t, groundY);
		}

		// --- eclats de glitch : retour au noir (9,7 s -> 10,7 s). Chaque eclat a sa propre vie, plus de re-tirage global.
		float glitch = 0.75f * ramp(t, BlackKnifeIntroState.RED_FADE_START, BlackKnifeIntroState.RED_FADE_END + 2.0f)
				* (1.0f - smoother(ramp(t, 198.0f, 218.0f)));
		if (glitch > 0.02f) {
			for (int i = 0; i < 16; i++) {
				float life = Mth.clamp(BlackKnifeIntroState.noise(t * 0.30f + i * 7.31f, 900 + i) * 1.8f - 0.25f, 0.0f, 1.0f);
				if (life <= 0.01f) {
					continue;
				}
				float ang = Mth.TWO_PI * hash01(i, 31) + 0.35f * BlackKnifeIntroState.noise(t * 0.05f + i, 32);
				float rad = 0.5f + 0.7f * hash01(i, 33);
				float y = 0.2f + 2.2f * hash01(i, 34) + 0.12f * BlackKnifeIntroState.noise(t * 0.08f + i * 3.0f, 35);
				float len = 0.25f + 0.65f * hash01(i, 36);
				float cx = Mth.cos(ang) * rad;
				float cz = Mth.sin(ang) * rad;
				float tx = -Mth.sin(ang);
				float tz = Mth.cos(ang);
				float a = life * glitch;
				for (int g = 0; g < 3; g++) {
					float shift = g * 0.10f;
					softBeam(pose, c,
							cx + tx * (shift - len * 0.5f), y, cz + tz * (shift - len * 0.5f),
							cx + tx * (shift + len * 0.5f), y, cz + tz * (shift + len * 0.5f),
							0.012f, 0.012f, 0xFFFFFF, a / (1 + 2 * g));
				}
			}
		}

		// --- fil blanc vertical qui pend du ciel jusqu'a la main du Knight (9,7 s -> 13,4 s, comme dans la video)
		float lineStart = BlackKnifeParameters.INTRO_LINE_START_TICK;
		float lineEnd = BlackKnifeParameters.INTRO_LINE_END_TICK;
		if (t >= lineStart && t < lineEnd) {
			float a = smoother(ramp(t, lineStart, lineStart + 4.0f)) * (1.0f - smoother(ramp(t, lineEnd - 4.0f, lineEnd)));
			if (a > 0.01f) {
				float top = hy + BlackKnifeParameters.INTRO_BLADE_HEIGHT_BLOCKS;
				// le fil descend du ciel jusqu'a la main (6 ticks), puis reste tendu
				float low = Mth.lerp(easeOutCubic(ramp(t, lineStart, lineStart + 8.0f)), top, hy);
				float sway = 0.012f * BlackKnifeIntroState.noise(t * 0.12f, 61);
				beamVertical(pose, c, hx + sway, low, hz, top, 0.0f, 0.20f, 0xFFFFFF, 0.16f * a);
				beamVertical(pose, c, hx + sway, low, hz, top, 0.0f, 0.06f, 0xFFFFFF, 0.55f * a);
				beamVertical(pose, c, hx + sway, low, hz, top, 0.0f, 0.022f, 0xFFFFFF, 0.98f * a);
			}
		}
	}

	/** Braises roses qui montent pendant la phase rouge : chaque braise boucle sur sa propre hauteur, sans a-coup. */
	private static void embers(PoseStack.Pose pose, VertexConsumer c, float t, float groundY) {
		float env = smoother(ramp(t, BlackKnifeIntroState.RED_START + 8.0f, BlackKnifeIntroState.RED_START + 30.0f))
				* (1.0f - smoother(ramp(t, BlackKnifeIntroState.RED_FADE_START, BlackKnifeIntroState.RED_FADE_END)));
		if (env <= 0.01f) {
			return;
		}
		final float height = 14.0f;
		for (int i = 0; i < 64; i++) {
			float speed = 0.045f + 0.05f * hash01(i, 41);
			float ph = fract(hash01(i, 42) + (t - BlackKnifeIntroState.RED_START) * speed / height * 6.0f);
			float ang = Mth.TWO_PI * hash01(i, 43);
			float rad = 1.2f + 11.0f * (float) Math.sqrt(hash01(i, 44));
			float x = Mth.cos(ang) * rad + 0.6f * BlackKnifeIntroState.noise(t * 0.04f + i, 45);
			float z = Mth.sin(ang) * rad + 0.6f * BlackKnifeIntroState.noise(t * 0.04f + i, 46);
			float y = groundY + 0.2f + ph * height;
			float a = Mth.sin(ph * Mth.PI) * 0.85f * env * (0.6f + 0.4f * hash01(i, 47));
			float len = 0.22f + 0.40f * hash01(i, 48);
			softBeam(pose, c, x, y, z, x, y + len, z, 0.025f, 0.025f, lerpColor(0xFF8A90, 0xFFD0D0, hash01(i, 49)), a);
		}
	}

	/**
	 * Petits tirets blancs detaches autour de la grosse sphere (comme dans la video) :
	 * courts et nombreux au debut (2,0 s), plus longs et plus fins en rayons ensuite (2,5 s - 3,0 s).
	 */
	private static void dashes(PoseStack.Pose pose, VertexConsumer c, float t) {
		if (t < SPHERE_START || t >= 70.0f) {
			return;
		}
		float fade = smoother(ramp(t, SPHERE_START, SPHERE_START + 2.5f)) * (1.0f - smoother(ramp(t, 65.0f, 70.0f)));
		float grow = ramp(t, SPHERE_START, 68.0f);
		float r = BlackKnifeIntroState.spline(t, SPHERE_T, SPHERE_R);
		for (int i = 0; i < 28; i++) {
			float[] d = dir(i, 9100);
			float rnd = hash01(i, 51);
			float dist = r * (1.10f + 0.9f * rnd) + (t - SPHERE_START) * 0.012f * (1.0f + hash01(i, 52));
			float len = 0.12f + (0.10f + 0.40f * hash01(i, 53)) * (0.4f + 1.6f * grow);
			// scintillement doux (bruit lisse) : certains tirets s'eteignent un instant, sans clignoter a la cadence des ticks
			float tw = Mth.clamp(0.55f + 0.75f * BlackKnifeIntroState.noise(t * 0.16f + i * 5.7f, 700 + i), 0.0f, 1.0f);
			softBeam(pose, c,
					d[0] * dist, BODY_Y + d[1] * dist, d[2] * dist,
					d[0] * (dist + len), BODY_Y + d[1] * (dist + len), d[2] * (dist + len),
					0.020f, 0.020f, 0xFFFFFF, 0.95f * fade * tw);
		}
	}

	/**
	 * Etincelles balistiques : tout est calcule a partir du temps continu (aucun etat, aucun hasard re-tire).
	 * Chaque etincelle part de (ox, oy, oz) dans une direction fixe, ralentit (ease-out) et retombe un peu.
	 */
	private static void sparks(
			PoseStack.Pose pose, VertexConsumer c, int count, int seed,
			float ox, float oy, float oz, float t, float t0, float dur,
			float minReach, float maxReach, float len, float width, int rgb, float alpha, float gravity
	) {
		for (int i = 0; i < count; i++) {
			float age = (t - t0 - 0.0f) / (dur * (0.55f + 0.45f * hash01(i, seed + 3)));
			if (age <= 0.0f || age >= 1.0f) {
				continue;
			}
			float[] d = dir(i, seed);
			float reach = Mth.lerp(hash01(i, seed + 1), minReach, maxReach);
			float e = easeOutCubic(age);
			float hx = ox + d[0] * reach * e;
			float hy = oy + d[1] * reach * e - gravity * age * age;
			float hz = oz + d[2] * reach * e;
			float l = len * (0.5f + 0.5f * hash01(i, seed + 2)) * (1.0f - 0.6f * age);
			float tx = hx - d[0] * l;
			float ty = hy - d[1] * l;
			float tz = hz - d[2] * l;
			float a = alpha * (1.0f - age) * (1.0f - age) * smooth(ramp(age, 0.0f, 0.04f));
			softBeam(pose, c, tx, ty, tz, hx, hy, hz, 0.0f, width, rgb, a);
		}
	}

	// ================================================================ flashs en billboard

	private static void emitFlares(PoseStack.Pose pose, VertexConsumer c, float t, View v, float hx, float hy, float hz) {
		float hit = BlackKnifeIntroState.HIT_TICK;

		// petit scintillement de charge sur la poitrine du Knight (3,4 s -> 4,5 s), qui grossit jusqu'au coup
		if (t >= 66.0f && t < hit + 1.0f) {
			float k = ramp(t, 66.0f, hit);
			float a = smoother(ramp(t, 66.0f, 74.0f)) * (1.0f - ramp(t, hit - 0.5f, hit + 1.0f));
			float s = 0.35f + 1.8f * k * k + 0.10f * Mth.sin(t * 1.9f);
			billboard(pose, c, 0.0f, BODY_Y + 0.15f, 0.0f, s, 0.0f, v, 0xFFFFFF, 0.55f * a);
		}

		// flash du gros coup : halo + etoile qui explosent puis se dissolvent
		float u = ramp(t, hit, hit + 22.0f);
		if (u > 0.0f && u < 1.0f) {
			float grow = easeOutExpo(ramp(u, 0.0f, 0.45f));
			float fade = (1.0f - smooth(ramp(u, 0.10f, 1.0f)));
			billboard(pose, c, 0.0f, BODY_Y + 0.15f, 0.0f, 1.0f + 9.0f * grow, 0.0f, v, FLASH, 0.95f * fade);
			billboard(pose, c, 0.0f, BODY_Y + 0.15f, 0.0f, 2.0f + 16.0f * grow, 0.0f, v, 0xFFFFFF, 0.80f * fade * fade);
			billboard(pose, c, 0.0f, BODY_Y + 0.15f, 0.0f, 1.5f + 11.0f * grow, 0.7853982f + 0.35f * u, v, PINK, 0.65f * fade);
		}

		// petite lueur de lame quand le fil se tend dans la main (10,0 s)
		float ls = BlackKnifeParameters.INTRO_LINE_START_TICK + 6.0f;
		float lu = ramp(t, ls, ls + 14.0f);
		if (lu > 0.0f && lu < 1.0f) {
			billboard(pose, c, hx, hy, hz, 0.25f + 0.9f * easeOutCubic(lu), 0.0f, v, 0xFFFFFF, 0.70f * (1.0f - lu));
		}
	}

	/** Quad face a la camera, a demi-cote s, tourne de rot (radians). UV complets de la texture. */
	private static void billboard(
			PoseStack.Pose pose, VertexConsumer c, float cx, float cy, float cz,
			float s, float rot, View v, int rgb, float alpha
	) {
		if (alpha <= 0.01f || s <= 0.0f) {
			return;
		}
		float cs = Mth.cos(rot) * s;
		float sn = Mth.sin(rot) * s;
		// axes tournes dans le plan de l'ecran
		float ax = v.rx() * cs + v.ux() * sn, ay = v.ry() * cs + v.uy() * sn, az = v.rz() * cs + v.uz() * sn;
		float bx = -v.rx() * sn + v.ux() * cs, by = -v.ry() * sn + v.uy() * cs, bz = -v.rz() * sn + v.uz() * cs;
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF, a = alphaByte(alpha);
		float[] px = { cx - ax - bx, cx + ax - bx, cx + ax + bx, cx - ax + bx };
		float[] py = { cy - ay - by, cy + ay - by, cy + ay + by, cy - ay + by };
		float[] pz = { cz - az - bz, cz + az - bz, cz + az + bz, cz - az + bz };
		float[] pu = { 0.0f, 1.0f, 1.0f, 0.0f };
		float[] pv = { 1.0f, 1.0f, 0.0f, 0.0f };
		for (int i = 0; i < 4; i++) {
			vtx(pose, c, px[i], py[i], pz[i], r, g, b, a, pu[i], pv[i]);
		}
		for (int i = 3; i >= 0; i--) {
			vtx(pose, c, px[i], py[i], pz[i], r, g, b, a, pu[i], pv[i]);
		}
	}

	// ================================================================ primitives 3D

	/**
	 * Faisceau doux : deux plans croises dont le bord s'estompe (texture gaussienne). w0/w1 = demi-largeur VISIBLE au debut/fin.
	 * Se voit de n'importe quel angle.
	 */
	private static void softBeam(
			PoseStack.Pose pose, VertexConsumer c,
			float x0, float y0, float z0, float x1, float y1, float z1,
			float w0, float w1, int rgb, float alpha
	) {
		if (alpha <= 0.01f) {
			return;
		}
		float dx = x1 - x0;
		float dy = y1 - y0;
		float dz = z1 - z0;
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0e-4f) {
			return;
		}
		dx /= len;
		dy /= len;
		dz /= len;
		float ax = 0.0f, ay = 1.0f, az = 0.0f;
		if (Math.abs(dy) > 0.9f) {
			ax = 1.0f;
			ay = 0.0f;
		}
		float ux = dy * az - dz * ay;
		float uy = dz * ax - dx * az;
		float uz = dx * ay - dy * ax;
		float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
		ux /= ul;
		uy /= ul;
		uz /= ul;
		float vx = dy * uz - dz * uy;
		float vy = dz * ux - dx * uz;
		float vz = dx * uy - dy * ux;
		w0 *= SOFT;
		w1 *= SOFT;

		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		int a = alphaByte(alpha);
		strip(pose, c, r, g, b, a, x0, y0, z0, x1, y1, z1, ux, uy, uz, w0, w1);
		strip(pose, c, r, g, b, a, x0, y0, z0, x1, y1, z1, vx, vy, vz, w0, w1);
	}

	private static void strip(
			PoseStack.Pose pose, VertexConsumer c, int r, int g, int b, int a,
			float x0, float y0, float z0, float x1, float y1, float z1,
			float ux, float uy, float uz, float w0, float w1
	) {
		// ordre : base-gauche (u=0), base-droite (u=1), fin-droite (u=1), fin-gauche (u=0)
		float[] px = { x0 - ux * w0, x0 + ux * w0, x1 + ux * w1, x1 - ux * w1 };
		float[] py = { y0 - uy * w0, y0 + uy * w0, y1 + uy * w1, y1 - uy * w1 };
		float[] pz = { z0 - uz * w0, z0 + uz * w0, z1 + uz * w1, z1 - uz * w1 };
		float[] pu = { 0.0f, 1.0f, 1.0f, 0.0f };
		for (int i = 0; i < 4; i++) {
			vtx(pose, c, px[i], py[i], pz[i], r, g, b, a, pu[i], 0.5f);
		}
		for (int i = 3; i >= 0; i--) {
			vtx(pose, c, px[i], py[i], pz[i], r, g, b, a, pu[i], 0.5f);
		}
	}

	/** Faisceau vertical a 3 couches : appele avec une demi-largeur visible. */
	private static void beamVertical(PoseStack.Pose pose, VertexConsumer c, float x, float yFrom, float z, float yTo, float unused, float halfWidth, int rgb, float alpha) {
		softBeam(pose, c, x, yFrom, z, x, yTo, z, halfWidth, halfWidth, rgb, alpha);
	}

	/**
	 * Sphere a degrade par sommet. Alpha = lerp(centre, bord, (1 - |n.v|)^exp) ou n = normale du sommet et v = direction
	 * vers la camera : exp > 0 donne un halo qui s'allume sur la silhouette. shadeAmt assombrit le bord (volume).
	 */
	private static void shell(
			PoseStack.Pose pose, VertexConsumer c, float cx, float cy, float cz, float radius, Grid g,
			int rgb, float aCenter, float aRim, int rimExp, float shadeAmt, float vx, float vy, float vz
	) {
		if (radius <= 0.0f || (aCenter <= 0.01f && aRim <= 0.01f)) {
			return;
		}
		int cr = (rgb >> 16) & 0xFF, cg = (rgb >> 8) & 0xFF, cb = rgb & 0xFF;
		int[] col = new int[(g.lat + 1) * (g.lon + 1)];
		for (int i = 0; i <= g.lat; i++) {
			for (int j = 0; j <= g.lon; j++) {
				float nx = g.cosP[i] * g.cosT[j];
				float ny = g.sinP[i];
				float nz = g.cosP[i] * g.sinT[j];
				float rim = 1.0f - Math.abs(nx * vx + ny * vy + nz * vz);
				float p = rimExp <= 1 ? rim : (rimExp == 2 ? rim * rim : rim * rim * rim);
				float shade = 1.0f - shadeAmt * p;
				int a = alphaByte(Mth.lerp(p, aCenter, aRim));
				col[i * (g.lon + 1) + j] = (a << 24)
						| (Math.round(cr * shade) << 16) | (Math.round(cg * shade) << 8) | Math.round(cb * shade);
			}
		}
		emitGrid(pose, c, g, cx, cy, cz, radius, col);
	}

	private static void emitGrid(PoseStack.Pose pose, VertexConsumer c, Grid g, float cx, float cy, float cz, float radius, int[] col) {
		int stride = g.lon + 1;
		for (int i = 0; i < g.lat; i++) {
			for (int j = 0; j < g.lon; j++) {
				int i0 = i * stride + j;
				int i1 = i * stride + j + 1;
				int i2 = (i + 1) * stride + j + 1;
				int i3 = (i + 1) * stride + j;
				if ((col[i0] >>> 24) == 0 && (col[i1] >>> 24) == 0 && (col[i2] >>> 24) == 0 && (col[i3] >>> 24) == 0) {
					continue;
				}
				float[] x = new float[4], y = new float[4], z = new float[4];
				int[] idx = { i0, i1, i2, i3 };
				int[] ii = { i, i, i + 1, i + 1 };
				int[] jj = { j, j + 1, j + 1, j };
				for (int k = 0; k < 4; k++) {
					x[k] = cx + radius * g.cosP[ii[k]] * g.cosT[jj[k]];
					y[k] = cy + radius * g.sinP[ii[k]];
					z[k] = cz + radius * g.cosP[ii[k]] * g.sinT[jj[k]];
				}
				for (int k = 0; k < 4; k++) {
					int cc = col[idx[k]];
					vtx(pose, c, x[k], y[k], z[k], (cc >> 16) & 0xFF, (cc >> 8) & 0xFF, cc & 0xFF, cc >>> 24, 0.5f, 0.5f);
				}
				for (int k = 3; k >= 0; k--) {
					int cc = col[idx[k]];
					vtx(pose, c, x[k], y[k], z[k], (cc >> 16) & 0xFF, (cc >> 8) & 0xFF, cc & 0xFF, cc >>> 24, 0.5f, 0.5f);
				}
			}
		}
	}

	/**
	 * Anneau (ou disque si r0 = 0) a plat. Bords doux grace au profil gaussien de la texture (u de 0 a 1 de r0 a r1).
	 * solid = true : disque plein a alpha constant (ombre sous le Knight), u fixe au centre opaque de la texture.
	 */
	private static void ring(PoseStack.Pose pose, VertexConsumer c, float y, float r0, float r1, int segs, int rgb, float alpha, boolean solid) {
		if (alpha <= 0.01f) {
			return;
		}
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		int a = alphaByte(alpha);
		float uIn = solid ? 0.5f : 0.0f;
		float uOut = solid ? 0.5f : 1.0f;
		for (int j = 0; j < segs; j++) {
			float t0 = Mth.TWO_PI * j / segs;
			float t1 = Mth.TWO_PI * (j + 1) / segs;
			float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
			vtx(pose, c, c0 * r0, y, s0 * r0, r, g, b, a, uIn, 0.5f);
			vtx(pose, c, c1 * r0, y, s1 * r0, r, g, b, a, uIn, 0.5f);
			vtx(pose, c, c1 * r1, y, s1 * r1, r, g, b, a, uOut, 0.5f);
			vtx(pose, c, c0 * r1, y, s0 * r1, r, g, b, a, uOut, 0.5f);
			vtx(pose, c, c0 * r1, y, s0 * r1, r, g, b, a, uOut, 0.5f);
			vtx(pose, c, c1 * r1, y, s1 * r1, r, g, b, a, uOut, 0.5f);
			vtx(pose, c, c1 * r0, y, s1 * r0, r, g, b, a, uIn, 0.5f);
			vtx(pose, c, c0 * r0, y, s0 * r0, r, g, b, a, uIn, 0.5f);
		}
	}

	private static void vtx(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, int r, int g, int b, int a, float u, float v) {
		c.addVertex(pose, x, y, z)
				.setColor(r, g, b, a)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULL_BRIGHT)
				.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}

	/** Quadrillage de sphere precalcule (sin/cos) pour ne pas recalculer des centaines de fois par image. */
	private static final class Grid {
		final int lat;
		final int lon;
		final float[] sinP;
		final float[] cosP;
		final float[] sinT;
		final float[] cosT;

		Grid(int lat, int lon) {
			this.lat = lat;
			this.lon = lon;
			this.sinP = new float[lat + 1];
			this.cosP = new float[lat + 1];
			this.sinT = new float[lon + 1];
			this.cosT = new float[lon + 1];
			for (int i = 0; i <= lat; i++) {
				float p = Mth.PI * (-0.5f + i / (float) lat);
				sinP[i] = Mth.sin(p);
				cosP[i] = Mth.cos(p);
			}
			for (int j = 0; j <= lon; j++) {
				float th = Mth.TWO_PI * j / lon;
				sinT[j] = Mth.sin(th);
				cosT[j] = Mth.cos(th);
			}
		}
	}

	// ================================================================ outils

	/** Direction uniforme sur la sphere, fixe pour un (index, seed) : jamais re-tiree d'une image a l'autre. */
	private static float[] dir(int i, int seed) {
		float z = hash01(i, seed) * 2.0f - 1.0f;
		float ang = hash01(i, seed + 101) * Mth.TWO_PI;
		float rr = (float) Math.sqrt(Math.max(0.0f, 1.0f - z * z));
		return new float[] { rr * Mth.cos(ang), z, rr * Mth.sin(ang) };
	}

	/** Hash entier -> [0, 1[ (deterministe). */
	private static float hash01(int i, int seed) {
		int h = i * 374761393 + seed * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h & 0xFFFFFF) / 16777216.0f;
	}

	private static float fract(float x) {
		return x - (float) Math.floor(x);
	}

	private static int alphaByte(float alpha) {
		return Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f);
	}

	private static int lerpColor(int from, int to, float k) {
		float cl = Mth.clamp(k, 0.0f, 1.0f);
		int r = Math.round(Mth.lerp(cl, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
		int g = Math.round(Mth.lerp(cl, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
		int b = Math.round(Mth.lerp(cl, from & 0xFF, to & 0xFF));
		return (r << 16) | (g << 8) | b;
	}

	private static float ramp(float t, float from, float to) {
		return Mth.clamp((t - from) / Math.max(1.0e-4f, to - from), 0.0f, 1.0f);
	}

	private static float smooth(float x) {
		float cl = Mth.clamp(x, 0.0f, 1.0f);
		return cl * cl * (3.0f - 2.0f * cl);
	}

	/** Version a derivee seconde nulle aux bornes : les fondus demarrent et finissent sans aucune cassure visible. */
	private static float smoother(float x) {
		float cl = Mth.clamp(x, 0.0f, 1.0f);
		return cl * cl * cl * (cl * (cl * 6.0f - 15.0f) + 10.0f);
	}

	private static float easeOutCubic(float x) {
		float cl = 1.0f - Mth.clamp(x, 0.0f, 1.0f);
		return 1.0f - cl * cl * cl;
	}

	private static float easeInCubic(float x) {
		float cl = Mth.clamp(x, 0.0f, 1.0f);
		return cl * cl * cl;
	}

	/** Demarrage tres brusque puis longue deceleration : l'onde de choc "claque" puis flotte. */
	private static float easeOutExpo(float x) {
		float cl = Mth.clamp(x, 0.0f, 1.0f);
		return cl >= 1.0f ? 1.0f : 1.0f - (float) Math.pow(2.0, -10.0 * cl);
	}
}
