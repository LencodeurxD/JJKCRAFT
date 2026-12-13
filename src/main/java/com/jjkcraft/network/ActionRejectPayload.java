package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur -> client : le sort du slot a été refusé par la machine à états, annule la prédiction locale. */
public record ActionRejectPayload(int slotIndex) implements CustomPacketPayload {
	public static final Type<ActionRejectPayload> TYPE =
		new Type<>(JjkcraftMod.id("action_reject"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ActionRejectPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			ActionRejectPayload::slotIndex,
			ActionRejectPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
