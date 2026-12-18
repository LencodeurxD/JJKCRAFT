package com.jjkcraft.mixin;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.client.combat.ClientActionState;
import com.jjkcraft.client.combat.ClientBlackKnifeState;
import com.jjkcraft.client.combat.ClientGojoActionState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.combat.GojoIntroState;
import com.jjkcraft.client.render.AvatarRenderStateDuck;
import com.jjkcraft.client.render.BlackKnifeAnimationHelper;
import com.jjkcraft.client.render.HeldItemHider;
import com.jjkcraft.spell.GojoSkillManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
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

		// Entree de Gojo (joueur local ET autres joueurs en multijoueur) :
		// seul l'AVATAR est dessine plus haut (le vrai joueur n'est pas teleporte)
		float introElapsed = !entity.isInvisible()
			? GojoIntroState.getEntityElapsed(entity.getId(), entity.tickCount + partialTick)
			: -1.0f;
		duck.jjkcraft$setGojoIntroElapsed(introElapsed);
		float introLift = GojoIntroState.getLift(entity.getId(), entity.tickCount + partialTick);
		if (introLift > 0.0f) {
			state.y += introLift;
		}

		// Mode infini : on ne voit rien dans les mains du joueur
		if (isLocal && BattleCameraController.isActive(mc)) {
			HeldItemHider.clearHeldItems(state);
		}
		float bodyYawDeg = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		float ageTicks = entity.tickCount + partialTick;
		float moveSpeed = (float) Math.hypot(entity.getDeltaMovement().x, entity.getDeltaMovement().z);
		boolean activeBlackKnife = !entity.isInvisible()
			&& !entity.isPassenger()
			&& !entity.isSwimming()
			&& !entity.isFallFlying()
			&& !entity.isSleeping()
			&& ClientCharacterState.isBlackKnife(entity.getId(), isLocal);
		float blackKnifeIntroElapsed = !entity.isInvisible()
			? BlackKnifeIntroState.getEntityElapsed(entity.getId(), ageTicks)
			: -1.0f;
		float blackKnifeIntroLift = activeBlackKnife
			? BlackKnifeIntroState.getLift(entity.getId(), ageTicks)
			: 0.0f;
		float blackKnifeLift = activeBlackKnife
			? (BlackKnifeAnimationHelper.computeHoverLift(ageTicks) + blackKnifeIntroLift)
			: 0.0f;
		if (blackKnifeLift > 0.0f) {
			state.y += blackKnifeLift;
		}
		float blackKnifeM1 = -1.0f;
		int blackKnifeM1Combo = 0;
		float blackKnifeStar = -1.0f;
		if (activeBlackKnife) {
			if (isLocal) {
				blackKnifeM1 = ClientBlackKnifeState.getLocalM1Progress(partialTick);
				blackKnifeM1Combo = ClientBlackKnifeState.getLocalM1ComboIndex();
				blackKnifeStar = ClientBlackKnifeState.getLocalStarProgress(partialTick);
			} else {
				blackKnifeM1 = ClientBlackKnifeState.getRemoteM1Progress(entity.getId(), partialTick);
				blackKnifeM1Combo = ClientBlackKnifeState.getRemoteM1ComboIndex(entity.getId());
				blackKnifeStar = ClientBlackKnifeState.getRemoteStarProgress(entity.getId(), partialTick);
			}
		}
		duck.jjkcraft$setBlackKnifeState(activeBlackKnife, entity.getId(), ageTicks, moveSpeed, blackKnifeLift);
		duck.jjkcraft$setBlackKnifeCombatState(blackKnifeM1, blackKnifeM1Combo, blackKnifeIntroElapsed, blackKnifeStar);

		boolean active74 = !entity.isInvisible() && ClientCharacterState.isCharacter74(entity.getId(), isLocal);
		duck.jjkcraft$setCharacter74State(active74, entity.getId(), bodyYawDeg, ageTicks, moveSpeed);

		boolean activeGojo = !entity.isInvisible() && !entity.isPassenger() && !entity.isSwimming() && !entity.isFallFlying()
			&& ClientCharacterState.isGojo(entity.getId(), isLocal);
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

		ClientGojoActionState.GojoAnimState gojoSkill = activeGojo ? ClientGojoActionState.get(entity.getId()) : null;
		if (gojoSkill != null) {
			Vec3 entPos = entity.getPosition(partialTick);
			float yawRad = bodyYawDeg * Mth.DEG_TO_RAD;
			float cosY = Mth.cos(yawRad);
			float sinY = Mth.sin(yawRad);

			boolean hasTarget = false;
			float tRelX = 0.0f, tRelY = 0.0f, tRelZ = 0.0f;
			if (gojoSkill.targetEntityId >= 0 && entity.level() != null) {
				Entity target = entity.level().getEntity(gojoSkill.targetEntityId);
				if (target != null && target.isAlive()) {
					Vec3 tCenter = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.55, 0.0);
					Vec3 casterNeck = entPos.add(0.0, 1.501, 0.0);
					double dx = tCenter.x - casterNeck.x;
					double dy = tCenter.y - casterNeck.y;
					double dz = tCenter.z - casterNeck.z;
					tRelX = (float) (dx * cosY + dz * sinY);
					tRelY = (float) (-dy);
					tRelZ = (float) (dx * sinY - dz * cosY);
					hasTarget = true;
				}
			}

			double odx = gojoSkill.origin.x - entPos.x;
			double ody = gojoSkill.origin.y - entPos.y;
			double odz = gojoSkill.origin.z - entPos.z;
			float oRelX = (float) (odx * cosY + odz * sinY);
			float oRelY = (float) (-ody);
			float oRelZ = (float) (odx * sinY - odz * cosY);

			duck.jjkcraft$setGojoSkillState(
				gojoSkill.skillId,
				gojoSkill.phase,
				gojoSkill.smoothAge(partialTick),
				gojoSkill.totalTicks,
				hasTarget,
				tRelX, tRelY, tRelZ,
				oRelX, oRelY, oRelZ
			);

			// Supprime l'animation de marche/course pendant Infinity: Flash
			if (gojoSkill.skillId == GojoSkillManager.SKILL_INFINITY_FLASH) {
				state.walkAnimationSpeed = 0.0f;
			}
		} else {
			duck.jjkcraft$setGojoSkillState(0, 0, 0.0f, 0, false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
		}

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

		boolean activeSukuna = !entity.isInvisible() && !entity.isPassenger() && !entity.isSwimming() && !entity.isFallFlying()
			&& ClientCharacterState.isSukuna(entity.getId(), isLocal);
		float sukunaM1 = -1.0f;
		int sukunaM1Combo = 0;
		if (activeSukuna && isLocal) {
			sukunaM1 = ClientSukunaAnimState.getLocalM1Progress(partialTick);
			sukunaM1Combo = ClientSukunaAnimState.getLocalM1ComboIndex();
		} else if (activeSukuna) {
			sukunaM1 = ClientSukunaAnimState.getRemoteM1Progress(entity.getId(), partialTick);
			sukunaM1Combo = ClientSukunaAnimState.getRemoteM1ComboIndex(entity.getId());
		}
		duck.jjkcraft$setSukunaAnimState(activeSukuna, entity.getId(), entity.isSprinting(), entity.onGround(), ageTicks, moveSpeed, sukunaM1, sukunaM1Combo);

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
