package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet C2S envoyé pendant que le joueur Sukuna maintient le clic gauche (curseur libre, posture prête à trancher).
 */
public record SukunaHoldPayload(boolean holding, float rollAngle) implements CustomPacketPayload {
	public static final Type<SukunaHoldPayload> TYPE =
		new Type<>(JjkcraftMod.id("sukuna_hold"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaHoldPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			SukunaHoldPayload::holding,
			ByteBufCodecs.FLOAT,
			SukunaHoldPayload::rollAngle,
			SukunaHoldPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
