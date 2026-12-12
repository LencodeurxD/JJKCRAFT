package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C diffusé aux joueurs proches pour synchroniser l'état de vol des ailes Eagle d'un joueur.
 */
public record EntityEagleFlightPayload(int entityId, boolean flying) implements CustomPacketPayload {
	public static final Type<EntityEagleFlightPayload> TYPE =
		new Type<>(JjkcraftMod.id("entity_eagle_flight"));

	public static final StreamCodec<RegistryFriendlyByteBuf, EntityEagleFlightPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			EntityEagleFlightPayload::entityId,
			ByteBufCodecs.BOOL,
			EntityEagleFlightPayload::flying,
			EntityEagleFlightPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
