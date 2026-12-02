package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.network.DomainWavePayload;
import com.jjkcraft.spell.DomainCutPlane;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Lames des vagues de coupures du Sanctuaire (côté client).
 *
 * Toutes les lames d'une vague apparaissent au même instant : la lame traverse son plan en une image,
 * flash blanc-chaud, puis se résorbe en rouge. Pas d'entité : les plans arrivent dans un seul paquet
 * par vague et sont dessinés en un seul lot de géométrie.
 */
public final class DomainWaveClient {
	private static final Identifier WHITE_TEX = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final int MAX_PLANES = 140;
	private static final float LIFE_SEC = 0.70f;
	private static final long LIFE_NS = (long) (LIFE_SEC * 1.0e9f);
	private static final int BLADE_SEGS = 6;
	private static final int SHEET_SEGS = 12;

	private static final class ActivePlane {
		final DomainCutPlane plane;
		final long spawnNs;

		ActivePlane(DomainCutPlane plane, long spawnNs) {
			this.plane = plane;
			this.spawnNs = spawnNs;
		}
	}

	private static final List<ActivePlane> ACTIVE = new ArrayList<>(MAX_PLANES);

	private DomainWaveClient() {}

	public static void clear() {
		ACTIVE.clear();
	}

	public static void enqueue(DomainWavePayload payload) {
		List<Float> data = payload.planes();
		if (data == null) {
			return;
		}
		int count = data.size() / DomainCutPlane.FLOATS_PER_PLANE;
		long now = System.nanoTime();
		Minecraft mc = Minecraft.getInstance();
		int sparksLeft = 20;
		for (int i = 0; i < count; i++) {
			DomainCutPlane plane = DomainCutPlane.decode(data, i, payload.centerX(), payload.centerY(), payload.centerZ());
			if (ACTIVE.size() >= MAX_PLANES) {
				ACTIVE.remove(0);
			}
			ACTIVE.add(new ActivePlane(plane, now));
			if (sparksLeft > 0) {
				sparksLeft -= spawnSparks(mc, plane);
			}
		}
	}

	/** Étincelles sur les lames proches du joueur (au plus quelques dizaines par vague). */
	private static int spawnSparks(Minecraft mc, DomainCutPlane plane) {
		if (mc.level == null || mc.player == null) {
			return 0;
		}
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();
		double rel = (px - plane.cx) * plane.ux + (py - plane.cy) * plane.uy + (pz - plane.cz) * plane.uz;
		double s = Mth.clamp(rel, -plane.halfU, plane.halfU);
		double nxp = plane.cx + plane.ux * s;
		double nyp = plane.cy + plane.uy * s;
		double nzp = plane.cz + plane.uz * s;
		double dx = nxp - px;
		double dy = nyp - py;
		double dz = nzp - pz;
		if (dx * dx + dy * dy + dz * dz > 40.0 * 40.0) {
			return 0;
		}
		RandomSource rng = mc.level.getRandom();
		int spawned = 0;
		for (int k = 0; k < 3; k++) {
			double ss = Mth.clamp(s + (rng.nextDouble() - 0.5) * 14.0, -plane.halfU, plane.halfU);
			double off = (rng.nextDouble() - 0.5) * 6.0;
			double x = plane.cx + plane.ux * ss + plane.vx * off;
			double y = plane.cy + plane.uy * ss + plane.vy * off;
			double z = plane.cz + plane.uz * ss + plane.vz * off;
			mc.level.addParticle(
				ParticleTypes.ELECTRIC_SPARK,
				x, y, z,
				(rng.nextDouble() - 0.5) * 0.25,
				(rng.nextDouble() - 0.5) * 0.25,
				(rng.nextDouble() - 0.5) * 0.25
			);
			spawned++;
		}
		return spawned;
	}

	/** Soumet toutes les lames vivantes en un seul lot (appelé une fois par image depuis DomainSlicedBlockClient). */
	public static void submit(
		double originX,
		double originY,
		double originZ,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int orderIdx
	) {
		final long now = System.nanoTime();
		ACTIVE.removeIf(ap -> now - ap.spawnNs > LIFE_NS);
		if (ACTIVE.isEmpty()) {
			return;
		}
		final List<ActivePlane> snapshot = new ArrayList<>(ACTIVE);
		collector.order(orderIdx).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(WHITE_TEX),
			(pose, consumer) -> emitAll(pose, consumer, snapshot, originX, originY, originZ, now)
		);
	}

	private static void emitAll(
		PoseStack.Pose pose,
		VertexConsumer c,
		List<ActivePlane> list,
		double ox,
		double oy,
		double oz,
		long nowNs
	) {
		for (int idx = 0; idx < list.size(); idx++) {
			ActivePlane ap = list.get(idx);
			DomainCutPlane p = ap.plane;
			float age = (nowNs - ap.spawnNs) * 1.0e-9f;
			if (age < 0.0f || age > LIFE_SEC) {
				continue;
			}
			// La lame traverse l'arène en ~1 image, puis la queue se résorbe
			float head = Mth.clamp(age / 0.06f, 0.0f, 1.0f);
			float tail = Mth.clamp((age - 0.10f) / 0.45f, 0.0f, 1.0f);
			if (head <= tail + 0.01f) {
				continue;
			}
			float s0 = p.halfU * (2.0f * tail - 1.0f);
			float s1 = p.halfU * (2.0f * head - 1.0f);
			float life = Mth.clamp(age / LIFE_SEC, 0.0f, 1.0f);
			float flash = Mth.clamp(1.0f - age / 0.10f, 0.0f, 1.0f);
			float fade = 1.0f - life * life;
			float cx = (float) (p.cx - ox);
			float cy = (float) (p.cy - oy);
			float cz = (float) (p.cz - oz);

			int gr;
			int gg;
			int gb;
			switch (p.style) {
				case 0 -> { gr = 255; gg = 236; gb = 236; }
				case 3 -> { gr = 255; gg = 118; gb = 28; }
				default -> { gr = 238; gg = 22; gb = 40; }
			}

			// Halo coloré, plus large au moment du flash
			int ga = Math.round(150.0f * fade);
			float glowW = 0.55f + 1.4f * flash;
			ribbon(pose, c, cx, cy, cz, p, s0, s1, true, glowW, gr, gg, gb, ga);
			ribbon(pose, c, cx, cy, cz, p, s0, s1, false, glowW, gr, gg, gb, ga);

			// Coeur blanc très chaud
			int ca = Math.round(255.0f * Math.min(1.0f, fade + flash));
			float coreW = 0.16f + 0.35f * flash;
			ribbon(pose, c, cx, cy, cz, p, s0, s1, true, coreW, 255, 250, 245, ca);
			ribbon(pose, c, cx, cy, cz, p, s0, s1, false, coreW, 255, 250, 245, ca);

			// Feuille de coupe très légère, uniquement juste après la naissance
			if (age < 0.32f) {
				sheet(pose, c, cx, cy, cz, p, Math.round((26.0f + 70.0f * flash) * fade), gr, gg, gb);
			}
		}
	}

	private static float taper(float s, float halfU) {
		float n = (s + halfU) / (2.0f * halfU);
		return Mth.clamp(Mth.sin(n * (float) Math.PI), 0.15f, 1.0f);
	}

	private static void ribbon(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		DomainCutPlane p,
		float s0, float s1,
		boolean inPlane, float halfWidth,
		int r, int g, int b, int a
	) {
		if (a <= 2) {
			return;
		}
		float wx = (float) (inPlane ? p.vx : p.nx);
		float wy = (float) (inPlane ? p.vy : p.ny);
		float wz = (float) (inPlane ? p.vz : p.nz);
		float ux = (float) p.ux;
		float uy = (float) p.uy;
		float uz = (float) p.uz;
		for (int i = 0; i < BLADE_SEGS; i++) {
			float ta = i / (float) BLADE_SEGS;
			float tb = (i + 1) / (float) BLADE_SEGS;
			float sa = Mth.lerp(ta, s0, s1);
			float sb = Mth.lerp(tb, s0, s1);
			float wa = halfWidth * taper(sa, p.halfU);
			float wb = halfWidth * taper(sb, p.halfU);
			float ax = cx + ux * sa;
			float ay = cy + uy * sa;
			float az = cz + uz * sa;
			float bx = cx + ux * sb;
			float by = cy + uy * sb;
			float bz = cz + uz * sb;

			float x0 = ax - wx * wa, y0 = ay - wy * wa, z0 = az - wz * wa;
			float x1 = bx - wx * wb, y1 = by - wy * wb, z1 = bz - wz * wb;
			float x2 = bx + wx * wb, y2 = by + wy * wb, z2 = bz + wz * wb;
			float x3 = ax + wx * wa, y3 = ay + wy * wa, z3 = az + wz * wa;

			addV(pose, c, x0, y0, z0, ta, 1f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x1, y1, z1, tb, 1f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x2, y2, z2, tb, 0f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x3, y3, z3, ta, 0f, 0, 1, 0, r, g, b, a);

			addV(pose, c, x1, y1, z1, tb, 1f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x0, y0, z0, ta, 1f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x3, y3, z3, ta, 0f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x2, y2, z2, tb, 0f, 0, -1, 0, r, g, b, a);
		}
	}

	private static void sheet(
		PoseStack.Pose pose, VertexConsumer c,
		float cx, float cy, float cz,
		DomainCutPlane p,
		int a, int r, int g, int b
	) {
		if (a <= 2) {
			return;
		}
		float ux = (float) p.ux * p.halfU;
		float uy = (float) p.uy * p.halfU;
		float uz = (float) p.uz * p.halfU;
		float vx = (float) p.vx * p.halfV;
		float vy = (float) p.vy * p.halfV;
		float vz = (float) p.vz * p.halfV;
		float step = (float) (Math.PI * 2.0) / SHEET_SEGS;
		for (int j = 0; j < SHEET_SEGS; j++) {
			float a0 = j * step;
			float a1 = (j + 1) * step;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			float x0 = cx + ux * c0 + vx * s0, y0 = cy + uy * c0 + vy * s0, z0 = cz + uz * c0 + vz * s0;
			float x1 = cx + ux * c1 + vx * s1, y1 = cy + uy * c1 + vy * s1, z1 = cz + uz * c1 + vz * s1;

			addV(pose, c, cx, cy, cz, 0.5f, 0.5f, 0, 1, 0, r, g, b, a);
			addV(pose, c, x0, y0, z0, 0f, 0f, 0, 1, 0, r, g, b, 0);
			addV(pose, c, x1, y1, z1, 1f, 0f, 0, 1, 0, r, g, b, 0);
			addV(pose, c, x1, y1, z1, 1f, 0f, 0, 1, 0, r, g, b, 0);

			addV(pose, c, cx, cy, cz, 0.5f, 0.5f, 0, -1, 0, r, g, b, a);
			addV(pose, c, x1, y1, z1, 1f, 0f, 0, -1, 0, r, g, b, 0);
			addV(pose, c, x0, y0, z0, 0f, 0f, 0, -1, 0, r, g, b, 0);
			addV(pose, c, x0, y0, z0, 0f, 0f, 0, -1, 0, r, g, b, 0);
		}
	}

	private static void addV(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z, float u, float v,
		float nx, float ny, float nz, int r, int g, int b, int a
	) {
		c.addVertex(pose, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(FULL_BRIGHT)
			.setNormal(pose, nx, ny, nz);
	}
}
