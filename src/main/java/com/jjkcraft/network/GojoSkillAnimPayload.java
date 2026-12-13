package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Paquet S2C synchronisant l'animation, la phase, la cible et les VFX des 8 techniques Gojo
 * (1P + 3P + multijoueur).
 */
public record GojoSkillAnimPayload(
	int entityId,
	int skillId,
	int phase,
	int ageTicks,
	int totalTicks,
	int targetEntityId,
	double originX,
	double originY,
	double originZ,
	double dirX,
	double dirY,
	double dirZ,
	float shakeStrength
) implements CustomPacketPayload {
	public static final Type<GojoSkillAnimPayload> TYPE =
		new Type<>(JjkcraftMod.id("gojo_skill_anim"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GojoSkillAnimPayload> CODEC =
		new StreamCodec<>() {
			@Override
			public GojoSkillAnimPayload decode(RegistryFriendlyByteBuf buf) {
				return new GojoSkillAnimPayload(
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readVarInt(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readDouble(),
					buf.readFloat()
				);
			}

			@Override
			public void encode(RegistryFriendlyByteBuf buf, GojoSkillAnimPayload p) {
				buf.writeVarInt(p.entityId);
				buf.writeVarInt(p.skillId);
				buf.writeVarInt(p.phase);
				buf.writeVarInt(p.ageTicks);
				buf.writeVarInt(p.totalTicks);
				buf.writeVarInt(p.targetEntityId);
				buf.writeDouble(p.originX);
				buf.writeDouble(p.originY);
				buf.writeDouble(p.originZ);
				buf.writeDouble(p.dirX);
				buf.writeDouble(p.dirY);
				buf.writeDouble(p.dirZ);
				buf.writeFloat(p.shakeStrength);
			}
		};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
