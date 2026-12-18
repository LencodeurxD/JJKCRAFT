package com.jjkcraft.client.render;

import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.parameter.BlackKnifeParameters;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Animation procedurale du personnage Black Knife (Roaring Knight - Deltarune)
 * calquee sur le systeme d'animation de Sukuna :
 * - Crossfade fluide entre poses (PoseSnapshot)
 * - Courbes par images cles + hit-stop visuel (impactClock)
 * - Intro de 96 ticks (descente + invocation de la lame)
 * - Deux M1 lourds qui alternent (0 <-> 1) et se figent clairement dans leurs poses de fin
 */
public final class BlackKnifeAnimationHelper {
	private static final float SM = 0.0f;
	private static final float OUT = 1.0f;
	private static final float IN = 2.0f;

	private static final float M1_STRIKE = 0.33f;
	private static final float M1_HOLD = 0.14f;

	private static final class PoseSnapshot {
		float headX, headY, headZ;
		float bodyX, bodyY, bodyZ;
		float rArmX, rArmY, rArmZ;
		float lArmX, lArmY, lArmZ;
		float rLegX, rLegY, rLegZ;
		float lLegX, lLegY, lLegZ;
		float rLegOffY = 0.0f;
		float rLegOffZ = 0.0f;
		float dip = 0.0f;
		float wholePitch = 0.0f;
		float wholeYaw = 0.0f;

		void copyFrom(PoseSnapshot o) {
			this.headX = o.headX; this.headY = o.headY; this.headZ = o.headZ;
			this.bodyX = o.bodyX; this.bodyY = o.bodyY; this.bodyZ = o.bodyZ;
			this.rArmX = o.rArmX; this.rArmY = o.rArmY; this.rArmZ = o.rArmZ;
			this.lArmX = o.lArmX; this.lArmY = o.lArmY; this.lArmZ = o.lArmZ;
			this.rLegX = o.rLegX; this.rLegY = o.rLegY; this.rLegZ = o.rLegZ;
			this.lLegX = o.lLegX; this.lLegY = o.lLegY; this.lLegZ = o.lLegZ;
			this.rLegOffY = o.rLegOffY;
			this.rLegOffZ = o.rLegOffZ;
			this.dip = o.dip;
			this.wholePitch = o.wholePitch;
			this.wholeYaw = o.wholeYaw;
		}

		void captureParts(
			ModelPart head, ModelPart body,
			ModelPart rightArm, ModelPart leftArm,
			ModelPart rightLeg, ModelPart leftLeg
		) {
			this.headX = wrapRadians(head.xRot); this.headY = wrapRadians(head.yRot); this.headZ = wrapRadians(head.zRot);
			this.bodyX = wrapRadians(body.xRot); this.bodyY = wrapRadians(body.yRot); this.bodyZ = wrapRadians(body.zRot);
			this.rArmX = wrapRadians(rightArm.xRot); this.rArmY = wrapRadians(rightArm.yRot); this.rArmZ = wrapRadians(rightArm.zRot);
			this.lArmX = wrapRadians(leftArm.xRot); this.lArmY = wrapRadians(leftArm.yRot); this.lArmZ = wrapRadians(leftArm.zRot);
			this.rLegX = wrapRadians(rightLeg.xRot); this.rLegY = wrapRadians(rightLeg.yRot); this.rLegZ = wrapRadians(rightLeg.zRot);
			this.lLegX = wrapRadians(leftLeg.xRot); this.lLegY = wrapRadians(leftLeg.yRot); this.lLegZ = wrapRadians(leftLeg.zRot);
			this.rLegOffY = rightLeg.y - 12.0f;
			this.rLegOffZ = rightLeg.z;
			this.dip = 0.0f;
			this.wholePitch = 0.0f;
			this.wholeYaw = 0.0f;
		}

		static void lerp(PoseSnapshot a, PoseSnapshot b, float k, PoseSnapshot out) {
			out.headX = Mth.lerp(k, a.headX, b.headX);
			out.headY = Mth.lerp(k, a.headY, b.headY);
			out.headZ = Mth.lerp(k, a.headZ, b.headZ);
			out.bodyX = Mth.lerp(k, a.bodyX, b.bodyX);
			out.bodyY = Mth.lerp(k, a.bodyY, b.bodyY);
			out.bodyZ = Mth.lerp(k, a.bodyZ, b.bodyZ);
			out.rArmX = Mth.lerp(k, a.rArmX, b.rArmX);
			out.rArmY = Mth.lerp(k, a.rArmY, b.rArmY);
			out.rArmZ = Mth.lerp(k, a.rArmZ, b.rArmZ);
			out.lArmX = Mth.lerp(k, a.lArmX, b.lArmX);
			out.lArmY = Mth.lerp(k, a.lArmY, b.lArmY);
			out.lArmZ = Mth.lerp(k, a.lArmZ, b.lArmZ);
			out.rLegX = Mth.lerp(k, a.rLegX, b.rLegX);
			out.rLegY = Mth.lerp(k, a.rLegY, b.rLegY);
			out.rLegZ = Mth.lerp(k, a.rLegZ, b.rLegZ);
			out.lLegX = Mth.lerp(k, a.lLegX, b.lLegX);
			out.lLegY = Mth.lerp(k, a.lLegY, b.lLegY);
			out.lLegZ = Mth.lerp(k, a.lLegZ, b.lLegZ);
			out.rLegOffY = Mth.lerp(k, a.rLegOffY, b.rLegOffY);
			out.rLegOffZ = Mth.lerp(k, a.rLegOffZ, b.rLegOffZ);
			out.dip = Mth.lerp(k, a.dip, b.dip);
			out.wholePitch = Mth.lerp(k, a.wholePitch, b.wholePitch);
			out.wholeYaw = Mth.lerp(k, a.wholeYaw, b.wholeYaw);
		}
	}

	private static final class AnimState {
		float lastAgeTicks = -1.0f;
		int lastModeTag = 0;
		float crossfadeT = 1.0f;
		float crossfadeDur = 0.14f;
		boolean hasRenderedPose = false;
		final PoseSnapshot prevPose = new PoseSnapshot();
		final PoseSnapshot blendFromPose = new PoseSnapshot();
		final PoseSnapshot targetPose = new PoseSnapshot();
		final PoseSnapshot finalPose = new PoseSnapshot();
	}

	private static final Map<Integer, AnimState> STATES = new ConcurrentHashMap<>();

	private BlackKnifeAnimationHelper() {}

	public static void forget(int entityId) {
		STATES.remove(entityId);
	}

	public static void clearAll() {
		STATES.clear();
	}

	/** Phase angulaire (radians) de l'oscillation verticale de flottement. */
	public static float computeHoverPhase(float ageTicks) {
		return (ageTicks / 20.0f) * BlackKnifeParameters.FLOAT_BOB_FREQUENCY_HZ * ((float) (Math.PI * 2.0));
	}

	/**
	 * Decalage vertical cosmetique au-dessus du sol (en blocs) :
	 * vaut exactement FLOAT_MIN_HEIGHT_BLOCKS (0.50) au point le plus bas
	 * et monte de FLOAT_BOB_RANGE_BLOCKS (0.30) jusqu'a 0.80 bloc.
	 */
	public static float computeHoverLift(float ageTicks) {
		float phase = computeHoverPhase(ageTicks);
		float wave01 = 0.5f + 0.5f * Mth.sin(phase);
		return BlackKnifeParameters.FLOAT_MIN_HEIGHT_BLOCKS + BlackKnifeParameters.FLOAT_BOB_RANGE_BLOCKS * wave01;
	}

	public static void apply(
		AvatarRenderState state,
		AvatarRenderStateDuck duck,
		ModelPart head,
		ModelPart body,
		ModelPart rightArm,
		ModelPart leftArm,
		ModelPart rightLeg,
		ModelPart leftLeg
	) {
		int entityId = duck.jjkcraft$getBlackKnifeEntityId();
		float age = duck.jjkcraft$getBlackKnifeAgeTicks();
		float introElapsed = duck.jjkcraft$getBlackKnifeIntroElapsed();
		float m1 = duck.jjkcraft$getBlackKnifeM1Progress();
		int m1Index = duck.jjkcraft$getBlackKnifeM1ComboIndex();
		float star = duck.jjkcraft$getBlackKnifeStarProgress();

		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		float dtSec = stepTime(anim, age, head, body, rightArm, leftArm, rightLeg, leftLeg);

		int modeTag;
		if (star >= 0.0f && star < 1.0f) {
			modeTag = 20;
		} else if (m1 >= 0.0f && m1 < 1.0f) {
			modeTag = 10 + (m1Index & 1);
		} else if (introElapsed >= 0.0f) {
			modeTag = 3;
		} else {
			modeTag = 0;
		}

		PoseSnapshot target = anim.targetPose;
		computeIdleHoverPose(state, age, head, target);
		if (modeTag == 20) {
			applyStarAttackPose(state, star, target);
		} else if (modeTag >= 10) {
			applyM1Overlay(state, m1, m1Index, target);
		} else if (modeTag == 3) {
			applyIntroPose(introElapsed, target);
		}

		if (!anim.hasRenderedPose) {
			anim.prevPose.copyFrom(target);
			anim.blendFromPose.copyFrom(target);
			anim.finalPose.copyFrom(target);
			anim.lastModeTag = modeTag;
			anim.crossfadeT = 1.0f;
			anim.hasRenderedPose = true;
		} else {
			if (modeTag != anim.lastModeTag) {
				anim.blendFromPose.copyFrom(anim.prevPose);
				anim.crossfadeT = 0.0f;
				anim.crossfadeDur = modeTag >= 10 ? 0.09f : 0.16f;
				anim.lastModeTag = modeTag;
			}
			if (anim.crossfadeT < 1.0f && dtSec > 0.0f) {
				anim.crossfadeT = Math.min(1.0f, anim.crossfadeT + dtSec / anim.crossfadeDur);
			}
			float blend = smoothStep(anim.crossfadeT);
			PoseSnapshot.lerp(anim.blendFromPose, target, blend, anim.finalPose);
			anim.prevPose.copyFrom(anim.finalPose);
		}

		applyToModelParts(anim.finalPose, head, body, rightArm, leftArm, rightLeg, leftLeg);
	}

	private static void computeIdleHoverPose(
		AvatarRenderState state,
		float age,
		ModelPart head,
		PoseSnapshot out
	) {
		float phase = computeHoverPhase(age);
		float bobWave = Mth.sin(phase);
		float bobCos = Mth.cos(phase);
		float bobLag = Mth.sin(phase - 0.55f);

		out.bodyX = 0.030f + 0.015f * bobCos;
		out.bodyY = 0.000f;
		out.bodyZ = 0.040f;

		out.headX = -0.020f + Mth.clamp(head.xRot, -0.45f, 0.45f) * 0.35f;
		out.headY = Mth.clamp(head.yRot, -0.55f, 0.55f) * 0.55f;
		out.headZ = 0.012f * bobWave;

		out.rArmX = -0.550f + 0.03f * bobLag;
		out.rArmY = 0.000f;
		out.rArmZ = 0.020f + 0.02f * bobCos;

		out.lArmX = 0.010f + 0.025f * bobLag;
		out.lArmY = 0.000f;
		out.lArmZ = -0.150f - 0.015f * bobCos;

		out.rLegX = 0.440f + 0.035f * bobLag;
		out.rLegY = 0.000f;
		out.rLegZ = 0.010f;
		out.rLegOffY = -1.800f;
		out.rLegOffZ = -0.550f;

		out.lLegX = -0.030f + 0.02f * bobLag;
		out.lLegY = 0.000f;
		out.lLegZ = -0.040f;

		out.dip = 0.0f;
		out.wholePitch = 0.0f;
		out.wholeYaw = 0.0f;
	}

	private static void applyIntroPose(float elapsed, PoseSnapshot pose) {
		float total = BlackKnifeIntroState.TOTAL_TICKS;
		float t = Mth.clamp(elapsed / total, 0.0f, 1.0f);
		float fadeStart = 240.0f;
		float fadeOut = 1.0f - smoothStep((elapsed - fadeStart) / (total - fadeStart));
		if (fadeOut <= 0.001f) {
			return;
		}
		// Repères en ticks (video 14 s) : 0 flotte en haut, bras replies | 20 -> 90 descente, bras qui s'ouvrent
		// | 90 gros coup, rugissement bras ecartes | 185 -> 200 bras de la lame leve | 240 -> 280 retour au repos
		float k20 = 20.0f / 280.0f, k90 = 90.0f / 280.0f, k100 = 100.0f / 280.0f;
		float k185 = 185.0f / 280.0f, k200 = 200.0f / 280.0f, k240 = 240.0f / 280.0f;
		// enveloppe douce : avant, le tremblement s'allumait/s'eteignait d'un coup (saut de ~1,7 degre a 100 et a 190)
		float trembleEnv = smoothStep((elapsed - 100.0f) / 8.0f) * (1.0f - smoothStep((elapsed - 182.0f) / 8.0f));
		float tremble = Mth.sin(elapsed * 1.6f) * 0.03f * trembleEnv;

		float bodyX = kfs(t, 0f, 0.14f, SM, k20, 0.18f, SM, k90, -0.08f, SM, k100, -0.16f, OUT, k185, -0.14f, SM, k200, 0.10f, SM, k240, 0.04f, SM, 1f, 0.03f, SM);
		float bodyY = kfs(t, 0f, 0.0f, SM, k90, -0.18f, SM, k100, 0.0f, OUT, k200, 0.16f, SM, 1f, 0.0f, SM);
		float bodyZ = kfs(t, 0f, 0.0f, SM, k90, 0.0f, SM, k200, -0.05f, SM, 1f, 0.0f, SM);

		float headX = kfs(t, 0f, 0.26f, SM, k90, 0.14f, SM, k100, -0.45f, OUT, k185, -0.42f, SM, k200, -0.06f, SM, 1f, -0.02f, SM);
		float headY = kfs(t, 0f, 0.0f, SM, k90, 0.16f, SM, k100, 0.0f, OUT, k185, 0.0f, SM, k200, -0.18f, SM, 1f, 0.0f, SM);

		float rArmX = kfs(t, 0f, -0.58f, SM, k20, -0.60f, SM, k90, -0.20f, SM, k100, -0.10f, OUT, k185, -0.10f, SM, k200, -0.12f, SM, k240, -0.30f, SM, 1f, -0.55f, SM);
		float rArmY = kfs(t, 0f, 0.55f, SM, k20, 0.50f, SM, k90, -0.15f, SM, k100, -0.10f, OUT, k185, -0.10f, SM, k200, -0.10f, SM, 1f, 0.0f, SM);
		float rArmZ = kfs(t, 0f, -0.12f, SM, k20, -0.10f, SM, k90, 0.52f, SM, k100, 1.35f, OUT, k185, 1.35f, SM, k200, 1.24f, SM, k240, 0.60f, SM, 1f, 0.02f, SM) + tremble;

		float lArmX = kfs(t, 0f, -0.62f, SM, k20, -0.64f, SM, k90, -1.18f, SM, k100, -0.10f, OUT, k185, -0.10f, SM, k200, -0.68f, SM, k240, -0.30f, SM, 1f, 0.01f, SM);
		float lArmY = kfs(t, 0f, -0.55f, SM, k20, -0.50f, SM, k90, 0.65f, SM, k100, 0.10f, OUT, k185, 0.10f, SM, k200, 0.92f, SM, 1f, 0.0f, SM);
		float lArmZ = kfs(t, 0f, 0.12f, SM, k20, 0.10f, SM, k90, -0.35f, SM, k100, -1.35f, OUT, k185, -1.35f, SM, k200, -0.26f, SM, 1f, -0.15f, SM) - tremble;

		float rLegX = kfs(t, 0f, 0.16f, SM, k90, 0.34f, SM, k100, 0.42f, OUT, 1f, 0.44f, SM);
		float lLegX = kfs(t, 0f, 0.06f, SM, k90, -0.10f, SM, k100, -0.04f, OUT, 1f, -0.03f, SM);

		pose.bodyX = mx(fadeOut, pose.bodyX, bodyX);
		pose.bodyY = mx(fadeOut, pose.bodyY, bodyY);
		pose.bodyZ = mx(fadeOut, pose.bodyZ, bodyZ);
		pose.headX = mx(fadeOut, pose.headX, headX);
		pose.headY = mx(fadeOut, pose.headY, headY);
		pose.rArmX = mx(fadeOut, pose.rArmX, rArmX);
		pose.rArmY = mx(fadeOut, pose.rArmY, rArmY);
		pose.rArmZ = mx(fadeOut, pose.rArmZ, rArmZ);
		pose.lArmX = mx(fadeOut, pose.lArmX, lArmX);
		pose.lArmY = mx(fadeOut, pose.lArmY, lArmY);
		pose.lArmZ = mx(fadeOut, pose.lArmZ, lArmZ);
		pose.rLegX = mx(fadeOut, pose.rLegX, rLegX);
		pose.lLegX = mx(fadeOut, pose.lLegX, lLegX);
	}

	/**
	 * Posture de l'attaque [1] Star Attack :
	 * - bras droit tendu droit vers l'avant pour projeter le cône et viser les étoiles ;
	 * - bras gauche tenant l'épée en retrait sur le côté ;
	 * - léger tremblement lors de la charge rouge (0.55..0.70) et recul net à la détonation (0.70).
	 */
	private static void applyStarAttackPose(AvatarRenderState state, float p, PoseSnapshot pose) {
		float pitchRad = Mth.clamp(state.xRot * Mth.DEG_TO_RAD * 0.65f, -0.55f, 0.55f);
		float w = smoothStep(p / 0.06f) * (1.0f - smoothStep((p - 0.88f) / 0.12f));
		float burstKick = (p >= 0.70f && p < 0.84f) ? Mth.sin(((p - 0.70f) / 0.14f) * (float) Math.PI) : 0.0f;
		float lockTremble = (p >= 0.55f && p < 0.71f) ? Mth.sin(p * 320.0f) * 0.03f : 0.0f;

		pose.bodyX = mx(w, pose.bodyX, kf(p, 0f, 0.04f, SM, 0.08f, 0.12f, OUT, 0.70f, 0.14f, SM, 0.74f, -0.18f, OUT, 1f, 0.03f, SM));
		pose.bodyY = mx(w, pose.bodyY, kf(p, 0f, 0.0f, SM, 0.08f, -0.22f, OUT, 0.70f, -0.24f, SM, 0.76f, 0.12f, OUT, 1f, 0.0f, SM));
		pose.headX = mx(w, pose.headX, pitchRad * 0.65f - burstKick * 0.14f);
		pose.headY = mx(w, pose.headY, kf(p, 0f, 0.0f, SM, 0.08f, 0.18f, OUT, 0.70f, 0.18f, SM, 1f, 0.0f, SM));

		// Bras droit pointé droit devant (viseur du cône)
		pose.rArmX = mx(w, pose.rArmX, -1.56f + pitchRad - burstKick * 0.35f + lockTremble);
		pose.rArmY = mx(w, pose.rArmY, -0.14f);
		pose.rArmZ = mx(w, pose.rArmZ, 0.06f + lockTremble);

		// Bras gauche avec l'épée tiré vers l'arrière en contrepoids
		pose.lArmX = mx(w, pose.lArmX, 0.38f + burstKick * 0.25f);
		pose.lArmY = mx(w, pose.lArmY, 0.24f);
		pose.lArmZ = mx(w, pose.lArmZ, -0.32f);
	}

	private static void applyM1Overlay(
		AvatarRenderState state,
		float p,
		int comboIndex,
		PoseSnapshot pose
	) {
		int idx = comboIndex & 1;
		float t = impactClock(p, M1_STRIKE, M1_HOLD);
		float pitchRad = Mth.clamp(state.xRot * Mth.DEG_TO_RAD * 0.50f, -0.45f, 0.45f);
		// Maintien prolonge dans la pose de fin (jusqu'a 88 % du coup) avant le retour vers idle
		float w = 1.0f - smoothStep((p - 0.88f) / 0.12f);
		float aim = smoothBellWindow(t, 0.12f, M1_STRIKE, 0.52f, 0.88f) * pitchRad;
		float shiver = (p > M1_STRIKE && p < M1_STRIKE + M1_HOLD) ? Mth.sin(p * 220.0f) * 0.035f : 0.0f;

		if (idx == 0) {
			m1Hit0(pose, w, t, M1_STRIKE, aim, shiver);
		} else {
			m1Hit1(pose, w, t, M1_STRIKE, aim, shiver);
		}
	}

	/**
	 * M1 #0 : grand coup diagonal qui balaie de bas-gauche vers haut-droite et se fige dans la pose 1 :
	 * - epee tenue en travers du torse, pointe vers le haut-droite
	 * - bras droit tendu a l'horizontale sur le cote
	 * - jambes resserrees/croisees en suspension
	 */
	private static void m1Hit0(PoseSnapshot pose, float w, float t, float S, float aim, float shiver) {
		float bodyX = kf(t, 0f, 0.04f, SM, 0.14f, -0.10f, SM, S, 0.20f, IN, 0.50f, 0.04f, OUT, 0.88f, 0.04f, SM, 1f, 0.03f, SM);
		float bodyY = kf(t, 0f, 0.0f, SM, 0.14f, -0.38f, SM, S, 0.24f, IN, 0.50f, 0.12f, OUT, 0.88f, 0.12f, SM, 1f, 0.0f, SM);
		float bodyZ = kf(t, 0f, 0.0f, SM, 0.14f, 0.08f, SM, S, -0.05f, IN, 0.50f, -0.04f, OUT, 0.88f, -0.04f, SM, 1f, 0.04f, SM) + shiver;
		float yaw = kf(t, 0f, 0.0f, SM, 0.14f, -0.18f, SM, S, 0.16f, IN, 0.50f, 0.10f, OUT, 0.88f, 0.10f, SM, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.0f, SM, 0.14f, 0.7f, SM, S, 1.3f, IN, 0.50f, 0.25f, OUT, 0.88f, 0.20f, SM, 1f, 0.0f, SM);

		pose.bodyX = mx(w, pose.bodyX, bodyX);
		pose.bodyY = mx(w, pose.bodyY, bodyY);
		pose.bodyZ = mx(w, pose.bodyZ, bodyZ);
		pose.wholeYaw = mx(w, pose.wholeYaw, yaw);
		pose.dip = mx(w, pose.dip, dip);

		pose.headX = mx(w, pose.headX, kf(t, 0f, 0.0f, SM, 0.14f, -0.08f, SM, S, 0.06f, IN, 0.50f, 0.02f, OUT, 0.88f, 0.02f, SM, 1f, -0.02f, SM));
		pose.headY = mx(w, pose.headY, kf(t, 0f, 0.0f, SM, 0.14f, 0.22f, SM, S, -0.18f, IN, 0.50f, -0.10f, OUT, 0.88f, -0.10f, SM, 1f, 0.0f, SM));
		pose.headZ = mx(w, pose.headZ, kf(t, 0f, 0.0f, SM, 0.50f, -0.03f, OUT, 0.88f, -0.03f, SM, 1f, 0.0f, SM));

		// Bras gauche (epee) : armement large a gauche-arriere -> travers du torse -> pose finale diagonale haut-droite
		pose.lArmX = mx(w, pose.lArmX, kf(t, 0f, -0.25f, SM, 0.14f, -1.68f, SM, S, -1.10f, IN, 0.50f, -0.72f, OUT, 0.88f, -0.72f, SM, 1f, 0.01f, SM) + aim * 0.40f);
		pose.lArmY = mx(w, pose.lArmY, kf(t, 0f, 0.0f, SM, 0.14f, -0.92f, SM, S, 0.45f, IN, 0.50f, 1.05f, OUT, 0.88f, 1.05f, SM, 1f, 0.0f, SM));
		pose.lArmZ = mx(w, pose.lArmZ, kf(t, 0f, -0.15f, SM, 0.14f, -0.42f, SM, S, -0.28f, IN, 0.50f, -0.22f, OUT, 0.88f, -0.22f, SM, 1f, -0.15f, SM));

		// Bras droit (libre) : contrepoids tendu droit a l'horizontale sur le cote
		pose.rArmX = mx(w, pose.rArmX, kf(t, 0f, -0.45f, SM, 0.14f, -0.85f, SM, S, -0.18f, IN, 0.50f, -0.04f, OUT, 0.88f, -0.04f, SM, 1f, -0.55f, SM));
		pose.rArmY = mx(w, pose.rArmY, kf(t, 0f, 0.0f, SM, 0.14f, 0.25f, SM, S, -0.10f, IN, 0.50f, 0.0f, OUT, 0.88f, 0.0f, SM, 1f, 0.0f, SM));
		pose.rArmZ = mx(w, pose.rArmZ, kf(t, 0f, 0.10f, SM, 0.14f, 0.55f, SM, S, 1.32f, IN, 0.50f, 1.46f, OUT, 0.88f, 1.46f, SM, 1f, 0.02f, SM));

		// Jambes resserrees/croisees en suspension
		pose.rLegX = mx(w, pose.rLegX, kf(t, 0f, 0.40f, SM, 0.14f, 0.24f, SM, S, 0.46f, IN, 0.50f, 0.36f, OUT, 0.88f, 0.36f, SM, 1f, 0.44f, SM));
		pose.rLegZ = mx(w, pose.rLegZ, kf(t, 0f, 0.01f, SM, 0.50f, -0.06f, OUT, 0.88f, -0.06f, SM, 1f, 0.01f, SM));
		pose.lLegX = mx(w, pose.lLegX, kf(t, 0f, -0.03f, SM, 0.14f, -0.14f, SM, S, -0.08f, IN, 0.50f, -0.04f, OUT, 0.88f, -0.04f, SM, 1f, -0.03f, SM));
		pose.lLegZ = mx(w, pose.lLegZ, kf(t, 0f, -0.04f, SM, 0.50f, 0.02f, OUT, 0.88f, 0.02f, SM, 1f, -0.04f, SM));
		pose.rLegOffY = mx(w, pose.rLegOffY, -1.2f);
		pose.rLegOffZ = mx(w, pose.rLegOffZ, -0.35f);
	}

	/**
	 * M1 #1 : tres large coupe ascendante de en bas a gauche jusqu'en haut a droite,
	 * finissant figee dans la pose 2 :
	 * - armement bas-gauche ample (torsion + lame en bas a gauche)
	 * - balayage explosif en diagonale montante vers le haut-droite
	 * - pose finale : corps incline en 3/4, bras d'epee haut-droite, bras droit horizontal, foulee asymetrique
	 */
	private static void m1Hit1(PoseSnapshot pose, float w, float t, float S, float aim, float shiver) {
		float bodyX = kf(t, 0f, 0.04f, SM, 0.15f, 0.28f, SM, 0.24f, 0.24f, IN, S, 0.22f, IN, 0.50f, 0.16f, OUT, 0.88f, 0.16f, SM, 1f, 0.03f, SM);
		float bodyY = kf(t, 0f, 0.0f, SM, 0.15f, -0.36f, SM, 0.24f, 0.05f, IN, S, 0.24f, IN, 0.50f, 0.18f, OUT, 0.88f, 0.18f, SM, 1f, 0.0f, SM);
		float bodyZ = kf(t, 0f, 0.0f, SM, 0.15f, 0.18f, SM, 0.24f, -0.05f, IN, S, -0.22f, IN, 0.50f, -0.28f, OUT, 0.88f, -0.28f, SM, 1f, 0.04f, SM) + shiver;
		float yaw = kf(t, 0f, 0.0f, SM, 0.15f, -0.55f, SM, 0.24f, 0.0f, IN, S, 0.36f, IN, 0.50f, 0.46f, OUT, 0.88f, 0.46f, SM, 1f, 0.0f, SM);
		float pitch = kf(t, 0f, 0.0f, SM, 0.15f, 0.10f, SM, S, -0.06f, IN, 0.50f, -0.05f, OUT, 0.88f, -0.05f, SM, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.0f, SM, 0.15f, 1.45f, SM, 0.24f, 0.85f, IN, S, 0.38f, IN, 0.50f, 0.15f, OUT, 0.88f, 0.15f, SM, 1f, 0.0f, SM);

		pose.bodyX = mx(w, pose.bodyX, bodyX);
		pose.bodyY = mx(w, pose.bodyY, bodyY);
		pose.bodyZ = mx(w, pose.bodyZ, bodyZ);
		pose.wholeYaw = mx(w, pose.wholeYaw, yaw);
		pose.wholePitch = mx(w, pose.wholePitch, pitch);
		pose.dip = mx(w, pose.dip, dip);

		pose.headX = mx(w, pose.headX, kf(t, 0f, 0.0f, SM, 0.15f, 0.16f, SM, S, 0.08f, IN, 0.50f, 0.08f, OUT, 0.88f, 0.08f, SM, 1f, -0.02f, SM));
		pose.headY = mx(w, pose.headY, kf(t, 0f, 0.0f, SM, 0.15f, 0.42f, SM, S, -0.28f, IN, 0.50f, -0.36f, OUT, 0.88f, -0.36f, SM, 1f, 0.0f, SM));
		pose.headZ = mx(w, pose.headZ, kf(t, 0f, 0.0f, SM, 0.15f, -0.10f, SM, 0.50f, 0.14f, OUT, 0.88f, 0.14f, SM, 1f, 0.0f, SM));

		// Bras gauche (epee) : armement ample en bas a gauche -> grande coupe diagonale -> haut-droite prolongeant le corps
		pose.lArmX = mx(w, pose.lArmX, kf(t, 0f, 0.20f, SM, 0.15f, 0.85f, SM, 0.24f, -0.45f, IN, S, -1.25f, IN, 0.50f, -1.45f, OUT, 0.88f, -1.45f, SM, 1f, 0.01f, SM) + aim * 0.35f);
		pose.lArmY = mx(w, pose.lArmY, kf(t, 0f, 0.0f, SM, 0.15f, -0.15f, SM, 0.24f, 0.25f, IN, S, 0.46f, IN, 0.50f, 0.40f, OUT, 0.88f, 0.40f, SM, 1f, 0.0f, SM));
		pose.lArmZ = mx(w, pose.lArmZ, kf(t, 0f, -0.25f, SM, 0.15f, -0.65f, SM, 0.24f, -0.20f, IN, S, -0.48f, IN, 0.50f, -0.58f, OUT, 0.88f, -0.58f, SM, 1f, -0.15f, SM));

		// Bras droit (libre) : elan vers l'arriere puis contrepoids tendu droit a l'horizontale sur le cote
		pose.rArmX = mx(w, pose.rArmX, kf(t, 0f, -0.30f, SM, 0.15f, -0.45f, SM, S, 0.04f, IN, 0.50f, 0.08f, OUT, 0.88f, 0.08f, SM, 1f, -0.55f, SM));
		pose.rArmY = mx(w, pose.rArmY, kf(t, 0f, 0.0f, SM, 0.15f, 0.22f, SM, S, -0.18f, IN, 0.50f, -0.22f, OUT, 0.88f, -0.22f, SM, 1f, 0.0f, SM));
		pose.rArmZ = mx(w, pose.rArmZ, kf(t, 0f, 0.25f, SM, 0.15f, 0.72f, SM, S, 1.38f, IN, 0.50f, 1.48f, OUT, 0.88f, 1.48f, SM, 1f, 0.02f, SM));

		// Foulee flottante asymetrique
		pose.rLegX = mx(w, pose.rLegX, kf(t, 0f, 0.40f, SM, 0.15f, 0.54f, SM, S, 0.48f, IN, 0.50f, 0.44f, OUT, 0.88f, 0.44f, SM, 1f, 0.44f, SM));
		pose.rLegZ = mx(w, pose.rLegZ, kf(t, 0f, 0.01f, SM, 0.50f, -0.24f, OUT, 0.88f, -0.24f, SM, 1f, 0.01f, SM));
		pose.lLegX = mx(w, pose.lLegX, kf(t, 0f, -0.03f, SM, 0.15f, -0.44f, SM, S, -0.30f, IN, 0.50f, -0.26f, OUT, 0.88f, -0.26f, SM, 1f, -0.03f, SM));
		pose.lLegZ = mx(w, pose.lLegZ, kf(t, 0f, -0.04f, SM, 0.50f, -0.26f, OUT, 0.88f, -0.26f, SM, 1f, -0.04f, SM));
		pose.rLegOffY = mx(w, pose.rLegOffY, -0.8f);
		pose.rLegOffZ = mx(w, pose.rLegOffZ, -0.20f);
	}

	private static void applyToModelParts(
		PoseSnapshot out,
		ModelPart head, ModelPart body,
		ModelPart rightArm, ModelPart leftArm,
		ModelPart rightLeg, ModelPart leftLeg
	) {
		float waistZ = -12.0f * Mth.sin(out.bodyX);
		float waistY = 12.0f * (1.0f - Mth.cos(out.bodyX));
		float shoulderWaistZ = -10.0f * Mth.sin(out.bodyX);
		float shoulderWaistY = 10.0f * (1.0f - Mth.cos(out.bodyX));
		float bodyY = out.dip + waistY;
		float armY = 2.0f + out.dip + shoulderWaistY;
		float rightArmX = -5.0f * Mth.cos(out.bodyY);
		float leftArmX = 5.0f * Mth.cos(out.bodyY);
		float rightArmZ = shoulderWaistZ + 5.0f * Mth.sin(out.bodyY);
		float leftArmZ = shoulderWaistZ - 5.0f * Mth.sin(out.bodyY);

		setRotatedPivot(body, 0.0f, bodyY, waistZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(head, 0.0f, bodyY, waistZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(rightArm, rightArmX, armY, rightArmZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(leftArm, leftArmX, armY, leftArmZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(rightLeg, -1.9f, 12.0f + out.rLegOffY + out.dip * 0.48f, out.rLegOffZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(leftLeg, 1.9f, 12.0f + out.dip * 0.48f, 0.0f, out.wholePitch, out.wholeYaw);

		head.xRot = out.headX + out.wholePitch; head.yRot = out.headY + out.wholeYaw; head.zRot = out.headZ;
		body.xRot = out.bodyX + out.wholePitch; body.yRot = out.bodyY + out.wholeYaw; body.zRot = out.bodyZ;
		rightArm.xRot = out.rArmX + out.wholePitch; rightArm.yRot = out.rArmY + out.wholeYaw; rightArm.zRot = out.rArmZ;
		leftArm.xRot = out.lArmX + out.wholePitch; leftArm.yRot = out.lArmY + out.wholeYaw; leftArm.zRot = out.lArmZ;
		rightLeg.xRot = out.rLegX + out.wholePitch; rightLeg.yRot = out.rLegY + out.wholeYaw; rightLeg.zRot = out.rLegZ;
		leftLeg.xRot = out.lLegX + out.wholePitch; leftLeg.yRot = out.lLegY + out.wholeYaw; leftLeg.zRot = out.lLegZ;
	}

	private static void setRotatedPivot(ModelPart part, float x, float y, float z, float pitch, float yaw) {
		float relativeY = y - 6.0f;
		float cosPitch = Mth.cos(pitch);
		float sinPitch = Mth.sin(pitch);
		float pitchedY = relativeY * cosPitch - z * sinPitch + 6.0f;
		float pitchedZ = relativeY * sinPitch + z * cosPitch;
		float cosYaw = Mth.cos(yaw);
		float sinYaw = Mth.sin(yaw);
		part.x = x * cosYaw + pitchedZ * sinYaw;
		part.y = pitchedY;
		part.z = -x * sinYaw + pitchedZ * cosYaw;
	}

	private static float stepTime(
		AnimState anim,
		float age,
		ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg
	) {
		float dtSec = 0.0f;
		if (!anim.hasRenderedPose || age < anim.lastAgeTicks - 0.5f) {
			anim.crossfadeT = 1.0f;
			anim.lastAgeTicks = age;
		} else if (age - anim.lastAgeTicks > 1.5f) {
			anim.blendFromPose.captureParts(head, body, rightArm, leftArm, rightLeg, leftLeg);
			anim.crossfadeT = 0.0f;
			anim.crossfadeDur = 0.16f;
			anim.lastAgeTicks = age;
			dtSec = 0.016f;
		} else if (age > anim.lastAgeTicks + 0.0001f) {
			dtSec = Mth.clamp((age - anim.lastAgeTicks) / 20.0f, 0.0f, 0.10f);
			anim.lastAgeTicks = age;
		}
		return dtSec;
	}

	private static float impactClock(float p, float strike, float hold) {
		if (p <= strike) return p;
		if (p < strike + hold) return strike;
		return strike + (p - strike - hold) * (1.0f - strike) / Math.max(0.01f, 1.0f - strike - hold);
	}

	/**
	 * Comme kf, mais sans freiner a chaque image cle : les segments "SM" sont relies par une spline C1 monotone
	 * (Fritsch-Carlson), donc le membre traverse l'image cle sans s'arreter. On garde un arret franc (vitesse nulle)
	 * aux extremites, aux maintiens, et de part et d'autre des segments OUT/IN (le coup sec du rugissement reste sec).
	 */
	private static float kfs(float t, float... k) {
		int n = k.length / 3;
		if (t <= k[0]) return k[1];
		if (t >= k[(n - 1) * 3]) return k[(n - 1) * 3 + 1];
		int i = 1;
		while (i < n - 1 && t > k[i * 3]) i++;
		int mode = (int) k[i * 3 + 2];
		if (mode != 0) {
			return kf(t, k);
		}
		float t0 = k[(i - 1) * 3], t1 = k[i * 3];
		float v0 = k[(i - 1) * 3 + 1], v1 = k[i * 3 + 1];
		float h = Math.max(1.0e-4f, t1 - t0);
		float sU = Mth.clamp((t - t0) / h, 0.0f, 1.0f);
		float d0 = kfsTangent(k, n, i - 1);
		float d1 = kfsTangent(k, n, i);
		float s2 = sU * sU, s3 = s2 * sU;
		return (2 * s3 - 3 * s2 + 1) * v0 + (s3 - 2 * s2 + sU) * h * d0 + (-2 * s3 + 3 * s2) * v1 + (s3 - s2) * h * d1;
	}

	private static float kfsTangent(float[] k, int n, int idx) {
		if (idx <= 0 || idx >= n - 1) return 0.0f;
		// segments voisins non "SM" : on s'arrete franchement sur l'image cle (anticipation avant le coup, fin de l'impact)
		if ((int) k[idx * 3 + 2] != 0 || (int) k[(idx + 1) * 3 + 2] != 0) return 0.0f;
		float dp = (k[idx * 3 + 1] - k[(idx - 1) * 3 + 1]) / Math.max(1.0e-4f, k[idx * 3] - k[(idx - 1) * 3]);
		float dn = (k[(idx + 1) * 3 + 1] - k[idx * 3 + 1]) / Math.max(1.0e-4f, k[(idx + 1) * 3] - k[idx * 3]);
		if (dp * dn <= 0.0f) return 0.0f;
		return 2.0f * dp * dn / (dp + dn);
	}

	private static float kf(float t, float... k) {
		if (t <= k[0]) return k[1];
		for (int i = 3; i < k.length; i += 3) {
			if (t <= k[i]) {
				float span = Math.max(1.0e-4f, k[i] - k[i - 3]);
				float u = Mth.clamp((t - k[i - 3]) / span, 0.0f, 1.0f);
				int mode = (int) k[i + 2];
				float e;
				if (mode == 1) e = easeOutCubic(u);
				else if (mode == 2) e = u * u * u;
				else e = smoothStep(u);
				return Mth.lerp(e, k[i - 2], k[i + 1]);
			}
		}
		return k[k.length - 2];
	}

	private static float mx(float weight, float current, float target) {
		return Mth.lerp(weight, current, target);
	}

	private static float smoothStep(float t) {
		float x = Mth.clamp(t, 0.0f, 1.0f);
		return x * x * (3.0f - 2.0f * x);
	}

	private static float easeOutCubic(float t) {
		float x = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - x * x * x;
	}

	private static float wrapRadians(float angle) {
		float twoPi = (float) (Math.PI * 2.0);
		float wrapped = angle % twoPi;
		if (wrapped > Math.PI) wrapped -= twoPi;
		if (wrapped < -Math.PI) wrapped += twoPi;
		return wrapped;
	}

	private static float smoothBellWindow(float t, float inStart, float inEnd, float outStart, float outEnd) {
		if (t <= inStart || t >= outEnd) return 0.0f;
		float a = smoothStep((t - inStart) / Math.max(0.01f, inEnd - inStart));
		float b = 1.0f - smoothStep((t - outStart) / Math.max(0.01f, outEnd - outStart));
		return a * b;
	}
}
