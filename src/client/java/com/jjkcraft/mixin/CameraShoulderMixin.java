package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.client.combat.ClientGojoActionState;
import com.jjkcraft.client.combat.GojoIntroState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mode infini : caméra d'épaule + secousse maîtrisée lors des impacts Gojo.
 * Pendant l'introduction de Gojo, la caméra reste totalement immobile à cette position exacte.
 */
@Mixin(Camera.class)
public abstract class CameraShoulderMixin {
	@Shadow
	protected abstract void move(float forwards, float up, float left);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	/**
	 * Intro de Black Knife : on remet le joueur dans l'orientation verrouillee A CHAQUE IMAGE, juste avant que la camera ne la lise.
	 * Avant, le verrou n'etait applique qu'une fois par tick : un mouvement de souris faisait tourner la camera pendant quelques images
	 * puis la ramenait d'un coup au tick suivant (a-coups visibles pendant toute l'intro).
	 */
	@Inject(method = "alignWithEntity", at = @At("HEAD"))
	private void jjkcraft$holdBlackKnifeIntroRotation(float partialTick, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && BlackKnifeIntroState.isInputLocked()) {
			BlackKnifeIntroState.holdRotation(mc.player);
		}
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void jjkcraft$shoulderCamera(float partialTick, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if ((BattleCameraController.SHOULDER_OFFSET == 0.0f && BattleCameraController.CAMERA_HEIGHT_OFFSET == 0.0f)
			|| !BattleCameraController.isActive(mc)) {
			return;
		}
		LocalPlayer player = mc.player;
		float yRot = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
		float xRot = Mth.lerp(partialTick, player.xRotO, player.getXRot());
		boolean introPlaying = GojoIntroState.isPlaying();
		float shakeYaw = introPlaying ? 0.0f : ClientGojoActionState.getCameraShakeYaw(partialTick);
		float shakePitch = introPlaying ? 0.0f : ClientGojoActionState.getCameraShakePitch(partialTick);

		// Intro de Black Knife : orientation verrouillee + tremblement et flottement continus (lus a chaque image, partialTick compris)
		boolean knightIntro = BlackKnifeIntroState.isInputLocked();
		if (knightIntro) {
			yRot = BlackKnifeIntroState.getLockYaw();
			xRot = BlackKnifeIntroState.getLockPitch();
			shakeYaw = BlackKnifeIntroState.getCameraYawOffset(partialTick);
			shakePitch = BlackKnifeIntroState.getCameraPitchOffset(partialTick);
		}

		float baseYaw = yRot - BattleCameraController.CONVERGENCE_YAW_DEGREES + shakeYaw;
		float basePitch = Mth.clamp(xRot + BattleCameraController.CONVERGENCE_PITCH_DEGREES + shakePitch, -89.5f, 89.5f);
		this.move(0.0f, BattleCameraController.CAMERA_HEIGHT_OFFSET, -BattleCameraController.SHOULDER_OFFSET);
		if (knightIntro) {
			// recul / travelling avant / coup de camera (positif = plus loin derriere le joueur)
			float pull = BlackKnifeIntroState.getCameraPullback(partialTick);
			if (pull != 0.0f) {
				this.move(-pull, 0.0f, 0.0f);
			}
		}
		this.setRotation(baseYaw, basePitch);
	}
}
