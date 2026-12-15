package com.jjkcraft.client.render;

import com.jjkcraft.parameter.BlackKnifeParameters;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Look du Roaring Knight (Deltarune) avec de vrais shaders (voir BlackKnifePipelines) :
 * - le corps est redessine en noir pur avec visiere blanche fine style Roaring Knight ;
 * - un contour blanc tres fin (0.35 px) repousse derriere tout le modele forme la bordure exterieure ;
 * - une trainee d'echos figes apparait en continu derriere le joueur (~10/s, duree 1s, recul 2 blocs).
 */
public class BlackKnifeRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final float SKIN_SIZE = 64.0f;
	/** Marge sous-pixel sur les UV pour ne jamais deborder sur les bords transparents de la texture. */
	private static final float UV_INSET = 0.02f;
	/** Couche interne : assez au-dessus du modele vanilla (0.18 px) pour ne jamais laisser voir le skin. */
	private static final float INNER_INFLATE = 0.18f;
	/** Couche externe (chapeau, veste, manches, pantalon) : couvre entierement la couche +0.25 px du jeu. */
	private static final float OUTER_INFLATE = 0.26f;
	/** UV garantis dans la zone interne (isInnerLayer == true) pour les rubans de silhouette des echos. */
	private static final float ECHO_INNER_UV = 8.5f / SKIN_SIZE;
	private static final int MAX_ECHOES_PER_ENTITY = 140;

	private static final class LimbPose {
		final float x, y, z;
		final float xRot, yRot, zRot;

		LimbPose(ModelPart part) {
			this.x = part.x;
			this.y = part.y;
			this.z = part.z;
			this.xRot = part.xRot;
			this.yRot = part.yRot;
			this.zRot = part.zRot;
		}

		void applyTo(Matrix4f mat) {
			mat.translate(this.x / 16.0f, this.y / 16.0f, this.z / 16.0f);
			if (this.xRot != 0.0f || this.yRot != 0.0f || this.zRot != 0.0f) {
				mat.rotate(new Quaternionf().rotationZYX(this.zRot, this.yRot, this.xRot));
			}
		}
	}

	private static final class EchoSnapshot {
		final double worldX, worldY, worldZ;
		final float bodyYawDeg;
		final float backX, backZ;
		final boolean slim;
		final float spawnClockSec;
		final LimbPose head, body, rightArm, leftArm, rightLeg, leftLeg;

		EchoSnapshot(
			double worldX, double worldY, double worldZ,
			float bodyYawDeg, boolean slim, float spawnClockSec,
			PlayerModel model
		) {
			this.worldX = worldX;
			this.worldY = worldY;
			this.worldZ = worldZ;
			this.bodyYawDeg = bodyYawDeg;
			float yawRad = bodyYawDeg * Mth.DEG_TO_RAD;
			// En repere Minecraft, l'avant est (-sin, cos), donc derriere le joueur = (+sin, -cos)
			this.backX = Mth.sin(yawRad);
			this.backZ = -Mth.cos(yawRad);
			this.slim = slim;
			this.spawnClockSec = spawnClockSec;
			this.head = new LimbPose(model.head);
			this.body = new LimbPose(model.body);
			this.rightArm = new LimbPose(model.rightArm);
			this.leftArm = new LimbPose(model.leftArm);
			this.rightLeg = new LimbPose(model.rightLeg);
			this.leftLeg = new LimbPose(model.leftLeg);
		}
	}

	private static final class EchoRenderEntry {
		final Matrix4f[] limbMats;
		final boolean slim;
		final int bodyAlpha;
		final int outlineAlpha;
		final float camDistSq;

		EchoRenderEntry(Matrix4f[] limbMats, boolean slim, int bodyAlpha, int outlineAlpha, float camDistSq) {
			this.limbMats = limbMats;
			this.slim = slim;
			this.bodyAlpha = bodyAlpha;
			this.outlineAlpha = outlineAlpha;
			this.camDistSq = camDistSq;
		}
	}

	private static final Map<Integer, List<EchoSnapshot>> ECHOES_BY_ENTITY = new HashMap<>();
	private static final Map<Integer, Float> LAST_SPAWN_CLOCK = new HashMap<>();
	private static long lastWallNs = 0L;
	private static float simClockSec = 0.0f;

	private static float advanceClock() {
		long now = System.nanoTime();
		if (lastWallNs == 0L) {
			lastWallNs = now;
			return simClockSec;
		}
		float dt = (now - lastWallNs) * 1.0e-9f;
		lastWallNs = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			ECHOES_BY_ENTITY.clear();
			LAST_SPAWN_CLOCK.clear();
			return simClockSec;
		}
		if (!mc.isPaused()) {
			simClockSec += Mth.clamp(dt, 0.0f, 0.1f);
		}
		return simClockSec;
	}

	public BlackKnifeRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		AvatarRenderState state,
		float yRot,
		float xRot
	) {
		if (!Boolean.TRUE.equals(state.getData(BlackKnifeRender.ACTIVE_KEY))) {
			return;
		}
		Identifier skin = state.getData(BlackKnifeRender.SKIN_KEY);
		if (skin == null) {
			return;
		}

		PlayerModel model = this.getParentModel();
		boolean slim = BlackKnifeParameters.SLIM_ARMS;

		Integer entityId = state.getData(BlackKnifeRender.ENTITY_ID_KEY);
		Float bodyYaw = state.getData(BlackKnifeRender.BODY_YAW_KEY);
		if (entityId != null && bodyYaw != null) {
			recordEchoIfDue(entityId, state.x, state.y, state.z, bodyYaw, slim, model);
		}

		RenderType body = BlackKnifePipelines.bodyType(skin);
		RenderType hull = BlackKnifePipelines.hullType(skin);

		float rArmX = slim ? -2.0f : -3.0f;
		float armW = slim ? 3.0f : 4.0f;

		// 1. Contour blanc exterieur fin (order 0 -> toujours rendu avant le corps noir 1..2 et avant les echos 3)
		float o = BlackKnifeParameters.OUTLINE_THICKNESS_PX;
		float innerHull = INNER_INFLATE + o;
		box(poseStack, collector, hull, model.head, 0, -4, -8, -4, 8, 8, 8, 0, 0, innerHull);
		box(poseStack, collector, hull, model.body, 0, -4, 0, -2, 8, 12, 4, 16, 16, innerHull);
		box(poseStack, collector, hull, model.rightArm, 0, rArmX, -2, -2, armW, 12, 4, 40, 16, innerHull);
		box(poseStack, collector, hull, model.leftArm, 0, -1, -2, -2, armW, 12, 4, 32, 48, innerHull);
		box(poseStack, collector, hull, model.rightLeg, 0, -2, 0, -2, 4, 12, 4, 0, 16, innerHull);
		box(poseStack, collector, hull, model.leftLeg, 0, -2, 0, -2, 4, 12, 4, 16, 48, innerHull);

		// Contour de la couche externe (chapeau, veste, manches, pantalon) uniquement la ou le skin est opaque
		box(poseStack, collector, hull, model.head, 0, -4, -8, -4, 8, 8, 8, 32, 0, 0.5f + OUTER_INFLATE + o);
		box(poseStack, collector, hull, model.body, 0, -4, 0, -2, 8, 12, 4, 16, 32, 0.25f + OUTER_INFLATE + o);
		box(poseStack, collector, hull, model.rightArm, 0, rArmX, -2, -2, armW, 12, 4, 40, 32, 0.25f + OUTER_INFLATE + o);
		box(poseStack, collector, hull, model.leftArm, 0, -1, -2, -2, armW, 12, 4, 48, 48, 0.25f + OUTER_INFLATE + o);
		box(poseStack, collector, hull, model.rightLeg, 0, -2, 0, -2, 4, 12, 4, 0, 32, 0.25f + OUTER_INFLATE + o);
		box(poseStack, collector, hull, model.leftLeg, 0, -2, 0, -2, 4, 12, 4, 0, 48, 0.25f + OUTER_INFLATE + o);

		// 2. Peau (couche interne du skin : noir pur + visiere Roaring Knight)
		box(poseStack, collector, body, model.head, 1, -4, -8, -4, 8, 8, 8, 0, 0, INNER_INFLATE);
		box(poseStack, collector, body, model.body, 1, -4, 0, -2, 8, 12, 4, 16, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.rightArm, 1, rArmX, -2, -2, armW, 12, 4, 40, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.leftArm, 1, -1, -2, -2, armW, 12, 4, 32, 48, INNER_INFLATE);
		box(poseStack, collector, body, model.rightLeg, 1, -2, 0, -2, 4, 12, 4, 0, 16, INNER_INFLATE);
		box(poseStack, collector, body, model.leftLeg, 1, -2, 0, -2, 4, 12, 4, 16, 48, INNER_INFLATE);

		// 3. Vetements (couche externe du skin : chapeau, veste, manches, pantalon)
		box(poseStack, collector, body, model.head, 2, -4, -8, -4, 8, 8, 8, 32, 0, 0.5f + OUTER_INFLATE);
		box(poseStack, collector, body, model.body, 2, -4, 0, -2, 8, 12, 4, 16, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.rightArm, 2, rArmX, -2, -2, armW, 12, 4, 40, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.leftArm, 2, -1, -2, -2, armW, 12, 4, 48, 48, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.rightLeg, 2, -2, 0, -2, 4, 12, 4, 0, 32, 0.25f + OUTER_INFLATE);
		box(poseStack, collector, body, model.leftLeg, 2, -2, 0, -2, 4, 12, 4, 0, 48, 0.25f + OUTER_INFLATE);
	}

	private static void recordEchoIfDue(
		int entityId, double worldX, double worldY, double worldZ,
		float bodyYawDeg, boolean slim, PlayerModel model
	) {
		float now = advanceClock();
		if (!BlackKnifeParameters.ECHO_ENABLED || BlackKnifeParameters.ECHO_SPAWN_PER_SECOND <= 0.0f) {
			ECHOES_BY_ENTITY.remove(entityId);
			LAST_SPAWN_CLOCK.remove(entityId);
			return;
		}
		float interval = 1.0f / BlackKnifeParameters.ECHO_SPAWN_PER_SECOND;
		Float prevSpawn = LAST_SPAWN_CLOCK.get(entityId);
		if (prevSpawn != null && (now - prevSpawn) < interval) {
			return;
		}
		LAST_SPAWN_CLOCK.put(entityId, now);
		List<EchoSnapshot> list = ECHOES_BY_ENTITY.computeIfAbsent(entityId, k -> new ArrayList<>());
		if (list.size() >= MAX_ECHOES_PER_ENTITY) {
			list.remove(0);
		}
		list.add(new EchoSnapshot(worldX, worldY, worldZ, bodyYawDeg, slim, now, model));
	}

	/** Dessine en espace monde tous les echos figes derriere le joueur (appele au TAIL de LivingEntityRenderer.submit). */
	public static void submitEchoes(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		LivingEntityRenderState state
	) {
		if (!BlackKnifeParameters.ECHO_ENABLED) {
			return;
		}
		Integer entityId = state.getData(BlackKnifeRender.ENTITY_ID_KEY);
		Identifier skin = state.getData(BlackKnifeRender.SKIN_KEY);
		if (entityId == null || skin == null) {
			return;
		}
		List<EchoSnapshot> list = ECHOES_BY_ENTITY.get(entityId);
		if (list == null || list.isEmpty()) {
			return;
		}

		float now = advanceClock();
		float lifetime = Math.max(0.1f, BlackKnifeParameters.ECHO_LIFETIME_SECONDS);
		float travel = BlackKnifeParameters.ECHO_TRAVEL_BLOCKS;
		Matrix4f camFromEntity = poseStack.last().pose();
		Vector3f camPos = new Vector3f();
		List<EchoRenderEntry> entries = new ArrayList<>(list.size());

		Iterator<EchoSnapshot> it = list.iterator();
		while (it.hasNext()) {
			EchoSnapshot echo = it.next();
			float age = now - echo.spawnClockSec;
			if (age < 0.0f || age >= lifetime) {
				it.remove();
				continue;
			}
			double dxSpawn = echo.worldX - state.x;
			double dySpawn = echo.worldY - state.y;
			double dzSpawn = echo.worldZ - state.z;
			if (dxSpawn * dxSpawn + dySpawn * dySpawn + dzSpawn * dzSpawn > 4096.0) {
				it.remove();
				continue;
			}

			float progress = Mth.clamp(age / lifetime, 0.0f, 1.0f);
			float dist = progress * travel;
			// Laisse l'echo se detacher un minimum du joueur pour ne pas z-fighter ou le recouvrir sur place
			if (travel > 0.25f && dist < 0.12f) {
				continue;
			}

			float fade = 1.0f - progress;
			int bodyAlpha = Math.round(255.0f * BlackKnifeParameters.ECHO_BODY_ALPHA * fade);
			int outlineAlpha = Math.round(255.0f * BlackKnifeParameters.ECHO_OUTLINE_ALPHA * fade);
			if (outlineAlpha <= 2 && bodyAlpha <= 2) {
				continue;
			}

			float relX = (float) (echo.worldX + echo.backX * dist - state.x);
			float relY = (float) (echo.worldY - state.y);
			float relZ = (float) (echo.worldZ + echo.backZ * dist - state.z);
			camFromEntity.transformPosition(relX, relY + 0.9f, relZ, camPos);
			float camDistSq = camPos.lengthSquared();

			Matrix4f root = new Matrix4f()
				.translate(relX, relY, relZ)
				.rotateY((180.0f - echo.bodyYawDeg) * Mth.DEG_TO_RAD)
				.scale(-0.9375f, -0.9375f, 0.9375f)
				.translate(0.0f, -1.501f, 0.0f);

			Matrix4f[] limbMats = new Matrix4f[6];
			LimbPose[] limbs = new LimbPose[] {
				echo.head, echo.body, echo.rightArm, echo.leftArm, echo.rightLeg, echo.leftLeg
			};
			for (int i = 0; i < 6; i++) {
				Matrix4f lm = new Matrix4f(root);
				limbs[i].applyTo(lm);
				limbMats[i] = lm;
			}
			entries.add(new EchoRenderEntry(limbMats, echo.slim, bodyAlpha, outlineAlpha, camDistSq));
		}

		if (entries.isEmpty()) {
			return;
		}

		// Tri peintre : du plus eloigne au plus proche de la camera pour preserver la profondeur du joueur et entre echos
		entries.sort((a, b) -> Float.compare(b.camDistSq, a.camDistSq));

		float outlinePx = BlackKnifeParameters.OUTLINE_THICKNESS_PX;
		RenderType echoType = BlackKnifePipelines.echoType(skin);

		// Echos rendus APRES le joueur (order 3) : contour blanc + corps noir a opacite egale dans le meme RenderType
		collector.order(3).submitCustomGeometry(poseStack, echoType, (pose, c) -> {
			Matrix4f camFromPlayer = pose.pose();
			Matrix4f camFromPlayerInv = new Matrix4f(camFromPlayer).invert();
			for (EchoRenderEntry entry : entries) {
				float rArmX = entry.slim ? -2.0f : -3.0f;
				float armW = entry.slim ? 3.0f : 4.0f;
				if (entry.outlineAlpha > 2) {
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[0], -4, -8, -4, 8, 8, 8, INNER_INFLATE, outlinePx, entry.outlineAlpha);
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[1], -4, 0, -2, 8, 12, 4, INNER_INFLATE, outlinePx, entry.outlineAlpha);
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[2], rArmX, -2, -2, armW, 12, 4, INNER_INFLATE, outlinePx, entry.outlineAlpha);
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[3], -1, -2, -2, armW, 12, 4, INNER_INFLATE, outlinePx, entry.outlineAlpha);
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[4], -2, 0, -2, 4, 12, 4, INNER_INFLATE, outlinePx, entry.outlineAlpha);
					emitEchoSilhouette(pose, c, camFromPlayer, camFromPlayerInv, entry.limbMats[5], -2, 0, -2, 4, 12, 4, INNER_INFLATE, outlinePx, entry.outlineAlpha);
				}
				if (entry.bodyAlpha > 2) {
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[0], -4, -8, -4, 8, 8, 8, INNER_INFLATE, entry.bodyAlpha);
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[1], -4, 0, -2, 8, 12, 4, INNER_INFLATE, entry.bodyAlpha);
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[2], rArmX, -2, -2, armW, 12, 4, INNER_INFLATE, entry.bodyAlpha);
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[3], -1, -2, -2, armW, 12, 4, INNER_INFLATE, entry.bodyAlpha);
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[4], -2, 0, -2, 4, 12, 4, INNER_INFLATE, entry.bodyAlpha);
					emitEchoBox(pose, c, camFromPlayer, entry.limbMats[5], -2, 0, -2, 4, 12, 4, INNER_INFLATE, entry.bodyAlpha);
				}
			}
		});
	}

	private static void emitEchoBox(
		PoseStack.Pose pose, VertexConsumer c, Matrix4f camFromPlayer, Matrix4f relMat,
		float x, float y, float z, float w, float h, float d,
		float inflate, int alpha
	) {
		float px = 1.0f / 16.0f;
		float x0 = (x - inflate) * px;
		float x1 = (x + w + inflate) * px;
		float y0 = (y - inflate) * px;
		float y1 = (y + h + inflate) * px;
		float z0 = (z - inflate) * px;
		float z1 = (z + d + inflate) * px;

		Matrix4f camMat = new Matrix4f(camFromPlayer).mul(relMat);
		Vector3f c0 = camMat.transformPosition(x0, y0, z0, new Vector3f());
		Vector3f c1 = camMat.transformPosition(x1, y0, z0, new Vector3f());
		Vector3f c2 = camMat.transformPosition(x0, y1, z0, new Vector3f());
		Vector3f c3 = camMat.transformPosition(x1, y1, z0, new Vector3f());
		Vector3f c4 = camMat.transformPosition(x0, y0, z1, new Vector3f());
		Vector3f c5 = camMat.transformPosition(x1, y0, z1, new Vector3f());
		Vector3f c6 = camMat.transformPosition(x0, y1, z1, new Vector3f());
		Vector3f c7 = camMat.transformPosition(x1, y1, z1, new Vector3f());
		Vector3f center = new Vector3f(c0).add(c7).mul(0.5f);

		// N'emet que les faces tournees vers la camera pour eviter tout double-assombrissement en transparence
		if (isFaceFront(center, c0, c3)) {
			blackEchoQuad(pose, c, relMat, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, alpha);
		}
		if (isFaceFront(center, c4, c7)) {
			blackEchoQuad(pose, c, relMat, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, alpha);
		}
		if (isFaceFront(center, c0, c6)) {
			blackEchoQuad(pose, c, relMat, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, alpha);
		}
		if (isFaceFront(center, c1, c7)) {
			blackEchoQuad(pose, c, relMat, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, alpha);
		}
		if (isFaceFront(center, c0, c5)) {
			blackEchoQuad(pose, c, relMat, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, alpha);
		}
		if (isFaceFront(center, c2, c7)) {
			blackEchoQuad(pose, c, relMat, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, alpha);
		}
	}

	private static void blackEchoQuad(
		PoseStack.Pose pose, VertexConsumer c, Matrix4f m,
		float ax, float ay, float az,
		float bx, float by, float bz,
		float cx, float cy, float cz,
		float dx, float dy, float dz,
		int alpha
	) {
		Vector3f p = new Vector3f();
		m.transformPosition(ax, ay, az, p);
		c.addVertex(pose, p.x, p.y, p.z).setUv(ECHO_INNER_UV, ECHO_INNER_UV).setColor(0, 0, 0, alpha);
		m.transformPosition(bx, by, bz, p);
		c.addVertex(pose, p.x, p.y, p.z).setUv(ECHO_INNER_UV, ECHO_INNER_UV).setColor(0, 0, 0, alpha);
		m.transformPosition(cx, cy, cz, p);
		c.addVertex(pose, p.x, p.y, p.z).setUv(ECHO_INNER_UV, ECHO_INNER_UV).setColor(0, 0, 0, alpha);
		m.transformPosition(dx, dy, dz, p);
		c.addVertex(pose, p.x, p.y, p.z).setUv(ECHO_INNER_UV, ECHO_INNER_UV).setColor(0, 0, 0, alpha);
	}

	private static void emitEchoSilhouette(
		PoseStack.Pose pose, VertexConsumer c,
		Matrix4f camFromPlayer, Matrix4f camFromPlayerInv, Matrix4f limbRelMat,
		float x, float y, float z, float w, float h, float d,
		float inflate, float outlinePx, int alpha
	) {
		float px = 1.0f / 16.0f;
		float x0 = (x - inflate) * px;
		float x1 = (x + w + inflate) * px;
		float y0 = (y - inflate) * px;
		float y1 = (y + h + inflate) * px;
		float z0 = (z - inflate) * px;
		float z1 = (z + d + inflate) * px;

		Matrix4f camMat = new Matrix4f(camFromPlayer).mul(limbRelMat);
		Vector3f[] corners = new Vector3f[] {
			camMat.transformPosition(x0, y0, z0, new Vector3f()),
			camMat.transformPosition(x1, y0, z0, new Vector3f()),
			camMat.transformPosition(x0, y1, z0, new Vector3f()),
			camMat.transformPosition(x1, y1, z0, new Vector3f()),
			camMat.transformPosition(x0, y0, z1, new Vector3f()),
			camMat.transformPosition(x1, y0, z1, new Vector3f()),
			camMat.transformPosition(x0, y1, z1, new Vector3f()),
			camMat.transformPosition(x1, y1, z1, new Vector3f()),
		};

		Vector3f center = new Vector3f(corners[0]).add(corners[7]).mul(0.5f);
		boolean[] front = new boolean[] {
			isFaceFront(center, corners[0], corners[3]), // 0: -Z
			isFaceFront(center, corners[4], corners[7]), // 1: +Z
			isFaceFront(center, corners[0], corners[6]), // 2: -X
			isFaceFront(center, corners[1], corners[7]), // 3: +X
			isFaceFront(center, corners[0], corners[5]), // 4: -Y
			isFaceFront(center, corners[2], corners[7]), // 5: +Y
		};

		int[][] edges = new int[][] {
			{0, 1, 0, 4}, {1, 3, 0, 3}, {3, 2, 0, 5}, {2, 0, 0, 2},
			{4, 5, 1, 4}, {5, 7, 1, 3}, {7, 6, 1, 5}, {6, 4, 1, 2},
			{0, 4, 2, 4}, {1, 5, 3, 4}, {2, 6, 2, 5}, {3, 7, 3, 5},
		};

		float ribbonW = outlinePx * px;
		Vector3f edgeDir = new Vector3f();
		Vector3f mid = new Vector3f();
		Vector3f outward = new Vector3f();
		Vector3f toOut = new Vector3f();
		Vector3f q = new Vector3f();

		for (int[] e : edges) {
			if (front[e[2]] == front[e[3]]) {
				continue;
			}
			Vector3f va = corners[e[0]];
			Vector3f vb = corners[e[1]];
			edgeDir.set(vb).sub(va);
			float lenSq = edgeDir.lengthSquared();
			if (lenSq < 1.0e-8f) {
				continue;
			}
			edgeDir.mul(1.0f / (float) Math.sqrt(lenSq));

			mid.set(va).add(vb).mul(0.5f);
			outward.set(edgeDir).cross(mid);
			float outSq = outward.lengthSquared();
			if (outSq < 1.0e-8f) {
				continue;
			}
			outward.mul(1.0f / (float) Math.sqrt(outSq));

			toOut.set(mid).sub(center);
			if (outward.dot(toOut) < 0.0f) {
				outward.negate();
			}

			float ext = ribbonW * 0.5f;
			q.set(va).fma(-ext, edgeDir);
			addEchoEdgeVertex(pose, c, camFromPlayerInv, q, alpha);
			q.set(vb).fma(ext, edgeDir);
			addEchoEdgeVertex(pose, c, camFromPlayerInv, q, alpha);
			q.set(vb).fma(ext, edgeDir).fma(ribbonW, outward);
			addEchoEdgeVertex(pose, c, camFromPlayerInv, q, alpha);
			q.set(va).fma(-ext, edgeDir).fma(ribbonW, outward);
			addEchoEdgeVertex(pose, c, camFromPlayerInv, q, alpha);
		}
	}

	private static boolean isFaceFront(Vector3f center, Vector3f diagA, Vector3f diagB) {
		float fx = (diagA.x + diagB.x) * 0.5f;
		float fy = (diagA.y + diagB.y) * 0.5f;
		float fz = (diagA.z + diagB.z) * 0.5f;
		return (fx - center.x) * (-fx) + (fy - center.y) * (-fy) + (fz - center.z) * (-fz) > 0.0f;
	}

	private static void addEchoEdgeVertex(
		PoseStack.Pose pose, VertexConsumer c, Matrix4f camFromPlayerInv, Vector3f camPos, int alpha
	) {
		Vector3f local = new Vector3f(camPos);
		camFromPlayerInv.transformPosition(local);
		c.addVertex(pose, local.x, local.y, local.z)
			.setUv(ECHO_INNER_UV, ECHO_INNER_UV)
			.setColor(255, 255, 255, alpha);
	}

	/** Dessine un bloc du modele du joueur (dimensions en pixels de skin). */
	private static void box(
		PoseStack poseStack, SubmitNodeCollector collector, RenderType type, ModelPart part, int order,
		float x, float y, float z, float w, float h, float d,
		float u, float v, float inflate
	) {
		poseStack.pushPose();
		part.translateAndRotate(poseStack);
		collector.order(order).submitCustomGeometry(
			poseStack,
			type,
			(pose, c) -> emitBox(pose, c, x, y, z, w, h, d, u, v, inflate)
		);
		poseStack.popPose();
	}

	private static void emitBox(
		PoseStack.Pose pose, VertexConsumer c,
		float x, float y, float z, float w, float h, float d,
		float u, float v, float inflate
	) {
		float px = 1.0f / 16.0f;
		float x0 = (x - inflate) * px;
		float x1 = (x + w + inflate) * px;
		float y0 = (y - inflate) * px;
		float y1 = (y + h + inflate) * px;
		float z0 = (z - inflate) * px;
		float z1 = (z + d + inflate) * px;

		// Avant (z minimal)
		quadRect(pose, c,
			x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0,
			u + d, v + d, u + d + w, v + d + h);
		// Arriere (z maximal)
		quadRect(pose, c,
			x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1,
			u + d + w + d, v + d, u + d + w + d + w, v + d + h);
		// Cote droit du personnage (x minimal)
		quadRect(pose, c,
			x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1,
			u, v + d, u + d, v + d + h);
		// Cote gauche du personnage (x maximal)
		quadRect(pose, c,
			x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0,
			u + d + w, v + d, u + d + w + d, v + d + h);
		// Dessus
		quadRect(pose, c,
			x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0,
			u + d, v, u + d + w, v + d);
		// Dessous
		quadRect(pose, c,
			x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1,
			u + d + w, v, u + d + w + w, v + d);
	}

	/** Le pipeline desactive le culling : le sens des sommets n'a pas d'importance. */
	private static void quadRect(
		PoseStack.Pose pose, VertexConsumer c,
		float ax, float ay, float az,
		float bx, float by, float bz,
		float cx, float cy, float cz,
		float dx, float dy, float dz,
		float u0, float v0, float u1, float v1
	) {
		float ua = u0 + UV_INSET;
		float va = v0 + UV_INSET;
		float ub = u1 - UV_INSET;
		float vb = v1 - UV_INSET;
		vertex(pose, c, ax, ay, az, ua, va);
		vertex(pose, c, bx, by, bz, ub, va);
		vertex(pose, c, cx, cy, cz, ub, vb);
		vertex(pose, c, dx, dy, dz, ua, vb);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer c, float x, float y, float z, float u, float v) {
		c.addVertex(pose, x, y, z)
			.setUv(u / SKIN_SIZE, v / SKIN_SIZE)
			.setColor(255, 255, 255, 255);
	}
}
