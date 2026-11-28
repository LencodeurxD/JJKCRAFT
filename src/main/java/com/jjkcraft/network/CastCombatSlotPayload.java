package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * @param slotIndex slot de sort sélectionné
 * @param leftClick vrai = clic gauche (orbe rouge), faux = clic droit (orbe bleue)
 */
public record CastCombatSlotPayload(int slotIndex, boolean leftClick) implements CustomPacketPayload {
	public static final Type<CastCombatSlotPayload> TYPE =
		new Type<>(JjkcraftMod.id("cast_combat_slot"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CastCombatSlotPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			CastCombatSlotPayload::slotIndex,
			ByteBufCodecs.BOOL,
			CastCombatSlotPayload::leftClick,
			CastCombatSlotPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
