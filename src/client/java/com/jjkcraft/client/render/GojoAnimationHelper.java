package com.jjkcraft.client.render;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Animations procédurales de Gojo sur le squelette cubique standard du joueur Minecraft :
 * 1. IDLE (4,0 s / 80 ticks, bouclable) : mains dans les poches, épaules relâchées, transfert d'appui discret.
 * 2. WALK (cycle 2 pas ~0,9 s, bouclable) : marche nonchalante, mains dans les poches, zéro glissement.
 * 3. RUN (cycle ~0,45 s, bouclable) : mains hors des poches, balancement maîtrisé, torse légèrement incliné.
 * 4. M1 (combo 3 coups : Bim droit -> Bam gauche -> Boum uppercut lourd avec cooldown 0,5 s).
 *
 * Toutes les transitions (IDLE <-> WALK <-> RUN, retour aux poches après la course,
 * enchaînement Bim -> Bam -> Boum et sortie de M1/accroupissement) sont lissées temporellement
 * par joueur avec mémoire de pose pour qu'aucun membre ne se téléporte jamais.
 */
public final class GojoAnimationHelper {
	private static final float IDLE_PERIOD_TICKS = 80.0f;

	private static final float POCKET_ARM_X = -0.22f;
	private static final float POCKET_ARM_Y = 0.28f;
	private static final float POCKET_ARM_Z = -0.11f;
	private static final float SHOULDER_DROP = 0.35f;

	private static final Map<Integer, AnimState> STATES = new ConcurrentHashMap<>();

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
		}

		void captureParts(
			ModelPart head,
			ModelPart body,
			ModelPart rightArm,
			ModelPart leftArm,
			ModelPart rightLeg,
			ModelPart leftLeg
		) {
			this.headX = head.xRot; this.headY = head.yRot; this.headZ = head.zRot;
			this.bodyX = body.xRot; this.bodyY = body.yRot; this.bodyZ = body.zRot;
			this.rArmX = rightArm.xRot; this.rArmY = rightArm.yRot; this.rArmZ = rightArm.zRot;
			this.lArmX = leftArm.xRot; this.lArmY = leftArm.yRot; this.lArmZ = leftArm.zRot;
			this.rLegX = rightLeg.xRot; this.rLegY = rightLeg.yRot; this.rLegZ = rightLeg.zRot;
			this.lLegX = leftLeg.xRot; this.lLegY = leftLeg.yRot; this.lLegZ = leftLeg.zRot;
			this.dip = 0.0f;
			this.shoulderDrop = 0.0f;
			this.extraRightZ = 0.0f;
			this.extraLeftZ = 0.0f;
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
		}
	}

	private static final class AnimState {
		float lastAgeTicks = -1.0f;
		float moveBlend = 0.0f;
		float sprintBlend = 0.0f;
		float legAmp = 0.0f;
		int lastModeTag = 0;
		float crossfadeT = 1.0f;
		float crossfadeDur = 0.25f;
		boolean hasRenderedPose = false;
		final PoseSnapshot prevPose = new PoseSnapshot();
		final PoseSnapshot blendFromPose = new PoseSnapshot();
		final PoseSnapshot targetPose = new PoseSnapshot();
		final PoseSnapshot finalPose = new PoseSnapshot();
	}

	private GojoAnimationHelper() {}

	public static void forget(int entityId) {
		STATES.remove(entityId);
	}

	public static void clearAll() {
		STATES.clear();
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
		float age = duck.jjkcraft$getGojoAgeTicks();
		int entityId = duck.jjkcraft$getGojoEntityId();
		float walkPos = state.walkAnimationPos;
		float walkSpeed = Mth.clamp(state.walkAnimationSpeed, 0.0f, 1.0f);
		float moveSpeed = duck.jjkcraft$getGojoMoveSpeed();

		AnimState anim = STATES.computeIfAbsent(entityId, id -> new AnimState());

		float targetMove = smoothStep((walkSpeed - 0.03f) / 0.20f);
		boolean sprintingNow = (duck.jjkcraft$isGojoSprinting() || moveSpeed > 0.165f) && walkSpeed > 0.04f;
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
			// Reprise après crouch / nage / sort : capture la pose sortante et fond fluidement vers Gojo
			anim.blendFromPose.captureParts(head, body, rightArm, leftArm, rightLeg, leftLeg);
			anim.crossfadeT = 0.0f;
			anim.crossfadeDur = 0.24f;
			dtSec = 0.016f;
			advanceTime = true;
		} else if (age > anim.lastAgeTicks + 0.0001f) {
			dtSec = Mth.clamp((age - anim.lastAgeTicks) / 20.0f, 0.0f, 0.10f);
			advanceTime = true;
		}

		if (advanceTime) {
			anim.lastAgeTicks = age;
			float moveRate = targetMove >= anim.moveBlend ? 11.0f : 5.2f;
			anim.moveBlend = damp(anim.moveBlend, targetMove, moveRate, dtSec);

			// Descente plus douce en sortie de course (4.2/s -> ~0,35-0,45 s) pour ramener les mains dans les poches sans téléportation
			float sprintRate = targetSprint >= anim.sprintBlend ? 8.5f : 4.2f;
			anim.sprintBlend = damp(anim.sprintBlend, targetSprint, sprintRate, dtSec);

			float legRate = walkSpeed >= anim.legAmp ? 14.0f : 6.0f;
			anim.legAmp = damp(anim.legAmp, walkSpeed, legRate, dtSec);
		}

		float moveBlend = Mth.clamp(anim.moveBlend, 0.0f, 1.0f);
		float sprintWeight = Mth.clamp(anim.sprintBlend, 0.0f, 1.0f);
		float runBlend = moveBlend * sprintWeight;
		float walkBlend = moveBlend * (1.0f - sprintWeight);
		float idleBlend = 1.0f - moveBlend;
		float legAmp = Mth.clamp(anim.legAmp, 0.0f, 1.0f);

		// =====================================================================
		// ÉTAPE 1 — IDLE (80 ticks = 4,0 s, boucle exacte)
		// =====================================================================
		float idlePhase = (age % IDLE_PERIOD_TICKS) * ((float) (Math.PI * 2.0) / IDLE_PERIOD_TICKS);
		float breath = Mth.sin(idlePhase);
		float shift = Mth.sin(idlePhase - 0.6f);

		float idleBodyX = -0.025f + breath * 0.015f;
		float idleBodyY = -shift * 0.032f;
		float idleBodyZ = 0.018f + shift * 0.010f;
		float idleHeadZ = -0.030f - shift * 0.020f;

		float idleRightArmX = POCKET_ARM_X + breath * 0.010f;
		float idleLeftArmX = POCKET_ARM_X + breath * 0.010f;
		float idleRightArmY = -POCKET_ARM_Y;
		float idleLeftArmY = POCKET_ARM_Y;
		float idleRightArmZ = POCKET_ARM_Z;
		float idleLeftArmZ = -POCKET_ARM_Z;

		float idleRightLegX = -0.08f + shift * 0.025f;
		float idleLeftLegX = 0.03f - shift * 0.015f;
		float idleRightLegY = 0.10f;
		float idleLeftLegY = -0.04f;
		float idleRightLegZ = 0.05f;
		float idleLeftLegZ = -0.02f;

		// =====================================================================
		// ÉTAPE 2 & 3 — WALK / RUN (phase unifiée walkPos * 0.6662f = zéro décalage)
		// =====================================================================
		float gaitCycle = walkPos * 0.6662f;
		float gaitStride = Mth.cos(gaitCycle);
		float gaitBounce = Math.abs(Mth.sin(gaitCycle));

		float walkBodyX = 0.025f + gaitBounce * 0.014f;
		float walkBodyY = -Mth.sin(gaitCycle) * 0.055f;
		float walkBodyZ = gaitStride * 0.014f;

		float walkRightArmX = POCKET_ARM_X + gaitStride * 0.024f;
		float walkLeftArmX = POCKET_ARM_X - gaitStride * 0.024f;
		float walkRightArmY = -POCKET_ARM_Y;
		float walkLeftArmY = POCKET_ARM_Y;
		float walkRightArmZ = POCKET_ARM_Z - 0.01f;
		float walkLeftArmZ = -POCKET_ARM_Z + 0.01f;

		float walkRightLegX = gaitStride * 0.62f * legAmp;
		float walkLeftLegX = -gaitStride * 0.62f * legAmp;

		float runBodyX = 0.17f + gaitBounce * 0.028f;
		float runBodyY = gaitStride * 0.09f;
		float runBodyZ = 0.0f;

		float runRightArmX = -0.34f - gaitStride * 0.70f * legAmp;
		float runLeftArmX = -0.34f + gaitStride * 0.70f * legAmp;
		float runRightArmY = -0.10f;
		float runLeftArmY = 0.10f;
		float runRightArmZ = 0.09f;
		float runLeftArmZ = -0.09f;

		float runRightLegX = gaitStride * 0.94f * legAmp;
		float runLeftLegX = -gaitStride * 0.94f * legAmp;

		PoseSnapshot target = anim.targetPose;
		target.bodyX = idleBlend * idleBodyX + walkBlend * walkBodyX + runBlend * runBodyX;
		target.bodyY = idleBlend * idleBodyY + walkBlend * walkBodyY + runBlend * runBodyY;
		target.bodyZ = idleBlend * idleBodyZ + walkBlend * walkBodyZ + runBlend * runBodyZ;

		target.dip = walkBlend * (gaitBounce * 0.22f * legAmp) + runBlend * (gaitBounce * 0.32f * legAmp);
		target.headZ = idleBlend * idleHeadZ;
		target.headX = Mth.clamp(head.xRot, -0.65f, 0.65f) - target.bodyX * 0.35f;
		target.headY = head.yRot;

		target.shoulderDrop = (idleBlend + walkBlend * 0.85f) * SHOULDER_DROP;

		target.rArmX = idleBlend * idleRightArmX + walkBlend * walkRightArmX + runBlend * runRightArmX;
		target.rArmY = idleBlend * idleRightArmY + walkBlend * walkRightArmY + runBlend * runRightArmY;
		target.rArmZ = idleBlend * idleRightArmZ + walkBlend * walkRightArmZ + runBlend * runRightArmZ;

		target.lArmX = idleBlend * idleLeftArmX + walkBlend * walkLeftArmX + runBlend * runLeftArmX;
		target.lArmY = idleBlend * idleLeftArmY + walkBlend * walkLeftArmY + runBlend * runLeftArmY;
		target.lArmZ = idleBlend * idleLeftArmZ + walkBlend * walkLeftArmZ + runBlend * runLeftArmZ;

		target.rLegX = idleBlend * idleRightLegX + walkBlend * walkRightLegX + runBlend * runRightLegX;
		target.rLegY = idleBlend * idleRightLegY;
		target.rLegZ = idleBlend * idleRightLegZ;

		target.lLegX = idleBlend * idleLeftLegX + walkBlend * walkLeftLegX + runBlend * runLeftLegX;
		target.lLegY = idleBlend * idleLeftLegY;
		target.lLegZ = idleBlend * idleLeftLegZ;

		target.extraRightZ = 0.0f;
		target.extraLeftZ = 0.0f;

		// =====================================================================
		// ÉTAPE 4 — M1 (Combo 3 coups : 0=Bim droit, 1=Bam gauche, 2=Boum uppercut)
		// =====================================================================
		float m1 = duck.jjkcraft$getGojoM1Progress();
		int comboIndex = duck.jjkcraft$getGojoM1ComboIndex();
		int modeTag = (m1 >= 0.0f && m1 < 1.0f) ? (10 + comboIndex) : 0;

		if (anim.hasRenderedPose && modeTag != anim.lastModeTag) {
			anim.blendFromPose.copyFrom(anim.prevPose);
			anim.crossfadeT = 0.0f;
			if (modeTag == 0) {
				anim.crossfadeDur = 0.26f;
			} else if (anim.lastModeTag >= 10) {
				anim.crossfadeDur = 0.09f;
			} else {
				anim.crossfadeDur = 0.07f;
			}
		}
		anim.lastModeTag = modeTag;

		if (advanceTime && anim.crossfadeT < 1.0f) {
			anim.crossfadeT = Mth.clamp(anim.crossfadeT + dtSec / Math.max(0.01f, anim.crossfadeDur), 0.0f, 1.0f);
		}

		if (modeTag >= 10) {
			boolean groundedIdle = duck.jjkcraft$isGojoOnGround() && moveSpeed < 0.05f;
			applyM1Overlay(state, m1, comboIndex, groundedIdle, target);
		}

		PoseSnapshot out = anim.finalPose;
		if (anim.crossfadeT < 1.0f) {
			PoseSnapshot.lerp(anim.blendFromPose, target, smoothStep(anim.crossfadeT), out);
		} else {
			out.copyFrom(target);
		}

		if (advanceTime || !anim.hasRenderedPose) {
			anim.prevPose.copyFrom(out);
			anim.hasRenderedPose = true;
		}

		// Application sur le squelette + verrouillage anatomique taille/épaules
		head.xRot = out.headX;
		head.yRot = out.headY;
		head.zRot = out.headZ;
		body.xRot = out.bodyX;
		body.yRot = out.bodyY;
		body.zRot = out.bodyZ;
		rightArm.xRot = out.rArmX;
		rightArm.yRot = out.rArmY;
		rightArm.zRot = out.rArmZ;
		leftArm.xRot = out.lArmX;
		leftArm.yRot = out.lArmY;
		leftArm.zRot = out.lArmZ;
		rightLeg.xRot = out.rLegX;
		rightLeg.yRot = out.rLegY;
		rightLeg.zRot = out.rLegZ;
		leftLeg.xRot = out.lLegX;
		leftLeg.yRot = out.lLegY;
		leftLeg.zRot = out.lLegZ;

		float legDipFactor = modeTag >= 10 ? 0.45f : 0.50f;
		rightLeg.y = 12.0f + out.dip * legDipFactor;
		leftLeg.y = 12.0f + out.dip * legDipFactor;

		float waistZ = -12.0f * Mth.sin(out.bodyX);
		float waistY = 12.0f * (1.0f - Mth.cos(out.bodyX));
		body.y = out.dip + waistY;
		body.z = waistZ;

		head.y = out.dip + waistY + idleBlend * (breath * 0.06f);
		head.z = waistZ;

		float shoulderWaistZ = -10.0f * Mth.sin(out.bodyX);
		float shoulderWaistY = 10.0f * (1.0f - Mth.cos(out.bodyX));
		rightArm.x = -5.0f * Mth.cos(out.bodyY);
		leftArm.x = 5.0f * Mth.cos(out.bodyY);
		rightArm.y = 2.0f + out.dip + shoulderWaistY + out.shoulderDrop;
		leftArm.y = 2.0f + out.dip + shoulderWaistY + out.shoulderDrop;
		rightArm.z = shoulderWaistZ + 5.0f * Mth.sin(out.bodyY) + out.extraRightZ;
		leftArm.z = shoulderWaistZ - 5.0f * Mth.sin(out.bodyY) + out.extraLeftZ;
	}

	/**
	 * Note repère Minecraft : -Z est devant, donc body.yRot < 0 avance l'épaule droite et recule la gauche.
	 */
	private static void applyM1Overlay(
		AvatarRenderState state,
		float p,
		int comboIndex,
		boolean groundedIdle,
		PoseSnapshot pose
	) {
		float pitchRad = state.xRot * ((float) Math.PI / 180.0f) * 0.55f;
		boolean leftHook = comboIndex == 1;
		boolean finisher = comboIndex == 2;

		float prepEnd = finisher ? 0.25f : 0.28f;
		float strikeEnd = finisher ? 0.44f : 0.56f;
		float impactEnd = finisher ? 0.60f : 0.70f;

		float rArmX, rArmY, rArmZ, rFwd = 0.0f;
		float lArmX, lArmY, lArmZ, lFwd = 0.0f;
		float torsoY, torsoX;
		float m1Dip = 0.0f;
		float weight;

		if (finisher) {
			float hitArmX = -2.02f + pitchRad * 0.75f;
			if (p < prepEnd) {
				float k = smoothStep(p / prepEnd);
				weight = k;
				rArmX = Mth.lerp(k, POCKET_ARM_X, 0.55f);
				rArmY = Mth.lerp(k, -POCKET_ARM_Y, 0.16f);
				rArmZ = Mth.lerp(k, POCKET_ARM_Z, 0.18f);
				rFwd = Mth.lerp(k, 0.0f, 0.20f);

				lArmX = Mth.lerp(k, POCKET_ARM_X, -0.95f);
				lArmY = Mth.lerp(k, POCKET_ARM_Y, -0.24f);
				lArmZ = Mth.lerp(k, -POCKET_ARM_Z, 0.10f);

				torsoY = Mth.lerp(k, 0.0f, 0.34f);
				torsoX = Mth.lerp(k, 0.0f, 0.22f);
				m1Dip = Mth.lerp(k, 0.0f, 1.05f);
			} else if (p < strikeEnd) {
				float u = (p - prepEnd) / (strikeEnd - prepEnd);
				float k = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
				weight = 1.0f;
				rArmX = Mth.lerp(k, 0.55f, hitArmX);
				rArmY = Mth.lerp(k, 0.16f, -0.18f);
				rArmZ = Mth.lerp(k, 0.18f, -0.10f);
				rFwd = Mth.lerp(k, 0.20f, -0.45f);

				lArmX = Mth.lerp(k, -0.95f, 0.42f);
				lArmY = Mth.lerp(k, -0.24f, 0.14f);
				lArmZ = Mth.lerp(k, 0.10f, -0.18f);

				torsoY = Mth.lerp(k, 0.34f, -0.44f);
				torsoX = Mth.lerp(k, 0.22f, 0.06f);
				m1Dip = Mth.lerp(k, 1.05f, 0.0f);
			} else if (p < impactEnd) {
				weight = 1.0f;
				rArmX = hitArmX;
				rArmY = -0.18f;
				rArmZ = -0.10f;
				rFwd = -0.45f;

				lArmX = 0.42f;
				lArmY = 0.14f;
				lArmZ = -0.18f;

				torsoY = -0.44f;
				torsoX = 0.06f;
				m1Dip = 0.0f;
			} else {
				float k = smoothStep((p - impactEnd) / (1.0f - impactEnd));
				weight = 1.0f - k;
				rArmX = hitArmX;
				rArmY = -0.18f;
				rArmZ = -0.10f;
				rFwd = -0.45f;

				lArmX = 0.42f;
				lArmY = 0.14f;
				lArmZ = -0.18f;

				torsoY = -0.44f;
				torsoX = 0.06f;
				m1Dip = 0.0f;
			}
		} else if (!leftHook) {
			float hitArmX = -1.55f + pitchRad;
			if (p < prepEnd) {
				float k = smoothStep(p / prepEnd);
				weight = k;
				rArmX = Mth.lerp(k, POCKET_ARM_X, 0.34f);
				rArmY = Mth.lerp(k, -POCKET_ARM_Y, 0.16f);
				rArmZ = Mth.lerp(k, POCKET_ARM_Z, 0.18f);
				rFwd = Mth.lerp(k, 0.0f, 0.18f);

				lArmX = Mth.lerp(k, POCKET_ARM_X, -0.35f);
				lArmY = Mth.lerp(k, POCKET_ARM_Y, 0.16f);
				lArmZ = Mth.lerp(k, -POCKET_ARM_Z, -0.10f);

				torsoY = Mth.lerp(k, 0.0f, 0.24f);
				torsoX = Mth.lerp(k, 0.0f, 0.02f);
			} else if (p < strikeEnd) {
				float u = (p - prepEnd) / (strikeEnd - prepEnd);
				float k = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
				weight = 1.0f;
				rArmX = Mth.lerp(k, 0.34f, hitArmX);
				rArmY = Mth.lerp(k, 0.16f, -0.06f);
				rArmZ = Mth.lerp(k, 0.18f, 0.02f);
				rFwd = Mth.lerp(k, 0.18f, -0.35f);

				lArmX = Mth.lerp(k, -0.35f, 0.24f);
				lArmY = Mth.lerp(k, 0.16f, 0.18f);
				lArmZ = Mth.lerp(k, -0.10f, -0.16f);

				torsoY = Mth.lerp(k, 0.24f, -0.30f);
				torsoX = Mth.lerp(k, 0.02f, 0.10f);
			} else if (p < impactEnd) {
				weight = 1.0f;
				rArmX = hitArmX;
				rArmY = -0.06f;
				rArmZ = 0.02f;
				rFwd = -0.35f;

				lArmX = 0.24f;
				lArmY = 0.18f;
				lArmZ = -0.16f;

				torsoY = -0.30f;
				torsoX = 0.10f;
			} else {
				float k = smoothStep((p - impactEnd) / (1.0f - impactEnd));
				weight = 1.0f - k;
				rArmX = hitArmX;
				rArmY = -0.06f;
				rArmZ = 0.02f;
				rFwd = -0.35f;

				lArmX = 0.24f;
				lArmY = 0.18f;
				lArmZ = -0.16f;

				torsoY = -0.30f;
				torsoX = 0.10f;
			}
		} else {
			float hitArmX = -1.48f + pitchRad;
			if (p < prepEnd) {
				float k = smoothStep(p / prepEnd);
				weight = k;
				lArmX = Mth.lerp(k, POCKET_ARM_X, 0.32f);
				lArmY = Mth.lerp(k, POCKET_ARM_Y, -0.24f);
				lArmZ = Mth.lerp(k, -POCKET_ARM_Z, -0.24f);
				lFwd = Mth.lerp(k, 0.0f, 0.18f);

				rArmX = Mth.lerp(k, POCKET_ARM_X, -0.35f);
				rArmY = Mth.lerp(k, -POCKET_ARM_Y, -0.16f);
				rArmZ = Mth.lerp(k, POCKET_ARM_Z, 0.12f);

				torsoY = Mth.lerp(k, 0.0f, -0.26f);
				torsoX = Mth.lerp(k, 0.0f, 0.02f);
			} else if (p < strikeEnd) {
				float u = (p - prepEnd) / (strikeEnd - prepEnd);
				float k = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
				weight = 1.0f;
				lArmX = Mth.lerp(k, 0.32f, hitArmX);
				lArmY = Mth.lerp(k, -0.24f, 0.24f);
				lArmZ = Mth.lerp(k, -0.24f, -0.16f);
				lFwd = Mth.lerp(k, 0.18f, -0.38f);

				rArmX = Mth.lerp(k, -0.35f, 0.28f);
				rArmY = Mth.lerp(k, -0.16f, -0.18f);
				rArmZ = Mth.lerp(k, 0.12f, 0.18f);

				torsoY = Mth.lerp(k, -0.26f, 0.34f);
				torsoX = Mth.lerp(k, 0.02f, 0.10f);
			} else if (p < impactEnd) {
				weight = 1.0f;
				lArmX = hitArmX;
				lArmY = 0.24f;
				lArmZ = -0.16f;
				lFwd = -0.38f;

				rArmX = 0.28f;
				rArmY = -0.18f;
				rArmZ = 0.18f;

				torsoY = 0.34f;
				torsoX = 0.10f;
			} else {
				float k = smoothStep((p - impactEnd) / (1.0f - impactEnd));
				weight = 1.0f - k;
				lArmX = hitArmX;
				lArmY = 0.24f;
				lArmZ = -0.16f;
				lFwd = -0.38f;

				rArmX = 0.28f;
				rArmY = -0.18f;
				rArmZ = 0.18f;

				torsoY = 0.34f;
				torsoX = 0.10f;
			}
		}

		pose.rArmX = Mth.lerp(weight, pose.rArmX, rArmX);
		pose.rArmY = Mth.lerp(weight, pose.rArmY, rArmY);
		pose.rArmZ = Mth.lerp(weight, pose.rArmZ, rArmZ);

		pose.lArmX = Mth.lerp(weight, pose.lArmX, lArmX);
		pose.lArmY = Mth.lerp(weight, pose.lArmY, lArmY);
		pose.lArmZ = Mth.lerp(weight, pose.lArmZ, lArmZ);

		pose.bodyY = Mth.lerp(weight, pose.bodyY, torsoY);
		pose.bodyX = Mth.lerp(weight, pose.bodyX, torsoX);
		pose.bodyZ = Mth.lerp(weight, pose.bodyZ, 0.0f);

		pose.headY = Mth.lerp(weight * 0.55f, pose.headY, -torsoY * 0.45f);
		pose.headZ = Mth.lerp(weight, pose.headZ, 0.0f);

		pose.dip = Mth.lerp(weight, pose.dip, m1Dip);
		pose.shoulderDrop = Mth.lerp(weight, pose.shoulderDrop, 0.0f);
		pose.extraRightZ = rFwd * weight;
		pose.extraLeftZ = lFwd * weight;

		if (groundedIdle) {
			if (leftHook) {
				pose.rLegX = Mth.lerp(weight, pose.rLegX, -0.22f);
				pose.lLegX = Mth.lerp(weight, pose.lLegX, 0.24f);
			} else if (finisher) {
				float crouchMix = p < prepEnd ? smoothStep(p / prepEnd) : (p < impactEnd ? 1.0f - smoothStep((p - prepEnd) / (strikeEnd - prepEnd)) : 0.0f);
				pose.lLegX = Mth.lerp(weight, pose.lLegX, Mth.lerp(crouchMix, -0.24f, 0.34f));
				pose.rLegX = Mth.lerp(weight, pose.rLegX, Mth.lerp(crouchMix, 0.26f, -0.26f));
			} else {
				pose.lLegX = Mth.lerp(weight, pose.lLegX, -0.18f);
				pose.rLegX = Mth.lerp(weight, pose.rLegX, 0.20f);
			}
		}
	}

	private static float damp(float current, float target, float rate, float dtSec) {
		if (dtSec <= 0.0f) {
			return current;
		}
		float alpha = 1.0f - (float) Math.exp(-rate * dtSec);
		return Mth.lerp(alpha, current, target);
	}

	private static float smoothStep(float t) {
		float x = Mth.clamp(t, 0.0f, 1.0f);
		return x * x * (3.0f - 2.0f * x);
	}
}
