package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Synchronise l'animation 3e personne du Roaring Knight pendant l'attaque [1] Starfall
 * (visée/canalisation du cône d'étoiles puis recul à la détonation) pour tous les joueurs proches.
 */
public record BlackKnifeStarAnimPayload(int entityId, int durationTicks) implements CustomPacketPayload {
	public static final Type<BlackKnifeStarAnimPayload> TYPE =
		new Type<>(JjkcraftMod.id("black_knife_star_anim"));

	public static final StreamCodec<RegistryFriendlyByteBuf, BlackKnifeStarAnimPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT, BlackKnifeStarAnimPayload::entityId,
			ByteBufCodecs.VAR_INT, BlackKnifeStarAnimPayload::durationTicks,
			BlackKnifeStarAnimPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
