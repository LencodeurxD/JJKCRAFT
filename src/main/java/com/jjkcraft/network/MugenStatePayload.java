package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C envoyé UNIQUEMENT au propriétaire d'Infinity :
 * synchronise l'état de la barrière passive et sa jauge (0..100%) + le compte à rebours si brisée.
 */
public record MugenStatePayload(boolean active, float gauge, int brokenTicks) implements CustomPacketPayload {
	public static final Type<MugenStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("mugen_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, MugenStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			MugenStatePayload::active,
			ByteBufCodecs.FLOAT,
			MugenStatePayload::gauge,
			ByteBufCodecs.VAR_INT,
			MugenStatePayload::brokenTicks,
			MugenStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
