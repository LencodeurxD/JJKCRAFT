package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CharacterStatePayload(String characterId) implements CustomPacketPayload {
	public static final Type<CharacterStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("character_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CharacterStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8,
			CharacterStatePayload::characterId,
			CharacterStatePayload::new
		);
	@Override
	public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
