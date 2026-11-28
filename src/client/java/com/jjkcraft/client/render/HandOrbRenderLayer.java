package com.jjkcraft.client.render;

import com.jjkcraft.mixin.AvatarRenderStateDuck;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Couche de rendu 3ème personne : place la petite sphère bleue ou rouge
 * exactement entre les deux mains tendues du joueur.
 */
public class HandOrbRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public HandOrbRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		AvatarRenderState state,
		float yRot,
		float xRot
	) {
		if (!(state instanceof AvatarRenderStateDuck duck)) {
			return;
		}
		float blend = duck.jjkcraft$getChannelBlend();
		if (blend <= 0.02f) {
			return;
		}

		boolean redMode = duck.jjkcraft$isChannelRed();
		float ageTicks = duck.jjkcraft$getChannelAgeTicks();

		poseStack.pushPose();
		// Position centrée devant le torse / entre les mains tendues du modèle joueur
		float pitchRad = Mth.clamp(xRot, -60.0f, 60.0f) * ((float) Math.PI / 180.0f);
		poseStack.translate(0.0f, 0.34f + Mth.sin(pitchRad) * 0.25f, -0.64f);
		poseStack.mulPose(new Matrix4f().rotateX(pitchRad * 0.5f));
		HandOrbRenderer.submitHandOrb(
			poseStack,
			collector,
			redMode,
			ageTicks,
			blend,
			0.38f
		);
		poseStack.popPose();
	}
}
