package com.jjkcraft.client.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Camera de l'entree de Gojo : entierement fixe a l'emplacement exact de la camera de combat en 3eme personne.
 * Aucun deplacement, zoom, rotation ou suivi du joueur pendant la descente.
 */
public final class GojoIntroCamera {
	public record Shot(double dx, double dy, double dz, float yaw, float pitch) {}

	private GojoIntroCamera() {}

	public static Shot compute(Minecraft mc, LocalPlayer player, float partialTick, float baseYaw, float basePitch) {
		return null;
	}
}
