package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.BattleCameraController;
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
 * Mode infini : la caméra de 3e personne passe légèrement sur l'épaule du joueur.
 *
 * La souris continue de tourner autour du joueur comme avant : on ne fait que décaler la caméra sur le côté
 * une fois que le jeu a fini de la placer derrière lui, puis on la tourne très légèrement vers la ligne de
 * visée du joueur pour que le réticule reste juste.
 *
 * On ne relit pas l'angle de la caméra (ses accesseurs n'existent plus en 26.3) : on le recalcule depuis le
 * joueur, exactement comme le fait le jeu en 3e personne normale (non inversée).
 */
@Mixin(Camera.class)
public abstract class CameraShoulderMixin {
	@Shadow
	protected abstract void move(float forwards, float up, float left);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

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

		// 2e nombre = vers le haut, 3e nombre = vers la GAUCHE du joueur quand il est positif
		this.move(0.0f, BattleCameraController.CAMERA_HEIGHT_OFFSET, -BattleCameraController.SHOULDER_OFFSET);
		this.setRotation(
			yRot - BattleCameraController.CONVERGENCE_YAW_DEGREES,
			xRot + BattleCameraController.CONVERGENCE_PITCH_DEGREES
		);
	}
}
