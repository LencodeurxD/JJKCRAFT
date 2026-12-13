package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C diffusé aux joueurs proches pour synchroniser les 3 coups du combo M1 de Gojo
 * (0 = Bim, 1 = Bam, 2 = Boum) en 3ème personne sans dépendre des champs swing vanilla.
 */
public record GojoM1SyncPayload(
	int entityId,
	int comboIndex,
	int totalTicks
) implements CustomPacketPayload {
	public static final Type<GojoM1SyncPayload> TYPE =
		new Type<>(JjkcraftMod.id("gojo_m1_sync"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GojoM1SyncPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			GojoM1SyncPayload::entityId,
			ByteBufCodecs.VAR_INT,
			GojoM1SyncPayload::comboIndex,
			ByteBufCodecs.VAR_INT,
			GojoM1SyncPayload::totalTicks,
			GojoM1SyncPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
