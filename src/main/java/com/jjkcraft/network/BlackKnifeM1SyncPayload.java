package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Synchronise le coup M1 de Black Knife pour les autres joueurs. */
public record BlackKnifeM1SyncPayload(int entityId, int comboIndex, int duration) implements CustomPacketPayload {
	public static final Type<BlackKnifeM1SyncPayload> TYPE = new Type<>(JjkcraftMod.id("black_knife_m1_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BlackKnifeM1SyncPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, BlackKnifeM1SyncPayload::entityId,
		ByteBufCodecs.VAR_INT, BlackKnifeM1SyncPayload::comboIndex,
		ByteBufCodecs.VAR_INT, BlackKnifeM1SyncPayload::duration,
		BlackKnifeM1SyncPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
