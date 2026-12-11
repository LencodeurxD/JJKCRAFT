package com.animecraft.network;

import com.animecraft.skilltree.SkillTreeDefinition;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Paquets réseau Fabric autonomes pour l'arbre de compétences AnimeCraft.
 * Fichier prêt à copier-coller dans src/main/java/com/animecraft/network/SkillTreePayloads.java
 */
public final class SkillTreePayloads {
	private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

	private SkillTreePayloads() {}

	private static Identifier modId(String path) {
		return Identifier.fromNamespaceAndPath("animecraft", path);
	}

	public static void registerAll() {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU || !REGISTERED.compareAndSet(false, true)) {
			return;
		}
		PayloadTypeRegistry.serverboundPlay().register(UnlockSkillNodePayload.TYPE, UnlockSkillNodePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BodyDashPayload.TYPE, BodyDashPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BodyBlockPayload.TYPE, BodyBlockPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BodyPunchSweepPayload.TYPE, BodyPunchSweepPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BodyShockwavePayload.TYPE, BodyShockwavePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ToggleOccultControlPayload.TYPE, ToggleOccultControlPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ToggleSimpleDomainPayload.TYPE, ToggleSimpleDomainPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SyncSkillTreePayload.TYPE, SyncSkillTreePayload.CODEC);
	}

	public record UnlockSkillNodePayload(String categoryId, String nodeId) implements CustomPacketPayload {
		public static final Type<UnlockSkillNodePayload> TYPE =
			new Type<>(modId("unlock_skill_node"));
		public static final StreamCodec<RegistryFriendlyByteBuf, UnlockSkillNodePayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, UnlockSkillNodePayload::categoryId,
				ByteBufCodecs.STRING_UTF8, UnlockSkillNodePayload::nodeId,
				UnlockSkillNodePayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record SyncSkillTreePayload(
		int skillPoints,
		double currentCe,
		double maxCe,
		boolean ceControlActive,
		boolean simpleDomainActive,
		boolean lastHopeActive,
		int lastHopeTicksLeft,
		List<String> unlockedKeys
	) implements CustomPacketPayload {
		public static final Type<SyncSkillTreePayload> TYPE =
			new Type<>(modId("sync_skill_tree"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SyncSkillTreePayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT, SyncSkillTreePayload::skillPoints,
				ByteBufCodecs.DOUBLE, SyncSkillTreePayload::currentCe,
				ByteBufCodecs.DOUBLE, SyncSkillTreePayload::maxCe,
				ByteBufCodecs.BOOL, SyncSkillTreePayload::ceControlActive,
				ByteBufCodecs.BOOL, SyncSkillTreePayload::simpleDomainActive,
				ByteBufCodecs.BOOL, SyncSkillTreePayload::lastHopeActive,
				ByteBufCodecs.VAR_INT, SyncSkillTreePayload::lastHopeTicksLeft,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), SyncSkillTreePayload::unlockedKeys,
				SyncSkillTreePayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record BodyDashPayload(boolean nearWall) implements CustomPacketPayload {
		public static final Type<BodyDashPayload> TYPE =
			new Type<>(modId("body_dash"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BodyDashPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.BOOL, BodyDashPayload::nearWall,
				BodyDashPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record BodyBlockPayload(boolean blocking) implements CustomPacketPayload {
		public static final Type<BodyBlockPayload> TYPE =
			new Type<>(modId("body_block"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BodyBlockPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.BOOL, BodyBlockPayload::blocking,
				BodyBlockPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record BodyPunchSweepPayload() implements CustomPacketPayload {
		public static final Type<BodyPunchSweepPayload> TYPE =
			new Type<>(modId("body_punch_sweep"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BodyPunchSweepPayload> CODEC =
			StreamCodec.unit(new BodyPunchSweepPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record BodyShockwavePayload(boolean slamDown) implements CustomPacketPayload {
		public static final Type<BodyShockwavePayload> TYPE =
			new Type<>(modId("body_shockwave"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BodyShockwavePayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.BOOL, BodyShockwavePayload::slamDown,
				BodyShockwavePayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record ToggleOccultControlPayload() implements CustomPacketPayload {
		public static final Type<ToggleOccultControlPayload> TYPE =
			new Type<>(modId("toggle_occult_control"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ToggleOccultControlPayload> CODEC =
			StreamCodec.unit(new ToggleOccultControlPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}

	public record ToggleSimpleDomainPayload() implements CustomPacketPayload {
		public static final Type<ToggleSimpleDomainPayload> TYPE =
			new Type<>(modId("toggle_simple_domain"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ToggleSimpleDomainPayload> CODEC =
			StreamCodec.unit(new ToggleSimpleDomainPayload());

		@Override
		public Type<? extends CustomPacketPayload> type() { return TYPE; }
	}
}
