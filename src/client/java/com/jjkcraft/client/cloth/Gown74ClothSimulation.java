package com.jjkcraft.client.cloth;

import net.minecraft.util.Mth;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simulation Verlet temps reel de la mega-robe et des rubans du personnage "74".
 * Coordonnees dans l'espace local du PlayerModel (+Y vers le bas, taille a y=0.75, sol a y=1.48, dos a +Z).
 * Vent constant du Nord vers le Sud (+Z monde) a 38%.
 */
public final class Gown74ClothSimulation {
	public static final float WIND_STRENGTH_RATIO = 0.38f;
	private static final float WIND_SCALE = WIND_STRENGTH_RATIO * 2.4f; // 0.912f
	private static final float WAIST_Y = 0.74f;
	private static final float FLOOR_Y = 1.48f;
	private static final long STALE_NANOS = 12_000_000_000L;

	private static final Map<Integer, EntityDressInstance> INSTANCES = new ConcurrentHashMap<>();

	private Gown74ClothSimulation() {}

	public static EntityDressInstance stepAndGet(
		int entityId,
		float bodyYawDeg,
		float ageTicks,
		float moveSpeed
	) {
		long now = System.nanoTime();
		EntityDressInstance instance = INSTANCES.computeIfAbsent(entityId, ignored -> new EntityDressInstance(now));
		instance.step(now, bodyYawDeg, ageTicks, moveSpeed);

		if (INSTANCES.size() > 32) {
			pruneStale(now);
		}
		return instance;
	}

	public static void forget(int entityId) {
		INSTANCES.remove(entityId);
	}

	public static void clearAll() {
		INSTANCES.clear();
	}

	private static void pruneStale(long now) {
		Iterator<Map.Entry<Integer, EntityDressInstance>> it = INSTANCES.entrySet().iterator();
		while (it.hasNext()) {
			if (now - it.next().getValue().lastAccessNanos > STALE_NANOS) {
				it.remove();
			}
		}
	}

	public static final class ClothMesh {
		public final int cols;
		public final int rows;
		public final float[] pos;
		public final float[] prev;
		public final float[] normals;
		public final boolean[] pinned;
		public final float damping;
		public final float gravity;
		public final float windFactor;
		public final float liftFactor;
		public final float bendFactor;

		private final float[] restH;
		private final float[] restV;
		private final float[] restD1;
		private final float[] restD2;
		private final float[] restBendH;
		private final float[] restBendV;

		public ClothMesh(
			int cols,
			int rows,
			float damping,
			float gravity,
			float windFactor,
			float liftFactor,
			float bendFactor
		) {
			this.cols = cols;
			this.rows = rows;
			this.damping = damping;
			this.gravity = gravity;
			this.windFactor = windFactor;
			this.liftFactor = liftFactor;
			this.bendFactor = bendFactor;

			int count = cols * rows;
			this.pos = new float[count * 3];
			this.prev = new float[count * 3];
			this.normals = new float[count * 3];
			this.pinned = new boolean[count];

			this.restH = new float[Math.max(0, (cols - 1) * rows)];
			this.restV = new float[Math.max(0, cols * (rows - 1))];
			this.restD1 = new float[Math.max(0, (cols - 1) * (rows - 1))];
			this.restD2 = new float[Math.max(0, (cols - 1) * (rows - 1))];
			this.restBendH = new float[Math.max(0, Math.max(0, cols - 2) * rows)];
			this.restBendV = new float[Math.max(0, cols * Math.max(0, rows - 2))];
		}

		public void captureRestLengths() {
			int k = 0;
			for (int r = 0; r < rows; r++) {
				for (int c = 0; c < cols - 1; c++) {
					restH[k++] = dist(r * cols + c, r * cols + c + 1);
				}
			}
			k = 0;
			for (int r = 0; r < rows - 1; r++) {
				for (int c = 0; c < cols; c++) {
					restV[k++] = dist(r * cols + c, (r + 1) * cols + c);
				}
			}
			k = 0;
			for (int r = 0; r < rows - 1; r++) {
				for (int c = 0; c < cols - 1; c++) {
					restD1[k] = dist(r * cols + c, (r + 1) * cols + c + 1);
					restD2[k] = dist(r * cols + c + 1, (r + 1) * cols + c);
					k++;
				}
			}
			if (cols > 2) {
				k = 0;
				for (int r = 0; r < rows; r++) {
					for (int c = 0; c < cols - 2; c++) {
						restBendH[k++] = dist(r * cols + c, r * cols + c + 2);
					}
				}
			}
			if (rows > 2) {
				k = 0;
				for (int r = 0; r < rows - 2; r++) {
					for (int c = 0; c < cols; c++) {
						restBendV[k++] = dist(r * cols + c, (r + 2) * cols + c);
					}
				}
			}
		}

		public void setPoint(int r, int c, float x, float y, float z, boolean isPinned) {
			int idx = r * cols + c;
			int p = idx * 3;
			pos[p] = x;
			pos[p + 1] = y;
			pos[p + 2] = z;
			prev[p] = x;
			prev[p + 1] = y;
			prev[p + 2] = z;
			pinned[idx] = isPinned;
		}

		public void pinPoint(int r, int c, float x, float y, float z) {
			int idx = r * cols + c;
			int p = idx * 3;
			pos[p] = x;
			pos[p + 1] = y;
			pos[p + 2] = z;
			prev[p] = x;
			prev[p + 1] = y;
			prev[p + 2] = z;
			pinned[idx] = true;
		}

		private float dist(int a, int b) {
			int ia = a * 3;
			int ib = b * 3;
			float dx = pos[ib] - pos[ia];
			float dy = pos[ib + 1] - pos[ia + 1];
			float dz = pos[ib + 2] - pos[ia + 2];
			return Mth.sqrt(dx * dx + dy * dy + dz * dz);
		}

		public void step(float dt, float windLx, float windLz, float timeSec, float phaseOffset, boolean collideLegs) {
			float dtSq = dt * dt;
			float denomR = Math.max(1.0f, rows - 1.0f);
			float denomC = Math.max(1.0f, cols - 1.0f);

			// Perpendiculaire horizontale au vent pour le flottement lateral doux
			float perpX = -windLz;
			float perpZ = windLx;

			for (int r = 0; r < rows; r++) {
				float rowT = r / denomR;
				for (int c = 0; c < cols; c++) {
					int idx = r * cols + c;
					if (pinned[idx]) {
						continue;
					}
					float colT = c / denomC;
					int p = idx * 3;

					float x = pos[p];
					float y = pos[p + 1];
					float z = pos[p + 2];

					float vx = (x - prev[p]) * damping;
					float vy = (y - prev[p + 1]) * damping;
					float vz = (z - prev[p + 2]) * damping;

					prev[p] = x;
					prev[p + 1] = y;
					prev[p + 2] = z;

					float wave1 = Mth.sin(timeSec * 2.4f - rowT * 3.8f + colT * 2.5f + phaseOffset);
					float wave2 = Mth.cos(timeSec * 3.9f - rowT * 5.1f - colT * 3.2f + phaseOffset * 1.4f);
					float gust = 1.0f + 0.16f * wave1 + 0.08f * wave2;

					float windAccel = WIND_SCALE * windFactor * (0.45f + 0.85f * rowT) * gust;
					float flutter = WIND_SCALE * windFactor * 0.19f * (0.3f + rowT) * wave2;

					float ax = windLx * windAccel + perpX * flutter;
					// +Y = vers le bas en espace PlayerModel ; la portance du vent souleve donc (-Y)
					float lift = WIND_SCALE * liftFactor * (0.35f + 0.85f * rowT) * (0.85f + 0.25f * wave1);
					float ay = gravity - lift;
					float az = windLz * windAccel + perpZ * flutter;

					float nx = x + vx + ax * dtSq;
					float ny = y + vy + ay * dtSq;
					float nz = z + vz + az * dtSq;

					if (ny > FLOOR_Y) {
						ny = FLOOR_Y;
						nx = x + (nx - x) * 0.72f;
						nz = z + (nz - z) * 0.72f;
					}

					pos[p] = nx;
					pos[p + 1] = ny;
					pos[p + 2] = nz;
				}
			}

			for (int iter = 0; iter < 3; iter++) {
				int k = 0;
				for (int r = 0; r < rows; r++) {
					for (int c = 0; c < cols - 1; c++) {
						solveLink(r * cols + c, r * cols + c + 1, restH[k++], 1.0f);
					}
				}
				k = 0;
				for (int r = 0; r < rows - 1; r++) {
					for (int c = 0; c < cols; c++) {
						solveLink(r * cols + c, (r + 1) * cols + c, restV[k++], 1.0f);
					}
				}
				k = 0;
				for (int r = 0; r < rows - 1; r++) {
					for (int c = 0; c < cols - 1; c++) {
						solveLink(r * cols + c, (r + 1) * cols + c + 1, restD1[k], 0.65f);
						solveLink(r * cols + c + 1, (r + 1) * cols + c, restD2[k], 0.65f);
						k++;
					}
				}
				if (bendFactor > 0.0f) {
					if (cols > 2) {
						k = 0;
						for (int r = 0; r < rows; r++) {
							for (int c = 0; c < cols - 2; c++) {
								solveLink(r * cols + c, r * cols + c + 2, restBendH[k++], bendFactor);
							}
						}
					}
					if (rows > 2) {
						k = 0;
						for (int r = 0; r < rows - 2; r++) {
							for (int c = 0; c < cols; c++) {
								solveLink(r * cols + c, (r + 2) * cols + c, restBendV[k++], bendFactor);
							}
						}
					}
				}
				if (collideLegs) {
					enforceLegCapsule();
				}
				enforceFloor();
			}
		}

		private void solveLink(int a, int b, float rest, float stiffness) {
			boolean pa = pinned[a];
			boolean pb = pinned[b];
			if (pa && pb) {
				return;
			}
			int ia = a * 3;
			int ib = b * 3;
			float dx = pos[ib] - pos[ia];
			float dy = pos[ib + 1] - pos[ia + 1];
			float dz = pos[ib + 2] - pos[ia + 2];
			float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
			if (d < 1.0e-5f) {
				return;
			}
			float diff = ((d - rest) / d) * stiffness;
			if (!pa && !pb) {
				float hx = dx * diff * 0.5f;
				float hy = dy * diff * 0.5f;
				float hz = dz * diff * 0.5f;
				pos[ia] += hx;
				pos[ia + 1] += hy;
				pos[ia + 2] += hz;
				pos[ib] -= hx;
				pos[ib + 1] -= hy;
				pos[ib + 2] -= hz;
			} else if (pa) {
				pos[ib] -= dx * diff;
				pos[ib + 1] -= dy * diff;
				pos[ib + 2] -= dz * diff;
			} else {
				pos[ia] += dx * diff;
				pos[ia + 1] += dy * diff;
				pos[ia + 2] += dz * diff;
			}
		}

		private void enforceLegCapsule() {
			final float rx = 0.34f;
			final float rz = 0.23f;
			int count = cols * rows;
			for (int i = 0; i < count; i++) {
				if (pinned[i]) {
					continue;
				}
				int p = i * 3;
				float y = pos[p + 1];
				if (y < 0.72f || y > 1.54f) {
					continue;
				}
				float x = pos[p];
				float z = pos[p + 2];
				float nx = x / rx;
				float nz = z / rz;
				float m2 = nx * nx + nz * nz;
				if (m2 < 1.0f && m2 > 1.0e-5f) {
					float inv = 1.0f / Mth.sqrt(m2);
					pos[p] = nx * inv * rx;
					pos[p + 2] = nz * inv * rz;
				}
			}
		}

		private void enforceFloor() {
			int count = cols * rows;
			for (int i = 0; i < count; i++) {
				if (!pinned[i] && pos[i * 3 + 1] > FLOOR_Y) {
					pos[i * 3 + 1] = FLOOR_Y;
				}
			}
		}

		public void computeNormals() {
			java.util.Arrays.fill(normals, 0.0f);
			for (int r = 0; r < rows - 1; r++) {
				for (int c = 0; c < cols - 1; c++) {
					int i00 = (r * cols + c) * 3;
					int i10 = (r * cols + c + 1) * 3;
					int i01 = ((r + 1) * cols + c) * 3;
					int i11 = ((r + 1) * cols + c + 1) * 3;

					float ux = pos[i10] - pos[i00];
					float uy = pos[i10 + 1] - pos[i00 + 1];
					float uz = pos[i10 + 2] - pos[i00 + 2];

					float vx = pos[i01] - pos[i00];
					float vy = pos[i01 + 1] - pos[i00 + 1];
					float vz = pos[i01 + 2] - pos[i00 + 2];

					float fnx = uy * vz - uz * vy;
					float fny = uz * vx - ux * vz;
					float fnz = ux * vy - uy * vx;

					addNormal(i00, fnx, fny, fnz);
					addNormal(i10, fnx, fny, fnz);
					addNormal(i01, fnx, fny, fnz);
					addNormal(i11, fnx, fny, fnz);
				}
			}
			int count = cols * rows;
			for (int i = 0; i < count; i++) {
				int p = i * 3;
				float nx = normals[p];
				float ny = normals[p + 1];
				float nz = normals[p + 2];
				float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
				if (len > 1.0e-5f) {
					normals[p] = nx / len;
					normals[p + 1] = ny / len;
					normals[p + 2] = nz / len;
				} else {
					normals[p] = 0.0f;
					normals[p + 1] = -0.35f;
					normals[p + 2] = 0.93f;
				}
			}
		}

		private void addNormal(int p, float nx, float ny, float nz) {
			normals[p] += nx;
			normals[p + 1] += ny;
			normals[p + 2] += nz;
		}
	}

	public static final class EntityDressInstance {
		public final ClothMesh mainTrain;
		public final ClothMesh[] ruffles = new ClothMesh[3];
		public final ClothMesh frontLeft;
		public final ClothMesh frontRight;
		public final ClothMesh[] ribbons = new ClothMesh[6];

		private long lastStepNanos;
		long lastAccessNanos;

		EntityDressInstance(long now) {
			this.lastStepNanos = now;
			this.lastAccessNanos = now;

			// 1. Grande traine gothique (15x12)
			this.mainTrain = new ClothMesh(15, 12, 0.932f, 7.6f, 6.2f, 3.3f, 0.42f);
			for (int r = 0; r < mainTrain.rows; r++) {
				float rt = r / (float) (mainTrain.rows - 1);
				float flare = 1.0f + rt * 2.55f;
				for (int c = 0; c < mainTrain.cols; c++) {
					float ct = c / (float) (mainTrain.cols - 1);
					float angle = (ct - 0.5f) * 2.15f; // -123deg..+123deg autour du dos (+Z)
					float radius = 0.31f + rt * 0.86f;
					float x = Mth.sin(angle) * radius * (0.92f + 0.25f * rt) + (ct - 0.5f) * 0.42f * flare;
					float y = WAIST_Y + rt * 0.72f;
					float z = 0.04f + Mth.cos(angle) * (0.20f + rt * 1.15f) + rt * 0.48f;
					mainTrain.setPoint(r, c, x, y, z, r == 0);
				}
			}
			mainTrain.captureRestLengths();

			// 2. Trois etages de volants en dentelle (15x4 chacun)
			int[] anchorRows = {3, 6, 9};
			for (int tier = 0; tier < 3; tier++) {
				ClothMesh ruffle = new ClothMesh(15, 4, 0.925f, 7.1f, 7.0f, 3.8f, 0.25f);
				int ar = anchorRows[tier];
				for (int r = 0; r < ruffle.rows; r++) {
					float rt = r / (float) (ruffle.rows - 1);
					for (int c = 0; c < ruffle.cols; c++) {
						int tp = (ar * mainTrain.cols + c) * 3;
						float bx = mainTrain.pos[tp];
						float by = mainTrain.pos[tp + 1];
						float bz = mainTrain.pos[tp + 2];
						float ct = c / (float) (ruffle.cols - 1);
						float out = (ct - 0.5f) * 0.28f * rt;
						ruffle.setPoint(r, c, bx + out, by + rt * 0.24f, bz + rt * (0.14f + tier * 0.03f), r == 0);
					}
				}
				ruffle.captureRestLengths();
				ruffles[tier] = ruffle;
			}

			// 3. Panneaux avant fendus gauche & droit (6x8 chacun)
			this.frontLeft = buildFrontPanel(+1.0f);
			this.frontRight = buildFrontPanel(-1.0f);

			// 4. Six rubans de soie flottants (2x9 chacun)
			float[][] ribbonAnchors = {
				{-0.28f, 0.72f, 0.16f},
				{ 0.28f, 0.72f, 0.16f},
				{-0.24f, 0.12f, 0.17f},
				{ 0.24f, 0.12f, 0.17f},
				{-0.52f, 0.96f, 0.56f},
				{ 0.52f, 0.96f, 0.56f}
			};
			for (int i = 0; i < 6; i++) {
				ClothMesh rib = new ClothMesh(2, 9, 0.94f, 5.4f, 8.2f, 4.4f, 0.18f);
				float ax = ribbonAnchors[i][0];
				float ay = ribbonAnchors[i][1];
				float az = ribbonAnchors[i][2];
				for (int r = 0; r < rib.rows; r++) {
					float rt = r / (float) (rib.rows - 1);
					for (int c = 0; c < 2; c++) {
						float halfW = c == 0 ? -0.028f : 0.028f;
						rib.setPoint(r, c, ax + halfW, ay + rt * 0.52f, az + rt * 0.62f, r == 0);
					}
				}
				rib.captureRestLengths();
				ribbons[i] = rib;
			}
		}

		private static ClothMesh buildFrontPanel(float sideSign) {
			ClothMesh panel = new ClothMesh(6, 8, 0.93f, 8.4f, 4.6f, 2.2f, 0.35f);
			for (int r = 0; r < panel.rows; r++) {
				float rt = r / (float) (panel.rows - 1);
				for (int c = 0; c < panel.cols; c++) {
					float ct = c / (float) (panel.cols - 1);
					// Laisse une fente gothique au centre avant (-Z)
					float x = sideSign * (0.06f + ct * (0.28f + rt * 0.24f));
					float y = WAIST_Y + rt * 0.72f;
					float z = -0.24f + ct * 0.26f - rt * 0.08f;
					panel.setPoint(r, c, x, y, z, r == 0);
				}
			}
			panel.captureRestLengths();
			return panel;
		}

		void step(long now, float bodyYawDeg, float ageTicks, float moveSpeed) {
			this.lastAccessNanos = now;
			float elapsed = (now - lastStepNanos) * 1.0e-9f;
			if (elapsed < 0.0005f) {
				return;
			}
			this.lastStepNanos = now;
			float totalDt = Math.min(elapsed, 0.045f);
			float subDt = totalDt * 0.5f;
			float timeSec = ageTicks / 20.0f;

			// Vent fixe du Nord vers le Sud (+Z monde) converti dans le repere local du modele joueur
			float yawRad = bodyYawDeg * ((float) Math.PI / 180.0f);
			float windLx = Mth.sin(yawRad);
			float windLz = -Mth.cos(yawRad);

			// Ajout d'une legere trainee si le joueur court vite
			float runDrag = Math.min(moveSpeed * 1.4f, 0.45f);
			float effWindLx = windLx;
			float effWindLz = windLz + runDrag * 0.45f;

			int[] anchorRows = {3, 6, 9};
			for (int sub = 0; sub < 2; sub++) {
				mainTrain.step(subDt, effWindLx, effWindLz, timeSec, 0.0f, true);

				for (int tier = 0; tier < 3; tier++) {
					ClothMesh ruffle = ruffles[tier];
					int ar = anchorRows[tier];
					for (int c = 0; c < ruffle.cols; c++) {
						int tp = (ar * mainTrain.cols + c) * 3;
						ruffle.pinPoint(0, c, mainTrain.pos[tp], mainTrain.pos[tp + 1], mainTrain.pos[tp + 2]);
					}
					ruffle.step(subDt, effWindLx, effWindLz, timeSec, 0.9f + tier * 1.15f, true);
				}

				frontLeft.step(subDt, effWindLx, effWindLz, timeSec, 0.4f, true);
				frontRight.step(subDt, effWindLx, effWindLz, timeSec, 1.7f, true);

				// Rubans arriere attaches a la taille/buste et aux bords de la traine
				int leftEdgeP = (5 * mainTrain.cols + 2) * 3;
				int rightEdgeP = (5 * mainTrain.cols + (mainTrain.cols - 3)) * 3;
				ribbons[4].pinPoint(0, 0, mainTrain.pos[leftEdgeP] - 0.025f, mainTrain.pos[leftEdgeP + 1], mainTrain.pos[leftEdgeP + 2]);
				ribbons[4].pinPoint(0, 1, mainTrain.pos[leftEdgeP] + 0.025f, mainTrain.pos[leftEdgeP + 1], mainTrain.pos[leftEdgeP + 2]);
				ribbons[5].pinPoint(0, 0, mainTrain.pos[rightEdgeP] - 0.025f, mainTrain.pos[rightEdgeP + 1], mainTrain.pos[rightEdgeP + 2]);
				ribbons[5].pinPoint(0, 1, mainTrain.pos[rightEdgeP] + 0.025f, mainTrain.pos[rightEdgeP + 1], mainTrain.pos[rightEdgeP + 2]);

				for (int i = 0; i < 6; i++) {
					ribbons[i].step(subDt, effWindLx, effWindLz, timeSec, 0.5f + i * 0.83f, false);
				}
			}

			mainTrain.computeNormals();
			for (ClothMesh r : ruffles) {
				r.computeNormals();
			}
			frontLeft.computeNormals();
			frontRight.computeNormals();
			for (ClothMesh rib : ribbons) {
				rib.computeNormals();
			}
		}
	}
}
