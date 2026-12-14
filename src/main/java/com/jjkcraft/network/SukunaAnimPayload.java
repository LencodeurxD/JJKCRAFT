package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C diffusé aux joueurs proches pour synchroniser les animations 3ème personne
 * de Sukuna (posture de maintien, coupure double en X, coupure directionnelle glissée).
 */
public record SukunaAnimPayload(
	int entityId,
	int animMode,
	float rollAngle,
	boolean holding
) implements CustomPacketPayload {
	public static final int MODE_CROSS_X = 0;
	public static final int MODE_PROJECTILE = 1;
	public static final int MODE_HOLD = 2;
	public static final int MODE_CLEAVE_SNAP = 3;
	public static final int MODE_REALITY_CHARGE = 4;
	public static final int MODE_REALITY_RELEASE = 5;
	public static final int MODE_FUGA_CHARGE = 6;
	public static final int MODE_FUGA_RELEASE = 7;

	public static final Type<SukunaAnimPayload> TYPE =
		new Type<>(JjkcraftMod.id("sukuna_anim"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SukunaAnimPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			SukunaAnimPayload::entityId,
			ByteBufCodecs.VAR_INT,
			SukunaAnimPayload::animMode,
			ByteBufCodecs.FLOAT,
			SukunaAnimPayload::rollAngle,
			ByteBufCodecs.BOOL,
			SukunaAnimPayload::holding,
			SukunaAnimPayload::new
		);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
