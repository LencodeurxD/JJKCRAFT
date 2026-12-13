package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> serveur : un clic gauche M1 (le serveur décide du coup dans la chaîne et de la touche). */
public record M1Payload() implements CustomPacketPayload {
	public static final Type<M1Payload> TYPE = new Type<>(JjkcraftMod.id("m1"));

	public static final StreamCodec<RegistryFriendlyByteBuf, M1Payload> CODEC =
		StreamCodec.unit(new M1Payload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
