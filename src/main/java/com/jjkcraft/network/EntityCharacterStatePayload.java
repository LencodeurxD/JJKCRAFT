package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Annonce a tous les joueurs quel personnage incarne une entite.
 * {@code intro} est vrai uniquement quand le joueur VIENT de changer de personnage : les autres joueurs
 * jouent alors son animation d'entree. Il est faux pour une simple synchronisation (connexion, respawn...).
 */
public record EntityCharacterStatePayload(int entityId, String characterId, boolean intro) implements CustomPacketPayload {
	public static final Type<EntityCharacterStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("entity_character_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, EntityCharacterStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			EntityCharacterStatePayload::entityId,
			ByteBufCodecs.STRING_UTF8,
			EntityCharacterStatePayload::characterId,
			ByteBufCodecs.BOOL,
			EntityCharacterStatePayload::intro,
			EntityCharacterStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
