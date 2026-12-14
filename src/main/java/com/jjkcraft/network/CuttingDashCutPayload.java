package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Serveur -> clients proches : la realite vient d'etre tranchee par le Cutting Dash.
 * Declenche l'eclat blanc, le decalage de couleurs et la secousse sur l'ecran (selon la distance).
 * (x, y, z) = milieu du couloir ; halfLength = demi-longueur du couloir.
 */
public record CuttingDashCutPayload(double x, double y, double z, float halfLength) implements CustomPacketPayload {
	public static final Type<CuttingDashCutPayload> TYPE =
		new Type<>(JjkcraftMod.id("cutting_dash_cut"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CuttingDashCutPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.DOUBLE, CuttingDashCutPayload::x,
			ByteBufCodecs.DOUBLE, CuttingDashCutPayload::y,
			ByteBufCodecs.DOUBLE, CuttingDashCutPayload::z,
			ByteBufCodecs.FLOAT, CuttingDashCutPayload::halfLength,
			CuttingDashCutPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
