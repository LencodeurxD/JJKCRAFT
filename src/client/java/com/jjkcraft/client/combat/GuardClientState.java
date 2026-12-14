package com.jjkcraft.client.combat;

import com.jjkcraft.network.GuardPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * Garde de Gojo cote client : maintenir le clic droit en mode combat.
 * Envoie l'etat au serveur (debut, rappel regulier, fin) et sert a afficher la pose de garde.
 */
public final class GuardClientState {
	private static final int HEARTBEAT_TICKS = 4;

	private static boolean guarding = false;
	private static int sinceLastSend = 0;

	private GuardClientState() {
	}

	public static boolean isLocalGuarding() {
		return guarding;
	}

	/** Vrai si l'identifiant correspond au joueur local qui est en train de garder. */
	public static boolean isGuardingEntity(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		return guarding && mc.player != null && mc.player.getId() == entityId;
	}

	public static void tick(Minecraft client) {
		boolean want = client.player != null
			&& client.gui.screen() == null
			&& client.player.isAlive()
			&& (com.jjkcraft.client.character.ClientCharacterState.get() == com.jjkcraft.character.JjkCharacter.GOJO
				|| com.jjkcraft.client.character.ClientCharacterState.get() == com.jjkcraft.character.JjkCharacter.SUKUNA)
			&& BattleCameraController.isActive(client)
			&& client.options.keyUse.isDown()
			&& !DomainClientState.isLocalParalyzed()
			&& !ClientHitstunState.isStunned();

		if (want != guarding) {
			guarding = want;
			sinceLastSend = 0;
			ClientPlayNetworking.send(new GuardPayload(want));
			return;
		}
		if (guarding) {
			sinceLastSend++;
			if (sinceLastSend >= HEARTBEAT_TICKS) {
				sinceLastSend = 0;
				ClientPlayNetworking.send(new GuardPayload(true));
			}
		}
	}

	public static void reset() {
		guarding = false;
		sinceLastSend = 0;
	}
}
