package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Paquet S2C synchronisant les manœuvres du pouvoir Eagle (X Vortex, C Serres, V Piqué)
 * entre le serveur et les clients pour une cinématique fluide sans clipping ni saccade.
 */
public record EagleActionPayload(
	int entityId,
	int actionMode,
	int phase,
	int durationTicks,
	List<Double> vecData
) implements CustomPacketPayload {
	public static final int ACTION_NONE = 0;
	public static final int ACTION_VORTEX_X = 1;
	public static final int ACTION_CLAW_C = 2;
	public static final int ACTION_PIERCE_V = 3;

	public static final int CLAW_PHASE_LUNGE = 0;
	public static final int CLAW_PHASE_ASCENT = 1;
	public static final int CLAW_PHASE_SLAM = 2;

	public static final Type<EagleActionPayload> TYPE =
		new Type<>(JjkcraftMod.id("eagle_action"));

	public static final StreamCodec<RegistryFriendlyByteBuf, EagleActionPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			EagleActionPayload::entityId,
			ByteBufCodecs.VAR_INT,
			EagleActionPayload::actionMode,
			ByteBufCodecs.VAR_INT,
			EagleActionPayload::phase,
			ByteBufCodecs.VAR_INT,
			EagleActionPayload::durationTicks,
			ByteBufCodecs.DOUBLE.apply(ByteBufCodecs.list()),
			EagleActionPayload::vecData,
			EagleActionPayload::new
		);

	public static EagleActionPayload create(
		int entityId,
		int actionMode,
		int phase,
		int durationTicks,
		Vec3 anchor,
		Vec3 direction
	) {
		return new EagleActionPayload(
			entityId,
			actionMode,
			phase,
			durationTicks,
			List.of(anchor.x, anchor.y, anchor.z, direction.x, direction.y, direction.z)
		);
	}

	public static EagleActionPayload clear(int entityId) {
		return create(entityId, ACTION_NONE, 0, 0, Vec3.ZERO, new Vec3(0.0, 0.0, 1.0));
	}

	public Vec3 anchor() {
		if (vecData == null || vecData.size() < 3) {
			return Vec3.ZERO;
		}
		return new Vec3(vecData.get(0), vecData.get(1), vecData.get(2));
	}

	public Vec3 direction() {
		if (vecData == null || vecData.size() < 6) {
			return new Vec3(0.0, 0.0, 1.0);
		}
		Vec3 d = new Vec3(vecData.get(3), vecData.get(4), vecData.get(5));
		return d.lengthSqr() > 1.0e-6 ? d.normalize() : new Vec3(0.0, 0.0, 1.0);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
