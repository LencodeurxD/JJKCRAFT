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
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animation custom 1ère personne pour le Sort 1 :
 * remplace le rendu normal des mains lorsque le joueur maintient clic droit (Bleu)
 * ou clic gauche (Rouge), place les deux bras en garde devant la caméra et rend
 * la petite sphère énergétique directement entre ses mains.
 *
 * Adapté aux signatures de rendu de Minecraft 26.3.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ItemInHandRendererMixin {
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

		float tremor = Mth.sin(ageTicks * (redMode ? 0.90f : 0.48f)) * (redMode ? 0.016f : 0.008f);
		float bob = Mth.cos(ageTicks * 0.25f) * 0.010f;
		float forwardPush = (redMode ? -0.09f : 0.0f) * blend;

		// Bras gauche en vue première personne.
		poseStack.pushPose();
		poseStack.translate(-0.24f * blend + tremor * 0.4f, -0.22f + bob, -0.44f + forwardPush);
		poseStack.mulPose(new Matrix4f()
			.rotateY((float) Math.toRadians(redMode ? -18.0 : -34.0))
			.rotateX((float) Math.toRadians(redMode ? -14.0 : -8.0))
			.rotateZ((float) Math.toRadians(redMode ? 12.0 : 26.0))
		);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, 0, 0.0f, 0.0f, HumanoidArm.LEFT, playerState
		);
		poseStack.popPose();

		// Bras droit en vue première personne.
		poseStack.pushPose();
		poseStack.translate(0.24f * blend - tremor * 0.4f, -0.22f - bob * 0.6f, -0.44f + forwardPush);
		poseStack.mulPose(new Matrix4f()
			.rotateY((float) Math.toRadians(redMode ? 18.0 : 34.0))
			.rotateX((float) Math.toRadians(redMode ? -14.0 : -8.0))
			.rotateZ((float) Math.toRadians(redMode ? -12.0 : -26.0))
		);
		this.jjkcraft$invokeRenderPlayerArm(
			poseStack, submitNodeCollector, 0, 0.0f, 0.0f, HumanoidArm.RIGHT, playerState
		);
		poseStack.popPose();

		// Petite sphère Bleue ou Rouge maintenue entre les mains.
		poseStack.pushPose();
		poseStack.translate(0.0f, -0.10f + bob * 0.5f, -0.68f + forwardPush);
		HandOrbRenderer.submitHandOrb(
			poseStack,
			submitNodeCollector,
			redMode,
			ageTicks,
			blend,
			0.24f
		);
		poseStack.popPose();

		ci.cancel();
	}
}
