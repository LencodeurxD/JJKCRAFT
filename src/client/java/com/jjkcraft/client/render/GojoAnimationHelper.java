package com.jjkcraft.client.render;

import com.jjkcraft.spell.GojoSkillManager;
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
 * 4. M1 (combo 3 coups : Bim droit -> Bam gauche -> Boum uppercut lourd).
 * 5. SKILLS 1..8 : poses multi-phases dynamiques pour les 8 techniques de Gojo.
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
		int skillId = duck.jjkcraft$getGojoSkillId();
		int skillPhase = duck.jjkcraft$getGojoSkillPhase();
		float skillAge = duck.jjkcraft$getGojoSkillAge();
		int skillTotal = duck.jjkcraft$getGojoSkillTotal();
		boolean hasSkill = skillId > 0 && !(skillId == GojoSkillManager.SKILL_UNLIMITED_VOID && skillPhase >= 3);

		float walkPos = state.walkAnimationPos;
		float walkSpeed = (hasSkill && skillId == GojoSkillManager.SKILL_INFINITY_FLASH)
			? 0.0f
			: Mth.clamp(state.walkAnimationSpeed, 0.0f, 1.0f);
		float moveSpeed = (hasSkill && skillId == GojoSkillManager.SKILL_INFINITY_FLASH)
			? 0.0f
			: duck.jjkcraft$getGojoMoveSpeed();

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
			anim.blendFromPose.captureParts(head, body, rightArm, leftArm, rightLeg, leftLeg);
			anim.crossfadeT = 0.0f;
			anim.crossfadeDur = 0.22f;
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
		float legAmp = (hasSkill && skillId == GojoSkillManager.SKILL_INFINITY_FLASH)
			? 0.0f
			: Mth.clamp(anim.legAmp, 0.0f, 1.0f);

		// =====================================================================
		// IDLE / WALK / RUN BASE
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
		// M1 & 8 TECHNIQUES GOJO
		// =====================================================================
		float m1 = duck.jjkcraft$getGojoM1Progress();
		int comboIndex = duck.jjkcraft$getGojoM1ComboIndex();
		int modeTag = hasSkill
			? (100 + skillId * 10 + skillPhase)
			: ((m1 >= 0.0f && m1 < 1.0f) ? (10 + comboIndex) : 0);

		if (anim.hasRenderedPose && modeTag != anim.lastModeTag) {
			anim.blendFromPose.copyFrom(anim.prevPose);
			anim.crossfadeT = 0.0f;
			if (modeTag >= 100) {
				anim.crossfadeDur = (skillId == GojoSkillManager.SKILL_INFINITY_FLASH || skillId == GojoSkillManager.SKILL_RED_REPULSE) ? 0.05f : 0.08f;
			} else if (modeTag == 0) {
				anim.crossfadeDur = 0.24f;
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

		if (hasSkill) {
			applySkillOverlay(state, skillId, skillPhase, skillAge, Math.max(1, skillTotal), target);
		} else if (modeTag >= 10) {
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

		head.y = out.dip + waistY + (hasSkill ? 0.0f : idleBlend * (breath * 0.06f));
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

	private static void applySkillOverlay(
		AvatarRenderState state,
		int skillId,
		int phase,
		float age,
		int total,
		PoseSnapshot pose
	) {
		float pitchRad = state.xRot * ((float) Math.PI / 180.0f) * 0.55f;
		float p = Mth.clamp(age / (float) total, 0.0f, 1.0f);
		float vib = Mth.sin(age * 1.45f) * 0.035f;

		switch (skillId) {
			case GojoSkillManager.SKILL_RED_REPULSE -> {
				pose.shoulderDrop = 0.0f;
				if (phase == 0) {
					// Phase 1 : Rapprochement des mains devant la poitrine, paumes l'une vers l'autre
					float k = smoothStep(Math.min(1.0f, age / 3.0f));
					pose.bodyX = Mth.lerp(k, 0.0f, 0.10f);
					pose.bodyY = 0.0f;
					pose.rArmX = Mth.lerp(k, POCKET_ARM_X, -1.22f) + pitchRad * 0.35f;
					pose.rArmY = Mth.lerp(k, -POCKET_ARM_Y, -0.46f);
					pose.rArmZ = Mth.lerp(k, POCKET_ARM_Z, 0.22f);
					pose.lArmX = Mth.lerp(k, POCKET_ARM_X, -1.22f) + pitchRad * 0.35f;
					pose.lArmY = Mth.lerp(k, POCKET_ARM_Y, 0.46f);
					pose.lArmZ = Mth.lerp(k, -POCKET_ARM_Z, -0.22f);
					pose.extraRightZ = Mth.lerp(k, 0.0f, -0.34f);
					pose.extraLeftZ = Mth.lerp(k, 0.0f, -0.34f);
					pose.dip = 0.75f * k;
					pose.rLegX = 0.20f * k;
					pose.lLegX = -0.18f * k;
				} else if (phase == 1) {
					// Phase 2 : Évocation de l'orbe rouge ENTRE les deux mains
					float k = smoothStep(Mth.clamp((age - 3.0f) / 5.5f, 0.0f, 1.0f));
					pose.bodyX = 0.10f;
					pose.bodyY = 0.0f;
					pose.rArmX = -1.22f + pitchRad * 0.40f + vib * 0.75f;
					pose.rArmY = Mth.lerp(k, -0.46f, -0.32f);
					pose.rArmZ = Mth.lerp(k, 0.22f, 0.16f);
					pose.lArmX = -1.22f + pitchRad * 0.40f - vib * 0.75f;
					pose.lArmY = Mth.lerp(k, 0.46f, 0.32f);
					pose.lArmZ = Mth.lerp(k, -0.22f, -0.16f);
					pose.extraRightZ = -0.38f;
					pose.extraLeftZ = -0.38f;
					pose.dip = 0.85f;
					pose.rLegX = 0.22f;
					pose.lLegX = -0.20f;
				} else if (phase == 2) {
					// Phase 3 : Explosion — les bras s'écartent VIOLENTEMENT vers l'extérieur (jamais l'un vers l'autre)
					float k = smoothStep(Mth.clamp((age - 9.0f) / 2.2f, 0.0f, 1.0f));
					pose.bodyX = Mth.lerp(k, 0.10f, -0.16f);
					pose.bodyY = 0.0f;
					pose.rArmX = Mth.lerp(k, -1.22f, -1.08f) + pitchRad * 0.25f;
					pose.rArmY = Mth.lerp(k, -0.32f, 1.15f);
					pose.rArmZ = Mth.lerp(k, 0.16f, 0.62f);
					pose.lArmX = Mth.lerp(k, -1.22f, -1.08f) + pitchRad * 0.25f;
					pose.lArmY = Mth.lerp(k, 0.32f, -1.15f);
					pose.lArmZ = Mth.lerp(k, -0.16f, -0.62f);
					pose.extraRightZ = Mth.lerp(k, -0.38f, 0.05f);
					pose.extraLeftZ = Mth.lerp(k, -0.38f, 0.05f);
					pose.dip = 0.35f * (1.0f - k);
					pose.rLegX = -0.28f;
					pose.lLegX = 0.30f;
				} else {
					// Phase 4 : Récupération fluide
					float k = smoothStep(Mth.clamp((age - 14.0f) / 4.0f, 0.0f, 1.0f));
					pose.bodyX = Mth.lerp(k, -0.14f, 0.0f);
					pose.rArmX = Mth.lerp(k, -1.08f, POCKET_ARM_X);
					pose.rArmY = Mth.lerp(k, 1.15f, -POCKET_ARM_Y);
					pose.rArmZ = Mth.lerp(k, 0.62f, POCKET_ARM_Z);
					pose.lArmX = Mth.lerp(k, -1.08f, POCKET_ARM_X);
					pose.lArmY = Mth.lerp(k, -1.15f, POCKET_ARM_Y);
					pose.lArmZ = Mth.lerp(k, -0.62f, -POCKET_ARM_Z);
					pose.dip = 0.0f;
				}
			}
			case GojoSkillManager.SKILL_BLUE_GRASP -> {
				pose.shoulderDrop = 0.0f;
				if (phase == 0 || phase == 1) {
					// Lève le bras droit, paume vers l'avant, puis pointe vers la cible
					float raiseK = smoothStep(Math.min(1.0f, age / 2.2f));
					pose.bodyY = Mth.lerp(raiseK, 0.0f, -0.22f);
					pose.bodyX = 0.05f * raiseK;
					pose.rArmX = Mth.lerp(raiseK, POCKET_ARM_X, -1.55f) + pitchRad * 0.85f + vib * 0.5f;
					pose.rArmY = Mth.lerp(raiseK, -POCKET_ARM_Y, -0.10f);
					pose.rArmZ = Mth.lerp(raiseK, POCKET_ARM_Z, 0.06f);
					pose.extraRightZ = Mth.lerp(raiseK, 0.0f, -0.48f);
					pose.lArmX = POCKET_ARM_X;
					pose.lArmY = POCKET_ARM_Y;
					pose.lArmZ = -POCKET_ARM_Z;
					pose.rLegX = -0.18f * raiseK;
					pose.lLegX = 0.16f * raiseK;
				} else if (phase == 2) {
					// Traction puissante : bras droit ramené vers le corps avec l'orbe visible au départ
					float k = smoothStep(Mth.clamp((age - 4.0f) / 7.0f, 0.0f, 1.0f));
					pose.bodyY = Mth.lerp(k, -0.22f, 0.30f);
					pose.bodyX = Mth.lerp(k, 0.05f, -0.12f);
					pose.rArmX = Mth.lerp(k, -1.55f, -0.86f) + pitchRad * 0.35f;
					pose.rArmY = Mth.lerp(k, -0.10f, 0.28f);
					pose.rArmZ = Mth.lerp(k, 0.06f, 0.14f);
					pose.extraRightZ = Mth.lerp(k, -0.48f, 0.24f);
					pose.lArmX = Mth.lerp(k, POCKET_ARM_X, -1.05f);
					pose.lArmY = Mth.lerp(k, POCKET_ARM_Y, -0.24f);
					pose.lArmZ = Mth.lerp(k, -POCKET_ARM_Z, -0.12f);
					pose.dip = 0.45f * k;
				} else if (phase == 3) {
					// Saisie des deux bras devant soi
					pose.bodyY = 0.0f;
					pose.bodyX = 0.08f;
					pose.rArmX = -1.58f;
					pose.rArmY = 0.30f;
					pose.rArmZ = -0.12f;
					pose.lArmX = -1.58f;
					pose.lArmY = -0.30f;
					pose.lArmZ = 0.12f;
					pose.extraRightZ = -0.55f;
					pose.extraLeftZ = -0.55f;
					pose.dip = 0.65f;
				} else if (phase == 4) {
					// Slam au sol + hitstop (genoux pliés, bras plaqués vers le bas)
					float k = smoothStep((age - 14.0f) / 2.2f);
					pose.bodyX = Mth.lerp(k, 0.08f, 0.48f);
					pose.bodyY = 0.0f;
					pose.rArmX = Mth.lerp(k, -2.05f, -0.55f);
					pose.lArmX = Mth.lerp(k, -2.05f, -0.55f);
					pose.rArmY = 0.22f;
					pose.lArmY = -0.22f;
					pose.extraRightZ = -0.45f;
					pose.extraLeftZ = -0.45f;
					pose.dip = 2.15f;
					pose.rLegX = -0.48f;
					pose.lLegX = 0.42f;
				} else {
					float k = smoothStep((age - 22.0f) / 3.0f);
					pose.bodyX = Mth.lerp(k, 0.48f, 0.0f);
					pose.rArmX = Mth.lerp(k, -0.55f, POCKET_ARM_X);
					pose.lArmX = Mth.lerp(k, -0.55f, POCKET_ARM_X);
					pose.dip = Mth.lerp(k, 2.15f, 0.0f);
					pose.rLegX = Mth.lerp(k, -0.48f, 0.0f);
					pose.lLegX = Mth.lerp(k, 0.42f, 0.0f);
				}
			}
			case GojoSkillManager.SKILL_INFINITY_FLASH -> {
				// AUCUN cycle de marche/course : appui comprimé -> dash aérodynamique -> arrêt net
				pose.shoulderDrop = 0.0f;
				if (phase == 0) {
					pose.bodyX = 0.34f;
					pose.bodyY = 0.08f;
					pose.dip = 2.1f;
					pose.rArmX = 0.62f;
					pose.rArmZ = 0.20f;
					pose.lArmX = -0.88f;
					pose.lArmZ = -0.15f;
					pose.rLegX = 0.46f;
					pose.lLegX = -0.42f;
				} else if (phase == 1) {
					pose.bodyX = 0.28f;
					pose.bodyY = -0.18f;
					pose.dip = 1.0f;
					pose.rArmX = 0.72f;
					pose.rArmZ = 0.24f;
					pose.lArmX = -1.18f;
					pose.lArmZ = -0.16f;
					pose.rLegX = 0.38f;
					pose.lLegX = -0.22f;
				} else {
					float k = smoothStep(Mth.clamp((age - 7.0f) / 3.0f, 0.0f, 1.0f));
					pose.bodyX = Mth.lerp(k, 0.22f, -0.02f);
					pose.bodyY = Mth.lerp(k, -0.14f, 0.0f);
					pose.dip = Mth.lerp(k, 0.85f, 0.0f);
					pose.rArmX = Mth.lerp(k, 0.45f, POCKET_ARM_X);
					pose.rArmY = Mth.lerp(k, 0.0f, -POCKET_ARM_Y);
					pose.rArmZ = Mth.lerp(k, 0.16f, POCKET_ARM_Z);
					pose.lArmX = Mth.lerp(k, -0.75f, POCKET_ARM_X);
					pose.lArmY = Mth.lerp(k, 0.0f, POCKET_ARM_Y);
					pose.lArmZ = Mth.lerp(k, -0.14f, -POCKET_ARM_Z);
					pose.rLegX = Mth.lerp(k, 0.25f, -0.06f);
					pose.lLegX = Mth.lerp(k, -0.18f, 0.04f);
				}
			}
			case GojoSkillManager.SKILL_RED_DETONATION -> {
				pose.shoulderDrop = 0.0f;
				if (phase <= 1) {
					// Armement épaule droite en arrière, bras gauche pointant la cible
					float k = smoothStep(Math.min(1.0f, age / 5.5f));
					pose.bodyY = Mth.lerp(k, 0.0f, 0.36f);
					pose.bodyX = 0.04f;
					pose.rArmX = Mth.lerp(k, POCKET_ARM_X, -0.95f) + vib * 0.7f;
					pose.rArmY = Mth.lerp(k, -POCKET_ARM_Y, -0.35f);
					pose.rArmZ = 0.34f;
					pose.lArmX = -1.48f + pitchRad * 0.6f;
					pose.lArmY = -0.08f;
					pose.lArmZ = -0.06f;
					pose.extraRightZ = 0.25f;
				} else if (phase == 2) {
					// Projection tendue droit vers l'avant
					pose.bodyY = -0.32f;
					pose.bodyX = 0.10f;
					pose.rArmX = -1.58f + pitchRad;
					pose.rArmY = -0.04f;
					pose.rArmZ = 0.04f;
					pose.extraRightZ = -0.68f;
					pose.lArmX = 0.24f;
					pose.lArmY = 0.14f;
					pose.lArmZ = -0.14f;
				} else {
					float k = smoothStep((age - 9.0f) / 3.0f);
					pose.bodyY = Mth.lerp(k, -0.32f, 0.0f);
					pose.rArmX = Mth.lerp(k, -1.58f + pitchRad, POCKET_ARM_X);
					pose.rArmY = Mth.lerp(k, -0.04f, -POCKET_ARM_Y);
					pose.lArmX = Mth.lerp(k, 0.24f, POCKET_ARM_X);
					pose.lArmY = Mth.lerp(k, 0.14f, POCKET_ARM_Y);
				}
			}
			case GojoSkillManager.SKILL_BLUE_SINGULARITY -> {
				pose.shoulderDrop = 0.0f;
				if (phase <= 1) {
					// Deux mains en coupe devant soi autour de l'orbe qui enfle
					float k = smoothStep(Math.min(1.0f, age / 7.5f));
					float widen = phase == 1 ? 0.20f : 0.0f;
					pose.bodyX = -0.08f * k;
					pose.rArmX = -1.38f + pitchRad * 0.55f + vib * 0.6f;
					pose.rArmY = -0.34f - widen;
					pose.rArmZ = 0.24f + widen * 0.5f;
					pose.lArmX = -1.38f + pitchRad * 0.55f - vib * 0.6f;
					pose.lArmY = 0.34f + widen;
					pose.lArmZ = -0.24f - widen * 0.5f;
					pose.extraRightZ = -0.45f;
					pose.extraLeftZ = -0.45f;
					pose.dip = 0.45f * k;
				} else {
					float k = smoothStep((age - 8.0f) / 4.0f);
					pose.rArmX = Mth.lerp(k, -1.55f + pitchRad * 0.5f, POCKET_ARM_X);
					pose.lArmX = Mth.lerp(k, -1.55f + pitchRad * 0.5f, POCKET_ARM_X);
					pose.rArmY = Mth.lerp(k, -0.18f, -POCKET_ARM_Y);
					pose.lArmY = Mth.lerp(k, 0.18f, POCKET_ARM_Y);
					pose.extraRightZ = Mth.lerp(k, -0.72f, 0.0f);
					pose.extraLeftZ = Mth.lerp(k, -0.72f, 0.0f);
				}
			}
			case GojoSkillManager.SKILL_CRIMSON_ORBIT -> {
				pose.shoulderDrop = 0.0f;
				if (phase <= 1) {
					// Bras droit levé haut vers le ciel
					float k = smoothStep(Math.min(1.0f, age / 5.5f));
					pose.bodyX = -0.08f * k;
					pose.headX = Mth.lerp(k, pose.headX, -0.34f);
					pose.rArmX = Mth.lerp(k, POCKET_ARM_X, -2.85f) + vib * 0.45f;
					pose.rArmY = 0.08f;
					pose.rArmZ = 0.14f;
					pose.lArmX = POCKET_ARM_X;
					pose.lArmY = POCKET_ARM_Y;
					pose.lArmZ = -POCKET_ARM_Z;
				} else {
					float k = smoothStep((age - 8.0f) / 4.0f);
					pose.rArmX = Mth.lerp(k, -2.85f, POCKET_ARM_X);
					pose.rArmY = Mth.lerp(k, 0.08f, -POCKET_ARM_Y);
					pose.rArmZ = Mth.lerp(k, 0.14f, POCKET_ARM_Z);
				}
			}
			case GojoSkillManager.SKILL_HOLLOW_PURPLE -> {
				pose.shoulderDrop = 0.0f;
				if (phase == 0) {
					// Invocation Blue à gauche
					float k = smoothStep(Math.min(1.0f, age / 5.0f));
					pose.bodyY = 0.16f * k;
					pose.lArmX = Mth.lerp(k, POCKET_ARM_X, -1.45f);
					pose.lArmY = Mth.lerp(k, POCKET_ARM_Y, -0.52f);
					pose.lArmZ = Mth.lerp(k, -POCKET_ARM_Z, -0.92f);
					pose.rArmX = POCKET_ARM_X;
					pose.rArmY = -POCKET_ARM_Y;
					pose.rArmZ = POCKET_ARM_Z;
					pose.headY = 0.28f * k;
				} else if (phase == 1) {
					// Invocation Red à droite -> les deux bras ouverts en croix
					float k = smoothStep(Math.min(1.0f, (age - 6.0f) / 5.0f));
					pose.bodyY = Mth.lerp(k, 0.16f, 0.0f);
					pose.lArmX = -1.45f + vib * 0.5f;
					pose.lArmY = -0.52f;
					pose.lArmZ = -0.92f;
					pose.rArmX = Mth.lerp(k, POCKET_ARM_X, -1.45f) - vib * 0.5f;
					pose.rArmY = Mth.lerp(k, -POCKET_ARM_Y, 0.52f);
					pose.rArmZ = Mth.lerp(k, POCKET_ARM_Z, 0.92f);
					pose.headY = Mth.lerp(k, 0.28f, 0.0f);
				} else if (phase == 2) {
					// Rapprochement des sphères devant le torse
					float k = smoothStep((age - 12.0f) / 8.0f);
					pose.bodyX = -0.06f * k;
					pose.lArmX = -1.46f + pitchRad * 0.35f;
					pose.rArmX = -1.46f + pitchRad * 0.35f;
					pose.lArmY = Mth.lerp(k, -0.52f, 0.16f);
					pose.rArmY = Mth.lerp(k, 0.52f, -0.16f);
					pose.lArmZ = Mth.lerp(k, -0.92f, -0.14f);
					pose.rArmZ = Mth.lerp(k, 0.92f, 0.14f);
				} else if (phase == 3 || phase == 4) {
					// Fusion & pause de 1s avec Hollow Purple maintenu devant les deux mains
					float holdTremor = phase == 4 ? vib * 0.75f : vib;
					pose.bodyX = -0.08f;
					pose.rArmX = -1.54f + pitchRad * 0.65f + holdTremor;
					pose.lArmX = -1.54f + pitchRad * 0.65f - holdTremor;
					pose.rArmY = -0.22f;
					pose.lArmY = 0.22f;
					pose.rArmZ = 0.12f;
					pose.lArmZ = -0.12f;
					pose.extraRightZ = -0.52f;
					pose.extraLeftZ = -0.52f;
					pose.dip = 0.35f;
				} else if (phase == 5) {
					// Tir brutal après la pause de 1s
					float k = smoothStep((age - 46.0f) / 5.0f);
					pose.bodyX = Mth.lerp(k, -0.08f, 0.16f);
					pose.rArmX = -1.62f + pitchRad;
					pose.lArmX = -1.62f + pitchRad;
					pose.rArmY = -0.06f;
					pose.lArmY = 0.06f;
					pose.extraRightZ = -0.86f;
					pose.extraLeftZ = -0.86f;
				} else {
					// Contrecoup (2,0s) : corps relâché vers l'avant, essoufflement
					float k = smoothStep(Math.min(1.0f, (age - 52.0f) / 8.0f));
					float breathHeavy = Mth.sin(age * 0.35f) * 0.04f;
					pose.bodyX = Mth.lerp(k, 0.16f, 0.26f) + breathHeavy;
					pose.headX = 0.32f + breathHeavy;
					pose.rArmX = -0.22f + breathHeavy;
					pose.lArmX = -0.22f - breathHeavy;
					pose.rArmY = 0.06f;
					pose.lArmY = -0.06f;
					pose.rArmZ = 0.10f;
					pose.lArmZ = -0.10f;
					pose.dip = 1.65f;
					pose.rLegX = -0.30f;
					pose.lLegX = 0.28f;
				}
			}
			case GojoSkillManager.SKILL_UNLIMITED_VOID -> {
				pose.shoulderDrop = 0.0f;
				float tremor = Mth.sin(age * 0.75f) * 0.025f;
				if (phase <= 1) {
					// Mudra Taishakuten (main droite devant le visage, main gauche calme)
					pose.rArmX = -1.62f + tremor;
					pose.rArmY = 0.36f;
					pose.rArmZ = -0.18f;
					pose.lArmX = 0.14f;
					pose.lArmY = 0.05f;
					pose.lArmZ = -0.08f;
					pose.headX = -0.08f;
				} else if (phase == 2) {
					// Transition warp spatiale : flottement droit
					pose.bodyX = -0.06f;
					pose.rArmX = -0.45f;
					pose.lArmX = -0.45f;
					pose.rArmZ = 0.28f;
					pose.lArmZ = -0.28f;
				}
			}
			default -> {
				// no-op
			}
		}

		// Prévenir les jambes de bouger pendant Flash
		if (skillId == GojoSkillManager.SKILL_INFINITY_FLASH && p > 0.0f) {
			pose.shoulderDrop = 0.0f;
		}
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
