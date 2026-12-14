package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> serveur : le joueur Sukuna appuie sur [2] (Cutting Dash). Le serveur gere tout le deroule. */
public record CuttingDashPayload() implements CustomPacketPayload {
	public static final Type<CuttingDashPayload> TYPE =
		new Type<>(JjkcraftMod.id("cutting_dash"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CuttingDashPayload> CODEC =
		StreamCodec.unit(new CuttingDashPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
