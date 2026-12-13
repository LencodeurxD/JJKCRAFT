package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> serveur : le joueur maintient (ou relache) le clic droit pour garder. */
public record GuardPayload(boolean guarding) implements CustomPacketPayload {
	public static final Type<GuardPayload> TYPE = new Type<>(JjkcraftMod.id("guard"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GuardPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			GuardPayload::guarding,
			GuardPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
