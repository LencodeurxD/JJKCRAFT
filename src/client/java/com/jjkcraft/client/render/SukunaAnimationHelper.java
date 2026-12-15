package com.jjkcraft.client.render;

import com.jjkcraft.client.combat.SukunaIntroState;
import com.jjkcraft.network.SukunaAnimPayload;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Solveur procedural complet d'animations pour Ryomen Sukuna (forme Heian a 4 bras).
 *
 * Principes :
 * - Mouvement ancre, lourd et physique : Sukuna se deplace comme un combattant humain surpuissant et maitrise,
 *   jamais comme un spectre ou une marionnette flottante.
 * - Transformation organique continue (courbes chevauchantes, sans decoupage rigide etape par etape).
 * - Quatre bras animes independamment avec appuis, anticipation et suivi naturel, sans aucune collision.
 */
public final class SukunaAnimationHelper {
	private static final float IDLE_CYCLE_TICKS = 160.0f; // 8 s : cycle exact pour boucle propre sans flottement

	public static final class LowerArmPose {
		public float emergence = 0.0f;
		public float shX, shY, shZ;
		public float elX, elY, elZ;

		public void copyFrom(LowerArmPose o) {
			this.emergence = o.emergence;
			this.shX = o.shX; this.shY = o.shY; this.shZ = o.shZ;
			this.elX = o.elX; this.elY = o.elY; this.elZ = o.elZ;
		}

		public static void lerp(LowerArmPose a, LowerArmPose b, float k, LowerArmPose out) {
			out.emergence = Mth.lerp(k, a.emergence, b.emergence);
			out.shX = Mth.lerp(k, a.shX, b.shX);
			out.shY = Mth.lerp(k, a.shY, b.shY);
			out.shZ = Mth.lerp(k, a.shZ, b.shZ);
			out.elX = Mth.lerp(k, a.elX, b.elX);
			out.elY = Mth.lerp(k, a.elY, b.elY);
			out.elZ = Mth.lerp(k, a.elZ, b.elZ);
		}
	}

	public static final class LayerState {
		public final LowerArmPose rightLower = new LowerArmPose();
		public final LowerArmPose leftLower = new LowerArmPose();
		public float markingAlpha = 1.0f;
		public float smirkAlpha = 1.0f;
	}

	private static final class PoseSnapshot {
		float headX, headY, headZ;
		float bodyX, bodyY, bodyZ;
		float rArmX, rArmY, rArmZ;
		float lArmX, lArmY, lArmZ;
		float rLegX, rLegY, rLegZ;
		float lLegX, lLegY, lLegZ;
		float dip;
		float shoulderDrop;
		float extraRightZ;
		float extraLeftZ;
		float wholePitch;
		float wholeYaw;
		final LowerArmPose rLower = new LowerArmPose();
		final LowerArmPose lLower = new LowerArmPose();
		float markingAlpha = 1.0f;
		float smirkAlpha = 1.0f;

		void copyFrom(PoseSnapshot o) {
			this.headX = o.headX; this.headY = o.headY; this.headZ = o.headZ;
			this.bodyX = o.bodyX; this.bodyY = o.bodyY; this.bodyZ = o.bodyZ;
			this.rArmX = o.rArmX; this.rArmY = o.rArmY; this.rArmZ = o.rArmZ;
			this.lArmX = o.lArmX; this.lArmY = o.lArmY; this.lArmZ = o.lArmZ;
			this.rLegX = o.rLegX; this.rLegY = o.rLegY; this.rLegZ = o.rLegZ;
			this.lLegX = o.lLegX; this.lLegY = o.lLegY; this.lLegZ = o.lLegZ;
			this.dip = o.dip;
			this.shoulderDrop = o.shoulderDrop;
			this.extraRightZ = o.extraRightZ;
			this.extraLeftZ = o.extraLeftZ;
			this.wholePitch = o.wholePitch;
			this.wholeYaw = o.wholeYaw;
			this.rLower.copyFrom(o.rLower);
			this.lLower.copyFrom(o.lLower);
			this.markingAlpha = o.markingAlpha;
			this.smirkAlpha = o.smirkAlpha;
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
			this.dip = 0.0f;
			this.shoulderDrop = 0.0f;
			this.extraRightZ = 0.0f;
			this.extraLeftZ = 0.0f;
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
			out.dip = Mth.lerp(k, a.dip, b.dip);
			out.shoulderDrop = Mth.lerp(k, a.shoulderDrop, b.shoulderDrop);
			out.extraRightZ = Mth.lerp(k, a.extraRightZ, b.extraRightZ);
			out.extraLeftZ = Mth.lerp(k, a.extraLeftZ, b.extraLeftZ);
			out.wholePitch = Mth.lerp(k, a.wholePitch, b.wholePitch);
			out.wholeYaw = Mth.lerp(k, a.wholeYaw, b.wholeYaw);
			LowerArmPose.lerp(a.rLower, b.rLower, k, out.rLower);
			LowerArmPose.lerp(a.lLower, b.lLower, k, out.lLower);
			out.markingAlpha = Mth.lerp(k, a.markingAlpha, b.markingAlpha);
			out.smirkAlpha = Mth.lerp(k, a.smirkAlpha, b.smirkAlpha);
		}
	}

	private static final class AnimState {
		float lastAgeTicks = -1.0f;
		float moveBlend = 0.0f;
		float sprintBlend = 0.0f;
		float legAmp = 0.0f;
		int lastModeTag = 0;
		float crossfadeT = 1.0f;
		float crossfadeDur = 0.14f;
		boolean hasRenderedPose = false;
		final PoseSnapshot prevPose = new PoseSnapshot();
		final PoseSnapshot blendFromPose = new PoseSnapshot();
		final PoseSnapshot targetPose = new PoseSnapshot();
		final PoseSnapshot introIdleScratch = new PoseSnapshot();
		final PoseSnapshot finalPose = new PoseSnapshot();
		final LayerState layerState = new LayerState();
	}

	private static final Map<Integer, AnimState> STATES = new ConcurrentHashMap<>();

	private SukunaAnimationHelper() {}

	public static void forget(int entityId) {
		STATES.remove(entityId);
		SukunaIntroState.forget(entityId);
	}

	public static void clearAll() {
		STATES.clear();
		SukunaIntroState.reset();
	}

	@Nullable
	public static LayerState getLayerState(int entityId) {
		AnimState st = STATES.get(entityId);
		return st != null ? st.layerState : null;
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
		int entityId = duck.jjkcraft$getSukunaEntityId();
		float age = duck.jjkcraft$getSukunaAgeTicks();
		float walkPos = state.walkAnimationPos;
		float walkSpeed = Mth.clamp(state.walkAnimationSpeed, 0.0f, 1.0f);
		float moveSpeed = duck.jjkcraft$getSukunaMoveSpeed();

		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		float dtSec = stepTime(anim, age, walkSpeed, moveSpeed, duck.jjkcraft$isSukunaSprinting(), head, body, rightArm, leftArm, rightLeg, leftLeg);

		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		float m1 = duck.jjkcraft$getSukunaM1Progress();
		int m1Index = duck.jjkcraft$getSukunaM1ComboIndex();

		float moveBlend = Mth.clamp(anim.moveBlend, 0.0f, 1.0f);
		float sprintWeight = Mth.clamp(anim.sprintBlend, 0.0f, 1.0f);
		float runBlend = moveBlend * sprintWeight;
		float walkBlend = moveBlend * (1.0f - sprintWeight);
		float idleBlend = 1.0f - moveBlend;
		float legAmp = Mth.clamp(anim.legAmp, 0.0f, 1.0f);

		int modeTag;
		if (m1 >= 0.0f && m1 < 1.0f) {
			modeTag = 10 + m1Index;
		} else if (introElapsed >= 0.0f) {
			modeTag = 3;
		} else if (runBlend > 0.35f) {
			modeTag = 2;
		} else if (moveBlend > 0.14f) {
			modeTag = 1;
		} else {
			modeTag = 0;
		}

		if (anim.hasRenderedPose && modeTag != anim.lastModeTag) {
			anim.blendFromPose.copyFrom(anim.prevPose);
			anim.crossfadeT = 0.0f;
			if (modeTag >= 10) {
				// Coup enchaine : on repart de la pose en cours, tres vite et sans retour par la pose neutre
				anim.crossfadeDur = anim.lastModeTag >= 10 ? 0.07f : 0.05f;
			} else if (anim.lastModeTag >= 10) {
				anim.crossfadeDur = 0.16f;
			} else if (anim.lastModeTag == 3) {
				anim.crossfadeDur = 0.18f;
			} else {
				anim.crossfadeDur = 0.13f;
			}
		}
		anim.lastModeTag = modeTag;
		if (anim.lastAgeTicks >= 0.0f && dtSec > 0.0f && anim.crossfadeT < 1.0f) {
			anim.crossfadeT = Mth.clamp(anim.crossfadeT + dtSec / Math.max(0.01f, anim.crossfadeDur), 0.0f, 1.0f);
		}

		PoseSnapshot target = anim.targetPose;
		if (introElapsed >= 0.0f && m1 < 0.0f) {
			evaluateContinuousIntroPose(entityId, introElapsed, age, state, walkPos, legAmp, moveBlend, anim.introIdleScratch, target);
		} else {
			evaluateLocomotionPose(entityId, age, state, walkPos, legAmp, idleBlend, walkBlend, runBlend, target);
			if (m1 >= 0.0f && m1 < 1.0f) {
				applyM1Overlay(state, m1, m1Index, target);
			}
		}

		enforceArmClearance(target, modeTag);

		PoseSnapshot out = anim.finalPose;
		if (anim.crossfadeT < 1.0f) {
			PoseSnapshot.lerp(anim.blendFromPose, target, smoothStep(anim.crossfadeT), out);
		} else {
			out.copyFrom(target);
		}
		if (dtSec > 0.0f || !anim.hasRenderedPose) {
			anim.prevPose.copyFrom(out);
			anim.hasRenderedPose = true;
		}

		applyToModelParts(out, head, body, rightArm, leftArm, rightLeg, leftLeg);
		anim.layerState.rightLower.copyFrom(out.rLower);
		anim.layerState.leftLower.copyFrom(out.lLower);
		anim.layerState.markingAlpha = out.markingAlpha;
		anim.layerState.smirkAlpha = out.smirkAlpha;
	}

	/**
	 * Synchronise les 4 bras pendant les techniques existantes (Dismantle, Cleave, World Slash).
	 */
	public static void syncActiveSkillArms(
		AvatarRenderState state,
		AvatarRenderStateDuck duck,
		int sukunaMode,
		float sukunaProgress,
		float sukunaHoldBlend,
		ModelPart body
	) {
		int entityId = duck.jjkcraft$getSukunaEntityId();
		float age = duck.jjkcraft$getSukunaAgeTicks();
		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		PoseSnapshot target = anim.targetPose;
		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		setTransformedFullLower(entityId, introElapsed, target);

		if (sukunaMode == 0) {
			float p = sukunaProgress;
			float sweep = 1.0f - (1.0f - p) * (1.0f - p);
			float env = Mth.sin(p * (float) Math.PI);
			setLowerArm(target.rLower, 1.0f,
				Mth.lerp(env, -0.10f, Mth.lerp(sweep, -1.28f, -0.30f)),
				Mth.lerp(env, -0.04f, Mth.lerp(sweep, -0.22f, 0.30f)),
				Mth.lerp(env, 0.22f, 0.36f),
				Mth.lerp(env, -0.34f, -0.22f), 0.08f, 0.0f);
			setLowerArm(target.lLower, 1.0f,
				Mth.lerp(env, 0.06f, Mth.lerp(sweep, -0.42f, -1.20f)),
				Mth.lerp(env, 0.04f, Mth.lerp(sweep, 0.28f, -0.26f)),
				Mth.lerp(env, -0.20f, -0.38f),
				Mth.lerp(env, -0.26f, -0.32f), -0.08f, 0.0f);
		} else if (sukunaMode == 1) {
			float p = sukunaProgress;
			float env = Mth.sin(p * (float) Math.PI);
			setLowerArm(target.rLower, 1.0f, -0.10f + 0.30f * env, -0.06f, 0.24f, -0.45f, 0.05f, 0.0f);
			setLowerArm(target.lLower, 1.0f, -0.22f - 0.50f * env, 0.10f, -0.26f, -0.48f, -0.08f, 0.0f);
		} else {
			setLowerArm(target.rLower, 1.0f, -0.24f, -0.06f, 0.24f, -0.56f, 0.08f, 0.0f);
			setLowerArm(target.lLower, 1.0f, -0.08f, 0.04f, -0.22f, -0.40f, -0.06f, 0.0f);
		}

		anim.layerState.rightLower.copyFrom(target.rLower);
		anim.layerState.leftLower.copyFrom(target.lLower);
		anim.layerState.markingAlpha = target.markingAlpha;
		anim.layerState.smirkAlpha = target.smirkAlpha;
		anim.lastModeTag = 100;
		anim.lastAgeTicks = age;
	}

	/**
	 * Ajoute aux poses de capacité le même rythme que les M1 : préparation, accélération,
	 * gel visuel au contact et suivi du geste. Les bras gardent leurs poses dédiées à chaque sort.
	 */
	public static void syncAbilityBodyMotion(
		int mode,
		float progress,
		float holdBlend,
		float holdTicks,
		float domainBlend,
		ModelPart body,
		ModelPart rightLeg,
		ModelPart leftLeg
	) {
		boolean domainSign = mode == -2;
		float p = Mth.clamp(progress, 0.0f, 1.0f);
		float strike = switch (mode) {
			case SukunaAnimPayload.MODE_CROSS_X -> 0.42f;
			case SukunaAnimPayload.MODE_PROJECTILE -> 0.48f;
			case SukunaAnimPayload.MODE_CLEAVE_SNAP -> 0.50f;
			case SukunaAnimPayload.MODE_REALITY_RELEASE -> 0.34f;
			case SukunaAnimPayload.MODE_FUGA_RELEASE -> 0.22f;
			default -> 0.46f;
		};
		float hold = mode == SukunaAnimPayload.MODE_CLEAVE_SNAP ? 0.14f : 0.10f;
		boolean charging = mode == SukunaAnimPayload.MODE_REALITY_CHARGE || mode == SukunaAnimPayload.MODE_FUGA_CHARGE;
		boolean sustained = mode == SukunaAnimPayload.MODE_HOLD;
		float t = charging || sustained || domainSign ? p : impactClock(p, strike, hold);
		float weight;
		if (domainSign) {
			weight = Mth.clamp(domainBlend, 0.0f, 1.0f);
		} else if (sustained) {
			weight = Mth.clamp(holdBlend, 0.0f, 1.0f);
		} else if (charging) {
			weight = smoothStep(p / 0.12f);
		} else {
			weight = smoothStep(p / 0.08f) * (1.0f - smoothStep((p - 0.88f) / 0.12f));
		}
		if (weight <= 0.001f) return;

		float anticipation = 1.0f - smoothStep(t / Math.max(0.01f, strike));
		float follow = smoothStep((t - strike) / Math.max(0.01f, 1.0f - strike));
		float hit = domainSign || charging || sustained ? 0.0f
			: smoothBellWindow(p, strike - 0.07f, strike, strike + hold, strike + hold + 0.08f);
		float breathe = Mth.sin(holdTicks * 0.11f);
		float bodyX = 0.0f, bodyY = 0.0f, bodyZ = 0.0f;
		float rightLegX = 0.0f, leftLegX = 0.0f, stance = 0.0f;

		if (domainSign) {
			// Le mudra du domaine reste planté : seuls le torse et la respiration bougent.
			bodyX = 0.10f + breathe * 0.012f;
			bodyZ = -0.035f;
			stance = 0.0f;
		} else if (charging) {
			float charge = p * p * (3.0f - 2.0f * p);
			bodyX = (mode == SukunaAnimPayload.MODE_FUGA_CHARGE ? 0.12f : 0.06f) + breathe * 0.018f;
			bodyY = (mode == SukunaAnimPayload.MODE_FUGA_CHARGE ? -0.10f : 0.08f) * charge;
			bodyZ = Mth.sin(p * (float) Math.PI * 2.0f) * 0.025f;
			// Les charges restent ancrées; la puissance vient du torse et des bras.
			stance = 0.045f + 0.015f * charge;
			rightLegX = 0.025f * charge;
			leftLegX = 0.025f * charge;
		} else if (sustained) {
			bodyX = 0.08f + breathe * 0.02f;
			bodyY = 0.10f * Mth.sin(holdTicks * 0.045f);
			bodyZ = -0.035f;
			stance = 0.05f;
			rightLegX = 0.015f;
			leftLegX = 0.015f;
		} else {
			switch (mode) {
				case SukunaAnimPayload.MODE_CROSS_X -> {
					bodyX = kf(t, 0f, 0.04f, SM, 0.18f, 0.16f, SM, strike, 0.28f, IN, 0.70f, 0.02f, OUT, 1f, 0f, SM);
					bodyY = kf(t, 0f, 0.12f, SM, 0.18f, 0.34f, SM, strike, -0.42f, IN, 0.70f, -0.12f, OUT, 1f, 0f, SM);
					bodyZ = hit * 0.035f;
					stance = 0.08f;
					rightLegX = 0.10f * anticipation - 0.03f * follow;
					leftLegX = -0.04f * anticipation + 0.07f * follow;
				}
				case SukunaAnimPayload.MODE_PROJECTILE -> {
					bodyX = kf(t, 0f, 0.12f, SM, 0.20f, 0.30f, SM, strike, 0.40f, IN, 0.68f, -0.08f, OUT, 1f, 0f, SM);
					bodyY = kf(t, 0f, -0.16f, SM, 0.20f, -0.28f, SM, strike, 0.16f, IN, 0.72f, 0.04f, OUT, 1f, 0f, SM);
					stance = 0.08f;
					rightLegX = 0.12f * anticipation - 0.04f * follow;
					leftLegX = -0.03f * anticipation + 0.08f * follow;
				}
				case SukunaAnimPayload.MODE_CLEAVE_SNAP -> {
					bodyX = kf(t, 0f, -0.04f, SM, 0.32f, -0.22f, SM, strike, 0.46f, IN, 0.76f, 0.05f, OUT, 1f, 0f, SM);
					bodyY = kf(t, 0f, 0.02f, SM, 0.32f, 0.16f, SM, strike, -0.08f, IN, 0.76f, -0.02f, OUT, 1f, 0f, SM);
					bodyZ = hit * 0.045f;
					// Cleave est un coup vertical planté, sans pas ni jambes qui s'écartent.
					stance = 0.055f;
					rightLegX = 0.055f * anticipation + 0.025f * follow;
					leftLegX = 0.035f * anticipation - 0.015f * follow;
				}
				case SukunaAnimPayload.MODE_REALITY_RELEASE -> {
					bodyX = kf(t, 0f, 0.06f, SM, 0.12f, 0.18f, SM, strike, 0.52f, IN, 0.72f, -0.10f, OUT, 1f, 0f, SM);
					bodyY = kf(t, 0f, 0.10f, SM, 0.12f, 0.26f, SM, strike, -0.36f, IN, 0.70f, -0.08f, OUT, 1f, 0f, SM);
					bodyZ = hit * 0.05f;
					stance = 0.06f;
					rightLegX = 0.09f * anticipation - 0.035f * follow;
					leftLegX = -0.025f * anticipation + 0.08f * follow;
				}
				case SukunaAnimPayload.MODE_FUGA_RELEASE -> {
					bodyX = kf(t, 0f, 0.10f, SM, 0.10f, 0.32f, SM, strike, 0.58f, IN, 0.70f, -0.12f, OUT, 1f, 0f, SM);
					bodyY = kf(t, 0f, 0f, SM, 0.10f, -0.10f, SM, strike, 0.12f, IN, 0.70f, 0.02f, OUT, 1f, 0f, SM);
					bodyZ = hit * 0.06f;
					// Fuga pousse depuis les appuis : petite flexion, sans grand pas avant.
					stance = 0.06f;
					rightLegX = 0.07f * anticipation - 0.02f * follow;
					leftLegX = 0.01f * anticipation + 0.055f * follow;
				}
				default -> { }
			}
		}

		body.xRot += bodyX * weight;
		body.yRot += bodyY * weight;
		body.zRot += bodyZ * weight;
		rightLeg.xRot += rightLegX * weight;
		leftLeg.xRot += leftLegX * weight;
		rightLeg.zRot -= stance * weight;
		leftLeg.zRot += stance * weight;
	}

	/** Pose les deux bras inferieurs en garde pour completer le blocage des deux bras superieurs. */
	public static void syncGuardPose(AvatarRenderStateDuck duck) {
		int entityId = duck.jjkcraft$getSukunaEntityId();
		float age = duck.jjkcraft$getSukunaAgeTicks();
		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		PoseSnapshot target = anim.targetPose;
		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		setTransformedFullLower(entityId, introElapsed, target);

		setLowerArm(target.rLower, 1.0f, -1.28f, -0.34f, 0.24f, -0.72f, -0.12f, 0.14f);
		setLowerArm(target.lLower, 1.0f, -1.28f, 0.34f, -0.24f, -0.72f, 0.12f, -0.14f);

		anim.layerState.rightLower.copyFrom(target.rLower);
		anim.layerState.leftLower.copyFrom(target.lLower);
		anim.layerState.markingAlpha = target.markingAlpha;
		anim.layerState.smirkAlpha = target.smirkAlpha;
		anim.lastModeTag = 101;
		anim.lastAgeTicks = age;
	}

	/** Animation de charge et de liberation de Reality Slash sur les deux bras inferieurs. */
	public static void syncRealitySlashPose(AvatarRenderStateDuck duck, int mode, float progress) {
		int entityId = duck.jjkcraft$getSukunaEntityId();
		float age = duck.jjkcraft$getSukunaAgeTicks();
		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		PoseSnapshot target = anim.targetPose;
		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		setTransformedFullLower(entityId, introElapsed, target);

		if (mode == 4 || mode == SukunaAnimPayload.MODE_FUGA_CHARGE) {
			float charge = Mth.clamp(progress, 0.0f, 1.0f);
			charge = charge * charge * (3.0f - 2.0f * charge);
			float pulse = Mth.sin(charge * (float) Math.PI);
			if (mode == SukunaAnimPayload.MODE_FUGA_CHARGE) {
				setLowerArm(target.rLower, 1.0f, -0.95f - charge * 0.18f, -0.28f, 0.54f,
					-0.78f - pulse * 0.10f, -0.08f, 0.10f);
				setLowerArm(target.lLower, 1.0f, -1.08f - charge * 0.10f, -0.62f, -0.48f,
					-0.72f - pulse * 0.08f, 0.08f, -0.08f);
			} else {
				setLowerArm(target.rLower, 1.0f, -0.72f - charge * 0.12f, -0.72f, 0.46f,
					-0.82f - pulse * 0.12f, -0.18f, 0.18f);
				setLowerArm(target.lLower, 1.0f, -0.78f - charge * 0.10f, -1.02f, 0.40f,
					-0.78f - pulse * 0.12f, -0.22f, 0.16f);
			}
		} else {
			float sweep = Mth.clamp(progress, 0.0f, 1.0f);
			float ease = sweep * sweep * (3.0f - 2.0f * sweep);
			setLowerArm(target.rLower, 1.0f,
				Mth.lerp(ease, -0.84f, -1.45f), Mth.lerp(ease, -0.72f, -0.08f),
				Mth.lerp(ease, 0.46f, 0.18f), -0.72f, -0.10f, 0.10f);
			setLowerArm(target.lLower, 1.0f,
				Mth.lerp(ease, -0.88f, -1.42f), Mth.lerp(ease, -1.02f, 0.08f),
				Mth.lerp(ease, 0.40f, -0.18f), -0.70f, 0.10f, -0.10f);
		}

		anim.layerState.rightLower.copyFrom(target.rLower);
		anim.layerState.leftLower.copyFrom(target.lLower);
		anim.layerState.markingAlpha = target.markingAlpha;
		anim.layerState.smirkAlpha = target.smirkAlpha;
		anim.lastModeTag = 102;
		anim.lastAgeTicks = age;
	}

	/**
	 * Synchronise les bras inferieurs pendant l'extension de territoire (Mudra Enmaten) ou crouch/nage.
	 */
	public static void syncAuxiliaryPose(AvatarRenderStateDuck duck, float domainBlend, boolean crouching) {
		int entityId = duck.jjkcraft$getSukunaEntityId();
		float age = duck.jjkcraft$getSukunaAgeTicks();
		AnimState anim = STATES.computeIfAbsent(entityId, ignored -> new AnimState());
		PoseSnapshot target = anim.targetPose;
		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		setTransformedFullLower(entityId, introElapsed, target);

		if (domainBlend > 0.02f) {
			setLowerArm(target.rLower, target.rLower.emergence,
				Mth.lerp(domainBlend, -0.08f, -0.44f), 0.14f * domainBlend, 0.24f,
				Mth.lerp(domainBlend, -0.34f, -0.82f), 0.14f, 0.0f);
			setLowerArm(target.lLower, target.lLower.emergence,
				Mth.lerp(domainBlend, 0.04f, -0.44f), -0.14f * domainBlend, -0.24f,
				Mth.lerp(domainBlend, -0.26f, -0.82f), -0.14f, 0.0f);
		} else if (crouching) {
			setLowerArm(target.rLower, target.rLower.emergence, -0.28f, -0.04f, 0.24f, -0.68f, 0.08f, 0.0f);
			setLowerArm(target.lLower, target.lLower.emergence, -0.16f, 0.04f, -0.24f, -0.58f, -0.08f, 0.0f);
		} else {
			setLowerArm(target.rLower, target.rLower.emergence, -0.08f, -0.04f, 0.20f, -0.34f, 0.04f, 0.0f);
			setLowerArm(target.lLower, target.lLower.emergence, 0.05f, 0.04f, -0.20f, -0.24f, -0.04f, 0.0f);
		}

		anim.layerState.rightLower.copyFrom(target.rLower);
		anim.layerState.leftLower.copyFrom(target.lLower);
		anim.layerState.markingAlpha = target.markingAlpha;
		anim.layerState.smirkAlpha = target.smirkAlpha;
	}

	// =========================================================================
	// 1. TRANSFORMATION ORGANIQUE CONTINUE (CHEVAUCHEMENT FLUIDE SUR 130 TICKS)
	// =========================================================================

	private static void evaluateContinuousIntroPose(
		int entityId,
		float t,
		float age,
		AvatarRenderState state,
		float walkPos,
		float legAmp,
		float moveBlend,
		PoseSnapshot idleScratch,
		PoseSnapshot p
	) {
		// Courbes continues superposees (aucune coupure nette d'etape)
		// 1) Onde d'impact & torsion physique (demarre des t=0, pic vers 28, se dissout vers 56)
		float surge = smoothBellWindow(t, 0.0f, 18.0f, 36.0f, 60.0f);
		// 2) Reflexe du bras gauche saisissant l'epaule/poitrine pendant la pression (12..54)
		float brace = smoothBellWindow(t, 10.0f, 24.0f, 38.0f, 56.0f);
		// 3) Compression / flechissement lourd avant l'eclosion (30..76, sommet 46..56)
		float coil = smoothBellWindow(t, 26.0f, 44.0f, 54.0f, 78.0f);
		// 4) Jaillissement du torse + epaules (50..94)
		float erupt = smoothStep((t - 48.0f) / 28.0f) * (1.0f - 0.55f * smoothStep((t - 82.0f) / 30.0f));
		// 5) Redressement souverain et ancrage dans la posture finale (70..116)
		float command = smoothStep((t - 68.0f) / 36.0f);
		// 6) Fondu final continu vers l'Idle exact (106..130) -> ZERO saccade a la fin
		float toIdle = smoothStep((t - 106.0f) / (SukunaIntroState.TOTAL_TICKS - 106.0f));

		float rEmerg = SukunaIntroState.getArmEmergence(entityId, t, true);
		float lEmerg = SukunaIntroState.getArmEmergence(entityId, t, false);
		float markA = SukunaIntroState.getMarkingAlpha(entityId, t);
		float smirkA = SukunaIntroState.getSmirkAlpha(entityId, t);

		// Torsion asymetrique fluide du haut du corps (pas de saccades mecaniques)
		float twistWave = Mth.sin((t - 8.0f) * 0.145f) * smoothBellWindow(t, 8.0f, 20.0f, 38.0f, 54.0f);

		p.bodyX = 0.16f * surge + 0.34f * coil - 0.18f * erupt - 0.04f * command;
		p.bodyY = -0.26f * twistWave + 0.08f * command;
		p.bodyZ = 0.07f * twistWave - 0.01f * command;

		// La tete suit le poids du corps, s'incline lourdement au creux puis se releve avec assurance
		p.headX = 0.18f * surge + 0.42f * coil - 0.16f * erupt - 0.02f * command;
		p.headY = 0.24f * twistWave - 0.06f * command;
		p.headZ = -0.14f * twistWave - 0.03f * command;

		p.dip = 0.70f * surge + 1.45f * coil - 0.25f * erupt;
		p.shoulderDrop = -0.35f * coil;

		// Bras superieur droit : se crispe en avant pendant le choc, recule au jaillissement puis se pose lourdement
		p.rArmX = Mth.lerp(command, -0.45f * surge + 0.24f * coil - 0.38f * erupt, 0.04f);
		p.rArmY = Mth.lerp(command, -0.25f * surge - 0.18f * twistWave + 0.24f * erupt, -0.06f);
		p.rArmZ = Mth.lerp(command, 0.18f + 0.22f * surge + 0.44f * erupt, 0.16f);
		p.extraRightZ = -0.06f * surge + 0.08f * coil;

		// Bras superieur gauche : vient appuyer/retenir le torse durant la montee, puis s'ouvre largement
		p.lArmX = Mth.lerp(command, -1.05f * brace + 0.20f * coil - 0.32f * erupt, -0.06f);
		p.lArmY = Mth.lerp(command, 0.62f * brace - 0.22f * erupt, 0.08f);
		p.lArmZ = Mth.lerp(command, -0.18f + 0.40f * brace - 0.46f * erupt, -0.15f);
		p.extraLeftZ = -0.12f * brace;

		// Jambes ancres solidement au sol avec flechissement naturel sous le poids
		p.rLegX = -0.14f * surge - 0.30f * coil + 0.04f * command;
		p.lLegX = 0.10f * surge + 0.22f * coil - 0.05f * command;
		p.rLegY = 0.12f;
		p.lLegY = -0.10f;
		p.rLegZ = 0.07f;
		p.lLegZ = -0.07f;

		// Bras inferieurs : jaillissent des flancs pendant la detente du torse et se stabilisent avec poids
		applyOrganicEmergence(p.rLower, rEmerg, command, true);
		applyOrganicEmergence(p.lLower, lEmerg, command, false);

		p.markingAlpha = markA;
		p.smirkAlpha = smirkA;

		// Si le joueur marche deja pendant la transformation, les jambes restent naturelles
		if (moveBlend > 0.05f) {
			float stride = Mth.sin(walkPos * 0.66f) * 0.68f * legAmp;
			p.rLegX = Mth.lerp(moveBlend, p.rLegX, stride);
			p.lLegX = Mth.lerp(moveBlend, p.lLegX, -stride);
		}

		// Transition finale continue vers l'Idle exact (zero saut a t=130)
		if (toIdle > 0.001f) {
			evaluateLocomotionPose(entityId, age, state, walkPos, legAmp, 1.0f - moveBlend, moveBlend, 0.0f, idleScratch);
			idleScratch.markingAlpha = markA;
			idleScratch.smirkAlpha = smirkA;
			idleScratch.rLower.emergence = rEmerg;
			idleScratch.lLower.emergence = lEmerg;
			PoseSnapshot.lerp(p, idleScratch, toIdle, p);
		}
	}

	private static void applyOrganicEmergence(LowerArmPose arm, float emerg, float command, boolean rightSide) {
		if (emerg <= 0.002f) {
			arm.emergence = 0.0f;
			arm.shX = 0.0f; arm.shY = 0.0f; arm.shZ = rightSide ? 0.20f : -0.20f;
			arm.elX = -0.25f; arm.elY = 0.0f; arm.elZ = 0.0f;
			return;
		}
		float sign = rightSide ? 1.0f : -1.0f;
		float flare = Mth.sin(emerg * (float) Math.PI);
		float settle = smoothStep((emerg - 0.55f) / 0.45f);
		arm.emergence = emerg;
		// Sort legerement replie puis s'etire avant de retomber naturellement au repos
		arm.shX = Mth.lerp(command, -0.18f * flare + 0.10f * (1.0f - settle), rightSide ? -0.06f : 0.05f);
		arm.shY = sign * (-0.08f * flare - 0.04f * command);
		arm.shZ = sign * Mth.lerp(command, 0.16f + 0.28f * flare, rightSide ? 0.22f : 0.20f);
		arm.elX = Mth.lerp(command, -1.05f * (1.0f - settle * 0.65f) - 0.25f, rightSide ? -0.32f : -0.24f);
		arm.elY = sign * 0.05f;
		arm.elZ = 0.0f;
	}

	// =========================================================================
	// 2, 3, 4. IDLE / MARCHE / COURSE (PHYSIQUE, ANCRE AU SOL, HUMAIN HYPER OP)
	// =========================================================================

	private static void evaluateLocomotionPose(
		int entityId,
		float age,
		AvatarRenderState state,
		float walkPos,
		float legAmp,
		float idleBlend,
		float walkBlend,
		float runBlend,
		PoseSnapshot out
	) {
		resetPoseDefaults(out);
		float introElapsed = SukunaIntroState.sampleElapsed(entityId, age);
		setTransformedFullLower(entityId, introElapsed, out);

		// --- IDLE : combattant humain surpuissant, calme, lourd et parfaitement ancre au sol ---
		float cyc = (age % IDLE_CYCLE_TICKS) * ((float) (Math.PI * 2.0) / IDLE_CYCLE_TICKS);
		float breath = Mth.sin(cyc * 2.0f);       // respiration lente 4 s, sobre et maitrisee
		float weightShift = Mth.sin(cyc);         // transfert subtil d'appui 8 s

		float idleBodyX = -0.03f + breath * 0.010f;
		float idleBodyY = 0.08f + weightShift * 0.018f;
		float idleBodyZ = -0.01f - weightShift * 0.010f;
		float idleHeadX = -0.02f - breath * 0.008f;
		float idleHeadY = -0.07f - weightShift * 0.012f;
		float idleHeadZ = -0.025f;

		// Paire superieure : bras lourds et detendus, posture de combattant confiant
		float idleRArmX = 0.04f + breath * 0.008f;
		float idleRArmY = -0.06f;
		float idleRArmZ = 0.30f + breath * 0.006f;

		float idleLArmX = -0.06f + breath * 0.008f;
		float idleLArmY = 0.08f;
		float idleLArmZ = -0.30f - breath * 0.006f;

		// Pieds solidement plantes au sol (aucun flottement)
		float idleRLegX = 0.05f + weightShift * 0.015f;
		float idleLLegX = -0.06f - weightShift * 0.015f;
		float idleRLegY = 0.12f;
		float idleLLegY = -0.10f;

		// --- MARCHE : allure calme et assuree, avec un transfert de poids discret ---
		// Garder la meme phase en marche et en course evite les changements de rythme
		// brusques quand le joueur accelere ou ralentit.
		float wPhase = walkPos * 0.6662f;
		float wSin = Mth.sin(wPhase);
		float wCos = Mth.cos(wPhase);
		float walkBodyX = 0.025f;
		float walkBodyY = -0.045f * wSin;
		float walkBodyZ = 0.012f * wCos;
		float walkHeadX = 0.0f;
		float walkHeadY = -walkBodyY * 0.65f;
		float walkHeadZ = -0.015f;

		// Balancement naturel et lourd d'un humain puissant
		float walkRArmX = -0.28f * wSin + 0.015f;
		float walkLArmX = 0.28f * wSin - 0.015f;
		float walkRArmY = -0.04f;
		float walkLArmY = 0.04f;
		float walkRArmZ = 0.30f + 0.02f * wCos;
		float walkLArmZ = -0.30f - 0.02f * wCos;

		float walkRLegX = 0.58f * wSin * legAmp;
		float walkLLegX = -0.58f * wSin * legAmp;

		// --- COURSE : charge basse, reguliere et maitrisee ---
		float rPhase = wPhase;
		float rSin = Mth.sin(rPhase);
		float rCos = Mth.cos(rPhase);
		float runBodyX = 0.16f;
		float runBodyY = -0.045f * rSin;
		float runBodyZ = 0.010f * rCos;
		float runHeadX = -0.08f; // tete stable, regard porte devant
		float runHeadY = -runBodyY * 0.70f;
		float runHeadZ = -0.015f;

		float runRArmX = -0.36f * rSin - 0.04f;
		float runLArmX = 0.36f * rSin - 0.04f;
		float runRArmY = 0.04f;
		float runLArmY = -0.04f;
		float runRArmZ = 0.30f + 0.015f * rCos;
		float runLArmZ = -0.30f - 0.015f * rCos;

		float runRLegX = 0.84f * rSin * legAmp;
		float runLLegX = -0.84f * rSin * legAmp;

		// Fusion fluide Idle / Marche / Course
		out.bodyX = idleBlend * idleBodyX + walkBlend * walkBodyX + runBlend * runBodyX;
		out.bodyY = idleBlend * idleBodyY + walkBlend * walkBodyY + runBlend * runBodyY;
		out.bodyZ = idleBlend * idleBodyZ + walkBlend * walkBodyZ + runBlend * runBodyZ;

		float lookPitch = Mth.clamp(state.xRot * 0.0085f, -0.45f, 0.45f);
		out.headX = (idleBlend * idleHeadX + walkBlend * walkHeadX + runBlend * runHeadX) + lookPitch * 0.65f;
		out.headY = idleBlend * idleHeadY + walkBlend * walkHeadY + runBlend * runHeadY;
		out.headZ = idleBlend * idleHeadZ + walkBlend * walkHeadZ + runBlend * runHeadZ;

		out.rArmX = idleBlend * idleRArmX + walkBlend * walkRArmX + runBlend * runRArmX;
		out.rArmY = idleBlend * idleRArmY + walkBlend * walkRArmY + runBlend * runRArmY;
		out.rArmZ = idleBlend * idleRArmZ + walkBlend * walkRArmZ + runBlend * runRArmZ;

		out.lArmX = idleBlend * idleLArmX + walkBlend * walkLArmX + runBlend * runLArmX;
		out.lArmY = idleBlend * idleLArmY + walkBlend * walkLArmY + runBlend * runLArmY;
		out.lArmZ = idleBlend * idleLArmZ + walkBlend * walkLArmZ + runBlend * runLArmZ;

		out.rLegX = idleBlend * idleRLegX + walkBlend * walkRLegX + runBlend * runRLegX;
		out.lLegX = idleBlend * idleLLegX + walkBlend * walkLLegX + runBlend * runLLegX;
		out.rLegY = idleBlend * idleRLegY + walkBlend * 0.06f;
		out.lLegY = idleBlend * idleLLegY + walkBlend * -0.06f;
		out.rLegZ = 0.05f;
		out.lLegZ = -0.05f;

		// Legere compression a chaque appui; le torse ne reste jamais souleve en course.
		float walkDip = walkBlend * (0.10f * Math.abs(wSin) * legAmp);
		float runDip = runBlend * (0.12f * Math.abs(rSin) * legAmp);
		out.dip = walkDip + runDip;

		// --- BRAS INFERIEURS : avant-bras replies vers les poches, comme Gojo ---
		float iRLShX = -0.06f + breath * 0.008f;
		float iLLShX = 0.05f + breath * 0.008f;
		// Les coudes se replient vers l'interieur et vers l'avant; le petit suivi
		// de l'epaule garde la pose vivante pendant la marche sans sortir les mains.
		float wPocketFollow = 0.035f * wSin;
		float rPocketFollow = 0.05f * rSin;

		out.rLower.shX = idleBlend * iRLShX + walkBlend * (-0.04f + wPocketFollow) + runBlend * (-0.08f + rPocketFollow);
		out.rLower.shY = idleBlend * -0.04f + walkBlend * -0.05f + runBlend * -0.08f;
		out.rLower.shZ = idleBlend * 0.20f + walkBlend * 0.18f + runBlend * 0.14f;
		out.rLower.elX = -0.92f - 0.025f * breath;
		out.rLower.elY = idleBlend * 0.04f + walkBlend * 0.06f + runBlend * 0.10f;
		out.rLower.elZ = -0.46f;

		out.lLower.shX = idleBlend * iLLShX + walkBlend * (-0.03f - wPocketFollow) + runBlend * (-0.08f - rPocketFollow);
		out.lLower.shY = idleBlend * 0.04f + walkBlend * 0.05f + runBlend * 0.08f;
		out.lLower.shZ = idleBlend * -0.20f + walkBlend * -0.18f + runBlend * -0.14f;
		out.lLower.elX = -0.92f - 0.025f * breath;
		out.lLower.elY = idleBlend * -0.04f + walkBlend * -0.06f + runBlend * -0.10f;
		out.lLower.elZ = 0.46f;
	}

	// =========================================================================
	// 5. M1 — COMBO EN QUATRE TEMPS (enchainement fluide, style jeu d'anime)
	//
	// Chaque coup suit le meme rythme : anticipation (le corps se charge) -> coup qui accelere
	// -> petit gel au contact (hit-stop visuel) -> suivi du geste -> retour. Le coup suivant
	// peut demarrer des la fenetre d'annulation : on repart de la pose en cours, pas de la pose neutre.
	// =========================================================================

	/** Moment du contact dans chaque coup (0 a 1) : la pose se fige brievement ici. */
	private static final float[] M1_STRIKE = { 0.38f, 0.40f, 0.44f, 0.44f, 0.40f, 0.38f, 0.19f };
	/** Duree du gel au contact (en fraction du coup). */
	private static final float[] M1_HOLD = { 0.10f, 0.10f, 0.10f, 0.14f, 0.10f, 0.26f, 0.08f };

	// Types de courbes entre deux images cles
	private static final float SM = 0.0f;   // doux
	private static final float OUT = 1.0f;  // part vite, finit doucement (suivi du geste)
	private static final float IN = 2.0f;   // accelere jusqu'a la cle (le coup qui part)

	private static final float FULL_TURN = (float) (Math.PI * 2.0);

	/** Gele la pose un court instant au moment du contact, puis reprend et rattrape le retard. */
	private static float impactClock(float p, float strike, float hold) {
		if (p <= strike) return p;
		if (p < strike + hold) return strike;
		return strike + (p - strike - hold) * (1.0f - strike) / Math.max(0.01f, 1.0f - strike - hold);
	}

	/**
	 * Courbe a images cles : suite de triplets (temps, valeur, type de courbe de l'approche vers cette cle).
	 */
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

	private static void mixLower(LowerArmPose arm, float w, float shX, float shY, float shZ, float elX, float elY) {
		arm.shX = mx(w, arm.shX, shX);
		arm.shY = mx(w, arm.shY, shY);
		arm.shZ = mx(w, arm.shZ, shZ);
		arm.elX = mx(w, arm.elX, elX);
		arm.elY = mx(w, arm.elY, elY);
	}

	private static void applyM1Overlay(
		AvatarRenderState state,
		float p,
		int comboIndex,
		PoseSnapshot pose
	) {
		int idx = Mth.clamp(comboIndex, 0, 6); // 4 = coup de pied inverse, 5 = Cutting Dash, 6 = Spider Cut
		float strike = M1_STRIKE[idx];
		float hold = M1_HOLD[idx];
		float t = impactClock(p, strike, hold);
		float pitchRad = Mth.clamp(state.xRot * Mth.DEG_TO_RAD * 0.65f, -0.60f, 0.60f);
		// Plein effet des la premiere image (le fondu de depart est fait par le croisement de poses),
		// retour progressif a la marche/idle seulement a la toute fin si on n'enchaine pas.
		float fadeStart = idx == 3 ? 0.72f : (idx == 5 ? 0.86f : (idx == 6 ? 0.78f : 0.80f));
		float w = 1.0f - smoothStep((p - fadeStart) / (1.0f - fadeStart));
		// Le coup suit un peu la hauteur de la visee (haut / bas)
		float aim = smoothBellWindow(t, 0.12f, strike, 0.55f, 0.90f) * pitchRad;
		// Petit tremblement pendant le gel au contact : donne du poids a l'impact
		float shiver = (p > strike && p < strike + hold) ? Mth.sin(p * 220.0f) * 0.04f : 0.0f;

		switch (idx) {
			case 0 -> m1Hit0(pose, w, t, strike, aim, shiver);
			case 1 -> m1Hit1(pose, w, t, strike, shiver, false);
			case 4 -> m1Hit1(pose, w, t, strike, shiver, true);
			case 5 -> cuttingDash(pose, w, t, strike, shiver);
			case 6 -> spiderCutStomp(pose, w, t, strike, shiver);
			case 2 -> m1Hit2(pose, w, t, strike, shiver);
			default -> m1Hit3(pose, w, t, strike, aim, shiver);
		}
	}

	// M1-1 : coupe diagonale du bras droit, torsion du corps, fente.
	// Le bras suit EXACTEMENT la ligne de la coupure (SukunaM1Manager.spawnSlashes, angle -0,62 rad) :
	// il part en bas a droite, remonte en travers du corps et finit en haut a gauche (vu de derriere le joueur).
	private static void m1Hit0(PoseSnapshot pose, float w, float t, float S, float aim, float shiver) {
		float bodyY = kf(t, 0f, 0.12f, SM, 0.15f, 0.46f, SM, S, -0.40f, IN, 0.65f, -0.18f, OUT, 1f, 0.0f, SM);
		float bodyX = kf(t, 0f, 0.0f, SM, 0.15f, -0.12f, SM, S, 0.30f, IN, 0.78f, 0.08f, OUT, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.2f, SM, 0.15f, 1.0f, SM, S, 1.7f, IN, 0.78f, 0.6f, OUT, 1f, 0.1f, SM);

		blendM1Common(pose, w, bodyX, bodyY, shiver);
		pose.dip = mx(w, pose.dip, dip);

		// Bras droit : bas-droite (armement) -> un peu devant, toujours a droite (contact) -> haut-gauche (fin de la coupure).
		// X = hauteur du bras (plus c'est negatif, plus il monte), Y = cote (positif = vers la droite, negatif = vers la gauche).
		pose.rArmX = mx(w, pose.rArmX, kf(t, 0f, -0.45f, SM, 0.15f, -0.84f, SM, S, -1.30f, IN, 0.64f, -2.07f, OUT, 1f, -0.2f, SM) + aim * 0.5f);
		pose.rArmY = mx(w, pose.rArmY, kf(t, 0f, 0.30f, SM, 0.15f, 1.12f, SM, S, 0.35f, IN, 0.64f, -0.79f, OUT, 1f, -0.05f, SM));
		pose.rArmZ = mx(w, pose.rArmZ, kf(t, 0f, 0.20f, SM, 0.15f, 0.0f, SM, S, 0.0f, IN, 0.64f, 0.0f, OUT, 1f, 0.15f, SM));
		pose.lArmX = mx(w, pose.lArmX, kf(t, 0f, -0.3f, SM, 0.15f, -0.9f, SM, S, 0.35f, IN, 0.80f, 0.05f, OUT, 1f, -0.1f, SM));
		pose.lArmY = mx(w, pose.lArmY, kf(t, 0f, 0.0f, SM, S, -0.10f, SM, 1f, 0.0f, SM));
		pose.lArmZ = mx(w, pose.lArmZ, kf(t, 0f, -0.30f, SM, S, -0.35f, SM, 1f, -0.20f, SM));
		pose.extraRightZ = mx(w, pose.extraRightZ, kf(t, 0f, 0.0f, SM, S, -0.10f, SM, 1f, 0.0f, SM));

		pose.rLegX = mx(w, pose.rLegX, kf(t, 0f, 0.10f, SM, 0.15f, 0.30f, SM, S, 0.55f, IN, 0.78f, 0.28f, OUT, 1f, 0.10f, SM));
		pose.lLegX = mx(w, pose.lLegX, kf(t, 0f, -0.10f, SM, 0.15f, 0.15f, SM, S, -0.70f, IN, 0.78f, -0.32f, OUT, 1f, -0.10f, SM));

		// Bras du bas : le gauche jabbe vers l'avant en meme temps, le droit se replie
		mixLower(pose.lLower, w,
			kf(t, 0f, 0.05f, SM, 0.15f, 0.35f, SM, S, -1.20f, IN, 0.80f, -0.30f, OUT, 1f, 0.0f, SM), 0.0f, -0.20f,
			kf(t, 0f, -0.24f, SM, 0.15f, -1.0f, SM, S, -0.20f, IN, 0.80f, -0.50f, OUT, 1f, -0.24f, SM), 0.0f);
		mixLower(pose.rLower, w,
			kf(t, 0f, -0.06f, SM, 0.15f, -0.55f, SM, S, 0.25f, IN, 0.80f, -0.10f, OUT, 1f, -0.08f, SM), 0.0f, 0.22f,
			kf(t, 0f, -0.32f, SM, 0.15f, -1.1f, SM, S, -0.55f, IN, 1f, -0.34f, SM), 0.0f);
	}

	// M1-2 : coup de pied tournant. Contre-rotation, puis le corps accelere dans la rotation et le pied gauche part.
	private static void m1Hit1(PoseSnapshot pose, float w, float t, float S, float shiver, boolean mirror) {
		// mirror = vrai : le meme coup de pied, inverse (rotation dans l'autre sens, autre jambe, bras echanges)
		float side = mirror ? -1.0f : 1.0f;
		float yaw = side * kf(t, 0f, 0.0f, SM, 0.14f, -0.55f, SM, S, 5.0f, SM, 0.70f, FULL_TURN, OUT, 1f, FULL_TURN, SM);
		float bodyX = kf(t, 0f, 0.0f, SM, 0.14f, 0.14f, SM, S, -0.10f, SM, 0.80f, 0.0f, OUT, 1f, 0.0f, SM);
		float bodyZ = side * (kf(t, 0f, 0.0f, SM, 0.14f, 0.05f, SM, S, -0.30f, SM, 0.80f, -0.05f, OUT, 1f, 0.0f, SM) + shiver);
		float dip = kf(t, 0f, 0.2f, SM, 0.14f, 1.6f, SM, 0.28f, 0.1f, SM, S, -0.3f, SM, 0.75f, 0.4f, OUT, 1f, 0.2f, SM);

		blendM1Common(pose, w, bodyX, 0.0f, bodyZ);
		pose.wholeYaw = wrapRadians(yaw);
		pose.dip = mx(w, pose.dip, dip);

		// Jambe qui frappe / jambe d'appui
		float kickX = kf(t, 0f, -0.10f, SM, 0.14f, 0.35f, SM, 0.28f, -0.80f, SM, S, -1.50f, IN, 0.66f, -1.0f, OUT, 0.86f, -0.15f, SM, 1f, -0.10f, SM);
		float kickZ = kf(t, 0f, -0.04f, SM, 0.14f, -0.10f, SM, S, -0.40f, SM, 0.80f, -0.10f, OUT, 1f, -0.04f, SM);
		float baseX = kf(t, 0f, 0.10f, SM, 0.14f, 0.50f, SM, S, 0.10f, SM, 0.80f, 0.20f, OUT, 1f, 0.10f, SM);

		// Les bras s'ecartent pour l'equilibre pendant la rotation
		float rArmX = kf(t, 0f, -0.5f, SM, 0.14f, -0.9f, SM, S, -1.15f, SM, 0.80f, -0.4f, OUT, 1f, -0.2f, SM);
		float rArmZ = kf(t, 0f, 0.30f, SM, 0.14f, 0.60f, SM, S, 1.25f, SM, 0.80f, 0.30f, OUT, 1f, 0.15f, SM);
		float lArmX = kf(t, 0f, -0.5f, SM, 0.14f, -0.9f, SM, S, -0.90f, SM, 0.80f, -0.3f, OUT, 1f, -0.2f, SM);
		float lArmZ = kf(t, 0f, -0.30f, SM, 0.14f, -0.60f, SM, S, -1.25f, SM, 0.80f, -0.3f, OUT, 1f, -0.15f, SM);

		float rShX = kf(t, 0f, -0.06f, SM, 0.14f, -0.30f, SM, S, -0.60f, SM, 1f, -0.08f, SM);
		float rShZ = kf(t, 0f, 0.22f, SM, S, 0.70f, SM, 1f, 0.22f, SM);
		float rElX = kf(t, 0f, -0.32f, SM, S, -0.90f, SM, 1f, -0.34f, SM);
		float lShX = kf(t, 0f, 0.05f, SM, 0.14f, -0.30f, SM, S, -0.60f, SM, 1f, 0.0f, SM);
		float lShZ = kf(t, 0f, -0.20f, SM, S, -0.70f, SM, 1f, -0.20f, SM);
		float lElX = kf(t, 0f, -0.24f, SM, S, -0.90f, SM, 1f, -0.24f, SM);

		if (!mirror) {
			pose.lLegX = mx(w, pose.lLegX, kickX);
			pose.lLegZ = mx(w, pose.lLegZ, kickZ);
			pose.rLegX = mx(w, pose.rLegX, baseX);
			pose.rArmX = mx(w, pose.rArmX, rArmX);
			pose.rArmZ = mx(w, pose.rArmZ, rArmZ);
			pose.lArmX = mx(w, pose.lArmX, lArmX);
			pose.lArmZ = mx(w, pose.lArmZ, lArmZ);
			mixLower(pose.rLower, w, rShX, 0.0f, rShZ, rElX, 0.0f);
			mixLower(pose.lLower, w, lShX, 0.0f, lShZ, lElX, 0.0f);
		} else {
			pose.rLegX = mx(w, pose.rLegX, kickX);
			pose.rLegZ = mx(w, pose.rLegZ, -kickZ);
			pose.lLegX = mx(w, pose.lLegX, baseX);
			pose.rArmX = mx(w, pose.rArmX, lArmX);
			pose.rArmZ = mx(w, pose.rArmZ, -lArmZ);
			pose.lArmX = mx(w, pose.lArmX, rArmX);
			pose.lArmZ = mx(w, pose.lArmZ, -rArmZ);
			mixLower(pose.rLower, w, lShX, 0.0f, -lShZ, lElX, 0.0f);
			mixLower(pose.lLower, w, rShX, 0.0f, -rShZ, rElX, 0.0f);
		}
	}

	// Cutting Dash : course penchee vers l'avant, les deux mains (bras superieurs) tracent des griffures de chaque cote
	// (elles balayent de l'avant vers l'arriere en restant ecartees), puis la pose se fige pendant l'attente de la coupure.
	private static void cuttingDash(PoseSnapshot pose, float w, float t, float S, float shiver) {
		float bodyX = kf(t, 0f, 0.05f, SM, 0.10f, 0.50f, SM, S, 0.58f, SM, 0.85f, 0.30f, OUT, 1f, 0.0f, SM);
		float bodyY = kf(t, 0f, 0.0f, SM, 0.10f, -0.18f, SM, S, 0.20f, SM, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.2f, SM, 0.10f, 1.3f, SM, S, 1.1f, SM, 0.85f, 0.4f, OUT, 1f, 0.1f, SM);

		blendM1Common(pose, w, bodyX, bodyY, shiver);
		pose.dip = mx(w, pose.dip, dip);

		// Bras superieurs : bras ecartes, balayage de l'avant (leve) vers l'arriere (griffure), la main gauche un peu en retard
		pose.rArmX = mx(w, pose.rArmX, kf(t, 0f, -1.35f, SM, 0.10f, -1.55f, SM, S, 0.55f, IN, 0.85f, -0.35f, OUT, 1f, -0.2f, SM));
		pose.rArmZ = mx(w, pose.rArmZ, kf(t, 0f, 0.55f, SM, 0.10f, 1.05f, SM, S, 1.45f, SM, 0.85f, 0.45f, OUT, 1f, 0.15f, SM));
		pose.lArmX = mx(w, pose.lArmX, kf(t, 0f, -1.10f, SM, 0.16f, -1.55f, SM, S, 0.45f, IN, 0.85f, -0.30f, OUT, 1f, -0.2f, SM));
		pose.lArmZ = mx(w, pose.lArmZ, kf(t, 0f, -0.55f, SM, 0.10f, -1.05f, SM, S, -1.45f, SM, 0.85f, -0.45f, OUT, 1f, -0.15f, SM));

		// Foulee : jambes ecartees d'avant en arriere
		pose.rLegX = mx(w, pose.rLegX, kf(t, 0f, 0.10f, SM, 0.10f, -0.95f, SM, S, 0.80f, SM, 0.85f, 0.20f, OUT, 1f, 0.10f, SM));
		pose.lLegX = mx(w, pose.lLegX, kf(t, 0f, -0.10f, SM, 0.10f, 0.85f, SM, S, -0.95f, SM, 0.85f, -0.20f, OUT, 1f, -0.10f, SM));

		// Bras du bas : repliees en arriere pour l'elan
		mixLower(pose.rLower, w,
			kf(t, 0f, 0.0f, SM, 0.10f, 0.55f, SM, S, 0.70f, SM, 1f, 0.0f, SM), 0.0f, kf(t, 0f, 0.2f, SM, S, 0.75f, SM, 1f, 0.22f, SM),
			kf(t, 0f, -0.30f, SM, S, -0.55f, SM, 1f, -0.34f, SM), 0.0f);
		mixLower(pose.lLower, w,
			kf(t, 0f, 0.0f, SM, 0.10f, 0.55f, SM, S, 0.70f, SM, 1f, 0.0f, SM), 0.0f, kf(t, 0f, -0.2f, SM, S, -0.75f, SM, 1f, -0.20f, SM),
			kf(t, 0f, -0.30f, SM, S, -0.55f, SM, 1f, -0.34f, SM), 0.0f);
	}

	// M1-3 : salto avant, puis les deux pieds partent ensemble au moment ou le corps se redresse.
	private static void m1Hit2(PoseSnapshot pose, float w, float t, float S, float shiver) {
		float pitch = kf(t, 0f, 0.0f, SM, 0.12f, -0.40f, SM, S, 5.65f, SM, 0.72f, FULL_TURN, OUT, 1f, FULL_TURN, SM);
		float bodyX = kf(t, 0f, 0.0f, SM, 0.12f, -0.20f, SM, S, 0.0f, SM, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.2f, SM, 0.12f, 1.6f, SM, 0.28f, -0.6f, SM, S, -0.7f, SM, 0.80f, 0.5f, OUT, 1f, 0.2f, SM);

		blendM1Common(pose, w, bodyX, 0.0f, shiver);
		pose.wholePitch = wrapRadians(pitch);
		pose.dip = mx(w, pose.dip, dip);

		float legs = kf(t, 0f, 0.10f, SM, 0.12f, 0.40f, SM, 0.30f, -1.0f, SM, S, -1.55f, IN, 0.70f, -0.9f, OUT, 0.90f, -0.1f, SM, 1f, -0.1f, SM);
		pose.rLegX = mx(w, pose.rLegX, legs - 0.04f);
		pose.lLegX = mx(w, pose.lLegX, legs + 0.04f);

		float armX = kf(t, 0f, -0.4f, SM, 0.12f, -0.2f, SM, 0.30f, -2.6f, SM, S, -0.5f, IN, 0.80f, -0.3f, OUT, 1f, -0.2f, SM);
		float armZ = kf(t, 0f, 0.30f, SM, 0.30f, 0.40f, SM, S, 0.50f, SM, 1f, 0.15f, SM);
		pose.rArmX = mx(w, pose.rArmX, armX);
		pose.lArmX = mx(w, pose.lArmX, armX);
		pose.rArmZ = mx(w, pose.rArmZ, armZ);
		pose.lArmZ = mx(w, pose.lArmZ, -armZ);

		float lowSh = kf(t, 0f, -0.06f, SM, 0.30f, -0.90f, SM, S, -1.20f, SM, 1f, -0.08f, SM);
		float lowEl = kf(t, 0f, -0.32f, SM, 0.30f, -1.30f, SM, S, -0.40f, SM, 1f, -0.34f, SM);
		mixLower(pose.rLower, w, lowSh, 0.0f, 0.22f, lowEl, 0.0f);
		mixLower(pose.lLower, w, lowSh, 0.0f, -0.20f, lowEl, 0.0f);
	}

	// Spider Cut (touche [3]) : transfert d'appui -> pied droit levé (genou plié) -> frappe brutale au sol -> retour calme.
	private static void spiderCutStomp(PoseSnapshot pose, float w, float t, float S, float shiver) {
		float bodyX = kf(t, 0f, 0.0f, SM, 0.04f, -0.05f, SM, 0.14f, -0.16f, SM, S, 0.24f, IN, 0.42f, 0.10f, OUT, 0.78f, 0.04f, SM, 1f, 0.0f, SM);
		float bodyZ = kf(t, 0f, 0.0f, SM, 0.04f, 0.07f, SM, 0.14f, 0.12f, SM, S, 0.02f + shiver, IN, 0.78f, 0.02f, SM, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.15f, SM, 0.14f, -0.2f, SM, S, 1.85f, IN, 0.45f, 0.9f, OUT, 1f, 0.15f, SM);
		blendM1Common(pose, w, bodyX, 0.0f, bodyZ);
		pose.dip = mx(w, pose.dip, dip);

		float rLegX = kf(t, 0f, 0.0f, SM, 0.04f, -0.10f, SM, 0.14f, -1.15f, SM, S, 0.24f, IN, 0.55f, 0.14f, OUT, 0.78f, 0.06f, SM, 1f, 0.0f, SM);
		float lLegX = kf(t, 0f, 0.0f, SM, 0.04f, 0.14f, SM, 0.14f, 0.22f, SM, S, -0.18f, IN, 0.78f, -0.04f, SM, 1f, 0.0f, SM);
		pose.rLegX = mx(w, pose.rLegX, rLegX);
		pose.lLegX = mx(w, pose.lLegX, lLegX);

		// Posture détendue mais menaçante des bras (équilibre pendant le stomp)
		float rArmX = kf(t, 0f, -0.15f, SM, 0.14f, -0.55f, SM, S, 0.25f, IN, 0.78f, 0.05f, SM, 1f, -0.10f, SM);
		float lArmX = kf(t, 0f, -0.15f, SM, 0.14f, -0.42f, SM, S, 0.22f, IN, 0.78f, 0.05f, SM, 1f, -0.10f, SM);
		pose.rArmX = mx(w, pose.rArmX, rArmX);
		pose.lArmX = mx(w, pose.lArmX, lArmX);
		pose.rArmZ = mx(w, pose.rArmZ, kf(t, 0f, 0.18f, SM, 0.14f, 0.42f, SM, S, 0.34f, SM, 1f, 0.16f, SM));
		pose.lArmZ = mx(w, pose.lArmZ, kf(t, 0f, -0.18f, SM, 0.14f, -0.42f, SM, S, -0.34f, SM, 1f, -0.16f, SM));

		float lowSh = kf(t, 0f, -0.06f, SM, 0.14f, -0.30f, SM, S, -0.45f, SM, 1f, -0.08f, SM);
		float lowEl = kf(t, 0f, -0.32f, SM, 0.14f, -0.78f, SM, S, -0.95f, SM, 1f, -0.34f, SM);
		mixLower(pose.rLower, w, lowSh, 0.0f, 0.26f, lowEl, 0.0f);
		mixLower(pose.lLower, w, lowSh, 0.0f, -0.26f, lowEl, 0.0f);
	}

	// M1-4 (finisseur) : les bras partent en hauteur, puis se croisent d'un coup en X devant le corps.
	private static void m1Hit3(PoseSnapshot pose, float w, float t, float S, float aim, float shiver) {
		float bodyY = kf(t, 0f, 0.0f, SM, 0.16f, 0.0f, SM, S, -0.18f, IN, 0.75f, 0.10f, OUT, 1f, 0.0f, SM);
		float bodyX = kf(t, 0f, 0.0f, SM, 0.16f, -0.30f, SM, S, 0.38f, IN, 0.80f, 0.10f, OUT, 1f, 0.0f, SM);
		float dip = kf(t, 0f, 0.2f, SM, 0.16f, 2.0f, SM, S, 1.2f, IN, 0.80f, 0.6f, OUT, 1f, 0.1f, SM);

		blendM1Common(pose, w, bodyX, bodyY, shiver);
		pose.dip = mx(w, pose.dip, dip);

		float armX = kf(t, 0f, -0.5f, SM, 0.16f, -2.35f, SM, S, -1.15f, IN, 0.74f, -0.25f, OUT, 1f, -0.2f, SM) + aim * 0.5f;
		float armY = kf(t, 0f, 0.0f, SM, 0.16f, 0.75f, SM, S, -0.62f, IN, 0.74f, 0.55f, OUT, 1f, 0.0f, SM);
		float armZ = kf(t, 0f, 0.30f, SM, 0.16f, 0.60f, SM, S, 0.05f, IN, 1f, 0.15f, SM);
		pose.rArmX = mx(w, pose.rArmX, armX);
		pose.lArmX = mx(w, pose.lArmX, armX);
		pose.rArmY = mx(w, pose.rArmY, armY);
		pose.lArmY = mx(w, pose.lArmY, -armY);
		pose.rArmZ = mx(w, pose.rArmZ, armZ);
		pose.lArmZ = mx(w, pose.lArmZ, -armZ);

		// Grande fente : jambes ecartees
		pose.rLegX = mx(w, pose.rLegX, kf(t, 0f, 0.10f, SM, 0.16f, 0.35f, SM, S, 0.55f, IN, 1f, 0.10f, SM));
		pose.lLegX = mx(w, pose.lLegX, kf(t, 0f, -0.10f, SM, 0.16f, 0.10f, SM, S, -0.65f, IN, 1f, -0.10f, SM));
		pose.rLegZ = mx(w, pose.rLegZ, kf(t, 0f, 0.04f, SM, S, 0.25f, SM, 1f, 0.04f, SM));
		pose.lLegZ = mx(w, pose.lLegZ, kf(t, 0f, -0.04f, SM, S, -0.25f, SM, 1f, -0.04f, SM));

		// Les deux bras du bas croisent aussi leur X, un peu plus bas
		float lowSh = kf(t, 0f, -0.06f, SM, 0.16f, -0.50f, SM, S, -1.45f, IN, 0.80f, -0.30f, OUT, 1f, -0.08f, SM);
		float lowY = kf(t, 0f, 0.0f, SM, 0.16f, 0.50f, SM, S, -0.60f, IN, 0.80f, 0.30f, OUT, 1f, 0.0f, SM);
		float lowEl = kf(t, 0f, -0.32f, SM, 0.16f, -1.20f, SM, S, -0.30f, IN, 1f, -0.34f, SM);
		mixLower(pose.rLower, w, lowSh, lowY, 0.22f, lowEl, 0.0f);
		mixLower(pose.lLower, w, lowSh, -lowY, -0.20f, lowEl, 0.0f);
	}

	private static void blendM1Common(PoseSnapshot pose, float weight, float torsoX, float torsoY, float torsoZ) {
		pose.bodyX = mx(weight, pose.bodyX, torsoX);
		pose.bodyY = mx(weight, pose.bodyY, torsoY);
		pose.bodyZ = mx(weight, pose.bodyZ, torsoZ);
		pose.headY = mx(weight * 0.55f, pose.headY, -torsoY * 0.80f);
		pose.headZ = mx(weight, pose.headZ, 0.0f);
		pose.shoulderDrop = mx(weight, pose.shoulderDrop, 0.0f);
	}

	private static void enforceArmClearance(PoseSnapshot p, int modeTag) {
		p.rLower.elX = Mth.clamp(p.rLower.elX, -2.05f, -0.05f);
		p.lLower.elX = Mth.clamp(p.lLower.elX, -2.05f, -0.05f);
		if (p.rLower.emergence > 0.01f) {
			p.rLower.shZ = Math.max(p.rLower.shZ, 0.14f);
			p.lLower.shZ = Math.min(p.lLower.shZ, -0.14f);
		}
		if (modeTag < 10 && modeTag != 3) {
			if (p.rArmX > -0.6f && p.rArmX < 0.6f) {
				p.rArmZ = Math.max(p.rArmZ, 0.12f);
			}
			if (p.lArmX > -0.6f && p.lArmX < 0.6f) {
				p.lArmZ = Math.min(p.lArmZ, -0.12f);
			}
		}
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
		float armY = 1.0f + out.dip + shoulderWaistY + out.shoulderDrop;
		float rightArmX = -5.0f * Mth.cos(out.bodyY);
		float leftArmX = 5.0f * Mth.cos(out.bodyY);
		float rightArmZ = shoulderWaistZ + 5.0f * Mth.sin(out.bodyY) + out.extraRightZ;
		float leftArmZ = shoulderWaistZ - 5.0f * Mth.sin(out.bodyY) + out.extraLeftZ;

		setRotatedPivot(body, 0.0f, bodyY, waistZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(head, 0.0f, bodyY, waistZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(rightArm, rightArmX, armY, rightArmZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(leftArm, leftArmX, armY, leftArmZ, out.wholePitch, out.wholeYaw);
		setRotatedPivot(rightLeg, -1.9f, 12.0f + out.dip * 0.48f, 0.0f, out.wholePitch, out.wholeYaw);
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
		float walkSpeed,
		float moveSpeed,
		boolean sprinting,
		ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg
	) {
		float targetMove = smoothStep((walkSpeed - 0.03f) / 0.20f);
		boolean sprintingNow = (sprinting || moveSpeed > 0.165f) && walkSpeed > 0.04f;
		float targetSprint = sprintingNow ? Mth.clamp(0.45f + 0.55f * walkSpeed, 0.0f, 1.0f) : 0.0f;
		float dtSec = 0.0f;
		boolean advanceTime = false;

		if (!anim.hasRenderedPose || age < anim.lastAgeTicks - 0.5f) {
			anim.moveBlend = targetMove;
			anim.sprintBlend = targetSprint;
			anim.legAmp = walkSpeed;
			anim.crossfadeT = 1.0f;
			anim.lastAgeTicks = age;
		} else if (age - anim.lastAgeTicks > 1.5f) {
			anim.blendFromPose.captureParts(head, body, rightArm, leftArm, rightLeg, leftLeg);
			anim.crossfadeT = 0.0f;
			anim.crossfadeDur = 0.18f;
			dtSec = 0.016f;
			advanceTime = true;
		} else if (age > anim.lastAgeTicks + 0.0001f) {
			dtSec = Mth.clamp((age - anim.lastAgeTicks) / 20.0f, 0.0f, 0.10f);
			advanceTime = true;
		}

		if (advanceTime) {
			anim.lastAgeTicks = age;
			float moveRate = targetMove >= anim.moveBlend ? 10.5f : 5.2f;
			anim.moveBlend = damp(anim.moveBlend, targetMove, moveRate, dtSec);
			float sprintRate = targetSprint >= anim.sprintBlend ? 8.0f : 4.2f;
			anim.sprintBlend = damp(anim.sprintBlend, targetSprint, sprintRate, dtSec);
			float legRate = walkSpeed >= anim.legAmp ? 13.0f : 6.0f;
			anim.legAmp = damp(anim.legAmp, walkSpeed, legRate, dtSec);
		}
		return dtSec;
	}

	private static void resetPoseDefaults(PoseSnapshot p) {
		p.headX = 0.0f; p.headY = 0.0f; p.headZ = 0.0f;
		p.bodyX = 0.0f; p.bodyY = 0.0f; p.bodyZ = 0.0f;
		p.rArmX = 0.0f; p.rArmY = 0.0f; p.rArmZ = 0.15f;
		p.lArmX = 0.0f; p.lArmY = 0.0f; p.lArmZ = -0.15f;
		p.rLegX = 0.0f; p.rLegY = 0.0f; p.rLegZ = 0.04f;
		p.lLegX = 0.0f; p.lLegY = 0.0f; p.lLegZ = -0.04f;
		p.dip = 0.0f;
		p.shoulderDrop = 0.0f;
		p.extraRightZ = 0.0f;
		p.extraLeftZ = 0.0f;
		p.wholePitch = 0.0f;
		p.wholeYaw = 0.0f;
		p.markingAlpha = 0.0f;
		p.smirkAlpha = 0.0f;
		setLowerArm(p.rLower, 0.0f, -0.06f, 0.0f, 0.22f, -0.32f, 0.0f, 0.0f);
		setLowerArm(p.lLower, 0.0f, 0.05f, 0.0f, -0.20f, -0.24f, 0.0f, 0.0f);
	}

	private static void setTransformedFullLower(int entityId, float introElapsed, PoseSnapshot out) {
		out.markingAlpha = SukunaIntroState.getMarkingAlpha(entityId, introElapsed);
		out.smirkAlpha = SukunaIntroState.getSmirkAlpha(entityId, introElapsed);
		out.rLower.emergence = SukunaIntroState.getArmEmergence(entityId, introElapsed, true);
		out.lLower.emergence = SukunaIntroState.getArmEmergence(entityId, introElapsed, false);
	}

	private static void setLowerArm(
		LowerArmPose arm,
		float emergence,
		float shX, float shY, float shZ,
		float elX, float elY, float elZ
	) {
		arm.emergence = emergence;
		arm.shX = shX; arm.shY = shY; arm.shZ = shZ;
		arm.elX = elX; arm.elY = elY; arm.elZ = elZ;
	}

	private static float damp(float current, float target, float rate, float dtSec) {
		if (dtSec <= 0.0f) return current;
		float alpha = 1.0f - (float) Math.exp(-rate * dtSec);
		return Mth.lerp(alpha, current, target);
	}

	private static float smoothStep(float t) {
		float x = Mth.clamp(t, 0.0f, 1.0f);
		return x * x * (3.0f - 2.0f * x);
	}

	private static float wrapRadians(float angle) {
		float twoPi = (float) (Math.PI * 2.0);
		float wrapped = angle % twoPi;
		if (wrapped > Math.PI) wrapped -= twoPi;
		if (wrapped < -Math.PI) wrapped += twoPi;
		return wrapped;
	}

	private static float easeOutCubic(float t) {
		float x = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - x * x * x;
	}

	private static float smoothBellWindow(float t, float inStart, float inEnd, float outStart, float outEnd) {
		if (t <= inStart || t >= outEnd) return 0.0f;
		float a = smoothStep((t - inStart) / Math.max(0.01f, inEnd - inStart));
		float b = 1.0f - smoothStep((t - outStart) / Math.max(0.01f, outEnd - outStart));
		return a * b;
	}
}
