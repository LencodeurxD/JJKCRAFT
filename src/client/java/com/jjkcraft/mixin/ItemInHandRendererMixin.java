package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.render.HandOrbRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animation custom 1ère personne :
 * - Sort 7 Gojo : signe de main (AUCUNE orbe bleue)
 * - Sukuna Lacération : posture armée (clic gauche maintenu), double balayage croisé en X (clic droit), balayage directionnel
 * - Sort 1 Gojo : orbes Bleue / Rouge à deux mains
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ItemInHandRendererMixin {
	private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

	@Invoker("renderPlayerArm")
	protected abstract void jjkcraft$invokeRenderPlayerArm(
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		int packedLight,
		float inverseArmHeight,
		float attackValue,
		HumanoidArm arm,
		PlayerRenderState playerState
	);

	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$renderFirstPersonOrbHands(
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState handState,
		CallbackInfo ci
	) {
		if (DomainClientState.isLocalHandSignVisible()) {
			float blend = DomainClientState.getLocalSignBlend();
			float ageTicks = DomainClientState.getLocalSignTicks() + partialTick;
			float tremor = Mth.sin(ageTicks * 0.82f) * 0.008f * blend;
			float enterY = (1.0f - blend) * -0.45f;

			poseStack.pushPose();
			poseStack.translate(-0.28f * blend + tremor, 0.22f * blend + enterY, -0.09f * blend);
			this.jjkcraft$invokeRenderPlayerArm(
				poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
			);
			poseStack.popPose();
			ci.cancel();
			return;
		}

		if (ClientSukunaAnimState.isLocalFirstPersonVisible()) {
			renderSukunaFirstPersonHands(partialTick, poseStack, submitNodeCollector, playerState);
			ci.cancel();
			return;
		}

		if (!ClientSpellChannelState.isLocalVisible()) {
			return;
		}

		float blend = ClientSpellChannelState.getLocalBlend();
		boolean redMode = ClientSpellChannelState.isLocalRedMode();
		float ageTicks = ClientSpellChannelState.getLocalTicks() + partialTick;

		float tremor = Mth.sin(ageTicks * (redMode ? 0.90f : 0.48f)) * (redMode ? 0.010f : 0.005f) * blend;
		float bob = Mth.cos(ageTicks * 0.25f) * 0.008f * blend;
		float forwardPush = (redMode ? -0.05f : 0.0f) * blend;
		float enterY = (1.0f - blend) * -0.45f;

		poseStack.pushPose();
		poseStack.translate(0.24f * blend + tremor, 0.17f * blend + enterY + bob, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.LEFT, playerState
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(-0.24f * blend - tremor, 0.17f * blend + enterY - bob * 0.6f, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
		);
		poseStack.popPose();

		poseStack.pushPose();
		poseStack.translate(0.0f, -0.10f + enterY * 0.5f + bob * 0.4f, -0.84f + forwardPush);
		HandOrbRenderer.submitHandOrb(
			poseStack,
			submitNodeCollector,
			redMode,
			ageTicks,
			blend,
			0.44f
		);
		poseStack.popPose();

		ci.cancel();
	}

	// Position de l'épaule en espace caméra (sous l'écran) : les bras pivotent autour de ce point,
	// comme un vrai bras, au lieu de tourner autour du centre de l'écran.
	private static final float SHOULDER_X = 0.45f;
	private static final float SHOULDER_Y = -0.95f;
	private static final float SHOULDER_Z = -0.15f;

	/**
	 * Dessine un bras en le faisant pivoter autour de l'épaule.
	 * yaw > 0 : la main va vers la gauche de l'écran / pitch > 0 : la main monte / roll : petite inclinaison.
	 */
	private void jjkcraft$renderArmSwing(
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState,
		HumanoidArm arm,
		float yaw,
		float pitch,
		float roll
	) {
		float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
		poseStack.pushPose();
		poseStack.translate(side * SHOULDER_X, SHOULDER_Y, SHOULDER_Z);
		poseStack.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch).rotateZ(roll));
		poseStack.translate(-side * SHOULDER_X, -SHOULDER_Y, -SHOULDER_Z);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, arm, playerState
		);
		poseStack.popPose();
	}

	/**
	 * Un coup de bras complet : repos -> armé (début) -> frappe (fin) -> repos.
	 * Renvoie {yaw, pitch, roll}.
	 */
	private float[] jjkcraft$strikePose(float u, float[] start, float[] end) {
		float[] out = new float[3];
		if (u <= 0.0f || u >= 1.0f) {
			return out; // repos (aucune rotation)
		}
		for (int i = 0; i < 3; i++) {
			if (u < 0.28f) {
				float k = u / 0.28f;
				k = k * k * (3.0f - 2.0f * k);
				out[i] = Mth.lerp(k, 0.0f, start[i]);
			} else if (u < 0.72f) {
				float k = (u - 0.28f) / 0.44f;
				k = 1.0f - (1.0f - k) * (1.0f - k) * (1.0f - k);
				out[i] = Mth.lerp(k, start[i], end[i]);
			} else {
				float k = (u - 0.72f) / 0.28f;
				k = k * k * (3.0f - 2.0f * k);
				out[i] = Mth.lerp(k, end[i], 0.0f);
			}
		}
		return out;
	}

	private void renderSukunaFirstPersonHands(
		float partialTick,
		PoseStack poseStack,
		SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerState
	) {
		int slashMode = ClientSukunaAnimState.getLocalSlashMode();

		if (slashMode == 0) {
			// Coupure en X : le bras droit trace \ (haut-droite -> bas-gauche), puis le bras gauche trace / (haut-gauche -> bas-droite)
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float uRight = Mth.clamp(p / 0.64f, 0.0f, 1.0f);
			float uLeft = Mth.clamp((p - 0.20f) / 0.64f, 0.0f, 1.0f);

			float[] right = jjkcraft$strikePose(uRight,
				new float[] { -0.35f, 0.70f, -0.15f },
				new float[] { 1.05f, -0.10f, 0.35f });
			float[] left = jjkcraft$strikePose(uLeft,
				new float[] { 0.35f, 0.70f, 0.15f },
				new float[] { -1.05f, -0.10f, -0.35f });

			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, right[0], right[1], right[2]);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT, left[0], left[1], left[2]);
			return;
		}

		if (slashMode == 1) {
			// Coupure dans le sens du mouvement de souris. La direction est lue comme un vecteur (dx, dy) :
			// la main balaie dans ce sens, sans jamais se retourner.
			float p = ClientSukunaAnimState.getLocalSlashProgress(partialTick);
			float roll = ClientSukunaAnimState.getLocalActiveRoll();
			float dx = Mth.cos(roll);
			float dyUp = -Mth.sin(roll);

			// Inclinaison de la lame : angle de la ligne ramené entre -90° et +90° (jamais à l'envers)
			float lineAngle = dx >= 0.0f ? (float) Math.atan2(dyUp, dx) : (float) Math.atan2(-dyUp, -dx);
			float tilt = -lineAngle * 0.35f;

			float[] right = jjkcraft$strikePose(p,
				new float[] { 0.25f + dx * 0.80f, 0.25f - dyUp * 0.50f, tilt },
				new float[] { 0.25f - dx * 0.80f, 0.25f + dyUp * 0.50f, tilt });

			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT, right[0], right[1], right[2]);
			jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT, -0.15f, 0.15f, 0.0f);
			return;
		}

		// Posture « prêt à trancher » (clic gauche maintenu, curseur libre) : main droite levée, main gauche en retrait
		float blend = ClientSukunaAnimState.getLocalHoldBlend();
		float holdTicks = ClientSukunaAnimState.getLocalHoldTicks() + partialTick;
		float tremor = Mth.sin(holdTicks * 0.85f) * 0.015f * blend;

		jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.RIGHT,
			0.10f * blend, 0.45f * blend + tremor, 0.0f);
		jjkcraft$renderArmSwing(poseStack, submitNodeCollector, playerState, HumanoidArm.LEFT,
			-0.20f * blend, 0.20f * blend, 0.0f);
	}
}
