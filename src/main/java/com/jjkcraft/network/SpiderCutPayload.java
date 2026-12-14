package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> serveur : le joueur Sukuna appuie sur [3] (Spider Cut). */
public record SpiderCutPayload() implements CustomPacketPayload {
	public static final Type<SpiderCutPayload> TYPE =
		new Type<>(JjkcraftMod.id("spider_cut"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SpiderCutPayload> CODEC =
		StreamCodec.unit(new SpiderCutPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
