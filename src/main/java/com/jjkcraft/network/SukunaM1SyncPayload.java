package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Synchronise le mouvement M1 de Sukuna pour les autres joueurs. */
public record SukunaM1SyncPayload(int entityId, int comboIndex, int duration) implements CustomPacketPayload {
	public static final Type<SukunaM1SyncPayload> TYPE = new Type<>(JjkcraftMod.id("sukuna_m1_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaM1SyncPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, SukunaM1SyncPayload::entityId,
		ByteBufCodecs.VAR_INT, SukunaM1SyncPayload::comboIndex,
		ByteBufCodecs.VAR_INT, SukunaM1SyncPayload::duration,
		SukunaM1SyncPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
