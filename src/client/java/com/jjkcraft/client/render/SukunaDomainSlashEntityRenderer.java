package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.SukunaDomainSlashEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class SukunaDomainSlashEntityRenderer extends EntityRenderer<SukunaDomainSlashEntity, SukunaDomainSlashEntityRenderer.DomainSlashRenderState> {
	private static final Identifier SLASH_TEX = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	public static class DomainSlashRenderState extends EntityRenderState {
		public float yaw;
		public float pitch;
		public float roll;
		public float length;
		public float ageTicks;
		public float partialTick;
		public int style;
		public double entityX;
		public double entityY;
		public double entityZ;
	}

	public SukunaDomainSlashEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(SukunaDomainSlashEntity entity) {
		return false;
	}

	@Override
	public DomainSlashRenderState createRenderState() {
		return new DomainSlashRenderState();
	}

	@Override
	public void extractRenderState(SukunaDomainSlashEntity entity, DomainSlashRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yaw = entity.getSlashYaw();
		state.pitch = entity.getSlashPitch();
		state.roll = entity.getRollAngle();
		state.length = entity.getSlashLength();
		state.ageTicks = entity.getAgeTicks() + partialTick;
		state.partialTick = partialTick;
		state.style = entity.getSlashStyle();
		state.entityX = entity.getX();
		state.entityY = entity.getY();
		state.entityZ = entity.getZ();
	}

	@Override
	public void submit(
		DomainSlashRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);

		// Garantir l'affichage des blocs qui tombent et se recoupent même si le Sanctuaire est derrière la caméra
		DomainSlicedBlockClient.tryRenderForFrame(
			state.entityX,
			state.entityY,
			state.entityZ,
			state.partialTick,
			poseStack,
			collector
		);

		float life = Mth.clamp(state.ageTicks / SukunaDomainSlashEntity.LIFE_TICKS, 0.0f, 1.0f);
		float sweepHead = Mth.clamp(state.ageTicks / 2.6f, 0.20f, 1.0f);
		float sweepTail = Mth.clamp((state.ageTicks - 6.5f) / 7.5f, 0.0f, 0.92f);
		if (sweepHead <= sweepTail + 0.03f) {
			return;
		}

		float fade = 1.0f - Math.max(0.0f, life - 0.45f) / 0.55f * 0.72f;
		int rimAlpha = Math.round(240.0f * fade);
		int coreAlpha = Math.round(255.0f * fade);
		float halfW = state.length * 0.5f;
		// Les lignes très longues (> 128) sont les lointaines : plus épaisses pour rester visibles de loin
		float thickBase = state.length > 128.0f ? 0.25f : (state.length > 26.0f ? 0.15f : (state.length > 14.0f ? 0.135f : 0.105f));
		float halfH = thickBase * (1.0f - life * 0.38f);
		// Ligne bien droite (plus de courbure) : une droite de la réalité qui est tranchée
		float arcDepth = 0.0f;

		final int r, g, b;
		if (state.style == 1) {
			r = 255; g = 248; b = 246;
		} else if (state.style == 2) {
			r = 255; g = 112; b = 28;
		} else {
			r = 238; g = 20; b = 38;
		}

		emitSingleSlash(poseStack, collector, state.yaw, state.pitch, state.roll, halfW, halfH, arcDepth, sweepTail, sweepHead, r, g, b, rimAlpha, coreAlpha, 0);
		if (state.style == 3) {
			emitSingleSlash(poseStack, collector, state.yaw + 22.0f, -state.pitch * 0.7f, state.roll + 1.18f, halfW * 0.88f, halfH * 0.92f, arcDepth, sweepTail, sweepHead, 255, 244, 244, rimAlpha, coreAlpha, 2);
		}
	}

	private static void emitSingleSlash(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		float yawDeg,
		float pitchDeg,
		float rollRad,
		float halfW,
		float halfH,
		float arcDepth,
		float sweepTail,
		float sweepHead,
		int r, int g, int b,
		int rimAlpha,
		int coreAlpha,
		int orderBase
	) {
		poseStack.pushPose();
		poseStack.mulPose(
			new Matrix4f()
				.rotateY((float) Math.toRadians(-yawDeg))
				.rotateX((float) Math.toRadians(pitchDeg))
				.rotateZ(-rollRad)
		);

		collector.order(orderBase).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucentEmissive(SLASH_TEX),
			(pose, consumer) -> emitCrossedArc(pose, consumer, halfW * 1.07f, halfH * 1.65f, arcDepth, sweepTail, sweepHead, r, g, b, rimAlpha)
		);
		collector.order(orderBase + 1).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(SLASH_TEX),
			(pose, consumer) -> emitCrossedArc(pose, consumer, halfW, halfH * 0.72f, arcDepth, sweepTail, sweepHead, 6, 3, 8, coreAlpha)
		);

		poseStack.popPose();
	}

	private static void emitCrossedArc(
		PoseStack.Pose pose, VertexConsumer c,
		float halfW, float halfH, float arcDepth,
		float sweepTail, float sweepHead,
		int r, int g, int b, int a
	) {
		int segs = 10;
		for (int i = 0; i < segs; i++) {
			float t0 = i / (float) segs;
			float t1 = (i + 1) / (float) segs;
			float u0 = Mth.lerp(t0, sweepTail, sweepHead);
			float u1 = Mth.lerp(t1, sweepTail, sweepHead);
			float n0 = u0 * 2.0f - 1.0f;
			float n1 = u1 * 2.0f - 1.0f;
			float x0 = n0 * halfW;
			float x1 = n1 * halfW;
			float z0 = (1.0f - n0 * n0) * arcDepth;
			float z1 = (1.0f - n1 * n1) * arcDepth;
			// Épaisseur constante sur presque toute la ligne, bouts pointus (fin de la ligne ET tête qui avance)
			float h0 = halfH * lineProfile(t0, u0);
			float h1 = halfH * lineProfile(t1, u1);

			// Plan vertical
			addQuadDoubleSided(pose, c, x0, -h0, z0, x1, -h1, z1, x1, h1, z1, x0, h0, z0, u0, u1, r, g, b, a);
			// Plan horizontal croisé en "+" (toujours visible peu importe l'angle de vue)
			addQuadDoubleSided(pose, c, x0, 0f, z0 - h0, x1, 0f, z1 - h1, x1, 0f, z1 + h1, x0, 0f, z0 + h0, u0, u1, r, g, b, a);
		}
	}

	private static float lineProfile(float t, float u) {
		float local = Mth.clamp(Math.min(t, 1.0f - t) * 6.0f, 0.10f, 1.0f);
		float absolute = Mth.clamp(Math.min(u, 1.0f - u) * 12.0f, 0.10f, 1.0f);
		return Math.min(local, absolute);
	}

	private static void addQuadDoubleSided(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float u0, float u1,
		int r, int g, int b, int a
	) {
		addV(pose, c, x0, y0, z0, u0, 1f, 0, 1, 0, r, g, b, a);
		addV(pose, c, x1, y1, z1, u1, 1f, 0, 1, 0, r, g, b, a);
		addV(pose, c, x2, y2, z2, u1, 0f, 0, 1, 0, r, g, b, a);
		addV(pose, c, x3, y3, z3, u0, 0f, 0, 1, 0, r, g, b, a);

		addV(pose, c, x1, y1, z1, u1, 1f, 0, -1, 0, r, g, b, a);
		addV(pose, c, x0, y0, z0, u0, 1f, 0, -1, 0, r, g, b, a);
		addV(pose, c, x3, y3, z3, u0, 0f, 0, -1, 0, r, g, b, a);
		addV(pose, c, x2, y2, z2, u1, 0f, 0, -1, 0, r, g, b, a);
	}

	private static void addV(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v, float nx, float ny, float nz, int r, int g, int b, int a) {
		c.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, nx, ny, nz);
	}
}
