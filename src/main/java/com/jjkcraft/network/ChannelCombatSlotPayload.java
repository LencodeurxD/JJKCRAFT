package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet C2S pour le Sort 1 (maintien) :
 * @param slotIndex index du slot sélectionné (0 = Sort 1)
 * @param active vrai tant que le joueur maintient le clic, faux au relâchement
 * @param leftClick vrai = clic gauche (orbe rouge), faux = clic droit (orbe bleue)
 */
public record ChannelCombatSlotPayload(int slotIndex, boolean active, boolean leftClick) implements CustomPacketPayload {
	public static final Type<ChannelCombatSlotPayload> TYPE =
		new Type<>(JjkcraftMod.id("channel_combat_slot"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ChannelCombatSlotPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			ChannelCombatSlotPayload::slotIndex,
			ByteBufCodecs.BOOL,
			ChannelCombatSlotPayload::active,
			ByteBufCodecs.BOOL,
			ChannelCombatSlotPayload::leftClick,
			ChannelCombatSlotPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
