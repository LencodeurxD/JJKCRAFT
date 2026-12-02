package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Une vague de coupures du Sanctuaire : toutes les lames d'une vague naissent en même temps.
 * Remplace les entités de lacération : un seul paquet léger par vague, aucune entité à suivre.
 * Le détail des plans est décrit dans DomainCutPlane.
 */
public record DomainWavePayload(
	int centerX,
	int centerY,
	int centerZ,
	int wave,
	float intensity,
	List<Float> planes
) implements CustomPacketPayload {
	public static final Type<DomainWavePayload> TYPE =
		new Type<>(JjkcraftMod.id("domain_wave"));

	public static final StreamCodec<RegistryFriendlyByteBuf, DomainWavePayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			DomainWavePayload::centerX,
			ByteBufCodecs.VAR_INT,
			DomainWavePayload::centerY,
			ByteBufCodecs.VAR_INT,
			DomainWavePayload::centerZ,
			ByteBufCodecs.VAR_INT,
			DomainWavePayload::wave,
			ByteBufCodecs.FLOAT,
			DomainWavePayload::intensity,
			ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()),
			DomainWavePayload::planes,
			DomainWavePayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
