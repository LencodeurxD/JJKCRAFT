package com.jjkcraft.spell;

import java.util.List;

/**
 * Plan de coupe elliptique du Sanctuaire : décrit une fois par le serveur, lu à l'identique
 * par le serveur (pour retirer les blocs) et par le client (pour dessiner la lame).
 *
 * Paquet : 9 flottants par plan = { dx, dy, dz (relatifs au centre du domaine), yaw, pitch, roll,
 * demi-longueur, demi-hauteur, style }.
 */
public final class DomainCutPlane {
	public static final int FLOATS_PER_PLANE = 9;

	public final double cx, cy, cz;
	/** Axe long de la lame. */
	public final double ux, uy, uz;
	/** Axe court, dans le plan. */
	public final double vx, vy, vz;
	/** Normale du plan. */
	public final double nx, ny, nz;
	public final float halfU;
	public final float halfV;
	public final int style;

	private DomainCutPlane(
		double cx, double cy, double cz,
		double ux, double uy, double uz,
		double vx, double vy, double vz,
		double nx, double ny, double nz,
		float halfU, float halfV, int style
	) {
		this.cx = cx; this.cy = cy; this.cz = cz;
		this.ux = ux; this.uy = uy; this.uz = uz;
		this.vx = vx; this.vy = vy; this.vz = vz;
		this.nx = nx; this.ny = ny; this.nz = nz;
		this.halfU = halfU;
		this.halfV = halfV;
		this.style = style;
	}

	public static DomainCutPlane of(
		double cx, double cy, double cz,
		float yaw, float pitch, float roll,
		float halfU, float halfV, int style
	) {
		double cp = Math.cos(pitch);
		double ux = cp * Math.cos(yaw);
		double uy = Math.sin(pitch);
		double uz = cp * Math.sin(yaw);

		// Axe court : "le haut" du monde ramené perpendiculaire à u, puis tourné autour de u par roll.
		double v0x = -uy * ux;
		double v0y = 1.0 - uy * uy;
		double v0z = -uy * uz;
		double v0len = Math.sqrt(v0x * v0x + v0y * v0y + v0z * v0z);
		if (v0len < 1.0e-6) {
			v0x = 1.0; v0y = 0.0; v0z = 0.0; v0len = 1.0;
		}
		v0x /= v0len; v0y /= v0len; v0z /= v0len;

		// n0 = u x v0
		double n0x = uy * v0z - uz * v0y;
		double n0y = uz * v0x - ux * v0z;
		double n0z = ux * v0y - uy * v0x;

		double cr = Math.cos(roll);
		double sr = Math.sin(roll);
		double vx = v0x * cr + n0x * sr;
		double vy = v0y * cr + n0y * sr;
		double vz = v0z * cr + n0z * sr;

		// n = u x v
		double nx = uy * vz - uz * vy;
		double ny = uz * vx - ux * vz;
		double nz = ux * vy - uy * vx;

		return new DomainCutPlane(cx, cy, cz, ux, uy, uz, vx, vy, vz, nx, ny, nz, halfU, halfV, style);
	}

	/** Relit le plan numéro {@code index} d'un paquet. */
	public static DomainCutPlane decode(List<Float> data, int index, int centerX, int centerY, int centerZ) {
		int o = index * FLOATS_PER_PLANE;
		return of(
			centerX + 0.5 + data.get(o),
			centerY + data.get(o + 1),
			centerZ + 0.5 + data.get(o + 2),
			data.get(o + 3), data.get(o + 4), data.get(o + 5),
			data.get(o + 6), data.get(o + 7),
			Math.round(data.get(o + 8))
		);
	}
}
