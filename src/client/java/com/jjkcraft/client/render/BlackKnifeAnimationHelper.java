package com.jjkcraft.client.render;

import com.jjkcraft.parameter.BlackKnifeParameters;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;

/**
 * Animation procedurale du personnage Black Knife (Roaring Knight - Deltarune) :
 * - Meme pose flottante pour Idle, Walk et Run (sans balancement de marche vanilla).
 * - Flottement cosmetique de haut en bas : entre FLOAT_MIN_HEIGHT_BLOCKS (0.50 bloc)
 *   et +FLOAT_BOB_RANGE_BLOCKS (+0.30 bloc -> 0.80 bloc).
 * - Pose exportee depuis le Studio 3D Black Knife.
 */
public final class BlackKnifeAnimationHelper {
	private BlackKnifeAnimationHelper() {}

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

	/** Applique la pose Roaring Knight (identique en Idle, Walk et Run). */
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
		float age = duck.jjkcraft$getBlackKnifeAgeTicks();
		float phase = computeHoverPhase(age);
		float bobWave = Mth.sin(phase);
		float bobCos = Mth.cos(phase);
		float bobLag = Mth.sin(phase - 0.55f);

		// Torse
		body.x = 0.000f;
		body.y = 0.000f;
		body.z = 0.000f;
		body.xRot = 0.030f + 0.015f * bobCos;
		body.yRot = 0.000f;
		body.zRot = 0.040f;

		// Tete
		head.x = 0.000f;
		head.y = 0.000f;
		head.z = 0.000f;
		head.xRot = -0.020f + Mth.clamp(head.xRot, -0.45f, 0.45f) * 0.35f;
		head.yRot = 0.000f + Mth.clamp(head.yRot, -0.55f, 0.55f) * 0.55f;
		head.zRot = 0.000f + 0.012f * bobWave;

		// Bras droit
		rightArm.x = -5.000f;
		rightArm.y = 2.000f;
		rightArm.z = 0.000f;
		rightArm.xRot = -0.550f + 0.03f * bobLag;
		rightArm.yRot = 0.000f;
		rightArm.zRot = 0.020f + 0.02f * bobCos;

		// Bras gauche
		leftArm.x = 5.000f;
		leftArm.y = 2.000f;
		leftArm.z = 0.000f;
		leftArm.xRot = 0.010f + 0.025f * bobLag;
		leftArm.yRot = 0.000f;
		leftArm.zRot = -0.150f - 0.015f * bobCos;

		// Jambe droite
		rightLeg.x = -1.900f;
		rightLeg.y = 10.200f;
		rightLeg.z = -0.550f;
		rightLeg.xRot = 0.440f + 0.035f * bobLag;
		rightLeg.yRot = 0.000f;
		rightLeg.zRot = 0.010f;

		// Jambe gauche
		leftLeg.x = 1.900f;
		leftLeg.y = 12.000f;
		leftLeg.z = 0.000f;
		leftLeg.xRot = -0.030f + 0.02f * bobLag;
		leftLeg.yRot = 0.000f;
		leftLeg.zRot = -0.040f;
	}
}
