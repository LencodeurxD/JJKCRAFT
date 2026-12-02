package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Paquet S2C synchronisant l'état visuel du Domaine Expansion (signe de la main,
 * entités figées par Muryōkūsho et état actif du lanceur).
 * Les sons sont joués par le serveur (voir DomainExpansionManager).
 */
public record DomainStatePayload(
	int casterEntityId,
	boolean handSignActive,
	boolean domainActive,
	int phase,
	List<Integer> capturedEntityIds
) implements CustomPacketPayload {

	public static final Type<DomainStatePayload> TYPE =
		new Type<>(JjkcraftMod.id("domain_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, DomainStatePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			DomainStatePayload::casterEntityId,
			ByteBufCodecs.BOOL,
			DomainStatePayload::handSignActive,
			ByteBufCodecs.BOOL,
			DomainStatePayload::domainActive,
			ByteBufCodecs.VAR_INT,
			DomainStatePayload::phase,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
			DomainStatePayload::capturedEntityIds,
			DomainStatePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
