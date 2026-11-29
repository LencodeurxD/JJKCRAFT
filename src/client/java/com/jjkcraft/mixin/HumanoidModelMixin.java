package com.jjkcraft.mixin;

import com.jjkcraft.client.render.AvatarRenderStateDuck;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animation custom 3ème personne pour le Sort 1 :
 * - Orbe Bleue (clic droit maintenu) : bras ramenés vers l'avant en coupe d'attraction, légère vibration d'énergie.
 * - Orbe Rouge (clic gauche maintenu) : bras projetés vers l'avant en poussée répulsive.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends HumanoidRenderState> {
	@Shadow @Final public ModelPart rightArm;
	@Shadow @Final public ModelPart leftArm;
	@Shadow @Final public ModelPart body;

	@Inject(method = "setupAnim", at = @At("TAIL"))
	private void jjkcraft$applyTwoHandedOrbPose(T state, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState avatarState) || !(avatarState instanceof AvatarRenderStateDuck duck)) {
			return;
		}
		float blend = duck.jjkcraft$getChannelBlend();
		if (blend <= 0.02f) {
			return;
		}
		boolean redMode = duck.jjkcraft$isChannelRed();
		float age = duck.jjkcraft$getChannelAgeTicks();
		float pitchRad = avatarState.xRot * ((float) Math.PI / 180.0f) * 0.65f;
		float tremor = Mth.sin(age * (redMode ? 0.85f : 0.45f)) * (redMode ? 0.045f : 0.022f);

		float targetX = (redMode ? -1.48f : -1.28f) + pitchRad + tremor;
		float targetY = redMode ? 0.20f : 0.38f;
		float targetZ = redMode ? -0.06f : 0.14f;

		this.rightArm.xRot = Mth.lerp(blend, this.rightArm.xRot, targetX);
		this.leftArm.xRot = Mth.lerp(blend, this.leftArm.xRot, targetX - tremor * 0.5f);
		this.rightArm.yRot = Mth.lerp(blend, this.rightArm.yRot, -targetY);
		this.leftArm.yRot = Mth.lerp(blend, this.leftArm.yRot, targetY);
		this.rightArm.zRot = Mth.lerp(blend, this.rightArm.zRot, targetZ);
		this.leftArm.zRot = Mth.lerp(blend, this.leftArm.zRot, -targetZ);
		this.body.xRot = Mth.lerp(blend, this.body.xRot, redMode ? 0.10f : -0.06f);
	}
}
