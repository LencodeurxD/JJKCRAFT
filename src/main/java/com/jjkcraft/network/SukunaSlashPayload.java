package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet C2S pour le premier pouvoir de Sukuna (Lacération / Dismantle).
 * mode 0 = double coupure en X devant le joueur (clic droit, sans projection)
 * mode 1 = coupure orientée projetée à 200 blocs/s (clic gauche maintenu)
 */
public record SukunaSlashPayload(int mode, float ndcX, float ndcY, float rollAngle) implements CustomPacketPayload {
	public static final Type<SukunaSlashPayload> TYPE =
		new Type<>(JjkcraftMod.id("sukuna_slash"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaSlashPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			SukunaSlashPayload::mode,
			ByteBufCodecs.FLOAT,
			SukunaSlashPayload::ndcX,
			ByteBufCodecs.FLOAT,
			SukunaSlashPayload::ndcY,
			ByteBufCodecs.FLOAT,
			SukunaSlashPayload::rollAngle,
			SukunaSlashPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
