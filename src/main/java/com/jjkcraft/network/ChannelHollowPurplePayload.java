package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChannelHollowPurplePayload(boolean leftHeld, boolean rightHeld, boolean moving) implements CustomPacketPayload {
	public static final Type<ChannelHollowPurplePayload> TYPE =
		new Type<>(JjkcraftMod.id("channel_hollow_purple"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ChannelHollowPurplePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL, ChannelHollowPurplePayload::leftHeld,
			ByteBufCodecs.BOOL, ChannelHollowPurplePayload::rightHeld,
			ByteBufCodecs.BOOL, ChannelHollowPurplePayload::moving,
			ChannelHollowPurplePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}