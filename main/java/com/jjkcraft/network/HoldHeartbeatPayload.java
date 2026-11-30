package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet C2S « signal de vie » : tant qu'un pouvoir est maintenu, le jeu du joueur le répète au serveur
 * (voir ChannelWatchdog). Il ne démarre jamais rien : il prolonge seulement un maintien déjà en cours.
 *
 * @param holding vrai tant que le joueur maintient bien un pouvoir
 */
public record HoldHeartbeatPayload(boolean holding) implements CustomPacketPayload {
	public static final Type<HoldHeartbeatPayload> TYPE =
		new Type<>(JjkcraftMod.id("hold_heartbeat"));

	public static final StreamCodec<RegistryFriendlyByteBuf, HoldHeartbeatPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			HoldHeartbeatPayload::holding,
			HoldHeartbeatPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
