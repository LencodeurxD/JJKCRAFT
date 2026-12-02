package com.jjkcraft.network;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Paquet S2C léger envoyant un lot de blocs fraîchement tranchés par le Sanctuaire Malveillant
 * pour animer leur découpe en deux moitiés côté client sans surcharger le serveur en entités.
 */
public record DomainBlockCutPayload(
	int centerX,
	int centerY,
	int centerZ,
	List<Integer> packedOffsets,
	List<Integer> blockStateIds
) implements CustomPacketPayload {
	public static final Type<DomainBlockCutPayload> TYPE =
		new Type<>(JjkcraftMod.id("domain_block_cut"));

	public static final StreamCodec<RegistryFriendlyByteBuf, DomainBlockCutPayload> CODEC =
		StreamCodec.composite(
			ByteBufCodecs.VAR_INT,
			DomainBlockCutPayload::centerX,
			ByteBufCodecs.VAR_INT,
			DomainBlockCutPayload::centerY,
			ByteBufCodecs.VAR_INT,
			DomainBlockCutPayload::centerZ,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
			DomainBlockCutPayload::packedOffsets,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()),
			DomainBlockCutPayload::blockStateIds,
			DomainBlockCutPayload::new
		);

	public static int packOffset(int dx, int dy, int dz) {
		int px = (dx + 256) & 0x1FF;
		int pz = (dz + 256) & 0x1FF;
		int py = (dy + 256) & 0x3FF;
		return px | (pz << 9) | (py << 18);
	}

	public static BlockPos unpackPos(int centerX, int centerY, int centerZ, int packed) {
		int dx = (packed & 0x1FF) - 256;
		int dz = ((packed >>> 9) & 0x1FF) - 256;
		int dy = ((packed >>> 18) & 0x3FF) - 256;
		return new BlockPos(centerX + dx, centerY + dy, centerZ + dz);
	}

	public static int encodeState(BlockState state) {
		return Block.getId(state);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
