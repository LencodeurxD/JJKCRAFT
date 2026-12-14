package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * @param slotIndex slot de sort sélectionné
 * @param leftClick vrai = clic gauche (orbe rouge), faux = clic droit (orbe bleue)
 * @param aimDirection direction de la caméra pour les techniques qui visent au curseur
 */
public record CastCombatSlotPayload(int slotIndex, boolean leftClick, @Nullable Vec3 aimDirection) implements CustomPacketPayload {
	public CastCombatSlotPayload(int slotIndex, boolean leftClick) {
		this(slotIndex, leftClick, null);
	}
	public static final Type<CastCombatSlotPayload> TYPE =
		new Type<>(JjkcraftMod.id("cast_combat_slot"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CastCombatSlotPayload> CODEC = new StreamCodec<>() {
		@Override
		public CastCombatSlotPayload decode(RegistryFriendlyByteBuf buf) {
			int slot = buf.readVarInt();
			boolean leftClick = buf.readBoolean();
			Vec3 aim = buf.readBoolean() ? new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null;
			return new CastCombatSlotPayload(slot, leftClick, aim);
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, CastCombatSlotPayload payload) {
			buf.writeVarInt(payload.slotIndex());
			buf.writeBoolean(payload.leftClick());
			buf.writeBoolean(payload.aimDirection() != null);
			if (payload.aimDirection() != null) {
				buf.writeDouble(payload.aimDirection().x);
				buf.writeDouble(payload.aimDirection().y);
				buf.writeDouble(payload.aimDirection().z);
			}
		}
	};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
