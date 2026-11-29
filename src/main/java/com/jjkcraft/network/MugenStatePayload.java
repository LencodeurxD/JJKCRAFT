package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C envoyé UNIQUEMENT au propriétaire du Mugen (jamais diffusé aux joueurs proches) :
 * il sert à son HUD de combat, pour qu'il sache lui-même si le sort est actif.
 * Les autres joueurs ne reçoivent rien : aucun signe visible de l'extérieur.
 *
 * @param active vrai = Mugen activé, faux = désactivé
 */
public record MugenStatePayload(boolean active) implements CustomPacketPayload {
	public static final Type<MugenStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("mugen_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, MugenStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.BOOL,
			MugenStatePayload::active,
			MugenStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
