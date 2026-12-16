package com.jjkcraft.mixin;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.render.AvatarRenderStateDuck;
import com.jjkcraft.client.render.BlackKnifeIntroFx;
import com.jjkcraft.client.render.BlackKnifeRender;
import com.jjkcraft.client.render.BlackKnifeRenderLayer;
import com.jjkcraft.client.render.ClientMobRigCache;
import com.jjkcraft.client.render.GojoIntroBubbleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererCaptureMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
	@Shadow public abstract M getModel();
	@Shadow public abstract Identifier getTextureLocation(S state);

	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
		at = @At("TAIL")
	)
	private void jjkcraft$markOutsideVoidDomain(
		T entity,
		S state,
		float partialTick,
		CallbackInfo ci
	) {
		Minecraft mc = Minecraft.getInstance();
		boolean hide = DomainClientState.isViewerInsideVoidDomain()
			&& entity != mc.player
			&& !DomainClientState.isInsideVoidDomainBounds(entity.getX(), entity.getY(), entity.getZ());
		state.setData(DomainClientState.OUTSIDE_VOID_DOMAIN_KEY, hide ? Boolean.TRUE : Boolean.FALSE);

		boolean blackKnife = entity instanceof Player
			&& !entity.isInvisible()
			&& ClientCharacterState.isBlackKnife(entity.getId(), entity == mc.player);
		state.setData(BlackKnifeRender.ACTIVE_KEY, blackKnife ? Boolean.TRUE : Boolean.FALSE);
		state.setData(BlackKnifeRender.ENTITY_ID_KEY, entity.getId());
		state.setData(BlackKnifeRender.BODY_YAW_KEY, Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot));

		boolean vortexHidden = EagleClientState.isEntityVortexHidden(entity.getId());
		state.setData(EagleClientState.EAGLE_VORTEX_HIDE_KEY, vortexHidden ? Boolean.TRUE : Boolean.FALSE);
	}

	/**
	 * Empeche completement le rendu du modele vanilla (skin de base, bras, col, veste)
	 * lorsque Black Knife est actif : seule BlackKnifeRenderLayer est dessinee.
	 */
	@Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true, require = 0)
	private void jjkcraft$hideVanillaModelForBlackKnife(
		S state,
		boolean isBodyVisible,
		boolean isTranslucent,
		boolean appearsGlowing,
		CallbackInfoReturnable<RenderType> cir
	) {
		if (Boolean.TRUE.equals(state.getData(BlackKnifeRender.ACTIVE_KEY))) {
			cir.setReturnValue(null);
		}
	}

	@Inject(method = "submit", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$captureMobRig(
		S state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState,
		CallbackInfo ci
	) {
		if (Boolean.TRUE.equals(state.getData(DomainClientState.OUTSIDE_VOID_DOMAIN_KEY))
				|| Boolean.TRUE.equals(state.getData(EagleClientState.EAGLE_VORTEX_HIDE_KEY))) {
			ci.cancel();
			return;
		}
		if (Boolean.TRUE.equals(state.getData(BlackKnifeRender.ACTIVE_KEY))) {
			Identifier knifeSkin = this.getTextureLocation(state);
			if (knifeSkin != null) {
				state.setData(BlackKnifeRender.SKIN_KEY, knifeSkin);
			}
		}
		if (state instanceof AvatarRenderStateDuck duck && duck.jjkcraft$isSukuna()) {
			Identifier playerSkin = this.getTextureLocation(state);
			if (playerSkin != null) {
				duck.jjkcraft$setSukunaSkinTexture(playerSkin);
			}
		}
		if (state.entityType == null) {
			return;
		}
		M model = this.getModel();
		Identifier texture = this.getTextureLocation(state);
		if (model != null && texture != null) {
			ClientMobRigCache.record(state.entityType, texture, model);
		}
	}

	@Inject(method = "submit", at = @At("TAIL"))
	private void jjkcraft$renderGojoIntroBubble(
		S state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState cameraState,
		CallbackInfo ci
	) {
		if (Boolean.TRUE.equals(state.getData(BlackKnifeRender.ACTIVE_KEY))) {
			BlackKnifeRenderLayer.submitEchoes(poseStack, collector, state);
			BlackKnifeIntroFx.submit(poseStack, collector, state, cameraState != null ? cameraState.orientation : null);
		}
		if (state instanceof AvatarRenderStateDuck duck) {
			float elapsed = duck.jjkcraft$getGojoIntroElapsed();
			if (elapsed >= 0.0f && cameraState != null && cameraState.orientation != null) {
				GojoIntroBubbleRenderer.submit(poseStack, collector, cameraState, elapsed);
			}
		}
	}
}
