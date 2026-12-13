package com.jjkcraft.client.render;

import com.jjkcraft.network.EagleActionPayload;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cinématique procédurale des ailes Eagle portée depuis AileTemp (PCHIP périodique 10 poses),
 * enrichie avec les animations directionnelles de vol :
 * - Repos au sol (ailes repliées)
 * - Marche / course (ailes arquées vers l'arrière)
 * - Vol stationnaire, vol avant (piqué rapide), vol arrière (freinage ailes ouvertes),
 *   et déplacements latéraux gauche/droite (roulis et inclinaison asymétrique des ailes).
 */
public final class EagleWingKinematics {
	public static final float AIR_LOOP_DURATION = 1.3f;

	public record Euler(float rx, float ry, float rz) {
		static Euler lerp(Euler a, Euler b, float t) {
			return new Euler(
				Mth.lerp(t, a.rx, b.rx),
				Mth.lerp(t, a.ry, b.ry),
				Mth.lerp(t, a.rz, b.rz)
			);
		}
	}

	public record SingleWingPose(
		Euler shoulder,
		Euler elbow,
		Euler wrist,
		float featherFan,
		float tipCurl
	) {
		static SingleWingPose lerp(SingleWingPose a, SingleWingPose b, float t) {
			return new SingleWingPose(
				Euler.lerp(a.shoulder, b.shoulder, t),
				Euler.lerp(a.elbow, b.elbow, t),
				Euler.lerp(a.wrist, b.wrist, t),
				Mth.lerp(t, a.featherFan, b.featherFan),
				Mth.lerp(t, a.tipCurl, b.tipCurl)
			);
		}
	}

	public record DualWingPose(SingleWingPose left, SingleWingPose right) {
	}

	private record Keyframe(
		float u,
		float sRx, float sRy, float sRz,
		float eRx, float eRy, float eRz,
		float wRx, float wRy, float wRz,
		float featherFan,
		float tipCurl
	) {
	}

	private static final Keyframe[] AIR_FLIGHT_KEYFRAMES = new Keyframe[] {
		new Keyframe(0.0f, 1.30f, 0.00f, 0.82f, 0.00f, 0.35f, 0.00f, 0.00f, 0.20f, 0.00f, 0.30f, 0.02f),
		new Keyframe(0.1f, 1.30f, 0.00f, 0.78f, 0.00f, 0.30f, 0.00f, 0.00f, 0.20f, 0.00f, 0.30f, 0.02f),
		new Keyframe(0.2f, 1.25f, 0.05f, 0.32f, 0.00f, 0.25f, 0.00f, 0.00f, 0.20f, 0.00f, 0.45f, 0.02f),
		new Keyframe(0.3f, 0.95f, 0.10f, 0.00f, 0.00f, -0.08f, 0.00f, 0.00f, -0.10f, 0.00f, 0.95f, 0.02f),
		new Keyframe(0.4f, 1.00f, 0.15f, -0.55f, 0.00f, -0.15f, 0.00f, 0.00f, -0.15f, 0.00f, 0.60f, 0.01f),
		new Keyframe(0.5f, 1.15f, 0.20f, -0.95f, 0.00f, -0.20f, 0.00f, 0.00f, -0.15f, 0.00f, 0.15f, 0.01f),
		new Keyframe(0.6f, 1.15f, 0.20f, -0.95f, 0.00f, -0.20f, 0.00f, 0.00f, -0.15f, 0.00f, 0.20f, 0.01f),
		new Keyframe(0.7f, 1.05f, 0.15f, -0.60f, 0.00f, -0.17f, 0.00f, 0.00f, -0.13f, 0.00f, 0.70f, 0.02f),
		new Keyframe(0.8f, 0.90f, 0.10f, 0.05f, 0.00f, -0.03f, 0.00f, 0.00f, -0.05f, 0.00f, 1.00f, 0.02f),
		new Keyframe(0.9f, 1.10f, 0.10f, 0.40f, 0.00f, 0.10f, 0.00f, 0.00f, 0.08f, 0.00f, 1.00f, 0.02f),
	};

	private static final class BlendState {
		float airWeight = 0.0f;
		float moveWeight = 0.0f;
		float forwardSmooth = 0.0f;
		float strafeSmooth = 0.0f;
		float lastAgeTicks = -1.0f;
		float flightCycleSec = 0.0f;
	}

	private static final Map<Integer, BlendState> BLENDS = new ConcurrentHashMap<>();

	private EagleWingKinematics() {
	}

	public static void forget(int entityId) {
		BLENDS.remove(entityId);
	}

	public static void clearAll() {
		BLENDS.clear();
	}

	public static DualWingPose evaluateForEntity(
		int entityId,
		float ageTicks,
		float moveSpeed,
		boolean flying,
		float forwardInput,
		float strafeInput
	) {
		return evaluateForEntity(entityId, ageTicks, moveSpeed, flying, forwardInput, strafeInput, EagleActionPayload.ACTION_NONE);
	}

	public static DualWingPose evaluateForEntity(
		int entityId,
		float ageTicks,
		float moveSpeed,
		boolean flying,
		float forwardInput,
		float strafeInput,
		int actionMode
	) {
		BlendState bs = BLENDS.computeIfAbsent(entityId, ignored -> new BlendState());
		float dtSec;
		if (bs.lastAgeTicks < 0.0f || ageTicks < bs.lastAgeTicks) {
			dtSec = 0.016f;
		} else {
			dtSec = Mth.clamp((ageTicks - bs.lastAgeTicks) / 20.0f, 0.0f, 0.1f);
		}
		bs.lastAgeTicks = ageTicks;

		float alpha = 1.0f - (float) Math.exp(-9.0f * dtSec);
		boolean actionInAir = actionMode == EagleActionPayload.ACTION_CLAW_C || actionMode == EagleActionPayload.ACTION_PIERCE_V;
		float targetAir = (flying || actionInAir) ? 1.0f : 0.0f;
		float targetMove = (!flying && !actionInAir && moveSpeed > 0.025f) ? Mth.clamp(moveSpeed * 5.0f, 0.0f, 1.0f) : 0.0f;
		bs.airWeight = Mth.lerp(alpha, bs.airWeight, targetAir);
		bs.moveWeight = Mth.lerp(alpha, bs.moveWeight, targetMove);
		bs.forwardSmooth = Mth.lerp(alpha, bs.forwardSmooth, Mth.clamp(forwardInput, -1.0f, 1.0f));
		bs.strafeSmooth = Mth.lerp(alpha, bs.strafeSmooth, Mth.clamp(strafeInput, -1.0f, 1.0f));

		float speedBoost = 1.0f + Math.max(0.0f, bs.forwardSmooth) * 0.35f + Math.abs(bs.strafeSmooth) * 0.18f;
		bs.flightCycleSec += dtSec * speedBoost;

		float timeSec = ageTicks / 20.0f;
		SingleWingPose idlePose = evalIdle(timeSec);
		SingleWingPose movePose = evalMove(timeSec);
		SingleWingPose groundPose = SingleWingPose.lerp(idlePose, movePose, bs.moveWeight);

		SingleWingPose airBase = evalAirCycle(bs.flightCycleSec);
		DualWingPose directionalAir = applyDirectionalFlight(airBase, bs.forwardSmooth, bs.strafeSmooth);

		if (actionMode == EagleActionPayload.ACTION_PIERCE_V) {
			SingleWingPose swept = new SingleWingPose(
				new Euler(1.38f, 0.78f, -0.35f),
				new Euler(0.0f, 0.42f, -0.18f),
				new Euler(0.0f, 0.30f, -0.05f),
				0.96f,
				0.02f
			);
			return new DualWingPose(swept, swept);
		}
		if (actionMode == EagleActionPayload.ACTION_CLAW_C) {
			float pulse = Mth.sin(timeSec * 14.0f);
			SingleWingPose flared = new SingleWingPose(
				new Euler(0.88f + pulse * 0.14f, -0.25f, 0.52f + pulse * 0.36f),
				new Euler(0.0f, 0.24f, 0.10f),
				new Euler(0.0f, 0.18f, 0.04f),
				1.0f,
				0.02f
			);
			return new DualWingPose(flared, flared);
		}

		SingleWingPose leftFinal = SingleWingPose.lerp(groundPose, directionalAir.left, bs.airWeight);
		SingleWingPose rightFinal = SingleWingPose.lerp(groundPose, directionalAir.right, bs.airWeight);
		return new DualWingPose(leftFinal, rightFinal);
	}

	private static SingleWingPose evalIdle(float timeSec) {
		float breath = Mth.sin(timeSec * 1.9f);
		float sway = Mth.sin(timeSec * 1.1f);
		return new SingleWingPose(
			new Euler(0.04f + breath * 0.012f, 0.14f + sway * 0.015f, 0.24f + breath * 0.045f),
			new Euler(-0.02f, 0.04f, -1.16f + breath * 0.035f),
			new Euler(0.02f, -0.02f, 0.08f + breath * 0.02f),
			0.12f + (breath + 1.0f) * 0.025f,
			0.01f
		);
	}

	private static SingleWingPose evalMove(float timeSec) {
		float phase = timeSec * 7.4f;
		float doubleBounce = Math.abs(Mth.sin(phase));
		float wingBob = Mth.sin(phase - 0.35f);
		float wingLag = Mth.sin(phase - 0.85f);
		return new SingleWingPose(
			new Euler(0.24f + wingBob * 0.035f, 0.34f + Mth.cos(phase) * 0.025f, 0.42f + wingBob * 0.09f),
			new Euler(-0.04f, 0.06f, -0.76f + wingLag * 0.06f),
			new Euler(0.0f, 0.02f, -0.08f + wingLag * 0.08f),
			0.68f + doubleBounce * 0.04f,
			0.02f
		);
	}

	private static SingleWingPose evalAirCycle(float cycleSec) {
		float u = ((cycleSec % AIR_LOOP_DURATION) + AIR_LOOP_DURATION) % AIR_LOOP_DURATION / AIR_LOOP_DURATION;
		return samplePeriodicPchip(u);
	}

	/**
	 * Applique les modificateurs d'animation de vol directionnel :
	 * - Avant (forward > 0) : ailes tirées vers l'arrière, piqué aérodynamique
	 * - Arrière (forward < 0) : ailes ramenées vers l'avant en frein aérien, plumes écartées
	 * - Côté (strafe != 0) : roulis asymétrique (aile intérieure abaissée, aile extérieure relevée)
	 */
	private static DualWingPose applyDirectionalFlight(SingleWingPose base, float forward, float strafe) {
		float fwd = Math.max(0.0f, forward);
		float back = Math.max(0.0f, -forward);

		// Symétrique (avant / arrière)
		float sRx = base.shoulder.rx + fwd * 0.24f - back * 0.46f;
		float sRy = base.shoulder.ry + fwd * 0.34f - back * 0.42f;
		float sRz = base.shoulder.rz - fwd * 0.08f + back * 0.14f;

		float eRy = base.elbow.ry - fwd * 0.10f + back * 0.28f;
		float eRz = base.elbow.rz - fwd * 0.08f + back * 0.14f;

		float wRy = base.wrist.ry - fwd * 0.08f + back * 0.22f;
		float fan = Mth.clamp(base.featherFan + fwd * 0.08f + back * 0.26f, 0.0f, 1.0f);

		// Asymétrique (déplacement latéral gauche / droite)
		// strafe > 0 = droite : l'aile droite s'abaisse et se replie légèrement, l'aile gauche s'élève et s'ouvre
		// strafe < 0 = gauche : inverse
		float rightBank = strafe;
		float leftBank = -strafe;

		SingleWingPose left = new SingleWingPose(
			new Euler(
				sRx + leftBank * 0.14f,
				sRy - leftBank * 0.16f,
				sRz - leftBank * 0.30f
			),
			new Euler(base.elbow.rx, eRy + leftBank * 0.12f, eRz - leftBank * 0.10f),
			new Euler(base.wrist.rx, wRy + leftBank * 0.10f, base.wrist.rz),
			Mth.clamp(fan + Math.abs(strafe) * 0.10f, 0.0f, 1.0f),
			base.tipCurl
		);

		SingleWingPose right = new SingleWingPose(
			new Euler(
				sRx + rightBank * 0.14f,
				sRy - rightBank * 0.16f,
				sRz - rightBank * 0.30f
			),
			new Euler(base.elbow.rx, eRy + rightBank * 0.12f, eRz - rightBank * 0.10f),
			new Euler(base.wrist.rx, wRy + rightBank * 0.10f, base.wrist.rz),
			Mth.clamp(fan + Math.abs(strafe) * 0.10f, 0.0f, 1.0f),
			base.tipCurl
		);

		return new DualWingPose(left, right);
	}

	private static SingleWingPose samplePeriodicPchip(float u) {
		Keyframe[] kf = AIR_FLIGHT_KEYFRAMES;
		int n = kf.length;
		int seg = n - 1;
		for (int i = 0; i < n - 1; i++) {
			if (u >= kf[i].u && u < kf[i + 1].u) {
				seg = i;
				break;
			}
		}
		float x0 = kf[seg].u;
		float uu = (seg == n - 1 && u < x0) ? u + 1.0f : u;
		float d = dx(kf, seg);
		float t = (uu - x0) / d;

		return new SingleWingPose(
			new Euler(
				pchipChannel(kf, seg, t, d, k -> k.sRx),
				pchipChannel(kf, seg, t, d, k -> k.sRy),
				pchipChannel(kf, seg, t, d, k -> k.sRz)
			),
			new Euler(
				pchipChannel(kf, seg, t, d, k -> k.eRx),
				pchipChannel(kf, seg, t, d, k -> k.eRy),
				pchipChannel(kf, seg, t, d, k -> k.eRz)
			),
			new Euler(
				pchipChannel(kf, seg, t, d, k -> k.wRx),
				pchipChannel(kf, seg, t, d, k -> k.wRy),
				pchipChannel(kf, seg, t, d, k -> k.wRz)
			),
			Mth.clamp(pchipChannel(kf, seg, t, d, k -> k.featherFan), 0.0f, 1.0f),
			pchipChannel(kf, seg, t, d, k -> k.tipCurl)
		);
	}

	private interface ChannelPicker {
		float pick(Keyframe k);
	}

	private static float dx(Keyframe[] kf, int i) {
		int n = kf.length;
		return i == n - 1 ? 1.0f - kf[n - 1].u + kf[0].u : kf[i + 1].u - kf[i].u;
	}

	private static float pchipChannel(Keyframe[] kf, int seg, float t, float d, ChannelPicker p) {
		int n = kf.length;
		int segNext = (seg + 1) % n;
		float y0 = p.pick(kf[seg]);
		float y1 = p.pick(kf[segNext]);
		float m0 = tangent(kf, seg, p) * d;
		float m1 = tangent(kf, segNext, p) * d;
		float t2 = t * t;
		float t3 = t2 * t;
		return (2.0f * t3 - 3.0f * t2 + 1.0f) * y0
			+ (t3 - 2.0f * t2 + t) * m0
			+ (-2.0f * t3 + 3.0f * t2) * y1
			+ (t3 - t2) * m1;
	}

	private static float tangent(Keyframe[] kf, int i, ChannelPicker p) {
		int n = kf.length;
		int iPrev = (i - 1 + n) % n;
		int iNext = (i + 1) % n;
		float dPrev = dx(kf, iPrev);
		float dNext = dx(kf, i);
		float sPrev = (p.pick(kf[i]) - p.pick(kf[iPrev])) / dPrev;
		float sNext = (p.pick(kf[iNext]) - p.pick(kf[i])) / dNext;
		if (sPrev * sNext <= 0.0f) {
			return 0.0f;
		}
		float w1 = 2.0f * dNext + dPrev;
		float w2 = dNext + 2.0f * dPrev;
		return (w1 + w2) / (w1 / sPrev + w2 / sNext);
	}
}
