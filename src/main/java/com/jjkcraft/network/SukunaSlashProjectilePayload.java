package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> serveur : le joueur Sukuna appuie sur [1] (Slash Projectile). Le serveur gere tout le deroule. */
public record SukunaSlashProjectilePayload() implements CustomPacketPayload {
	public static final Type<SukunaSlashProjectilePayload> TYPE =
		new Type<>(JjkcraftMod.id("sukuna_slash_projectile"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaSlashProjectilePayload> CODEC =
		StreamCodec.unit(new SukunaSlashProjectilePayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
