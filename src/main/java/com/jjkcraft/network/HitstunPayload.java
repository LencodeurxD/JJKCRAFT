package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur -> client : tu viens d'être touché, tes commandes sont bloquées pendant {@code ticks}. */
public record HitstunPayload(int ticks) implements CustomPacketPayload {
	public static final Type<HitstunPayload> TYPE = new Type<>(JjkcraftMod.id("hitstun"));

	public static final StreamCodec<RegistryFriendlyByteBuf, HitstunPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			HitstunPayload::ticks,
			HitstunPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
