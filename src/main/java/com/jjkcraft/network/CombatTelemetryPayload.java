package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet serveur -> client optionnel pour forcer un passage immédiat en Combat Épique
 * lors d'un coup critique, d'un Hollow Purple ou de l'engagement d'un boss.
 */
public record CombatTelemetryPayload(float tensionImpulse, boolean impactDuck) implements CustomPacketPayload {
	public static final Type<CombatTelemetryPayload> TYPE =
		new Type<>(JjkcraftMod.id("combat_telemetry"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CombatTelemetryPayload> STREAM_CODEC =
		StreamCodec.composite(
			ByteBufCodecs.FLOAT, CombatTelemetryPayload::tensionImpulse,
			ByteBufCodecs.BOOL, CombatTelemetryPayload::impactDuck,
			CombatTelemetryPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
