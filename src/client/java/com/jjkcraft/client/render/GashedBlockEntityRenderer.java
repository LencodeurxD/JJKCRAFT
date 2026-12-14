package com.jjkcraft.client.render;

import com.jjkcraft.entity.GashedBlockEntity;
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
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class GashedBlockEntityRenderer extends EntityRenderer<GashedBlockEntity, GashedBlockRenderState> {
	private static final double FACE_INSET_BOUND = 0.455;

	public GashedBlockEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public GashedBlockRenderState createRenderState() {
		return new GashedBlockRenderState();
	}

	@Override
	public void extractRenderState(GashedBlockEntity entity, GashedBlockRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.gashesEncoded = entity.getGashesEncoded();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.closing = entity.isClosing();
		Level level = entity.level();
		BlockPos basePos = BlockPos.containing(entity.getX(), entity.getY() + 0.5, entity.getZ());
		for (int axis = 0; axis < 3; axis++) {
			for (int signIdx = 0; signIdx < 2; signIdx++) {
				int sign = signIdx == 0 ? -1 : 1;
				Direction dir = toDirection(axis, sign);
				BlockPos faceAirPos = basePos.relative(dir);
				int blockL = level != null ? level.getBrightness(LightLayer.BLOCK, faceAirPos) : 15;
				int skyL = level != null ? level.getBrightness(LightLayer.SKY, faceAirPos) : 15;
				state.faceLightCoords[axis * 2 + signIdx] = (skyL << 20) | (blockL << 4);
			}
		}
	}

	private static float smooth(float t) {
		return t * t * (3.0f - 2.0f * t);
	}

	private static Direction toDirection(int axis, int sign) {
		if (axis == 0) {
			return sign < 0 ? Direction.WEST : Direction.EAST;
		}
		if (axis == 1) {
			return sign < 0 ? Direction.DOWN : Direction.UP;
		}
		return sign < 0 ? Direction.NORTH : Direction.SOUTH;
	}

	@Override
	public void submit(
		GashedBlockRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		if (state.gashesEncoded.isEmpty()) {
			return;
		}

		List<GashedBlockEntity.GashMark> gashes = GashedBlockEntity.parseGashes(state.gashesEncoded);
		if (gashes.isEmpty()) {
			return;
		}

		float fade = state.ageTicks > 370.0f
			? Mth.clamp(1.0f - (state.ageTicks - 370.0f) / 30.0f, 0.0f, 1.0f)
			: 1.0f;
		float widthScale = 1.0f;
		if (state.closing) {
			// Entaille qui s'ouvre vite (0 -> 2,5 ticks), reste ouverte un instant, puis se referme (tick 5 -> 15).
			float open = smooth(Mth.clamp(state.ageTicks / 2.5f, 0.0f, 1.0f));
			float close = 1.0f - smooth(Mth.clamp((state.ageTicks - 5.0f) / 10.0f, 0.0f, 1.0f));
			widthScale = 2.6f * open * close;
			fade = Mth.clamp(close * 4.0f, 0.0f, 1.0f);
			if (widthScale < 0.03f) {
				return;
			}
		}
		final float lineWidthScale = widthScale;
		int coreAlpha = Math.round(235.0f * fade);
		int rimAlpha = Math.round(130.0f * fade);
		if (coreAlpha <= 4) {
			return;
		}

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.5f, 0.0f);

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(BlockTextureResolver.WHITE_PIXEL),
			(pose, consumer) -> {
				for (GashedBlockEntity.GashMark gash : gashes) {
					Vec3 n = new Vec3(gash.nx(), gash.ny(), gash.nz());
					if (n.lengthSqr() < 1.0e-6) {
						continue;
					}
					n = n.normalize();
					int axis = gash.faceAxis();
					int sign = gash.faceSign();
					int faceIdx = axis * 2 + (sign >= 0 ? 1 : 0);
					int lightCoords = state.faceLightCoords[faceIdx];
					Vec3 faceNormal = axis == 0
						? new Vec3(sign, 0.0, 0.0)
						: (axis == 1 ? new Vec3(0.0, sign, 0.0) : new Vec3(0.0, 0.0, sign));
					emitFaceSegment(pose, consumer, axis, sign * 0.5, faceNormal, n, gash.d(), coreAlpha, rimAlpha, lightCoords, lineWidthScale);
				}
			}
		);

		poseStack.popPose();
	}

	private static void emitFaceSegment(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		int axis,
		double coord,
		Vec3 faceNormal,
		Vec3 n,
		double d,
		int coreAlpha,
		int rimAlpha,
		int lightCoords,
		float widthScale
	) {
		double nAx = axis == 0 ? n.x : (axis == 1 ? n.y : n.z);
		double nu = axis == 0 ? n.y : (axis == 1 ? n.x : n.x);
		double nv = axis == 0 ? n.z : (axis == 1 ? n.z : n.y);
		double rhs = d - nAx * coord;

		// Ne jamais dessiner sur une face presque parallèle à l'angle du slash
		double planeLen = Math.hypot(nu, nv);
		if (planeLen < 0.08) {
			return;
		}

		List<double[]> pts2d = new ArrayList<>(4);
		final double eps = 1.0e-4;
		if (Math.abs(nv) > eps) {
			addIfInSquare(pts2d, -FACE_INSET_BOUND, (rhs - nu * -FACE_INSET_BOUND) / nv, eps);
			addIfInSquare(pts2d, FACE_INSET_BOUND, (rhs - nu * FACE_INSET_BOUND) / nv, eps);
		}
		if (Math.abs(nu) > eps) {
			addIfInSquare(pts2d, (rhs - nv * -FACE_INSET_BOUND) / nu, -FACE_INSET_BOUND, eps);
			addIfInSquare(pts2d, (rhs - nv * FACE_INSET_BOUND) / nu, FACE_INSET_BOUND, eps);
		}

		List<Vec3> pts3d = new ArrayList<>();
		for (double[] uv : pts2d) {
			Vec3 p = to3D(axis, coord, uv[0], uv[1]);
			boolean dup = false;
			for (Vec3 ex : pts3d) {
				if (ex.distanceToSqr(p) < 1.0e-6) {
					dup = true;
					break;
				}
			}
			if (!dup) {
				pts3d.add(p);
			}
		}
		if (pts3d.size() < 2) {
			return;
		}

		Vec3 a = pts3d.get(0);
		Vec3 b = pts3d.get(1);
		double bestSq = a.distanceToSqr(b);
		for (int i = 0; i < pts3d.size(); i++) {
			for (int j = i + 1; j < pts3d.size(); j++) {
				double sq = pts3d.get(i).distanceToSqr(pts3d.get(j));
				if (sq > bestSq) {
					bestSq = sq;
					a = pts3d.get(i);
					b = pts3d.get(j);
				}
			}
		}
		if (bestSq < 0.01) {
			return;
		}

		// Raccourcit légèrement les pointes pour rester bien à l'intérieur de la face du bloc
		Vec3 mid = a.add(b).scale(0.5);
		a = mid.add(a.subtract(mid).scale(0.86));
		b = mid.add(b.subtract(mid).scale(0.86));

		Vec3 dir = b.subtract(a).normalize();
		Vec3 perp = faceNormal.cross(dir).normalize();

		Vec3 aRim = a.add(faceNormal.scale(0.0035));
		Vec3 bRim = b.add(faceNormal.scale(0.0035));
		emitStripQuad(pose, consumer, aRim, bRim, perp, faceNormal, 0.048f * widthScale, 225, 232, 240, rimAlpha, lightCoords);

		Vec3 aCore = a.add(faceNormal.scale(0.0055));
		Vec3 bCore = b.add(faceNormal.scale(0.0055));
		emitStripQuad(pose, consumer, aCore, bCore, perp, faceNormal, 0.026f * widthScale, 14, 16, 22, coreAlpha, lightCoords);
	}

	private static void emitStripQuad(
		PoseStack.Pose pose,
		VertexConsumer consumer,
		Vec3 a, Vec3 b,
		Vec3 perp,
		Vec3 faceNormal,
		float halfWidth,
		int r, int g, int bCol, int alpha,
		int lightCoords
	) {
		Vec3 p1 = a.subtract(perp.scale(halfWidth));
		Vec3 p2 = b.subtract(perp.scale(halfWidth));
		Vec3 p3 = b.add(perp.scale(halfWidth));
		Vec3 p4 = a.add(perp.scale(halfWidth));

		Vec3 e1 = p2.subtract(p1);
		Vec3 e2 = p4.subtract(p1);
		if (e1.cross(e2).dot(faceNormal) < 0.0) {
			addV(pose, consumer, p1, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p4, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p3, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p2, faceNormal, r, g, bCol, alpha, lightCoords);
		} else {
			addV(pose, consumer, p1, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p2, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p3, faceNormal, r, g, bCol, alpha, lightCoords);
			addV(pose, consumer, p4, faceNormal, r, g, bCol, alpha, lightCoords);
		}
	}

	private static void addV(PoseStack.Pose pose, VertexConsumer c, Vec3 p, Vec3 n, int r, int g, int b, int a, int lightCoords) {
		c.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
			.setColor(r, g, b, a)
			.setUv(0.5f, 0.5f)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(lightCoords)
			.setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}

	private static void addIfInSquare(List<double[]> out, double u, double v, double eps) {
		if (u >= -FACE_INSET_BOUND - eps && u <= FACE_INSET_BOUND + eps
				&& v >= -FACE_INSET_BOUND - eps && v <= FACE_INSET_BOUND + eps) {
			out.add(new double[]{
				Mth.clamp(u, -FACE_INSET_BOUND, FACE_INSET_BOUND),
				Mth.clamp(v, -FACE_INSET_BOUND, FACE_INSET_BOUND)
			});
		}
	}

	private static Vec3 to3D(int axis, double coord, double u, double v) {
		if (axis == 0) {
			return new Vec3(coord, u, v);
		}
		if (axis == 1) {
			return new Vec3(u, coord, v);
		}
		return new Vec3(u, v, coord);
	}
}
