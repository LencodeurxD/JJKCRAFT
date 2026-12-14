package com.jjkcraft.client;

import net.minecraft.client.model.player.PlayerModel;

/**
 * Pose de référence de la frappe du pied (Phase 1) puis du retour naturel (Phase 5).
 * Placé dans src/client/java pour Fabric Split Sources (MC 26.3).
 */
public final class SpiderCutPlayerAnimator {
	public static void applyPose(PlayerModel model, float tickProgress) {
		if (tickProgress <= 0.0F || tickProgress >= 32.0F) return;

		if (tickProgress < 1.2F) {
			float u = tickProgress / 1.2F;
			model.body.zRot = 0.07F * u;
			model.leftLeg.xRot = 0.14F * u;
		} else if (tickProgress < 4.4F) {
			float u = (tickProgress - 1.2F) / 3.2F;
			model.rightLeg.xRot = -1.15F * u;
			model.body.xRot = -0.16F * u;
			model.body.zRot = 0.07F + 0.05F * u;
		} else if (tickProgress < 6.0F) {
			float u = (tickProgress - 4.4F) / 1.6F;
			model.rightLeg.xRot = -1.15F + 1.33F * (u * u);
			model.body.xRot = -0.16F + 0.34F * u;
		} else if (tickProgress >= 25.0F) {
			float u = 1.0F - (tickProgress - 25.0F) / 7.0F;
			model.rightLeg.xRot = 0.18F * u;
			model.body.xRot = 0.08F * u;
		}
	}
}
