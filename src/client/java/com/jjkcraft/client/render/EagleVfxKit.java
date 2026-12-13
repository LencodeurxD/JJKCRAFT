package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Boîte à outils de rendu VFX pour le pouvoir Eagle (style Blox Fruits).
 *
 * Principe : tout est fait de couches de géométrie TEXTURÉE (dégradés doux, traînées de vent,
 * anneaux de choc, fumée) rendues en additif ("eyes") pour l'éclat, et en alpha émissif pour
 * la fumée, l'encre noire et les plumes. Plus aucun aplat de couleur unie.
 *
 * Conventions de texture :
 * - STREAK : u = queue (0) -> tête (1), v = travers (centre brillant).
 * - BEAM   : u = symétrique (pointes douces), v = travers.
 * - WIND   : tuile horizontale de filets de vent (u = autour/longueur, v = hauteur/travers).
 * - RING   : u = autour (tuile), v = 0 intérieur -> 1 bord extérieur très lumineux.
 * - GLOW / FLARE / BURST / SPARK : sprites plein cadre.
 * - SMOKE / FEATHER / BEAM_A : alpha "droit" (non additif) pour fumée, plumes, encre.
 */
final class EagleVfxKit {
	static final Identifier GLOW = JjkcraftMod.id("textures/entity/eagle_glow.png");
	static final Identifier FLARE = JjkcraftMod.id("textures/entity/eagle_flare.png");
	static final Identifier STREAK = JjkcraftMod.id("textures/entity/eagle_streak.png");
	static final Identifier BEAM = JjkcraftMod.id("textures/entity/eagle_beam.png");
	static final Identifier BEAM_A = JjkcraftMod.id("textures/entity/eagle_beam_a.png");
	static final Identifier WIND = JjkcraftMod.id("textures/entity/eagle_wind.png");
	static final Identifier RING = JjkcraftMod.id("textures/entity/eagle_ring.png");
	static final Identifier BURST = JjkcraftMod.id("textures/entity/eagle_burst.png");
	static final Identifier SPARK = JjkcraftMod.id("textures/entity/eagle_spark.png");
	static final Identifier SMOKE = JjkcraftMod.id("textures/entity/eagle_smoke.png");
	static final Identifier FEATHER = JjkcraftMod.id("textures/entity/red_feather.png");

	static final int FULL_BRIGHT = 0x00F000F0;
	static final float PI = (float) Math.PI;
	static final float TAU = (float) (Math.PI * 2.0);

	private EagleVfxKit() {
	}

	/** Dessin d'une couche : indépendant du nom exact de l'interface du collecteur. */
	interface Geo {
		void draw(PoseStack.Pose pose, VertexConsumer c);
	}

	/** Couche additive (lumière). */
	static void addLayer(SubmitNodeCollector col, PoseStack ps, int order, Identifier tex, Geo g) {
		col.order(order).submitCustomGeometry(ps, RenderTypes.eyes(tex), (pose, c) -> g.draw(pose, c));
	}

	/** Couche alpha émissive (fumée, encre, plumes). */
	static void alphaLayer(SubmitNodeCollector col, PoseStack ps, int order, Identifier tex, Geo g) {
		col.order(order).submitCustomGeometry(ps, RenderTypes.entityTranslucentEmissive(tex), (pose, c) -> g.draw(pose, c));
	}

	/** Base de la caméra exprimée dans l'espace de l'entité. */
	record Cam(float rx, float ry, float rz, float ux, float uy, float uz, float fx, float fy, float fz) {
		static Cam of(Matrix4f m) {
			return new Cam(m.m00(), m.m01(), m.m02(), m.m10(), m.m11(), m.m12(), m.m20(), m.m21(), m.m22());
		}
	}

	// ------------------------------------------------------------------ maths

	static int ci(float v) {
		int i = Math.round(v);
		return i < 0 ? 0 : Math.min(i, 255);
	}

	static float sstep(float a, float b, float x) {
		float t = Mth.clamp((x - a) / (b - a), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	/** Ease-out cubique. */
	static float eo(float t) {
		float k = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - k * k * k;
	}

	/** Ease-out quintique (explosions très rapides au début). */
	static float eo5(float t) {
		float k = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - k * k * k * k * k;
	}

	/** Hash déterministe -> [0,1). */
	static float rnd(int n) {
		n = (n << 13) ^ n;
		n = n * (n * n * 15731 + 789221) + 1376312589;
		return (n & 0x7fffffff) / (float) 0x7fffffff;
	}

	static float rnd(int n, int salt) {
		return rnd(n * 7919 + salt * 104729 + 17);
	}

	/** Base (a, b) d'un plan horizontal incliné par tiltX puis tiltZ. */
	static float[] tiltBasis(float tiltX, float tiltZ) {
		float cx = Mth.cos(tiltX), sx = Mth.sin(tiltX);
		float cz = Mth.cos(tiltZ), sz = Mth.sin(tiltZ);
		// a = (1,0,0), b = (0,0,1) ; rotation X puis Z
		float[] out = new float[6];
		// a -> X: (1,0,0) ; Z: (cz, sz, 0)
		out[0] = cz;
		out[1] = sz;
		out[2] = 0.0f;
		// b -> X: (0, -sx, cx) ; Z: (sz*sx, -cz*sx, cx)
		out[3] = sz * sx;
		out[4] = -cz * sx;
		out[5] = cx;
		return out;
	}

	// ------------------------------------------------------------------ sommet

	static void v(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float vv,
				  float nx, float ny, float nz, int r, int g, int b, int a) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, vv)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}

	/** Sommet avec intensité k : additif => couleur ET alpha modulés ; alpha-blend => alpha seul. */
	static void vk(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float vv,
				   float nx, float ny, float nz, int r, int g, int b, int a, float k, boolean add) {
		if (add) {
			v(pose, c, x, y, z, u, vv, nx, ny, nz, ci(r * k), ci(g * k), ci(b * k), ci(a * k));
		} else {
			v(pose, c, x, y, z, u, vv, nx, ny, nz, r, g, b, ci(a * k));
		}
	}

	/** Quad double face, un uv/intensité par coin (ordre : p0 p1 p2 p3 en boucle). */
	static void quad(PoseStack.Pose pose, VertexConsumer c,
					 float x0, float y0, float z0, float u0, float v0, float k0,
					 float x1, float y1, float z1, float u1, float v1, float k1,
					 float x2, float y2, float z2, float u2, float v2, float k2,
					 float x3, float y3, float z3, float u3, float v3, float k3,
					 float nx, float ny, float nz, int r, int g, int b, int a, boolean add) {
		vk(pose, c, x0, y0, z0, u0, v0, nx, ny, nz, r, g, b, a, k0, add);
		vk(pose, c, x1, y1, z1, u1, v1, nx, ny, nz, r, g, b, a, k1, add);
		vk(pose, c, x2, y2, z2, u2, v2, nx, ny, nz, r, g, b, a, k2, add);
		vk(pose, c, x3, y3, z3, u3, v3, nx, ny, nz, r, g, b, a, k3, add);

		vk(pose, c, x3, y3, z3, u3, v3, -nx, -ny, -nz, r, g, b, a, k3, add);
		vk(pose, c, x2, y2, z2, u2, v2, -nx, -ny, -nz, r, g, b, a, k2, add);
		vk(pose, c, x1, y1, z1, u1, v1, -nx, -ny, -nz, r, g, b, a, k1, add);
		vk(pose, c, x0, y0, z0, u0, v0, -nx, -ny, -nz, r, g, b, a, k0, add);
	}

	// ------------------------------------------------------------------ sprites

	/** Sprite face caméra, texture complète, rotation autour de l'axe de vue. */
	static void bb(PoseStack.Pose pose, VertexConsumer c, Cam cam, float cx, float cy, float cz,
				   float hw, float hh, float rot, int r, int g, int b, int a, float k, boolean add) {
		bbUv(pose, c, cam, cx, cy, cz, hw, hh, rot, 0.0f, 0.0f, 1.0f, 1.0f, r, g, b, a, k, add);
	}

	static void bbUv(PoseStack.Pose pose, VertexConsumer c, Cam cam, float cx, float cy, float cz,
					 float hw, float hh, float rot, float u0, float v0, float u1, float v1,
					 int r, int g, int b, int a, float k, boolean add) {
		float cs = Mth.cos(rot), sn = Mth.sin(rot);
		float rx = (cam.rx() * cs + cam.ux() * sn) * hw;
		float ry = (cam.ry() * cs + cam.uy() * sn) * hw;
		float rz = (cam.rz() * cs + cam.uz() * sn) * hw;
		float ux = (-cam.rx() * sn + cam.ux() * cs) * hh;
		float uy = (-cam.ry() * sn + cam.uy() * cs) * hh;
		float uz = (-cam.rz() * sn + cam.uz() * cs) * hh;
		quad(pose, c,
			cx - rx - ux, cy - ry - uy, cz - rz - uz, u0, v1, k,
			cx + rx - ux, cy + ry - uy, cz + rz - uz, u1, v1, k,
			cx + rx + ux, cy + ry + uy, cz + rz + uz, u1, v0, k,
			cx - rx + ux, cy - ry + uy, cz - rz + uz, u0, v0, k,
			cam.fx(), cam.fy(), cam.fz(), r, g, b, a, add);
	}

	/** Quad horizontal (disque de lumière / fissures au sol). */
	static void flat(PoseStack.Pose pose, VertexConsumer c, float cx, float y, float cz, float half, float rot,
					 int r, int g, int b, int a, float k, boolean add) {
		float cs = Mth.cos(rot) * half, sn = Mth.sin(rot) * half;
		quad(pose, c,
			cx - cs + sn, y, cz - sn - cs, 0.0f, 1.0f, k,
			cx + cs + sn, y, cz + sn - cs, 1.0f, 1.0f, k,
			cx + cs - sn, y, cz + sn + cs, 1.0f, 0.0f, k,
			cx - cs - sn, y, cz - sn + cs, 0.0f, 0.0f, k,
			0.0f, 1.0f, 0.0f, r, g, b, a, add);
	}

	// ------------------------------------------------------------------ ruban

	/**
	 * Ruban texturé face caméra le long d'une polyligne. kk = intensité par point,
	 * hw = demi-largeur par point. u court de u0 à u1 de la queue vers la tête.
	 */
	static void ribbon(PoseStack.Pose pose, VertexConsumer c, Cam cam,
					   float[] px, float[] py, float[] pz, float[] hw, float[] kk, int n,
					   float u0, float u1, int r, int g, int b, int a, boolean add) {
		if (n < 2) {
			return;
		}
		float[] lx = new float[n], ly = new float[n], lz = new float[n];
		float[] rx = new float[n], ry = new float[n], rz = new float[n];
		for (int i = 0; i < n; i++) {
			int p = Math.max(0, i - 1);
			int q = Math.min(n - 1, i + 1);
			float tx = px[q] - px[p], ty = py[q] - py[p], tz = pz[q] - pz[p];
			float sx = ty * cam.fz() - tz * cam.fy();
			float sy = tz * cam.fx() - tx * cam.fz();
			float sz = tx * cam.fy() - ty * cam.fx();
			float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
			if (len < 1.0e-5f) {
				sx = cam.rx();
				sy = cam.ry();
				sz = cam.rz();
			} else {
				sx /= len;
				sy /= len;
				sz /= len;
			}
			lx[i] = px[i] - sx * hw[i];
			ly[i] = py[i] - sy * hw[i];
			lz[i] = pz[i] - sz * hw[i];
			rx[i] = px[i] + sx * hw[i];
			ry[i] = py[i] + sy * hw[i];
			rz[i] = pz[i] + sz * hw[i];
		}
		for (int i = 0; i < n - 1; i++) {
			float ua = Mth.lerp(i / (float) (n - 1), u0, u1);
			float ub = Mth.lerp((i + 1) / (float) (n - 1), u0, u1);
			quad(pose, c,
				lx[i], ly[i], lz[i], ua, 1.0f, kk[i],
				lx[i + 1], ly[i + 1], lz[i + 1], ub, 1.0f, kk[i + 1],
				rx[i + 1], ry[i + 1], rz[i + 1], ub, 0.0f, kk[i + 1],
				rx[i], ry[i], rz[i], ua, 0.0f, kk[i],
				cam.fx(), cam.fy(), cam.fz(), r, g, b, a, add);
		}
	}

	/** Trait droit entre deux points (lignes de vitesse, étincelles étirées, rayons). */
	static void line(PoseStack.Pose pose, VertexConsumer c, Cam cam,
					 float x0, float y0, float z0, float x1, float y1, float z1,
					 float hwTail, float hwHead, float kTail, float kHead,
					 int r, int g, int b, int a, boolean add) {
		float[] px = {x0, x1}, py = {y0, y1}, pz = {z0, z1};
		float[] hw = {hwTail, hwHead};
		float[] kk = {kTail, kHead};
		ribbon(pose, c, cam, px, py, pz, hw, kk, 2, 0.0f, 1.0f, r, g, b, a, add);
	}

	/** Trait posé à plat (fissures / rayons au sol), largeur dans le plan XZ. */
	static void groundStreak(PoseStack.Pose pose, VertexConsumer c, float y,
							 float x0, float z0, float x1, float z1, float hwTail, float hwHead,
							 float kTail, float kHead, int r, int g, int b, int a, boolean add) {
		float dx = x1 - x0, dz = z1 - z0;
		float len = (float) Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0e-4f) {
			return;
		}
		float sx = -dz / len, sz = dx / len;
		quad(pose, c,
			x0 - sx * hwTail, y, z0 - sz * hwTail, 0.0f, 1.0f, kTail,
			x1 - sx * hwHead, y, z1 - sz * hwHead, 1.0f, 1.0f, kHead,
			x1 + sx * hwHead, y, z1 + sz * hwHead, 1.0f, 0.0f, kHead,
			x0 + sx * hwTail, y, z0 + sz * hwTail, 0.0f, 0.0f, kTail,
			0.0f, 1.0f, 0.0f, r, g, b, a, add);
	}

	// ------------------------------------------------------------------ arcs & anneaux

	/**
	 * Croissant (arc effilé aux deux bouts) dans le plan (a, b) centré en o.
	 * taperPow <= 0 : largeur constante (cercle complet).
	 */
	static void arc(PoseStack.Pose pose, VertexConsumer c,
					float ox, float oy, float oz,
					float ax, float ay, float az, float bx, float by, float bz,
					float radius, float halfW, float start, float span, int segs, float taperPow,
					float u0, float u1, int r, int g, int b, int a, float k, boolean add) {
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
		float pix = 0, piy = 0, piz = 0, pox = 0, poy = 0, poz = 0;
		for (int s = 0; s <= segs; s++) {
			float t = s / (float) segs;
			float ang = start + t * span;
			float ca = Mth.cos(ang), sa = Mth.sin(ang);
			float dx = ax * ca + bx * sa, dy = ay * ca + by * sa, dz = az * ca + bz * sa;
			float w = taperPow <= 0.0f ? halfW : halfW * (float) Math.pow(Math.max(0.0f, Mth.sin(t * PI)), taperPow);
			float rin = Math.max(0.02f, radius - w), rout = radius + w;
			float ix = ox + dx * rin, iy = oy + dy * rin, iz = oz + dz * rin;
			float xx = ox + dx * rout, xy = oy + dy * rout, xz = oz + dz * rout;
			float u = Mth.lerp(t, u0, u1);
			if (s > 0) {
				float up = Mth.lerp((s - 1) / (float) segs, u0, u1);
				quad(pose, c,
					pix, piy, piz, up, 0.0f, k,
					ix, iy, iz, u, 0.0f, k,
					xx, xy, xz, u, 1.0f, k,
					pox, poy, poz, up, 1.0f, k,
					nx, ny, nz, r, g, b, a, add);
			}
			pix = ix;
			piy = iy;
			piz = iz;
			pox = xx;
			poy = xy;
			poz = xz;
		}
	}

	/** Anneau texturé (texture RING) : v 0 = bord intérieur, 1 = bord extérieur lumineux. */
	static void ring(PoseStack.Pose pose, VertexConsumer c,
					 float ox, float oy, float oz,
					 float ax, float ay, float az, float bx, float by, float bz,
					 float rIn, float rOut, float rot, int segs, float uRep, float uScroll,
					 int r, int g, int b, int a, float k, boolean add) {
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
		for (int s = 0; s < segs; s++) {
			float t0 = s / (float) segs, t1 = (s + 1) / (float) segs;
			float a0 = rot + t0 * TAU, a1 = rot + t1 * TAU;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			float d0x = ax * c0 + bx * s0, d0y = ay * c0 + by * s0, d0z = az * c0 + bz * s0;
			float d1x = ax * c1 + bx * s1, d1y = ay * c1 + by * s1, d1z = az * c1 + bz * s1;
			float u0 = t0 * uRep + uScroll, u1 = t1 * uRep + uScroll;
			quad(pose, c,
				ox + d0x * rIn, oy + d0y * rIn, oz + d0z * rIn, u0, 0.0f, k,
				ox + d1x * rIn, oy + d1y * rIn, oz + d1z * rIn, u1, 0.0f, k,
				ox + d1x * rOut, oy + d1y * rOut, oz + d1z * rOut, u1, 1.0f, k,
				ox + d0x * rOut, oy + d0y * rOut, oz + d0z * rOut, u0, 1.0f, k,
				nx, ny, nz, r, g, b, a, add);
		}
	}

	/** Anneau horizontal. */
	static void ringFlat(PoseStack.Pose pose, VertexConsumer c, float cx, float y, float cz,
						 float rIn, float rOut, float rot, int segs, float uRep, float uScroll,
						 int r, int g, int b, int a, float k, boolean add) {
		ring(pose, c, cx, y, cz, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, rIn, rOut, rot, segs, uRep, uScroll, r, g, b, a, k, add);
	}

	// ------------------------------------------------------------------ surfaces de révolution

	/**
	 * Surface de révolution (tornade, dôme, cône). Lignes (rad[i], ys[i]) avec intensité kk[i].
	 * alongZ : l'axe est Z (cône de Mach) au lieu de Y.
	 */
	static void lathe(PoseStack.Pose pose, VertexConsumer c, float[] rad, float[] ys, float[] kk, int rows, int segs,
					  float uRep, float uScroll, float rot, int r, int g, int b, int a, boolean add, boolean alongZ) {
		for (int i = 0; i < rows - 1; i++) {
			float v0 = i / (float) (rows - 1), v1 = (i + 1) / (float) (rows - 1);
			for (int s = 0; s < segs; s++) {
				float t0 = s / (float) segs, t1 = (s + 1) / (float) segs;
				float a0 = rot + t0 * TAU, a1 = rot + t1 * TAU;
				float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
				float u0 = t0 * uRep + uScroll, u1 = t1 * uRep + uScroll;
				if (alongZ) {
					quad(pose, c,
						c0 * rad[i], s0 * rad[i], ys[i], u0, v0, kk[i],
						c1 * rad[i], s1 * rad[i], ys[i], u1, v0, kk[i],
						c1 * rad[i + 1], s1 * rad[i + 1], ys[i + 1], u1, v1, kk[i + 1],
						c0 * rad[i + 1], s0 * rad[i + 1], ys[i + 1], u0, v1, kk[i + 1],
						c0, s0, 0.0f, r, g, b, a, add);
				} else {
					quad(pose, c,
						c0 * rad[i], ys[i], s0 * rad[i], u0, v0, kk[i],
						c1 * rad[i], ys[i], s1 * rad[i], u1, v0, kk[i],
						c1 * rad[i + 1], ys[i + 1], s1 * rad[i + 1], u1, v1, kk[i + 1],
						c0 * rad[i + 1], ys[i + 1], s0 * rad[i + 1], u0, v1, kk[i + 1],
						c0, 0.0f, s0, r, g, b, a, add);
				}
			}
		}
	}

	/** Tube de vent évasé : rayon rBase -> rTop sur la hauteur h, fondu en bas et en haut. */
	static void windTube(PoseStack.Pose pose, VertexConsumer c, float y0, float h, float rBase, float rTop,
						 float uRep, float uScroll, float rot, float fadeIn, float fadeOut, float k,
						 int r, int g, int b, int a) {
		int rows = 7;
		float[] rad = new float[rows], ys = new float[rows], kk = new float[rows];
		for (int i = 0; i < rows; i++) {
			float t = i / (float) (rows - 1);
			rad[i] = Mth.lerp(t, rBase, rTop);
			ys[i] = y0 + h * t;
			kk[i] = k * sstep(0.0f, fadeIn, t) * (1.0f - sstep(1.0f - fadeOut, 1.0f, t));
		}
		lathe(pose, c, rad, ys, kk, rows, 22, uRep, uScroll, rot, r, g, b, a, true, false);
	}

	/** Dôme de vent hémisphérique. */
	static void windDome(PoseStack.Pose pose, VertexConsumer c, float baseY, float radius, float height,
						 float uRep, float uScroll, float rot, float k, int r, int g, int b, int a) {
		int rows = 7;
		float[] rad = new float[rows], ys = new float[rows], kk = new float[rows];
		for (int i = 0; i < rows; i++) {
			float phi = (i / (float) (rows - 1)) * (PI * 0.5f);
			rad[i] = Mth.cos(phi) * radius;
			ys[i] = baseY + Mth.sin(phi) * height;
			float t = i / (float) (rows - 1);
			kk[i] = k * (0.35f + 0.65f * (1.0f - t)) * (1.0f - sstep(0.80f, 1.0f, t));
		}
		lathe(pose, c, rad, ys, kk, rows, 26, uRep, uScroll, rot, r, g, b, a, true, false);
	}

	// ------------------------------------------------------------------ plumes & débris

	/** Plume orientée (base en c, pointe vers d), face caméra autour de son axe. */
	static void feather(PoseStack.Pose pose, VertexConsumer c, Cam cam, float cx, float cy, float cz,
						float dx, float dy, float dz, float len, float hw, int r, int g, int b, int a) {
		float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dl < 1.0e-5f) {
			return;
		}
		dx /= dl;
		dy /= dl;
		dz /= dl;
		float sx = dy * cam.fz() - dz * cam.fy();
		float sy = dz * cam.fx() - dx * cam.fz();
		float sz = dx * cam.fy() - dy * cam.fx();
		float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (sl < 1.0e-5f) {
			sx = cam.rx();
			sy = cam.ry();
			sz = cam.rz();
		} else {
			sx /= sl;
			sy /= sl;
			sz /= sl;
		}
		float tx = cx + dx * len, ty = cy + dy * len, tz = cz + dz * len;
		quad(pose, c,
			cx - sx * hw, cy - sy * hw, cz - sz * hw, 0.0f, 1.0f, 1.0f,
			cx + sx * hw, cy + sy * hw, cz + sz * hw, 1.0f, 1.0f, 1.0f,
			tx + sx * hw, ty + sy * hw, tz + sz * hw, 1.0f, 0.0f, 1.0f,
			tx - sx * hw, ty - sy * hw, tz - sz * hw, 0.0f, 0.0f, 1.0f,
			cam.fx(), cam.fy(), cam.fz(), r, g, b, a, false);
	}

	/** Cube de débris en rotation (texture : pixel central opaque de GLOW => couleur unie ombrée). */
	static void debris(PoseStack.Pose pose, VertexConsumer c, float cx, float cy, float cz, float h, float rot,
					   int r, int g, int b, int a) {
		float cos = Mth.cos(rot), sin = Mth.sin(rot);
		float x0 = -h * cos + h * sin, z0 = -h * sin - h * cos;
		float x1 = h * cos + h * sin, z1 = h * sin - h * cos;
		float x2 = h * cos - h * sin, z2 = h * sin + h * cos;
		float x3 = -h * cos - h * sin, z3 = -h * sin + h * cos;
		int dr = Math.round(r * 0.62f), dg = Math.round(g * 0.62f), db = Math.round(b * 0.62f);
		quad(pose, c,
			cx + x0, cy + h, cz + z0, 0.5f, 0.5f, 1.0f, cx + x1, cy + h, cz + z1, 0.5f, 0.5f, 1.0f,
			cx + x2, cy + h, cz + z2, 0.5f, 0.5f, 1.0f, cx + x3, cy + h, cz + z3, 0.5f, 0.5f, 1.0f,
			0.0f, 1.0f, 0.0f, r, g, b, a, false);
		debrisWall(pose, c, cx + x0, cz + z0, cx + x1, cz + z1, cy - h, cy + h, dr, dg, db, a);
		debrisWall(pose, c, cx + x1, cz + z1, cx + x2, cz + z2, cy - h, cy + h, r, g, b, a);
		debrisWall(pose, c, cx + x2, cz + z2, cx + x3, cz + z3, cy - h, cy + h, dr, dg, db, a);
		debrisWall(pose, c, cx + x3, cz + z3, cx + x0, cz + z0, cy - h, cy + h, r, g, b, a);
	}

	private static void debrisWall(PoseStack.Pose pose, VertexConsumer c, float ax, float az, float bx, float bz,
								   float yBot, float yTop, int r, int g, int b, int a) {
		quad(pose, c,
			ax, yBot, az, 0.5f, 0.5f, 1.0f, bx, yBot, bz, 0.5f, 0.5f, 1.0f,
			bx, yTop, bz, 0.5f, 0.5f, 1.0f, ax, yTop, az, 0.5f, 0.5f, 1.0f,
			0.0f, 0.0f, 1.0f, r, g, b, a, false);
	}
}
