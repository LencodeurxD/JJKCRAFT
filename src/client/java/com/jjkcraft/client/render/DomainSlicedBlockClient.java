package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coupe récursive en 10 passes en chute libre (gravité réelle) côté client :
 * 1) Chaque bloc se détache immédiatement dès la 1ère coupe et tombe avec la gravité.
 * 2) Pendant qu'il tombe (et même après impact au sol), des lames visibles le découpent
 *    1, 2, 3, 4, 5, 6, 7, 8, 9, 10 fois jusqu'à le réduire en miettes puis en poussière.
 * 3) Tous les gabarits BSP sont précalculés une fois au chargement : 0 allocation en vol.
 */
public final class DomainSlicedBlockClient {
	private static final Identifier WHITE_TEX = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final int MAX_ACTIVE = 420;
	private static final int MAX_TEXTURE_BATCHES = 18;
	private static final int NUM_CUTS = 10;
	private static final float LIFE_SECONDS = 5.00f;
	private static final float GRAVITY = 11.5f;

	// Instants des 10 coupes successives pendant la chute du bloc
	private static final float[] CUT_TIMES = {
		0.00f, 0.44f, 0.88f, 1.32f, 1.76f, 2.20f, 2.65f, 3.10f, 3.55f, 4.00f
	};
	private static final float SLASH_VIS_WINDOW = 0.34f;
	private static final float SPLIT_LAG = 0.055f;

	private static final class CutFace {
		final float[] vx;
		final float[] vy;
		final float[] vz;
		final float nx;
		final float ny;
		final float nz;
		final int cutStage;

		CutFace(float[] vx, float[] vy, float[] vz, float nx, float ny, float nz, int cutStage) {
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.cutStage = cutStage;
		}
	}

	private static final class CutShard {
		final List<CutFace> faces;
		final float dirX, dirY, dirZ;
		final float speedMul;
		final float tiltAxisX, tiltAxisY, tiltAxisZ;
		final float spinMul;

		CutShard(
			List<CutFace> faces,
			float dirX, float dirY, float dirZ, float speedMul,
			float tiltAxisX, float tiltAxisY, float tiltAxisZ, float spinMul
		) {
			this.faces = faces;
			this.dirX = dirX;
			this.dirY = dirY;
			this.dirZ = dirZ;
			this.speedMul = speedMul;
			this.tiltAxisX = tiltAxisX;
			this.tiltAxisY = tiltAxisY;
			this.tiltAxisZ = tiltAxisZ;
			this.spinMul = spinMul;
		}
	}

	private static final class CutTemplate {
		final List<CutShard>[] stages;
		final float[] planeNormalsX;
		final float[] planeNormalsY;
		final float[] planeNormalsZ;
		final float[] planeOffsets;

		CutTemplate(
			List<CutShard>[] stages,
			float[] planeNormalsX, float[] planeNormalsY, float[] planeNormalsZ,
			float[] planeOffsets
		) {
			this.stages = stages;
			this.planeNormalsX = planeNormalsX;
			this.planeNormalsY = planeNormalsY;
			this.planeNormalsZ = planeNormalsZ;
			this.planeOffsets = planeOffsets;
		}
	}

	private static final class RawFace {
		final List<Vec3> verts;
		final Vec3 normal;
		final int cutStage;

		RawFace(List<Vec3> verts, Vec3 normal, int cutStage) {
			this.verts = verts;
			this.normal = normal;
			this.cutStage = cutStage;
		}
	}

	private static final CutTemplate[] TEMPLATES = buildTemplates();

	private static final class ActiveCut {
		int bx, by, bz;
		int domainBaseY;
		float spawnSec;
		int templateIdx;
		int yawQuarter;
		float popVelY;
		float driftX, driftZ;
		Identifier texture;
		int tintRgb;
		int fallbackRgb;
		boolean active;
	}

	private static final ActiveCut[] POOL = new ActiveCut[MAX_ACTIVE];
	private static int writeCursor = 0;
	private static final long BASE_NANOS = System.nanoTime();
	private static final Map<Identifier, List<ActiveCut>> BATCHES = new LinkedHashMap<>();
	private static final List<ActiveCut> FALLBACK_BATCH = new ArrayList<>(MAX_ACTIVE);
	private static final List<ActiveCut> SLASH_LIST = new ArrayList<>(MAX_ACTIVE);

	private static volatile boolean renderedThisFrame = false;
	private static volatile float lastRenderedPartial = -1.0f;
	private static volatile long lastRenderNanos = 0L;

	static {
		for (int i = 0; i < MAX_ACTIVE; i++) {
			POOL[i] = new ActiveCut();
		}
	}

	private DomainSlicedBlockClient() {}

	public static void beginFrame() {
		renderedThisFrame = false;
	}

	public static void clear() {
		for (int i = 0; i < MAX_ACTIVE; i++) {
			POOL[i].active = false;
		}
		writeCursor = 0;
		renderedThisFrame = false;
	}

	public static void enqueueCuts(DomainBlockCutPayload payload) {
		Minecraft mc = Minecraft.getInstance();
		Level level = mc.level;
		if (level == null || payload.packedOffsets() == null || payload.blockStateIds() == null) {
			return;
		}
		int count = Math.min(payload.packedOffsets().size(), payload.blockStateIds().size());
		float nowSec = (float) ((System.nanoTime() - BASE_NANOS) * 1.0e-9);
		int cx = payload.centerX();
		int cy = payload.centerY();
		int cz = payload.centerZ();
		for (int i = 0; i < count; i++) {
			int stateId = payload.blockStateIds().get(i);
			BlockState state = Block.stateById(stateId);
			if (state == null || state.isAir()) {
				continue;
			}
			BlockPos pos = DomainBlockCutPayload.unpackPos(cx, cy, cz, payload.packedOffsets().get(i));
			BlockTextureResolver.ResolvedTextures resolved = BlockTextureResolver.resolve(state, pos);
			int tintRgb = resolved.tintAll()
				? BlockTextureResolver.getTintColor(state, pos)
				: 0xFFFFFF;
			Identifier tex = resolved.sideTex();
			int hash = (pos.getX() * 73856093) ^ (pos.getY() * 19349663) ^ (pos.getZ() * 83492791);
			int hAbs = hash & 0x7FFFFFFF;

			ActiveCut slot = POOL[writeCursor];
			writeCursor = (writeCursor + 1) % MAX_ACTIVE;
			slot.bx = pos.getX();
			slot.by = pos.getY();
			slot.bz = pos.getZ();
			slot.domainBaseY = cy;
			slot.spawnSec = nowSec;
			slot.templateIdx = hAbs % TEMPLATES.length;
			slot.yawQuarter = (hAbs >>> 4) & 3;
			slot.popVelY = 0.55f + ((hAbs >>> 7) % 7) * 0.16f;
			double awayX = (pos.getX() + 0.5) - (cx + 0.5);
			double awayZ = (pos.getZ() + 0.5) - (cz + 0.5);
			double len = Math.max(1.0, Math.sqrt(awayX * awayX + awayZ * awayZ));
			float spread = 0.35f + ((hAbs >>> 11) % 6) * 0.14f;
			slot.driftX = (float) (awayX / len) * spread;
			slot.driftZ = (float) (awayZ / len) * spread;
			slot.texture = tex;
			slot.tintRgb = tintRgb;
			slot.fallbackRgb = resolved.fallbackRgb();
			slot.active = true;
		}
	}

	public static void tryRenderForFrame(
		double originX,
		double originY,
		double originZ,
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector collector
	) {
		long nowNanos = System.nanoTime();
		boolean newPartial = Math.abs(partialTick - lastRenderedPartial) > 1.0e-4f;
		boolean f1Fallback = (nowNanos - lastRenderNanos) > 15_000_000L;
		if (renderedThisFrame && !newPartial && !f1Fallback) {
			return;
		}
		renderedThisFrame = true;
		lastRenderedPartial = partialTick;
		lastRenderNanos = nowNanos;
		render(originX, originY, originZ, poseStack, collector);
	}

	public static void render(
		double originX,
		double originY,
		double originZ,
		PoseStack poseStack,
		SubmitNodeCollector collector
	) {
		float nowSec = (float) ((System.nanoTime() - BASE_NANOS) * 1.0e-9);
		for (List<ActiveCut> list : BATCHES.values()) {
			list.clear();
		}
		FALLBACK_BATCH.clear();
		SLASH_LIST.clear();

		for (int i = 0; i < MAX_ACTIVE; i++) {
			ActiveCut cut = POOL[i];
			if (!cut.active) {
				continue;
			}
			float ageSec = nowSec - cut.spawnSec;
			if (ageSec > LIFE_SECONDS) {
				cut.active = false;
				continue;
			}
			if (ageSec < 0.0f) {
				continue;
			}
			SLASH_LIST.add(cut);
			Identifier tex = cut.texture;
			List<ActiveCut> target = BATCHES.get(tex);
			if (tex.equals(BlockTextureResolver.WHITE_PIXEL) || (target == null && BATCHES.size() >= MAX_TEXTURE_BATCHES)) {
				FALLBACK_BATCH.add(cut);
			} else {
				if (target == null) {
					target = new ArrayList<>(32);
					BATCHES.put(tex, target);
				}
				target.add(cut);
			}
		}

		if (SLASH_LIST.isEmpty()) {
			return;
		}

		int orderIdx = 8;
		for (Map.Entry<Identifier, List<ActiveCut>> entry : BATCHES.entrySet()) {
			List<ActiveCut> bucket = entry.getValue();
			if (bucket.isEmpty()) {
				continue;
			}
			Identifier tex = entry.getKey();
			final List<ActiveCut> snapshot = new ArrayList<>(bucket);
			final int drawOrder = orderIdx++;
			collector.order(drawOrder).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(tex),
				(pose, consumer) -> emitBatch(pose, consumer, snapshot, false, originX, originY, originZ, nowSec)
			);
		}
		if (!FALLBACK_BATCH.isEmpty()) {
			final List<ActiveCut> fbSnapshot = new ArrayList<>(FALLBACK_BATCH);
			collector.order(orderIdx++).submitCustomGeometry(
				poseStack,
				RenderTypes.entityTranslucent(WHITE_TEX),
				(pose, consumer) -> emitBatch(pose, consumer, fbSnapshot, true, originX, originY, originZ, nowSec)
			);
		}

		final List<ActiveCut> slashSnapshot = new ArrayList<>(SLASH_LIST);
		final int rimOrder = orderIdx++;
		final int coreOrder = orderIdx;
		collector.order(rimOrder).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(WHITE_TEX),
			(pose, consumer) -> emitCutSlashes(pose, consumer, slashSnapshot, true, originX, originY, originZ, nowSec)
		);
		collector.order(coreOrder).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WHITE_TEX),
			(pose, consumer) -> emitCutSlashes(pose, consumer, slashSnapshot, false, originX, originY, originZ, nowSec)
		);
	}

	private static int stageForAge(float ageSec) {
		for (int s = NUM_CUTS; s >= 1; s--) {
			if (ageSec >= CUT_TIMES[s - 1] + SPLIT_LAG) {
				return s;
			}
		}
		return 0;
	}

	private static float computeFallingWorldY(ActiveCut cut, float ageSec) {
		float rawY = (cut.by + 0.5f) + cut.popVelY * ageSec - 0.5f * GRAVITY * ageSec * ageSec;
		if (cut.by >= cut.domainBaseY) {
			float floorY = cut.domainBaseY + 0.14f;
			if (rawY < floorY) {
				return floorY;
			}
		}
		return rawY;
	}

	private static void emitBatch(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		List<ActiveCut> list,
		boolean useFallbackColor,
		double originX,
		double originY,
		double originZ,
		float nowSec
	) {
		Matrix4f mat = new Matrix4f();
		Vector3f tv = new Vector3f();
		Vector3f tn = new Vector3f();

		for (int idx = 0; idx < list.size(); idx++) {
			ActiveCut cut = list.get(idx);
			float ageSec = nowSec - cut.spawnSec;
			if (ageSec < 0.0f || ageSec > LIFE_SECONDS) {
				continue;
			}
			int stage = stageForAge(ageSec);
			float stageOrigin = stage == 0 ? 0.0f : (CUT_TIMES[stage - 1] + SPLIT_LAG);
			float sinceStage = ageSec - stageOrigin;

			// Gravité immédiate dès la 1ère coupe + écartement progressif à chaque nouvelle entaille
			float worldY = computeFallingWorldY(cut, ageSec);
			boolean onFloor = (cut.by >= cut.domainBaseY) && (worldY <= cut.domainBaseY + 0.145f);
			float stageFrac = stage / (float) NUM_CUTS;
			float endFrac = Mth.clamp((ageSec - 4.05f) / (LIFE_SECONDS - 4.05f), 0.0f, 1.0f);

			float sepDist = 0.06f * stage + 0.36f * stageFrac + (onFloor ? 0.25f * ageSec : 0.0f) + 0.55f * endFrac;
			float spinRad = stage * 0.28f + ageSec * 0.52f;
			float scale = endFrac <= 0.0f
				? Mth.clamp(1.0f - stageFrac * 0.18f, 0.78f, 1.0f)
				: Mth.clamp(0.82f * (1.0f - endFrac * 0.88f), 0.06f, 0.82f);
			int alpha = endFrac < 0.35f ? 255 : Math.round(255.0f * (1.0f - (endFrac - 0.35f) / 0.65f));
			if (alpha <= 6) {
				continue;
			}

			float tremble = stage == 0 ? Mth.sin(ageSec * 75.0f) * 0.03f : 0.0f;
			float relX = (float) (cut.bx + 0.5 - originX) + cut.driftX * ageSec + tremble;
			float relY = (float) (worldY - originY);
			float relZ = (float) (cut.bz + 0.5 - originZ) + cut.driftZ * ageSec - tremble * 0.7f;
			float yawRad = cut.yawQuarter * ((float) Math.PI * 0.5f);

			CutTemplate tpl = TEMPLATES[cut.templateIdx];
			List<CutShard> shards = tpl.stages[stage];

			int rgb = useFallbackColor ? cut.fallbackRgb : cut.tintRgb;
			int baseR = (rgb >> 16) & 0xFF;
			int baseG = (rgb >> 8) & 0xFF;
			int baseB = rgb & 0xFF;
			float freshFlash = stage == 0 ? 0.0f : Mth.clamp(1.0f - sinceStage / 0.26f, 0.0f, 1.0f);

			for (int s = 0; s < shards.size(); s++) {
				CutShard shard = shards.get(s);
				float travel = sepDist * shard.speedMul;

				mat.identity()
					.translate(relX, relY, relZ)
					.rotateY(yawRad)
					.translate(shard.dirX * travel, shard.dirY * travel * (onFloor ? 0.45f : 1.0f), shard.dirZ * travel)
					.rotate(spinRad * shard.spinMul, shard.tiltAxisX, shard.tiltAxisY, shard.tiltAxisZ)
					.scale(scale, scale, scale);

				for (int f = 0; f < shard.faces.size(); f++) {
					CutFace face = shard.faces.get(f);
					tn.set(face.nx, face.ny, face.nz);
					mat.transformDirection(tn);
					if (tn.lengthSquared() > 1.0e-6f) {
						tn.normalize();
					}

					float shade;
					if (tn.y > 0.55f) shade = 1.0f;
					else if (tn.y < -0.55f) shade = 0.62f;
					else if (Math.abs(tn.z) >= Math.abs(tn.x)) shade = 0.88f;
					else shade = 0.78f;

					int r = Math.round(baseR * shade);
					int g = Math.round(baseG * shade);
					int b = Math.round(baseB * shade);
					int light = FULL_BRIGHT;

					if (face.cutStage > 0) {
						if (face.cutStage == stage && freshFlash > 0.02f) {
							r = Mth.clamp(Math.round(Mth.lerp(freshFlash, r, 255.0f)), 0, 255);
							g = Mth.clamp(Math.round(Mth.lerp(freshFlash, g, 72.0f)), 0, 255);
							b = Mth.clamp(Math.round(Mth.lerp(freshFlash, b, 64.0f)), 0, 255);
						} else {
							r = Math.round(r * 0.76f);
							g = Math.round(g * 0.68f);
							b = Math.round(b * 0.68f);
						}
					}

					int vc = face.vx.length;
					if (vc < 3) continue;
					float x0 = face.vx[0], y0 = face.vy[0], z0 = face.vz[0];
					for (int k = 1; k + 1 < vc; k++) {
						float x1 = face.vx[k], y1 = face.vy[k], z1 = face.vz[k];
						float x2 = face.vx[k + 1], y2 = face.vy[k + 1], z2 = face.vz[k + 1];
						emitVert(pose, consumer, mat, tv, x0, y0, z0, 0.1f, 0.9f, tn.x, tn.y, tn.z, r, g, b, alpha, light);
						emitVert(pose, consumer, mat, tv, x1, y1, z1, 0.9f, 0.9f, tn.x, tn.y, tn.z, r, g, b, alpha, light);
						emitVert(pose, consumer, mat, tv, x2, y2, z2, 0.9f, 0.1f, tn.x, tn.y, tn.z, r, g, b, alpha, light);
						emitVert(pose, consumer, mat, tv, x2, y2, z2, 0.9f, 0.1f, tn.x, tn.y, tn.z, r, g, b, alpha, light);
					}
				}
			}
		}
	}

	private static void emitCutSlashes(
		PoseStack.Pose pose,
		VertexConsumer c,
		List<ActiveCut> list,
		boolean rimPass,
		double originX,
		double originY,
		double originZ,
		float nowSec
	) {
		for (int idx = 0; idx < list.size(); idx++) {
			ActiveCut cut = list.get(idx);
			float ageSec = nowSec - cut.spawnSec;
			if (ageSec < 0.0f || ageSec > LIFE_SECONDS) {
				continue;
			}
			CutTemplate tpl = TEMPLATES[cut.templateIdx];
			float yawRad = cut.yawQuarter * ((float) Math.PI * 0.5f);
			float cyw = Mth.cos(yawRad);
			float syw = Mth.sin(yawRad);

			float worldY = computeFallingWorldY(cut, ageSec);
			float relX = (float) (cut.bx + 0.5 - originX) + cut.driftX * ageSec;
			float relY = (float) (worldY - originY);
			float relZ = (float) (cut.bz + 0.5 - originZ) + cut.driftZ * ageSec;

			for (int cutIdx = 0; cutIdx < NUM_CUTS; cutIdx++) {
				float dt = ageSec - CUT_TIMES[cutIdx];
				if (dt < 0.0f || dt > SLASH_VIS_WINDOW) {
					continue;
				}
				float u = dt / SLASH_VIS_WINDOW;
				float sweepHead = Mth.clamp(u * 4.2f, 0.25f, 1.0f);
				float sweepTail = Mth.clamp((u - 0.34f) * 1.55f, 0.0f, 0.90f);
				if (sweepHead <= sweepTail + 0.04f) {
					continue;
				}

				float lnx = tpl.planeNormalsX[cutIdx];
				float lny = tpl.planeNormalsY[cutIdx];
				float lnz = tpl.planeNormalsZ[cutIdx];
				float nX = lnx * cyw + lnz * syw;
				float nY = lny;
				float nZ = -lnx * syw + lnz * cyw;

				float refX = Math.abs(nY) > 0.85f ? 1.0f : 0.0f;
				float refY = Math.abs(nY) > 0.85f ? 0.0f : 1.0f;
				float refZ = 0.0f;
				float t1x = refY * nZ - refZ * nY;
				float t1y = refZ * nX - refX * nZ;
				float t1z = refX * nY - refY * nX;
				float t1Len = Mth.sqrt(t1x * t1x + t1y * t1y + t1z * t1z);
				if (t1Len < 1.0e-4f) continue;
				t1x /= t1Len; t1y /= t1Len; t1z /= t1Len;

				float t2x = nY * t1z - nZ * t1y;
				float t2y = nZ * t1x - nX * t1z;
				float t2z = nX * t1y - nY * t1x;

				float angle = ((cut.templateIdx * 17 + cutIdx * 29 + idx * 7) % 12) * 0.5235988f;
				float ca = Mth.cos(angle), sa = Mth.sin(angle);
				float dirX = t1x * ca + t2x * sa;
				float dirY = t1y * ca + t2y * sa;
				float dirZ = t1z * ca + t2z * sa;

				float off = tpl.planeOffsets[cutIdx] * 0.72f;
				float cx = relX + nX * off;
				float cy = relY + nY * off;
				float cz = relZ + nZ * off;

				float fade = 1.0f - Math.max(0.0f, u - 0.45f) / 0.55f * 0.75f;
				float halfLen = (1.85f + cutIdx * 0.14f) * (rimPass ? 1.07f : 1.0f);
				float halfThick = (0.095f + 0.025f * (1.0f - u)) * (rimPass ? 1.75f : 0.75f);

				final int r, g, b, a;
				if (!rimPass) {
					r = 6; g = 3; b = 8;
					a = Math.round(255.0f * fade);
				} else if ((cutIdx + cut.templateIdx) % 3 == 0) {
					r = 255; g = 248; b = 246;
					a = Math.round(240.0f * fade);
				} else {
					r = 244; g = 22; b = 42;
					a = Math.round(235.0f * fade);
				}

				float s0 = sweepTail * 2.0f - 1.0f;
				float s1 = sweepHead * 2.0f - 1.0f;
				float ax = cx + dirX * (s0 * halfLen);
				float ay = cy + dirY * (s0 * halfLen);
				float az = cz + dirZ * (s0 * halfLen);
				float bx = cx + dirX * (s1 * halfLen);
				float by = cy + dirY * (s1 * halfLen);
				float bz = cz + dirZ * (s1 * halfLen);

				float p1x = nX * halfThick, p1y = nY * halfThick, p1z = nZ * halfThick;
				float c2x = nY * dirZ - nZ * dirY;
				float c2y = nZ * dirX - nX * dirZ;
				float c2z = nX * dirY - nY * dirX;
				float p2x = c2x * halfThick, p2y = c2y * halfThick, p2z = c2z * halfThick;

				emitSlashRibbon(pose, c, ax, ay, az, bx, by, bz, p1x, p1y, p1z, sweepTail, sweepHead, r, g, b, a);
				emitSlashRibbon(pose, c, ax, ay, az, bx, by, bz, p2x, p2y, p2z, sweepTail, sweepHead, r, g, b, a);
			}
		}
	}

	private static void emitSlashRibbon(
		PoseStack.Pose pose, VertexConsumer c,
		float ax, float ay, float az,
		float bx, float by, float bz,
		float px, float py, float pz,
		float u0, float u1,
		int r, int g, int b, int a
	) {
		addSlashV(pose, c, ax - px, ay - py, az - pz, u0, 1f, 0, 1, 0, r, g, b, a);
		addSlashV(pose, c, bx - px, by - py, bz - pz, u1, 1f, 0, 1, 0, r, g, b, a);
		addSlashV(pose, c, bx + px, by + py, bz + pz, u1, 0f, 0, 1, 0, r, g, b, a);
		addSlashV(pose, c, ax + px, ay + py, az + pz, u0, 0f, 0, 1, 0, r, g, b, a);

		addSlashV(pose, c, bx - px, by - py, bz - pz, u1, 1f, 0, -1, 0, r, g, b, a);
		addSlashV(pose, c, ax - px, ay - py, az - pz, u0, 1f, 0, -1, 0, r, g, b, a);
		addSlashV(pose, c, ax + px, ay + py, az + pz, u0, 0f, 0, -1, 0, r, g, b, a);
		addSlashV(pose, c, bx + px, by + py, bz + pz, u1, 0f, 0, -1, 0, r, g, b, a);
	}

	private static void addSlashV(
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

	private static void emitVert(
		PoseStack.Pose pose, VertexConsumer consumer,
		Matrix4f mat, Vector3f tv,
		float lx, float ly, float lz, float u, float v,
		float nx, float ny, float nz,
		int r, int g, int b, int a, int light
	) {
		tv.set(lx, ly, lz);
		mat.transformPosition(tv);
		consumer.addVertex(pose, tv.x, tv.y, tv.z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(light)
			.setNormal(pose, nx, ny, nz);
	}

	@SuppressWarnings("unchecked")
	private static CutTemplate[] buildTemplates() {
		Vec3[] baseDirs = {
			new Vec3(1.0, 0.45, 0.25),
			new Vec3(-0.75, 0.85, 0.45),
			new Vec3(0.35, -0.55, 0.95),
			new Vec3(0.92, -0.35, -0.60),
			new Vec3(-0.45, 0.65, -0.85),
			new Vec3(0.60, 0.95, -0.45),
			new Vec3(-0.95, 0.25, -0.35),
			new Vec3(0.25, 0.72, 0.88),
			new Vec3(-0.55, -0.62, 0.72),
			new Vec3(0.85, 0.30, 0.78)
		};
		float[] baseOffsets = {
			0.03f, -0.04f, 0.05f, -0.03f, 0.04f,
			-0.05f, 0.02f, -0.04f, 0.06f, -0.02f
		};

		CutTemplate[] out = new CutTemplate[baseDirs.length];
		for (int i = 0; i < baseDirs.length; i++) {
			Vec3[] normals = new Vec3[NUM_CUTS];
			float[] offsets = new float[NUM_CUTS];

			normals[0] = baseDirs[i].normalize();
			normals[1] = baseDirs[(i + 3) % baseDirs.length].add(0.18, -0.22, 0.14).normalize();
			Vec3 cross = normals[0].cross(normals[1]);
			normals[2] = (cross.lengthSqr() > 1.0e-4 ? cross : new Vec3(0.4, 0.8, -0.4)).normalize();
			for (int c = 3; c < NUM_CUTS; c++) {
				Vec3 a = baseDirs[(i + c * 3) % baseDirs.length];
				Vec3 b = baseDirs[(i + c * 7 + 1) % baseDirs.length];
				normals[c] = a.scale(0.75).add(b.scale(-0.55)).add(0.12 * ((c % 3) - 1), 0.18, -0.14).normalize();
			}
			for (int c = 0; c < NUM_CUTS; c++) {
				offsets[c] = baseOffsets[(i + c * 3) % baseOffsets.length] * (c < 3 ? 1.0f : 0.65f);
			}

			List<CutShard>[] stages = new List[NUM_CUTS + 1];
			List<List<RawFace>> current = new ArrayList<>();
			current.add(unitCube());
			stages[0] = bakeShards(current, normals[0], i, 0);

			for (int c = 0; c < NUM_CUTS; c++) {
				int maxSplits = (c < 2) ? Integer.MAX_VALUE : 2;
				current = splitLargestPieces(current, normals[c], offsets[c], c + 1, maxSplits);
				stages[c + 1] = bakeShards(current, normals[c], i, c + 1);
			}

			float[] nx = new float[NUM_CUTS];
			float[] ny = new float[NUM_CUTS];
			float[] nz = new float[NUM_CUTS];
			for (int c = 0; c < NUM_CUTS; c++) {
				nx[c] = (float) normals[c].x;
				ny[c] = (float) normals[c].y;
				nz[c] = (float) normals[c].z;
			}
			out[i] = new CutTemplate(stages, nx, ny, nz, offsets);
		}
		return out;
	}

	private static List<List<RawFace>> splitLargestPieces(
		List<List<RawFace>> in,
		Vec3 n,
		float d,
		int cutStage,
		int maxSplits
	) {
		if (maxSplits >= in.size()) {
			return splitAll(in, n, d, cutStage);
		}
		// Trier les indices par taille décroissante pour découper d'abord les plus gros morceaux
		List<Integer> order = new ArrayList<>(in.size());
		double[] spans = new double[in.size()];
		for (int i = 0; i < in.size(); i++) {
			order.add(i);
			spans[i] = pieceExtentScore(in.get(i));
		}
		order.sort((a, b) -> Double.compare(spans[b], spans[a]));

		boolean[] shouldSplit = new boolean[in.size()];
		for (int k = 0; k < Math.min(maxSplits, order.size()); k++) {
			shouldSplit[order.get(k)] = true;
		}

		List<List<RawFace>> out = new ArrayList<>(in.size() + maxSplits);
		for (int i = 0; i < in.size(); i++) {
			List<RawFace> piece = in.get(i);
			if (!shouldSplit[i]) {
				out.add(piece);
				continue;
			}
			Vec3 centroid = computeCentroid(piece);
			double localD = n.dot(centroid) + d * 0.25;
			if (!trySplitOne(piece, n, localD, cutStage, out)) {
				out.add(piece);
			}
		}
		return out;
	}

	private static double pieceExtentScore(List<RawFace> piece) {
		double minX = 1e9, minY = 1e9, minZ = 1e9;
		double maxX = -1e9, maxY = -1e9, maxZ = -1e9;
		for (RawFace f : piece) {
			for (Vec3 v : f.verts) {
				if (v.x < minX) minX = v.x;
				if (v.y < minY) minY = v.y;
				if (v.z < minZ) minZ = v.z;
				if (v.x > maxX) maxX = v.x;
				if (v.y > maxY) maxY = v.y;
				if (v.z > maxZ) maxZ = v.z;
			}
		}
		double dx = Math.max(0.01, maxX - minX);
		double dy = Math.max(0.01, maxY - minY);
		double dz = Math.max(0.01, maxZ - minZ);
		return dx * dy * dz;
	}

	private static List<List<RawFace>> splitAll(List<List<RawFace>> in, Vec3 n, float d, int cutStage) {
		List<List<RawFace>> out = new ArrayList<>();
		for (List<RawFace> piece : in) {
			if (!trySplitOne(piece, n, d, cutStage, out)) {
				out.add(piece);
			}
		}
		return out;
	}

	private static boolean trySplitOne(
		List<RawFace> piece,
		Vec3 n,
		double d,
		int cutStage,
		List<List<RawFace>> out
	) {
		List<RawFace> front = new ArrayList<>();
		List<RawFace> back = new ArrayList<>();
		List<Vec3> capPts = new ArrayList<>();
		double eps = 1.0e-4;
		for (RawFace f : piece) {
			List<Vec3> fv = clipPoly(f.verts, n, d, true, eps, capPts);
			List<Vec3> bv = clipPoly(f.verts, n, d, false, eps, capPts);
			if (fv.size() >= 3) front.add(new RawFace(fv, f.normal, f.cutStage));
			if (bv.size() >= 3) back.add(new RawFace(bv, f.normal, f.cutStage));
		}
		List<Vec3> uniq = dedup(capPts, 1.0e-3);
		if (front.size() >= 3 && back.size() >= 3 && uniq.size() >= 3) {
			List<Vec3> capB = sortCap(uniq, n);
			List<Vec3> capF = new ArrayList<>(capB);
			Collections.reverse(capF);
			front.add(new RawFace(capF, n.scale(-1.0), cutStage));
			back.add(new RawFace(capB, n, cutStage));
			out.add(front);
			out.add(back);
			return true;
		}
		return false;
	}

	private static List<CutShard> bakeShards(List<List<RawFace>> pieces, Vec3 fallbackDir, int tplIdx, int stage) {
		List<CutShard> shards = new ArrayList<>(pieces.size());
		for (int sIdx = 0; sIdx < pieces.size(); sIdx++) {
			List<RawFace> piece = pieces.get(sIdx);
			Vec3 centroid = computeCentroid(piece);
			Vec3 dir = centroid.lengthSqr() > 1.0e-4 ? centroid.normalize() : fallbackDir;
			Vec3 burstDir = stage >= 6
				? new Vec3(dir.x, dir.y * 0.72 + 0.18, dir.z).normalize()
				: dir;
			Vec3 up = Math.abs(burstDir.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
			Vec3 axis = burstDir.cross(up);
			axis = axis.lengthSqr() > 1.0e-4 ? axis.normalize() : new Vec3(1, 0, 0);

			List<CutFace> cFaces = new ArrayList<>(piece.size());
			for (RawFace rf : piece) {
				int m = rf.verts.size();
				float[] vx = new float[m];
				float[] vy = new float[m];
				float[] vz = new float[m];
				for (int v = 0; v < m; v++) {
					vx[v] = (float) rf.verts.get(v).x;
					vy[v] = (float) rf.verts.get(v).y;
					vz[v] = (float) rf.verts.get(v).z;
				}
				cFaces.add(new CutFace(vx, vy, vz, (float) rf.normal.x, (float) rf.normal.y, (float) rf.normal.z, rf.cutStage));
			}

			float speedMul = 0.72f + ((sIdx * 37 + tplIdx * 13) % 7) * 0.12f;
			float spinMul = 0.75f + ((sIdx * 19 + tplIdx * 7) % 5) * 0.28f;
			shards.add(new CutShard(
				cFaces,
				(float) burstDir.x, (float) burstDir.y, (float) burstDir.z,
				speedMul,
				(float) axis.x, (float) axis.y, (float) axis.z,
				spinMul
			));
		}
		return shards;
	}

	private static List<Vec3> clipPoly(List<Vec3> verts, Vec3 n, double d, boolean front, double eps, List<Vec3> cap) {
		List<Vec3> res = new ArrayList<>();
		int m = verts.size();
		for (int i = 0; i < m; i++) {
			Vec3 a = verts.get(i);
			Vec3 b = verts.get((i + 1) % m);
			double da = n.dot(a) - d;
			double db = n.dot(b) - d;
			boolean aIn = front ? (da >= -eps) : (da <= eps);
			boolean bIn = front ? (db >= -eps) : (db <= eps);
			if (Math.abs(da) <= eps) cap.add(a);
			if (aIn) addSeq(res, a);
			if ((da > eps && db < -eps) || (da < -eps && db > eps)) {
				double t = da / (da - db);
				Vec3 p = a.add(b.subtract(a).scale(t));
				cap.add(p);
				addSeq(res, p);
			}
			if (aIn != bIn && Math.abs(db) <= eps) cap.add(b);
		}
		if (res.size() >= 2 && res.get(0).distanceToSqr(res.get(res.size() - 1)) < 1.0e-8) {
			res.remove(res.size() - 1);
		}
		return res;
	}

	private static void addSeq(List<Vec3> list, Vec3 p) {
		if (list.isEmpty() || list.get(list.size() - 1).distanceToSqr(p) > 1.0e-8) {
			list.add(p);
		}
	}

	private static List<Vec3> dedup(List<Vec3> pts, double minDist) {
		List<Vec3> out = new ArrayList<>();
		double sq = minDist * minDist;
		for (Vec3 p : pts) {
			boolean dup = false;
			for (Vec3 e : out) {
				if (e.distanceToSqr(p) <= sq) {
					dup = true;
					break;
				}
			}
			if (!dup) out.add(p);
		}
		return out;
	}

	private static List<Vec3> sortCap(List<Vec3> pts, Vec3 normal) {
		Vec3 c = Vec3.ZERO;
		for (Vec3 p : pts) c = c.add(p);
		c = c.scale(1.0 / pts.size());
		Vec3 up = Math.abs(normal.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
		Vec3 b1 = up.cross(normal).normalize();
		Vec3 b2 = normal.cross(b1).normalize();
		final Vec3 center = c;
		List<Vec3> sorted = new ArrayList<>(pts);
		sorted.sort(Comparator.comparingDouble(p -> {
			Vec3 rel = p.subtract(center);
			return Math.atan2(rel.dot(b2), rel.dot(b1));
		}));
		if (sorted.size() >= 3) {
			Vec3 e1 = sorted.get(1).subtract(sorted.get(0));
			Vec3 e2 = sorted.get(2).subtract(sorted.get(0));
			if (e1.cross(e2).dot(normal) < 0.0) Collections.reverse(sorted);
		}
		return sorted;
	}

	private static Vec3 computeCentroid(List<RawFace> faces) {
		Vec3 sum = Vec3.ZERO;
		int count = 0;
		for (RawFace f : faces) {
			for (Vec3 v : f.verts) {
				sum = sum.add(v);
				count++;
			}
		}
		return count > 0 ? sum.scale(1.0 / count) : Vec3.ZERO;
	}

	private static List<RawFace> unitCube() {
		double h = 0.5;
		List<RawFace> f = new ArrayList<>(6);
		f.add(new RawFace(List.of(new Vec3(-h, h, h), new Vec3(h, h, h), new Vec3(h, h, -h), new Vec3(-h, h, -h)), new Vec3(0, 1, 0), 0));
		f.add(new RawFace(List.of(new Vec3(-h, -h, -h), new Vec3(h, -h, -h), new Vec3(h, -h, h), new Vec3(-h, -h, h)), new Vec3(0, -1, 0), 0));
		f.add(new RawFace(List.of(new Vec3(-h, -h, h), new Vec3(h, -h, h), new Vec3(h, h, h), new Vec3(-h, h, h)), new Vec3(0, 0, 1), 0));
		f.add(new RawFace(List.of(new Vec3(h, -h, -h), new Vec3(-h, -h, -h), new Vec3(-h, h, -h), new Vec3(h, h, -h)), new Vec3(0, 0, -1), 0));
		f.add(new RawFace(List.of(new Vec3(h, -h, h), new Vec3(h, -h, -h), new Vec3(h, h, -h), new Vec3(h, h, h)), new Vec3(1, 0, 0), 0));
		f.add(new RawFace(List.of(new Vec3(-h, -h, -h), new Vec3(-h, -h, h), new Vec3(-h, h, h), new Vec3(-h, h, -h)), new Vec3(-1, 0, 0), 0));
		return f;
	}
}
