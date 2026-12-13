package com.jjkcraft.mixin;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.ClientActionState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.render.AvatarRenderStateDuck;
import com.jjkcraft.client.render.HeldItemHider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class PlayerRendererMixin<AvatarlikeEntity extends Avatar & ClientAvatarEntity> {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void jjkcraft$extractChannelState(
		AvatarlikeEntity entity,
		AvatarRenderState state,
		float partialTick,
		CallbackInfo ci
	) {
		if (!(state instanceof AvatarRenderStateDuck duck)) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		boolean isLocal = mc.player != null && entity.getId() == mc.player.getId();

		// Mode infini : on ne voit rien dans les mains du joueur
		if (isLocal && BattleCameraController.isActive(mc)) {
			HeldItemHider.clearHeldItems(state);
		}
		boolean active74 = !entity.isInvisible() && ClientCharacterState.isCharacter74(entity.getId(), isLocal);
		float bodyYawDeg = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		float ageTicks = entity.tickCount + partialTick;
		float moveSpeed = (float) Math.hypot(entity.getDeltaMovement().x, entity.getDeltaMovement().z);
		duck.jjkcraft$setCharacter74State(active74, entity.getId(), bodyYawDeg, ageTicks, moveSpeed);
		boolean activeGojo = !entity.isInvisible() && !entity.isPassenger() && !entity.isSwimming() && !entity.isFallFlying() && ClientCharacterState.isGojo(entity.getId(), isLocal);
		float gojoM1 = -1.0f;
		int gojoM1Combo = 0;
		if (activeGojo) {
			if (isLocal) {
				gojoM1 = ClientActionState.getLocalM1Progress(partialTick);
				gojoM1Combo = ClientActionState.getLocalM1ComboIndex();
			} else {
				gojoM1 = ClientActionState.getRemoteM1Progress(entity.getId(), partialTick);
				gojoM1Combo = ClientActionState.getRemoteM1ComboIndex(entity.getId());
			}
		}
		duck.jjkcraft$setGojoState(activeGojo, entity.getId(), entity.isSprinting(), entity.onGround(), ageTicks, moveSpeed, gojoM1, gojoM1Combo);

		boolean activeEagle = !entity.isInvisible() && ClientCharacterState.isEagle(entity.getId(), isLocal);
		int eagleActionMode = activeEagle ? EagleClientState.getEntityActionMode(entity.getId(), isLocal) : 0;
		boolean eagleFlying = activeEagle && EagleClientState.isEntityFlying(entity.getId(), isLocal);
		float eagleForward = 0.0f;
		float eagleStrafe = 0.0f;
		if (eagleFlying) {
			double vx = entity.getDeltaMovement().x;
			double vz = entity.getDeltaMovement().z;
			float yawRad = (float) Math.toRadians(bodyYawDeg);
			double fwd = vx * (-Mth.sin(yawRad)) + vz * Mth.cos(yawRad);
			double str = vx * (-Mth.cos(yawRad)) + vz * (-Mth.sin(yawRad));
			eagleForward = Mth.clamp((float) (fwd / 0.45), -1.0f, 1.0f);
			eagleStrafe = Mth.clamp((float) (str / 0.45), -1.0f, 1.0f);
		}
		duck.jjkcraft$setEagleState(activeEagle, eagleFlying, entity.getId(), ageTicks, moveSpeed, eagleForward, eagleStrafe, eagleActionMode);

		if (isLocal) {
			duck.jjkcraft$setChannelState(
				ClientSpellChannelState.getLocalBlend(),
				ClientSpellChannelState.isLocalRedMode(),
				ClientSpellChannelState.getLocalTicks() + partialTick
			);
			duck.jjkcraft$setDomainSignState(
				DomainClientState.getLocalSignBlend(),
				DomainClientState.getLocalSignTicks() + partialTick
			);
			duck.jjkcraft$setSukunaState(
				ClientSukunaAnimState.getLocalSlashMode(),
				ClientSukunaAnimState.getLocalSlashProgress(partialTick),
				ClientSukunaAnimState.getLocalActiveRoll(),
				ClientSukunaAnimState.getLocalHoldBlend(),
				ClientSukunaAnimState.getLocalHoldTicks() + partialTick
			);
			return;
		}

		ClientSpellChannelState.EntityChannelVisual remote = ClientSpellChannelState.getEntityVisual(entity.getId());
		if (remote != null) {
			duck.jjkcraft$setChannelState(remote.blend, remote.redMode, remote.ticks + partialTick);
		} else {
			duck.jjkcraft$setChannelState(0.0f, false, 0.0f);
		}

		DomainClientState.RemoteSign remoteSign = DomainClientState.getRemoteSign(entity.getId());
		if (remoteSign != null) {
			duck.jjkcraft$setDomainSignState(remoteSign.blend, remoteSign.ticks + partialTick);
		} else {
			duck.jjkcraft$setDomainSignState(0.0f, 0.0f);
		}

		ClientSukunaAnimState.RemoteSukunaAnim sukuna = ClientSukunaAnimState.getRemote(entity.getId());
		if (sukuna != null) {
			duck.jjkcraft$setSukunaState(
				sukuna.slashMode,
				sukuna.getSlashProgress(partialTick),
				sukuna.getActiveRoll(),
				sukuna.holdBlend,
				sukuna.holdTicks + partialTick
			);
		} else {
			duck.jjkcraft$setSukunaState(-1, 0.0f, 0.0f, 0.0f, 0.0f);
		}
	}
}
