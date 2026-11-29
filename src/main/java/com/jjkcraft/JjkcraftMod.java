package com.jjkcraft;

import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.OrbSafety;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.ChannelCombatSlotPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.LimitlessHoldManager;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class JjkcraftMod implements ModInitializer {
	public static final String MOD_ID = "jjkcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Map<UUID, long[]> PLAYER_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> PLAYER_CURVE_SIGN = new ConcurrentHashMap<>();

	@Override
	public void onInitialize() {
		ModEntityTypes.initialize();
		ModSounds.initialize();

		PayloadTypeRegistry.serverboundPlay().register(
			CastCombatSlotPayload.TYPE,
			CastCombatSlotPayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			ChannelCombatSlotPayload.TYPE,
			ChannelCombatSlotPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			ImpactFramePayload.TYPE,
			ImpactFramePayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			PlayerSpellChannelPayload.TYPE,
			PlayerSpellChannelPayload.CODEC
		);

		ServerPlayNetworking.registerGlobalReceiver(
			CastCombatSlotPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				int slot = payload.slotIndex();
				if (slot < 0 || slot >= 9) {
					return;
				}
				ServerPlayer player = context.player();
				if (player.isSpectator()) {
					return;
				}
				handleSpellCast(player, slot, payload.leftClick());
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			ChannelCombatSlotPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				int slot = payload.slotIndex();
				if (slot < 0 || slot >= 9) {
					return;
				}
				ServerPlayer player = context.player();
				if (player.isSpectator()) {
					LimitlessHoldManager.stopForPlayer(player);
					return;
				}
				LimitlessHoldManager.handleChannelPacket(
					player,
					slot,
					payload.active(),
					payload.leftClick(),
					PLAYER_COOLDOWN_UNTIL
				);
			})
		);

		ServerTickEvents.END_SERVER_TICK.register(LimitlessHoldManager::tick);

		// Sécurités à la sortie de la partie : les orbes ne doivent jamais rester figées en l'air.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			UUID playerId = player.getUUID();
			LimitlessHoldManager.stopForPlayer(player);
			OrbSafety.discardOwnedBy(playerId);
			PLAYER_COOLDOWN_UNTIL.remove(playerId);
			PLAYER_CURVE_SIGN.remove(playerId);
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			LimitlessHoldManager.stopAll(server);
			OrbSafety.discardAll();
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			LimitlessHoldManager.clearAll();
			OrbSafety.forgetAll();
			PLAYER_COOLDOWN_UNTIL.clear();
			PLAYER_CURVE_SIGN.clear();
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(
				Commands.literal("summon")
					.then(
						Commands.literal("blueorb")
							.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
							.executes(context -> {
								CommandSourceStack source = context.getSource();
								Vec3 base = source.getPosition();
								return summonBlueOrb(source, new Vec3(base.x, base.y + 1.15, base.z));
							})
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> summonBlueOrb(
										context.getSource(),
										Vec3Argument.getVec3(context, "pos")
									))
							)
					)
					.then(
						Commands.literal("redorb")
							.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
							.executes(context -> {
								CommandSourceStack source = context.getSource();
								Vec3 base = source.getPosition();
								return summonRedOrb(source, new Vec3(base.x, base.y + 1.15, base.z));
							})
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> summonRedOrb(
										context.getSource(),
										Vec3Argument.getVec3(context, "pos")
									))
							)
					)
			);
		});

		LOGGER.info("JJKCRAFT mod initialized.");
	}

	private static void handleSpellCast(ServerPlayer player, int slot, boolean leftClick) {
		CombatSpell spell = CombatSpell.bySlot(slot);
		if (spell == null || spell.isChanneled()) {
			return;
		}
		ServerLevel level = player.level();
		long nowTick = level.getGameTime();
		long[] cooldowns = PLAYER_COOLDOWN_UNTIL.computeIfAbsent(player.getUUID(), ignored -> new long[9]);
		if (nowTick < cooldowns[slot]) {
			return;
		}
		cooldowns[slot] = nowTick + spell.cooldownTicks(leftClick);

		Vec3 look = player.getLookAngle();
		Vec3 spawnPos = player.getEyePosition().add(look.scale(1.1)).subtract(0.0, 0.25, 0.0);

		switch (spell) {
			case INFINITE_PROJECTILE -> {
				if (leftClick) {
					// Clic gauche : orbe rouge
					int curveSign = PLAYER_CURVE_SIGN.merge(player.getUUID(), -1, (prev, unused) -> -prev);
					RedOrbEntity redOrb = new RedOrbEntity(ModEntityTypes.RED_ORB, level);
					redOrb.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
					redOrb.launchInfinieBall(player, look, curveSign);
					level.addFreshEntity(redOrb);
					level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.RED_LAUNCH, SoundSource.PLAYERS, 1.0f, 1.0f);
				} else {
					// Clic droit : orbe bleue
					BlueOrbEntity blueOrb = new BlueOrbEntity(ModEntityTypes.BLUE_ORB, level);
					blueOrb.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
					blueOrb.launchSlowBlue(player, look);
					level.addFreshEntity(blueOrb);
					level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 1.0f, 1.0f);
				}
			}
			case LIMITLESS_HOLD -> {
				// Géré par LimitlessHoldManager via ChannelCombatSlotPayload
			}
		}
	}

	private static int summonBlueOrb(CommandSourceStack source, Vec3 pos) {
		ServerLevel level = source.getLevel();
		BlueOrbEntity orb = new BlueOrbEntity(ModEntityTypes.BLUE_ORB, level);
		orb.setPos(pos.x, pos.y, pos.z);
		if (!level.addFreshEntity(orb)) {
			source.sendFailure(Component.translatable("commands.summon.failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.summon.success", orb.getDisplayName()), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int summonRedOrb(CommandSourceStack source, Vec3 pos) {
		ServerLevel level = source.getLevel();
		RedOrbEntity orb = new RedOrbEntity(ModEntityTypes.RED_ORB, level);
		orb.setPos(pos.x, pos.y, pos.z);
		if (!level.addFreshEntity(orb)) {
			source.sendFailure(Component.translatable("commands.summon.failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.summon.success", orb.getDisplayName()), true);
		return Command.SINGLE_SUCCESS;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
