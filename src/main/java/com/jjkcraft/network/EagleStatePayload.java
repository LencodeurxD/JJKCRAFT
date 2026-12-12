package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C envoyé au joueur possédant le pouvoir Eagle :
 * synchronise l'état de vol, la jauge Feather (0..100), et la raison du dernier changement.
 */
public record EagleStatePayload(boolean flying, float feather, int reason) implements CustomPacketPayload {
	public static final int REASON_SYNC = 0;
	public static final int REASON_ON = 1;
	public static final int REASON_OFF = 2;
	public static final int REASON_LIQUID = 3;
	public static final int REASON_EMPTY = 4;

	public static final Type<EagleStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("eagle_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, EagleStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			EagleStatePayload::flying,
			ByteBufCodecs.FLOAT,
			EagleStatePayload::feather,
			ByteBufCodecs.VAR_INT,
			EagleStatePayload::reason,
			EagleStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
