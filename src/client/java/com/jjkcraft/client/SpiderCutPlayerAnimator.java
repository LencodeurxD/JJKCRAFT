package com.jjkcraft.client;

import net.minecraft.client.model.player.PlayerModel;

/**
 * Pose anime 24 ticks de Sukuna pour Spider Cut :
 * 0..4 stomp nerveux, 4..12 charge des griffes, 12..18 éruption guillotine, 18..24 retour.
 */
public final class SpiderCutPlayerAnimator {
	private SpiderCutPlayerAnimator() {}

	public static void applyPose(PlayerModel model, float tickProgress) {
		if (tickProgress <= 0.0F || tickProgress >= 24.0F) return;

		if (tickProgress < 2.7F) {
			float u = tickProgress / 2.7F;
			float k = 1.0F - (1.0F - u) * (1.0F - u);
			model.rightLeg.xRot = -1.25F * k;
			model.body.xRot = -0.20F * k;
			model.body.zRot = 0.10F * k;
			model.rightArm.xRot = -0.75F * k;
			model.leftArm.xRot = -0.55F * k;
		} else if (tickProgress < 4.0F) {
			float u = (tickProgress - 2.7F) / 1.3F;
			float snap = u * u;
			model.rightLeg.xRot = -1.25F + 1.45F * snap;
			model.body.xRot = -0.20F + 0.44F * snap;
			model.rightArm.xRot = -0.75F + 0.95F * snap;
		} else if (tickProgress < 12.0F) {
			float u = (tickProgress - 4.0F) / 8.0F;
			model.rightLeg.xRot = 0.20F * (1.0F - u * 0.6F);
			model.body.xRot = 0.24F * (1.0F - u) - 0.14F * u;
			model.rightArm.xRot = -0.35F - 0.95F * u;
			model.leftArm.xRot = -0.30F - 0.85F * u;
		} else if (tickProgress < 18.0F) {
			float u = Math.min(1.0F, (tickProgress - 12.0F) / 2.5F);
			model.body.xRot = -0.14F;
			model.rightArm.xRot = -1.30F - 0.35F * u;
			model.rightArm.zRot = 0.35F + 0.55F * u;
			model.leftArm.xRot = -1.15F - 0.35F * u;
			model.leftArm.zRot = -0.35F - 0.55F * u;
		} else {
			float u = 1.0F - (tickProgress - 18.0F) / 6.0F;
			model.body.xRot = -0.14F * u;
			model.rightArm.xRot = -1.65F * u;
			model.rightArm.zRot = 0.90F * u;
			model.leftArm.xRot = -1.50F * u;
			model.leftArm.zRot = -0.90F * u;
		}
	}
}