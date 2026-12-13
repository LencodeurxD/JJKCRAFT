package com.jjkcraft.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Mise en scene de la camera pour l'entree de Gojo.
 *
 * Plan 1 (0 -> 56)  : camera basse, DE FACE, au sol. Gojo descend du ciel tout en haut du cadre ; la camera avance
 *                     lentement et bascule vers le bas pour l'accompagner (contre-plongee).
 * Plan 2 (56 -> 104): la camera contourne Gojo pendant qu'il se pose, du devant vers l'epaule, en montant a hauteur de
 *                     poitrine.
 * Fondu (84 -> 110) : retour exact sur la camera normale de combat (BattleCameraController), sans le moindre saut.
 *
 * Tout est exprime comme un ecart par rapport a la camera de combat « theorique » : a la fin l'ecart vaut exactement 0.
 */
public final class GojoIntroCamera {
	/** +1 : la camera passe par la gauche de Gojo ; -1 : par sa droite. */
	private static final float ORBIT_SIDE = 1.0f;

	private static final float R_START = 17.0f;
	private static final float R_MID = 9.5f;
	private static final float R_END = 4.6f;

	private static final float H_START = 0.7f;
	private static final float H_MID = 1.2f;
	private static final float H_END = 2.2f;

	/** Au debut, on vise un peu sous Gojo pour le garder dans le haut du cadre (laisse le ciel et l'horizon lire). */
	private static final float AIM_LOW_START = 3.0f;

	public record Shot(double dx, double dy, double dz, float yaw, float pitch) {}

	private GojoIntroCamera() {}

	/**
	 * @param baseYaw   rotation yaw que la camera de combat vient de poser
	 * @param basePitch rotation pitch que la camera de combat vient de poser
	 */
	public static Shot compute(Minecraft mc, LocalPlayer player, float partialTick, float baseYaw, float basePitch) {
		float t = GojoIntroState.getElapsed(partialTick);
		if (t < 0.0f || mc.level == null) {
			return null;
		}
		float yaw = GojoIntroState.getLockYaw();
		float pitch = GojoIntroState.getLockPitch();
		float yawRad = yaw * Mth.DEG_TO_RAD;
		float pitchRad = pitch * Mth.DEG_TO_RAD;

		Vec3 feet = player.getPosition(partialTick);
		float lift = GojoIntroState.liftAt(t);
		Vec3 chest = feet.add(0.0, lift + 1.0, 0.0);

		// ---- Position de la camera de combat « theorique » (4 blocs derriere les yeux + decalage d'epaule)
		Vec3 eye = player.getEyePosition(partialTick);
		double lookX = -Mth.sin(yawRad) * Mth.cos(pitchRad);
		double lookY = -Mth.sin(pitchRad);
		double lookZ = Mth.cos(yawRad) * Mth.cos(pitchRad);
		Vec3 look = new Vec3(lookX, lookY, lookZ);
		Vec3 left = new Vec3(Mth.cos(yawRad), 0.0, Mth.sin(yawRad));
		Vec3 up = look.cross(left);
		Vec3 base = eye.subtract(look.scale(4.0))
			.add(left.scale(-BattleCameraController.SHOULDER_OFFSET))
			.add(up.scale(BattleCameraController.CAMERA_HEIGHT_OFFSET));

		// ---- Position voulue pour le plan
		float push = easeInOut(Mth.clamp(t / GojoIntroState.ORBIT_START, 0.0f, 1.0f));
		float orbit = easeInOut(Mth.clamp(
			(t - GojoIntroState.ORBIT_START) / (GojoIntroState.ORBIT_END - GojoIntroState.ORBIT_START), 0.0f, 1.0f));
		float radius;
		float height;
		if (t < GojoIntroState.ORBIT_START) {
			radius = Mth.lerp(push, R_START, R_MID);
			height = Mth.lerp(push, H_START, H_MID);
		} else {
			radius = Mth.lerp(orbit, R_MID, R_END);
			height = Mth.lerp(orbit, H_MID, H_END);
		}
		// 180 degres = de face, 0 = derriere le joueur
		float phi = ORBIT_SIDE * (float) Math.PI * (1.0f - orbit);
		double fwdX = -Mth.sin(yawRad);
		double fwdZ = Mth.cos(yawRad);
		double bx = -fwdX;
		double bz = -fwdZ;
		double hx = bx * Mth.cos(phi) - bz * Mth.sin(phi);
		double hz = bx * Mth.sin(phi) + bz * Mth.cos(phi);

		Vec3 pos = new Vec3(feet.x + hx * radius, feet.y + height, feet.z + hz * radius);
		pos = keepOutOfWalls(mc, player, feet.add(0.0, 1.6, 0.0), pos);

		// ---- Point regarde : Gojo (un peu plus bas au debut pour le garder en haut du cadre)
		float aimLow = AIM_LOW_START * (1.0f - Mth.clamp(t / GojoIntroState.DESCENT_END, 0.0f, 1.0f));
		Vec3 aim = chest.add(0.0, -aimLow, 0.0);
		double dx = aim.x - pos.x;
		double dy = aim.y - pos.y;
		double dz = aim.z - pos.z;
		float shotYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float shotPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		shotPitch = Mth.clamp(shotPitch, -80.0f, 89.0f);

		// ---- Retour progressif sur la camera de combat (w = 1 : exactement la camera normale)
		float w = smooth((t - GojoIntroState.CAM_BLEND_START) / (GojoIntroState.CAM_BLEND_END - GojoIntroState.CAM_BLEND_START));
		double k = 1.0 - w;
		float outYaw = Mth.rotLerp(w, shotYaw, baseYaw);
		float outPitch = Mth.lerp(w, shotPitch, basePitch);
		return new Shot((pos.x - base.x) * k, (pos.y - base.y) * k, (pos.z - base.z) * k, outYaw, outPitch);
	}

	/** Raccourcit le trajet camera si un bloc se trouve entre Gojo et la camera (evite de filmer l'interieur d'un mur). */
	private static Vec3 keepOutOfWalls(Minecraft mc, LocalPlayer player, Vec3 from, Vec3 to) {
		BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) {
			return to;
		}
		Vec3 dir = to.subtract(from);
		double len = dir.length();
		if (len < 1.0e-4) {
			return to;
		}
		double keep = Math.max(0.0, from.distanceTo(hit.getLocation()) - 0.4);
		return from.add(dir.scale(keep / len));
	}

	private static float easeInOut(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c * c * c * (c * (c * 6.0f - 15.0f) + 10.0f);
	}

	private static float smooth(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}
}
