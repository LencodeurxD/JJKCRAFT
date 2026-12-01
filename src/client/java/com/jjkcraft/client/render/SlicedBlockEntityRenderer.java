package com.jjkcraft.client.render;

import com.jjkcraft.entity.SlicedBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SlicedBlockEntityRenderer extends EntityRenderer<SlicedBlockEntity, SlicedBlockRenderState> {
	private static final int FACE_TOP = 0;
	private static final int FACE_BOTTOM = 1;
	private static final int FACE_SIDE = 2;
	private static final int FACE_CUT = 3;

	private static final class PolyFace {
		final List<Vec3> verts;
		final Vec3 normal;
		final int kind;

		PolyFace(List<Vec3> verts, Vec3 normal, int kind) {
			this.verts = verts;
			this.normal = normal;
			this.kind = kind;
		}
	}

	private static final class SplitStep {
		final Vec3 dir;
		final int cutTick;

		SplitStep(Vec3 dir, int cutTick) {
			this.dir = dir;
			this.cutTick = cutTick;
		}
	}

	private static final class PolyPiece {
		final List<PolyFace> faces;
		final List<SplitStep> splits;

		PolyPiece(List<PolyFace> faces, List<SplitStep> splits) {
			this.faces = faces;
			this.splits = splits;
		}
	}

	private static final class BatchedPiece {
		final PolyPiece piece;
		final Matrix4f transform;
		final float cutFlash;

		BatchedPiece(PolyPiece piece, Matrix4f transform, float cutFlash) {
			this.piece = piece;
			this.transform = transform;
			this.cutFlash = cutFlash;
		}
	}

	private static final Map<String, List<PolyPiece>> MESH_CACHE = Collections.synchronizedMap(
		new LinkedHashMap<>(256, 0.75f, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, List<PolyPiece>> eldest) {
				return size() > 256;
			}
		}
	);

	public SlicedBlockEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public SlicedBlockRenderState createRenderState() {
		return new SlicedBlockRenderState();
	}

	@Override
	public void extractRenderState(SlicedBlockEntity entity, SlicedBlockRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.blockState = entity.getOriginalState();
		state.blockPos = entity.getTargetBlockPos();
		state.cutsEncoded = entity.getCutsEncoded();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.airborne = !entity.onGround();
		state.domainStyle = entity.isDomainStyle();
		BlockPos lightPos = BlockPos.containing(entity.getX(), entity.getY() + 0.5, entity.getZ());
		state.worldLightCoords = sampleWorldLight(entity.level(), lightPos);
	}

	private static int sampleWorldLight(Level level, BlockPos pos) {
		if (level == null) {
			return 0x00F000F0;
		}
		int maxBlock = level.getBrightness(LightLayer.BLOCK, pos);
		int maxSky = level.getBrightness(LightLayer.SKY, pos);
		for (Direction dir : Direction.values()) {
			BlockPos np = pos.relative(dir);
			maxBlock = Math.max(maxBlock, level.getBrightness(LightLayer.BLOCK, np));
			maxSky = Math.max(maxSky, level.getBrightness(LightLayer.SKY, np));
		}
		return (maxSky << 20) | (maxBlock << 4);
	}

	@Override
	public void submit(
		SlicedBlockRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		if (state.blockState.isAir() || state.cutsEncoded.isEmpty()) {
			return;
		}
		List<PolyPiece> pieces = getOrBuildPieces(state.cutsEncoded);
		if (pieces.isEmpty()) {
			return;
		}

		BlockTextureResolver.ResolvedTextures tex = BlockTextureResolver.resolve(state.blockState, state.blockPos);
		int biomeTint = (tex.tintTop() || tex.tintAll()) ? BlockTextureResolver.getTintColor(state.blockState, state.blockPos) : 0xFFFFFF;
		int fallbackTint = tex.fallbackRgb();

		float tremble = state.domainStyle
			? 0.024f * Mth.sin(state.ageTicks * 3.1f)
			: (state.ageTicks > 84.0f ? 0.016f * Mth.sin(state.ageTicks * 2.1f) : 0.0f);

		List<BatchedPiece> batched = new ArrayList<>(pieces.size());
		for (int pIdx = 0; pIdx < pieces.size(); pIdx++) {
			PolyPiece piece = pieces.get(pIdx);
			Vec3 totalOffset = Vec3.ZERO;
			Vec3 tiltNormal = Vec3.ZERO;
			float tiltStrength = 0.0f;
			int newestCutTick = -100;

			for (int s = 0; s < piece.splits.size(); s++) {
				SplitStep step = piece.splits.get(s);
				if (step.cutTick > newestCutTick) {
					newestCutTick = step.cutTick;
				}
				float dt = Math.max(0.0f, state.ageTicks - step.cutTick);
				float prog = Mth.clamp(dt / (state.domainStyle ? 4.5f : 6.0f), 0.0f, 1.0f);
				prog = 1.0f - (1.0f - prog) * (1.0f - prog) * (1.0f - prog);
				float dist = state.domainStyle
					? (s == 0 ? 0.34f : 0.22f)
					: (s == 0 ? 0.13f : 0.075f);
				totalOffset = totalOffset.add(step.dir.scale(dist * prog));
				tiltNormal = tiltNormal.add(step.dir.scale(prog));
				tiltStrength += prog;
			}

			Matrix4f mat = new Matrix4f().translate((float) totalOffset.x, (float) totalOffset.y, (float) totalOffset.z);
			if (tiltNormal.lengthSqr() > 1.0e-4) {
				Vec3 n = tiltNormal.normalize();
				Vec3 upRef = Math.abs(n.y) > 0.9 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
				Vec3 axis = n.cross(upRef);
				if (axis.lengthSqr() > 1.0e-4) {
					axis = axis.normalize();
					float angle;
					if (state.domainStyle) {
						float spin = 0.22f * Mth.clamp(state.ageTicks / 10.0f, 0.0f, 1.0f);
						angle = Mth.clamp(tiltStrength * 0.36f + spin, 0.0f, 1.15f);
					} else {
						float extraTilt = state.airborne ? 0.10f * Mth.clamp(state.ageTicks / 12.0f, 0.0f, 1.0f) : 0.0f;
						angle = Mth.clamp(tiltStrength * 0.09f + extraTilt, 0.0f, 0.30f);
					}
					mat.rotate(angle, (float) axis.x, (float) axis.y, (float) axis.z);
				}
			}

			float cutFlash = state.domainStyle
				? Mth.clamp(1.0f - (state.ageTicks - newestCutTick) / 6.0f, 0.0f, 1.0f)
				: 0.0f;
			batched.add(new BatchedPiece(piece, mat, cutFlash));
		}

		poseStack.pushPose();
		poseStack.translate(tremble, 0.5f, tremble * 0.7f);

		emitBatchedKind(poseStack, collector, batched, FACE_TOP, tex.topTex(), (tex.tintTop() || tex.tintAll()) ? biomeTint : 0xFFFFFF, fallbackTint, state.worldLightCoords, 0);
		emitBatchedKind(poseStack, collector, batched, FACE_BOTTOM, tex.bottomTex(), tex.tintAll() ? biomeTint : 0xFFFFFF, fallbackTint, state.worldLightCoords, 1);
		emitBatchedKind(poseStack, collector, batched, FACE_SIDE, tex.sideTex(), tex.tintAll() ? biomeTint : 0xFFFFFF, fallbackTint, state.worldLightCoords, 2);
		emitBatchedKind(poseStack, collector, batched, FACE_CUT, tex.cutTex(), tex.tintAll() ? biomeTint : 0xFFFFFF, fallbackTint, state.worldLightCoords, 3);

		poseStack.popPose();
	}

	private static void emitBatchedKind(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		List<BatchedPiece> batched,
		int kind,
		Identifier texture,
		int tintRgb,
		int fallbackRgb,
		int lightCoords,
		int order
	) {
		boolean any = false;
		for (BatchedPiece bp : batched) {
			for (PolyFace f : bp.piece.faces) {
				if (f.kind == kind && f.verts.size() >= 3) {
					any = true;
					break;
				}
			}
			if (any) break;
		}
		if (!any) {
			return;
		}

		boolean isWhiteFallback = texture.equals(BlockTextureResolver.WHITE_PIXEL);
		int effectiveRgb = isWhiteFallback ? fallbackRgb : tintRgb;
		collector.order(order).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(texture),
			(pose, consumer) -> {
				Vector3f tv = new Vector3f();
				Vector3f tn = new Vector3f();
				for (BatchedPiece bp : batched) {
					for (PolyFace face : bp.piece.faces) {
						if (face.kind != kind || face.verts.size() < 3) {
							continue;
						}
						float shade = computeFaceShade(face.normal, face.kind == FACE_CUT);
						int baseR = Math.round(((effectiveRgb >> 16) & 0xFF) * shade);
						int baseG = Math.round(((effectiveRgb >> 8) & 0xFF) * shade);
						int baseB = Math.round((effectiveRgb & 0xFF) * shade);
						int r = baseR;
						int g = baseG;
						int b = baseB;
						int light = lightCoords;
						if (kind == FACE_CUT && bp.cutFlash > 0.01f) {
							float fl = bp.cutFlash;
							r = Mth.clamp(Math.round(Mth.lerp(fl, (float) baseR, 235.0f)), 0, 255);
							g = Mth.clamp(Math.round(Mth.lerp(fl, (float) baseG, 36.0f)), 0, 255);
							b = Mth.clamp(Math.round(Mth.lerp(fl, (float) baseB, 48.0f)), 0, 255);
							light = 0x00F000F0;
						}
						emitPolygonTransformed(pose, consumer, bp.transform, face, r, g, b, 255, light, tv, tn);
					}
				}
			}
		);
	}

	private static float computeFaceShade(Vec3 normal, boolean isCut) {
		float base;
		if (normal.y > 0.6) {
			base = 1.0f;
		} else if (normal.y < -0.6) {
			base = 0.62f;
		} else if (Math.abs(normal.z) >= Math.abs(normal.x)) {
			base = 0.86f;
		} else {
			base = 0.76f;
		}
		return isCut ? base * 0.84f : base;
	}

	private static void emitPolygonTransformed(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		Matrix4f pieceMat,
		PolyFace face,
		int r, int g, int b, int a,
		int lightCoords,
		Vector3f tv,
		Vector3f tn
	) {
		Vec3 n = face.normal;
		Vec3 uAxis;
		Vec3 vAxis;
		if (Math.abs(n.y) > 0.9) {
			uAxis = new Vec3(1.0, 0.0, 0.0);
			vAxis = new Vec3(0.0, 0.0, n.y > 0 ? 1.0 : -1.0);
		} else {
			Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
			uAxis = worldUp.cross(n).normalize();
			vAxis = n.cross(uAxis).normalize();
		}

		tn.set((float) n.x, (float) n.y, (float) n.z);
		pieceMat.transformDirection(tn);
		if (tn.lengthSquared() > 1.0e-6f) {
			tn.normalize();
		}

		Vec3 v0 = face.verts.get(0);
		for (int i = 1; i + 1 < face.verts.size(); i++) {
			Vec3 v1 = face.verts.get(i);
			Vec3 v2 = face.verts.get(i + 1);
			emitVertexTransformed(pose, consumer, pieceMat, v0, uAxis, vAxis, tn, r, g, b, a, lightCoords, tv);
			emitVertexTransformed(pose, consumer, pieceMat, v1, uAxis, vAxis, tn, r, g, b, a, lightCoords, tv);
			emitVertexTransformed(pose, consumer, pieceMat, v2, uAxis, vAxis, tn, r, g, b, a, lightCoords, tv);
			emitVertexTransformed(pose, consumer, pieceMat, v2, uAxis, vAxis, tn, r, g, b, a, lightCoords, tv);
		}
	}

	private static void emitVertexTransformed(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		Matrix4f pieceMat,
		Vec3 localPos,
		Vec3 uAxis,
		Vec3 vAxis,
		Vector3f tn,
		int r, int g, int b, int a,
		int lightCoords,
		Vector3f tv
	) {
		float u = Mth.clamp((float) localPos.dot(uAxis) + 0.5f, 0.001f, 0.999f);
		float v = Mth.clamp(0.5f - (float) localPos.dot(vAxis), 0.001f, 0.999f);
		tv.set((float) localPos.x, (float) localPos.y, (float) localPos.z);
		pieceMat.transformPosition(tv);
		consumer.addVertex(pose, tv.x, tv.y, tv.z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(lightCoords)
			.setNormal(pose, tn.x, tn.y, tn.z);
	}

	private static List<PolyPiece> getOrBuildPieces(String encoded) {
		List<PolyPiece> cached = MESH_CACHE.get(encoded);
		if (cached != null) {
			return cached;
		}
		List<SlicedBlockEntity.CutPlane> cuts = SlicedBlockEntity.parseCuts(encoded);
		List<PolyPiece> pieces = new ArrayList<>();
		pieces.add(createUnitCubePiece());
		for (SlicedBlockEntity.CutPlane cut : cuts) {
			Vec3 n = new Vec3(cut.nx(), cut.ny(), cut.nz());
			if (n.lengthSqr() < 1.0e-6) {
				continue;
			}
			n = n.normalize();
			List<PolyPiece> nextPieces = new ArrayList<>();
			for (PolyPiece piece : pieces) {
				splitPiece(piece, n, cut.d(), cut.cutTick(), nextPieces);
			}
			pieces = nextPieces;
		}
		MESH_CACHE.put(encoded, pieces);
		return pieces;
	}

	private static void splitPiece(
		PolyPiece piece,
		Vec3 n,
		float d,
		int cutTick,
		List<PolyPiece> out
	) {
		final double eps = 1.0e-4;
		List<PolyFace> frontFaces = new ArrayList<>();
		List<PolyFace> backFaces = new ArrayList<>();
		List<Vec3> capPoints = new ArrayList<>();

		for (PolyFace face : piece.faces) {
			List<Vec3> fVerts = clipPolygon(face.verts, n, d, true, eps, capPoints);
			List<Vec3> bVerts = clipPolygon(face.verts, n, d, false, eps, capPoints);
			if (fVerts.size() >= 3) {
				frontFaces.add(new PolyFace(fVerts, face.normal, face.kind));
			}
			if (bVerts.size() >= 3) {
				backFaces.add(new PolyFace(bVerts, face.normal, face.kind));
			}
		}

		List<Vec3> uniqueCap = deduplicatePoints(capPoints, 1.0e-3);
		if (frontFaces.size() >= 3 && backFaces.size() >= 3 && uniqueCap.size() >= 3) {
			List<Vec3> capBack = sortConvexPolygon(uniqueCap, n);
			List<Vec3> capFront = new ArrayList<>(capBack);
			Collections.reverse(capFront);
			frontFaces.add(new PolyFace(capFront, n.scale(-1.0), FACE_CUT));
			backFaces.add(new PolyFace(capBack, n, FACE_CUT));

			List<SplitStep> frontSplits = new ArrayList<>(piece.splits);
			frontSplits.add(new SplitStep(n, cutTick));
			List<SplitStep> backSplits = new ArrayList<>(piece.splits);
			backSplits.add(new SplitStep(n.scale(-1.0), cutTick));

			out.add(new PolyPiece(frontFaces, frontSplits));
			out.add(new PolyPiece(backFaces, backSplits));
		} else {
			out.add(piece);
		}
	}

	private static List<Vec3> clipPolygon(
		List<Vec3> verts,
		Vec3 n,
		double d,
		boolean keepFront,
		double eps,
		List<Vec3> capPoints
	) {
		List<Vec3> result = new ArrayList<>();
		int count = verts.size();
		if (count < 3) {
			return result;
		}
		for (int i = 0; i < count; i++) {
			Vec3 a = verts.get(i);
			Vec3 b = verts.get((i + 1) % count);
			double da = n.dot(a) - d;
			double db = n.dot(b) - d;
			boolean aIn = keepFront ? (da >= -eps) : (da <= eps);
			boolean bIn = keepFront ? (db >= -eps) : (db <= eps);
			if (Math.abs(da) <= eps) {
				capPoints.add(a);
			}
			if (aIn) {
				addUniqueSequential(result, a, 1.0e-4);
			}
			if ((da > eps && db < -eps) || (da < -eps && db > eps)) {
				double t = da / (da - db);
				Vec3 p = a.add(b.subtract(a).scale(t));
				capPoints.add(p);
				addUniqueSequential(result, p, 1.0e-4);
			}
			if (aIn != bIn && Math.abs(db) <= eps) {
				capPoints.add(b);
			}
		}
		if (result.size() >= 2 && result.get(0).distanceToSqr(result.get(result.size() - 1)) < 1.0e-8) {
			result.remove(result.size() - 1);
		}
		return result;
	}

	private static void addUniqueSequential(List<Vec3> list, Vec3 p, double minDist) {
		if (list.isEmpty() || list.get(list.size() - 1).distanceToSqr(p) > minDist * minDist) {
			list.add(p);
		}
	}

	private static List<Vec3> deduplicatePoints(List<Vec3> points, double minDist) {
		List<Vec3> out = new ArrayList<>();
		double minSq = minDist * minDist;
		for (Vec3 p : points) {
			boolean dup = false;
			for (Vec3 existing : out) {
				if (existing.distanceToSqr(p) <= minSq) {
					dup = true;
					break;
				}
			}
			if (!dup) {
				out.add(p);
			}
		}
		return out;
	}

	private static List<Vec3> sortConvexPolygon(List<Vec3> pts, Vec3 normal) {
		Vec3 centroid = Vec3.ZERO;
		for (Vec3 p : pts) {
			centroid = centroid.add(p);
		}
		centroid = centroid.scale(1.0 / pts.size());
		Vec3 upRef = Math.abs(normal.y) > 0.9 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 b1 = upRef.cross(normal).normalize();
		Vec3 b2 = normal.cross(b1).normalize();
		final Vec3 center = centroid;
		List<Vec3> sorted = new ArrayList<>(pts);
		sorted.sort(Comparator.comparingDouble(p -> {
			Vec3 rel = p.subtract(center);
			return Math.atan2(rel.dot(b2), rel.dot(b1));
		}));
		if (sorted.size() >= 3) {
			Vec3 e1 = sorted.get(1).subtract(sorted.get(0));
			Vec3 e2 = sorted.get(2).subtract(sorted.get(0));
			if (e1.cross(e2).dot(normal) < 0.0) {
				Collections.reverse(sorted);
			}
		}
		return sorted;
	}

	private static PolyPiece createUnitCubePiece() {
		double h = 0.5;
		List<PolyFace> faces = new ArrayList<>(6);
		faces.add(new PolyFace(List.of(
			new Vec3(-h, h, h), new Vec3(h, h, h), new Vec3(h, h, -h), new Vec3(-h, h, -h)
		), new Vec3(0.0, 1.0, 0.0), FACE_TOP));
		faces.add(new PolyFace(List.of(
			new Vec3(-h, -h, -h), new Vec3(h, -h, -h), new Vec3(h, -h, h), new Vec3(-h, -h, h)
		), new Vec3(0.0, -1.0, 0.0), FACE_BOTTOM));
		faces.add(new PolyFace(List.of(
			new Vec3(-h, -h, h), new Vec3(h, -h, h), new Vec3(h, h, h), new Vec3(-h, h, h)
		), new Vec3(0.0, 0.0, 1.0), FACE_SIDE));
		faces.add(new PolyFace(List.of(
			new Vec3(h, -h, -h), new Vec3(-h, -h, -h), new Vec3(-h, h, -h), new Vec3(h, h, -h)
		), new Vec3(0.0, 0.0, -1.0), FACE_SIDE));
		faces.add(new PolyFace(List.of(
			new Vec3(h, -h, h), new Vec3(h, -h, -h), new Vec3(h, h, -h), new Vec3(h, h, h)
		), new Vec3(1.0, 0.0, 0.0), FACE_SIDE));
		faces.add(new PolyFace(List.of(
			new Vec3(-h, -h, -h), new Vec3(-h, -h, h), new Vec3(-h, h, h), new Vec3(-h, h, -h)
		), new Vec3(-1.0, 0.0, 0.0), FACE_SIDE));
		return new PolyPiece(faces, List.of());
	}
}
