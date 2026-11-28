package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C diffusé aux joueurs proches pour synchroniser les animations 1ère/3ème personne
 * et l'orbe bleue/rouge tenue entre les mains.
 */
public record PlayerSpellChannelPayload(int entityId, boolean active, boolean redMode) implements CustomPacketPayload {
	public static final Type<PlayerSpellChannelPayload> TYPE =
		new Type<>(JjkcraftMod.id("player_spell_channel"));

	public static final StreamCodec<RegistryFriendlyByteBuf, PlayerSpellChannelPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			PlayerSpellChannelPayload::entityId,
			ByteBufCodecs.BOOL,
			PlayerSpellChannelPayload::active,
			ByteBufCodecs.BOOL,
			PlayerSpellChannelPayload::redMode,
			PlayerSpellChannelPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
