package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ImpactFramePayload(float intensity, byte phase) implements CustomPacketPayload {

	public static final byte PHASE_KA = 0;
	public static final byte PHASE_BOOM = 1;
	public static final byte PHASE_FULL = 2;
	public static final byte PHASE_PURPLE_FREEZE = 3;
	public static final byte PHASE_PURPLE_BOOM = 4;
	public static final byte PHASE_DOMAIN_INVERT = 5;
	public static final byte PHASE_DOMAIN_EYE = 6;
	public static final byte PHASE_DOMAIN_BURST = 7;

	public static final Type<ImpactFramePayload> TYPE =
		new Type<>(JjkcraftMod.id("impact_frame"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ImpactFramePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.FLOAT,
			ImpactFramePayload::intensity,
			ByteBufCodecs.BYTE,
			ImpactFramePayload::phase,
			ImpactFramePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
