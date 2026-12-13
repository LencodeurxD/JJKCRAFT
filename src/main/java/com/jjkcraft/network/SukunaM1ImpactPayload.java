package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Secousse de camera quand un M1 de Sukuna touche (envoye a l'attaquant et a la victime). */
public record SukunaM1ImpactPayload(float strength) implements CustomPacketPayload {
	public static final Type<SukunaM1ImpactPayload> TYPE = new Type<>(JjkcraftMod.id("sukuna_m1_impact"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaM1ImpactPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.FLOAT, SukunaM1ImpactPayload::strength,
		SukunaM1ImpactPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
