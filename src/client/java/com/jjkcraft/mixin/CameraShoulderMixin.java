package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.ClientGojoActionState;
import com.jjkcraft.client.combat.GojoIntroCamera;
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
		float shakeYaw = ClientGojoActionState.getCameraShakeYaw(partialTick);
		float shakePitch = ClientGojoActionState.getCameraShakePitch(partialTick);

		float baseYaw = yRot - BattleCameraController.CONVERGENCE_YAW_DEGREES + shakeYaw;
		float basePitch = Mth.clamp(xRot + BattleCameraController.CONVERGENCE_PITCH_DEGREES + shakePitch, -89.5f, 89.5f);
		this.move(0.0f, BattleCameraController.CAMERA_HEIGHT_OFFSET, -BattleCameraController.SHOULDER_OFFSET);
		this.setRotation(baseYaw, basePitch);

		// Entree de Gojo : mise en scene de la camera par-dessus la camera de combat (ecart nul a la fin)
		GojoIntroCamera.Shot shot = GojoIntroCamera.compute(mc, player, partialTick, baseYaw, basePitch);
		if (shot != null) {
			// Avec une rotation (0, 0) : avant = +Z, haut = +Y, gauche = +X, donc move(dz, dy, dx) = ecart en coordonnees monde
			this.setRotation(0.0f, 0.0f);
			this.move((float) shot.dz(), (float) shot.dy(), (float) shot.dx());
			this.setRotation(shot.yaw(), shot.pitch());
		}
	}
}
