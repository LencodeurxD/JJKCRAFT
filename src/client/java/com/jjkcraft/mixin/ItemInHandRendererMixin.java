package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.render.HandOrbRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animation custom 1ère personne pour le Sort 1 :
 * Important : renderPlayerArm() applique en interne des translations (3.6f, 5.6f) après rotation.
 * Toute rotation sur poseStack AVANT renderPlayerArm envoie les bras hors de l'écran.
 * On utilise donc uniquement des translations pures pour rapprocher les deux bras devant le joueur,
 * avec l'orbe Bleue ou Rouge centrée directement entre les deux mains.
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

		// Bras gauche ramené vers le centre devant la caméra (translation pure)
		poseStack.pushPose();
		poseStack.translate(0.24f * blend + tremor, 0.17f * blend + enterY + bob, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.LEFT, playerState
		);
		poseStack.popPose();

		// Bras droit ramené vers le centre devant la caméra (translation pure)
		poseStack.pushPose();
		poseStack.translate(-0.24f * blend - tremor, 0.17f * blend + enterY - bob * 0.6f, -0.06f * blend + forwardPush);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, FULL_BRIGHT_LIGHT, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
		);
		poseStack.popPose();

		// Orbe Bleue ou Rouge centrée exactement entre les deux mains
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
}
