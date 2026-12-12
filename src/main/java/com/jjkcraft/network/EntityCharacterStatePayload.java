package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record EntityCharacterStatePayload(int entityId, String characterId) implements CustomPacketPayload {
	public static final Type<EntityCharacterStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("entity_character_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, EntityCharacterStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			EntityCharacterStatePayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			EntityCharacterStatePayload::characterId,
			EntityCharacterStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
