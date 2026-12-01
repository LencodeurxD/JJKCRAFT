package com.jjkcraft.client.render;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.entity.SeveredCorpseEntity;
import com.jjkcraft.mixin.ModelPartAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Rend les membres sectionnés d'un mob tué par la coupure de Sukuna.
 *
 * Les membres sont les VRAIES parties du modèle du mob (vraie texture, vraies proportions) :
 * à l'instant de la mort, elles sont exactement à leur place dans le corps (le mob "se casse" sur place),
 * puis chaque partie est projetée depuis son propre point d'attache, retombe au sol, reste 3 secondes
 * (60 ticks) puis s'évapore. Aucune teinte rouge.
 *
 * Si le modèle du mob ne peut pas être utilisé (rendu non standard), l'ancien rendu en boîtes sert de secours.
 */
public class SeveredCorpseEntityRenderer extends EntityRenderer<SeveredCorpseEntity, SeveredCorpseRenderState> {
	private static final Identifier WHITE_PIXEL = JjkcraftMod.id("textures/entity/severed_white.png");
	private static final int LIGHT = 0x00D000D0;

	private static final float GRAVITY = 24.0f;
	private static final float SIM_STEP = 1.0f / 60.0f;
	private static final float MODEL_OFFSET_Y = 1.501f;

	/** Un groupe de parties qui bougent ensemble (ex. la tête et son "hat"). */
	private static final class PartGroup {
		final String name;
		final ModelPart primary;
		final List<ModelPart> extras = new ArrayList<>();
		/** Point d'attache (pivot) du membre, en pixels, dans la pose neutre du modèle. */
		float pivotX;
		float pivotY;
		float pivotZ;

		PartGroup(String name, ModelPart primary) {
			this.name = name;
			this.primary = primary;
		}
	}

	private static final class Rig {
		final boolean usable;
		final Identifier texture;
		final ModelPart root;
		final List<PartGroup> groups;

		Rig(boolean usable, Identifier texture, ModelPart root, List<PartGroup> groups) {
			this.usable = usable;
			this.texture = texture;
			this.root = root;
			this.groups = groups;
		}
	}

	private static final Rig NO_RIG = new Rig(false, null, null, List.of());
	private static final Map<String, Rig> RIGS = new HashMap<>();

	public SeveredCorpseEntityRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public SeveredCorpseRenderState createRenderState() {
		return new SeveredCorpseRenderState();
	}

	@Override
	public void extractRenderState(SeveredCorpseEntity entity, SeveredCorpseRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.mobTypeId = entity.getMobTypeId();
		state.bodyYaw = entity.getBodyYaw();
		state.corpseWidth = entity.getCorpseWidth();
		state.corpseHeight = entity.getCorpseHeight();
		state.ageTicks = entity.getAgeTicks() + partialTick;
	}

	@Override
	public void submit(
		SeveredCorpseRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState
	) {
		super.submit(state, poseStack, collector, cameraState);
		float tSec = state.ageTicks / 20.0f;
		// Évaporation progressive dans la dernière demi-seconde (50..60 ticks = 2.5s..3.0s)
		float evap = state.ageTicks > 50.0f
			? Mth.clamp(1.0f - (state.ageTicks - 50.0f) / 10.0f, 0.0f, 1.0f)
			: 1.0f;
		int alpha = Math.round(255.0f * evap);
		if (alpha <= 4) {
			return;
		}

		Rig rig = getRig(state.mobTypeId);
		if (rig.usable) {
			submitRealModelParts(state, poseStack, collector, rig, tSec, alpha);
		} else {
			submitFallbackBoxes(state, poseStack, collector, tSec, alpha);
		}
	}

	// ------------------------------------------------------------------------------------------
	// Vrai modèle du mob
	// ------------------------------------------------------------------------------------------

	private static Rig getRig(String mobTypeId) {
		Rig cached = RIGS.get(mobTypeId);
		if (cached != null) {
			return cached;
		}
		if (Minecraft.getInstance().level == null) {
			return NO_RIG; // pas mis en cache : on réessaiera
		}
		Rig built;
		try {
			built = buildRig(mobTypeId);
		} catch (Throwable t) {
			JjkcraftMod.LOGGER.warn("Modèle de membres indisponible pour {} : rendu de secours", mobTypeId, t);
			built = NO_RIG;
		}
		RIGS.put(mobTypeId, built);
		return built;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Rig buildRig(String mobTypeId) {
		Minecraft mc = Minecraft.getInstance();
		Identifier typeId = Identifier.tryParse(mobTypeId);
		if (typeId == null) {
			return NO_RIG;
		}
		Optional<EntityType<?>> typeOpt = BuiltInRegistries.ENTITY_TYPE.getOptional(typeId);
		if (typeOpt.isEmpty()) {
			return NO_RIG;
		}
		Entity dummy = typeOpt.get().create(mc.level, EntitySpawnReason.LOAD);
		if (dummy == null) {
			return NO_RIG;
		}

		EntityRenderer renderer = mc.getEntityRenderDispatcher().getRenderer(dummy);
		if (!(renderer instanceof LivingEntityRenderer living)) {
			return NO_RIG;
		}

		EntityRenderState renderState = renderer.createRenderState();
		renderer.extractRenderState(dummy, renderState, 0.0f);
		Identifier texture = living.getTextureLocation((LivingEntityRenderState) renderState);
		ModelPart root = living.getModel().root();
		if (texture == null || root == null) {
			return NO_RIG;
		}

		// Pose neutre : on lit les points d'attache dans la pose d'origine du modèle
		root.getAllParts().forEach(ModelPart::resetPose);

		Map<String, ModelPart> children = ((ModelPartAccessor) (Object) root).jjkcraft$getChildren();
		Map<String, PartGroup> groups = new LinkedHashMap<>();
		for (Map.Entry<String, ModelPart> entry : children.entrySet()) {
			if (entry.getKey().equals("hat")) {
				continue;
			}
			PartGroup group = new PartGroup(entry.getKey(), entry.getValue());
			group.pivotX = entry.getValue().x;
			group.pivotY = entry.getValue().y;
			group.pivotZ = entry.getValue().z;
			groups.put(entry.getKey(), group);
		}
		// Le "hat" (couche externe de la tête) reste collé à la tête
		ModelPart hat = children.get("hat");
		if (hat != null) {
			PartGroup head = groups.get("head");
			if (head != null) {
				head.extras.add(hat);
			} else {
				PartGroup hatGroup = new PartGroup("hat", hat);
				hatGroup.pivotX = hat.x;
				hatGroup.pivotY = hat.y;
				hatGroup.pivotZ = hat.z;
				groups.put("hat", hatGroup);
			}
		}
		if (groups.isEmpty()) {
			return NO_RIG;
		}
		return new Rig(true, texture, root, new ArrayList<>(groups.values()));
	}

	private void submitRealModelParts(
		SeveredCorpseRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		Rig rig,
		float tSec,
		int alpha
	) {
		float yawRad = (float) Math.toRadians(180.0f - state.bodyYaw);
		List<Matrix4f> transforms = new ArrayList<>(rig.groups.size());
		for (int i = 0; i < rig.groups.size(); i++) {
			transforms.add(partTransform(rig.groups.get(i), i, yawRad, tSec));
		}
		int color = (alpha << 24) | 0x00FFFFFF;

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(rig.texture),
			(pose, consumer) -> {
				// Le modèle est partagé avec les vrais mobs : on le remet en pose neutre juste avant de dessiner
				rig.root.getAllParts().forEach(ModelPart::resetPose);
				for (int i = 0; i < rig.groups.size(); i++) {
					PartGroup group = rig.groups.get(i);
					PoseStack partStack = new PoseStack();
					partStack.mulPose(new Matrix4f(pose.pose()).mul(transforms.get(i)));
					group.primary.render(partStack, consumer, LIGHT, OverlayTexture.NO_OVERLAY, color);
					for (ModelPart extra : group.extras) {
						extra.render(partStack, consumer, LIGHT, OverlayTexture.NO_OVERLAY, color);
					}
				}
			}
		);
	}

	/**
	 * Position/rotation d'un membre au temps tSec.
	 * À t = 0 la matrice équivaut exactement au rendu normal du mob : le membre part de sa vraie place.
	 */
	private static Matrix4f partTransform(PartGroup group, int index, float yawRad, float tSec) {
		// Point d'attache du membre dans le repère du mob (avant le retournement du modèle), en blocs
		Vector3f pivot = new Vector3f(
			-group.pivotX / 16.0f,
			MODEL_OFFSET_Y - group.pivotY / 16.0f,
			group.pivotZ / 16.0f
		).rotateY(yawRad);

		boolean isHead = group.name.contains("head");
		boolean isBody = group.name.contains("body") && !group.name.contains("leg");

		int h = (group.name.hashCode() * 31 + index * 7919) * 0x9E3779B1;
		float r1 = ((h >>> 4) & 0xFFFF) / 65535.0f;
		float r2 = ((h >>> 12) & 0xFFFF) / 65535.0f;

		// Direction de projection : vers l'extérieur du corps (ou aléatoire pour la tête / le torse)
		float outX = pivot.x;
		float outZ = pivot.z;
		float outLen = (float) Math.sqrt(outX * outX + outZ * outZ);
		if (outLen < 0.12f) {
			float a = r1 * (float) (Math.PI * 2.0);
			outX = Mth.cos(a);
			outZ = Mth.sin(a);
		} else {
			outX /= outLen;
			outZ /= outLen;
		}

		float hSpeed = isHead ? 1.0f : (isBody ? 0.5f : 1.3f) + r2 * 0.4f;
		float vy0 = isHead ? 3.4f : (isBody ? 1.5f : 2.4f + r1 * 0.6f);
		float vx = outX * hSpeed;
		float vz = outZ * hSpeed;
		float vy = vy0;

		// Le point d'attache ne descend pas sous cette hauteur : le membre repose au sol
		float rest = Math.min(0.2f, Math.max(0.03f, pivot.y * 0.9f));

		float dx = 0.0f;
		float dy = 0.0f;
		float dz = 0.0f;
		boolean landed = false;
		float t = 0.0f;
		while (t < tSec) {
			float dt = Math.min(SIM_STEP, tSec - t);
			if (!landed) {
				vy -= GRAVITY * dt;
				dx += vx * dt;
				dz += vz * dt;
				dy += vy * dt;
				if (vy < 0.0f && pivot.y + dy <= rest) {
					dy = rest - pivot.y;
					landed = true;
					vx *= 0.25f;
					vz *= 0.25f;
				}
			} else {
				float friction = Math.max(0.0f, 1.0f - 9.0f * dt);
				vx *= friction;
				vz *= friction;
				dx += vx * dt;
				dz += vz * dt;
			}
			t += dt;
		}

		// Rotation : le membre bascule jusqu'à être couché pendant sa chute
		float flightTime = (vy0 + (float) Math.sqrt(vy0 * vy0 + 2.0f * GRAVITY * Math.max(0.0f, pivot.y - rest))) / GRAVITY;
		float prog = Mth.clamp(tSec / Math.max(0.05f, flightTime), 0.0f, 1.0f);
		prog = prog * prog * (3.0f - 2.0f * prog);
		float lieAngle = (float) (Math.PI / 2.0) * (isHead ? -1.0f : 1.0f);
		float twist = (r2 - 0.5f) * 1.2f;

		Matrix4f m = new Matrix4f();
		m.translate(dx, dy, dz);
		m.translate(pivot.x, pivot.y, pivot.z);
		m.rotateY(twist * prog);
		m.rotate(lieAngle * prog, -outZ, 0.0f, outX);
		m.translate(-pivot.x, -pivot.y, -pivot.z);
		// Même chaîne de transformation que le rendu vanilla d'un mob
		m.rotateY(yawRad);
		m.scale(-1.0f, -1.0f, 1.0f);
		m.translate(0.0f, -MODEL_OFFSET_Y, 0.0f);
		return m;
	}

	// ------------------------------------------------------------------------------------------
	// Rendu de secours (anciennes boîtes colorées)
	// ------------------------------------------------------------------------------------------

	private void submitFallbackBoxes(
		SeveredCorpseRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		float tSec,
		int alpha
	) {
		int[] headCol = pickHeadColor(state.mobTypeId);
		int[] bodyCol = pickBodyColor(state.mobTypeId);
		int[] limbCol = pickLimbColor(state.mobTypeId);

		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.bodyYaw)));

		collector.order(0).submitCustomGeometry(
			poseStack,
			RenderTypes.entityTranslucent(WHITE_PIXEL),
			(pose, consumer) -> {
				// Tête, torse, bras droit, bras gauche, jambe droite, jambe gauche
				emitSeveredPart(pose, consumer, 0.0f, 1.55f, 0.0f, 0.25f, 0.65f, 0.35f, 0.24f, 0.24f, 0.24f, tSec, 0.4f, headCol, alpha);
				emitSeveredPart(pose, consumer, 0.0f, 1.00f, 0.0f, -0.18f, 0.35f, -0.22f, 0.24f, 0.36f, 0.14f, tSec, -0.5f, bodyCol, alpha);
				emitSeveredPart(pose, consumer, 0.36f, 1.05f, 0.0f, 0.85f, 0.45f, 0.28f, 0.12f, 0.34f, 0.12f, tSec, 1.1f, limbCol, alpha);
				emitSeveredPart(pose, consumer, -0.36f, 1.05f, 0.0f, -0.92f, 0.50f, -0.25f, 0.12f, 0.34f, 0.12f, tSec, -1.2f, limbCol, alpha);
				emitSeveredPart(pose, consumer, 0.14f, 0.38f, 0.0f, 0.52f, 0.25f, -0.65f, 0.12f, 0.34f, 0.12f, tSec, 0.8f, limbCol, alpha);
				emitSeveredPart(pose, consumer, -0.14f, 0.38f, 0.0f, -0.58f, 0.28f, 0.60f, 0.12f, 0.34f, 0.12f, tSec, -0.9f, limbCol, alpha);
			}
		);
		poseStack.popPose();
	}

	private static void emitSeveredPart(
		PoseStack.Pose pose, VertexConsumer c,
		float x0, float y0, float z0,
		float vx, float vy, float vz,
		float hx, float hy, float hz,
		float tSec, float spinRate,
		int[] rgb, int alpha
	) {
		float g = 9.8f;
		// Temps d'atterrissage approximatif sur le sol (y = hy)
		float fallTime = Math.min(tSec, 0.55f);
		float px = x0 + vx * fallTime;
		float py = Math.max(hy, y0 + vy * fallTime - 0.5f * g * fallTime * fallTime);
		float pz = z0 + vz * fallTime;
		float tilt = Math.min(1.0f, fallTime / 0.45f) * 1.57f * Math.signum(spinRate);

		Matrix4f m = new Matrix4f(pose.pose())
			.translate(px, py, pz)
			.rotateX(tilt)
			.rotateZ(spinRate * 0.6f);

		emitBox(m, pose, c, hx, hy, hz, rgb[0], rgb[1], rgb[2], alpha);
	}

	private static void emitBox(
		Matrix4f m, PoseStack.Pose normalPose, VertexConsumer c,
		float hx, float hy, float hz,
		int r, int g, int b, int a
	) {
		// 6 faces du membre sectionné (sans aucune teinte rouge Minecraft)
		quad(m, normalPose, c, -hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz, 0, 0, 1, r, g, b, a);
		quad(m, normalPose, c, hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz, 0, 0, -1, r, g, b, a);
		quad(m, normalPose, c, -hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz, 0, 1, 0, r, g, b, a);
		quad(m, normalPose, c, -hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz, 0, -1, 0, r, g, b, a);
		quad(m, normalPose, c, hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz, 1, 0, 0, r, g, b, a);
		quad(m, normalPose, c, -hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz, -1, 0, 0, r, g, b, a);
	}

	private static void quad(
		Matrix4f m, PoseStack.Pose normalPose, VertexConsumer c,
		float x1, float y1, float z1, float x2, float y2, float z2,
		float x3, float y3, float z3, float x4, float y4, float z4,
		float nx, float ny, float nz, int r, int g, int b, int a
	) {
		addV(m, normalPose, c, x1, y1, z1, 0.5f, 0.5f, nx, ny, nz, r, g, b, a);
		addV(m, normalPose, c, x2, y2, z2, 0.5f, 0.5f, nx, ny, nz, r, g, b, a);
		addV(m, normalPose, c, x3, y3, z3, 0.5f, 0.5f, nx, ny, nz, r, g, b, a);
		addV(m, normalPose, c, x4, y4, z4, 0.5f, 0.5f, nx, ny, nz, r, g, b, a);
	}

	private static void addV(
		Matrix4f m, PoseStack.Pose normalPose, VertexConsumer c,
		float x, float y, float z, float u, float v,
		float nx, float ny, float nz, int r, int g, int b, int a
	) {
		c.addVertex(m, x, y, z)
			.setColor(r, g, b, a)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(LIGHT)
			.setNormal(normalPose, nx, ny, nz);
	}

	private static int[] pickHeadColor(String id) {
		if (id.contains("zombie")) return new int[]{88, 134, 72};
		if (id.contains("skeleton")) return new int[]{218, 218, 210};
		if (id.contains("creeper")) return new int[]{78, 175, 72};
		if (id.contains("enderman")) return new int[]{24, 24, 28};
		return new int[]{180, 150, 130};
	}

	private static int[] pickBodyColor(String id) {
		if (id.contains("zombie")) return new int[]{46, 134, 152};
		if (id.contains("skeleton")) return new int[]{205, 205, 196};
		if (id.contains("creeper")) return new int[]{64, 158, 58};
		if (id.contains("enderman")) return new int[]{18, 18, 22};
		return new int[]{120, 130, 145};
	}

	private static int[] pickLimbColor(String id) {
		if (id.contains("zombie")) return new int[]{72, 114, 60};
		if (id.contains("skeleton")) return new int[]{198, 198, 190};
		if (id.contains("creeper")) return new int[]{58, 142, 52};
		if (id.contains("enderman")) return new int[]{20, 20, 24};
		return new int[]{95, 105, 120};
	}
}
