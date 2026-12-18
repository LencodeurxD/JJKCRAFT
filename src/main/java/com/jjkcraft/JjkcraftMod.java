package com.jjkcraft;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.HollowPurpleEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.OrbSafety;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.combat.ActionManager;
import com.jjkcraft.combat.AttackBlocker;
import com.jjkcraft.combat.GuardManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.combat.CombatVitalityManager;
import com.jjkcraft.combat.M1Manager;
import com.jjkcraft.network.HitstunPayload;
import com.jjkcraft.network.GuardPayload;
import com.jjkcraft.network.M1Payload;
import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.network.EntityCharacterStatePayload;
import com.jjkcraft.network.GojoM1SyncPayload;
import com.jjkcraft.network.GojoSkillAnimPayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaHoldPayload;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.network.SukunaM1SyncPayload;
import com.jjkcraft.network.BlackKnifeM1SyncPayload;
import com.jjkcraft.network.BlackKnifeStarAnimPayload;
import com.jjkcraft.network.SukunaSlashPayload;
import com.jjkcraft.network.SukunaSlashProjectilePayload;
import com.jjkcraft.combat.SukunaSlashProjectileManager;
import com.jjkcraft.ability.SpiderCutManager;
import com.jjkcraft.combat.CuttingDashManager;
import com.jjkcraft.network.CuttingDashPayload;
import com.jjkcraft.network.SpiderCutPayload;
import com.jjkcraft.network.CuttingDashCutPayload;
import com.jjkcraft.network.ChannelCombatSlotPayload;
import com.jjkcraft.network.ChannelHollowPurplePayload;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.network.EagleStatePayload;
import com.jjkcraft.network.EntityEagleFlightPayload;
import com.jjkcraft.network.HoldHeartbeatPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.BlackKnifeManager;
import com.jjkcraft.spell.BlackKnifeStarManager;
import com.jjkcraft.spell.ChannelWatchdog;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.DomainExpansionManager;
import com.jjkcraft.spell.EagleAttackManager;
import com.jjkcraft.spell.EagleFlightManager;
import com.jjkcraft.spell.FugaManager;
import com.jjkcraft.spell.GiantBlueOrbManager;
import com.jjkcraft.spell.GojoSkillManager;
import com.jjkcraft.spell.HollowPurpleManager;
import com.jjkcraft.spell.LimitlessHoldManager;
import com.jjkcraft.spell.MalevolentShrineManager;
import com.jjkcraft.spell.SukunaSlashManager;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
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

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;

public class JjkcraftMod implements ModInitializer {
	public static final String MOD_ID = "jjkcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final Map<UUID, long[]> PLAYER_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> PLAYER_CURVE_SIGN = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> DASH_FALL_IMMUNE_UNTIL = new ConcurrentHashMap<>();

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
		PayloadTypeRegistry.serverboundPlay().register(
			ChannelHollowPurplePayload.TYPE,
			ChannelHollowPurplePayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			HoldHeartbeatPayload.TYPE,
			HoldHeartbeatPayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			M1Payload.TYPE,
			M1Payload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			GuardPayload.TYPE,
			GuardPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			HitstunPayload.TYPE,
			HitstunPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			ActionRejectPayload.TYPE,
			ActionRejectPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			ImpactFramePayload.TYPE,
			ImpactFramePayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			PlayerSpellChannelPayload.TYPE,
			PlayerSpellChannelPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			DomainStatePayload.TYPE,
			DomainStatePayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			DomainBlockCutPayload.TYPE,
			DomainBlockCutPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			CharacterStatePayload.TYPE,
			CharacterStatePayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			EntityCharacterStatePayload.TYPE,
			EntityCharacterStatePayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			SukunaSlashPayload.TYPE,
			SukunaSlashPayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			SukunaHoldPayload.TYPE,
			SukunaHoldPayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			SukunaSlashProjectilePayload.TYPE,
			SukunaSlashProjectilePayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			CuttingDashPayload.TYPE,
			CuttingDashPayload.CODEC
		);
		PayloadTypeRegistry.serverboundPlay().register(
			SpiderCutPayload.TYPE,
			SpiderCutPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			CuttingDashCutPayload.TYPE,
			CuttingDashCutPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			SukunaAnimPayload.TYPE,
			SukunaAnimPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			GojoM1SyncPayload.TYPE,
			GojoM1SyncPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			SukunaM1SyncPayload.TYPE,
			SukunaM1SyncPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			BlackKnifeM1SyncPayload.TYPE,
			BlackKnifeM1SyncPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			BlackKnifeStarAnimPayload.TYPE,
			BlackKnifeStarAnimPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			SukunaM1ImpactPayload.TYPE,
			SukunaM1ImpactPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			GojoSkillAnimPayload.TYPE,
			GojoSkillAnimPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			EagleStatePayload.TYPE,
			EagleStatePayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			EntityEagleFlightPayload.TYPE,
			EntityEagleFlightPayload.CODEC
		);
		PayloadTypeRegistry.clientboundPlay().register(
			EagleActionPayload.TYPE,
			EagleActionPayload.CODEC
		);

		SpiderCutManager.register();
		M1Manager.register();
		ServerPlayNetworking.registerGlobalReceiver(
			M1Payload.TYPE,
			(payload, context) -> context.server().execute(() -> M1Manager.handle(context.player()))
		);

		EagleFlightManager.registerFallDamageProtection();
		BlackKnifeManager.registerFallDamageProtection();
		AttackBlocker.register();
		CuttingDashManager.registerDamageImmunity();
		GuardManager.register();
		ServerPlayNetworking.registerGlobalReceiver(
			GuardPayload.TYPE,
			(payload, context) -> context.server().execute(() -> GuardManager.setGuarding(context.player(), payload.guarding()))
		);

		ServerPlayNetworking.registerGlobalReceiver(
			CastCombatSlotPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				int slot = payload.slotIndex();
				if (slot < 0 || slot >= CombatSpell.SLOT_COUNT) {
					return;
				}
				ServerPlayer player = context.player();
				JjkCharacter ch = PlayerCharacterManager.getCharacter(player);
				if (player.isSpectator() || !ch.canUseSpell(CombatSpell.byCharacterAndSlot(ch, slot))) {
					return;
				}
				handleSpellCast(player, ch, slot, payload.leftClick(), payload.aimDirection());
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			ChannelCombatSlotPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				// Anciens canaux Gojo maintenus désactivés au profit des touches 1-8
				ServerPlayer player = context.player();
				LimitlessHoldManager.stopForPlayer(player);
				GiantBlueOrbManager.stopForPlayer(player);
				HollowPurpleManager.stopForPlayer(player);
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			ChannelHollowPurplePayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				HollowPurpleManager.stopForPlayer(context.player());
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			SukunaHoldPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				ServerPlayer player = context.player();
				if (!CombatSpell.LEGACY_SUKUNA_ATTACKS_ENABLED) {
					return; // anciennes attaques de Sukuna desactivees
				}
				if (player.isSpectator() || PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA) {
					return;
				}
				SukunaSlashManager.broadcastHold(player, payload.holding(), payload.rollAngle());
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			SukunaSlashPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				ServerPlayer player = context.player();
				if (!CombatSpell.LEGACY_SUKUNA_ATTACKS_ENABLED) {
					return; // anciennes attaques de Sukuna desactivees
				}
				if (player.isSpectator() || PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA) {
					return;
				}
				if (payload.mode() == 0) {
					SukunaSlashManager.castCrossX(player);
				} else {
					SukunaSlashManager.castDraggedProjectile(player, payload.ndcX(), payload.ndcY(), payload.rollAngle());
				}
			})
		);

		ServerPlayNetworking.registerGlobalReceiver(
			CuttingDashPayload.TYPE,
			(payload, context) -> context.server().execute(() ->
				CuttingDashManager.handle(context.player())
			)
		);
		ServerPlayNetworking.registerGlobalReceiver(
			SpiderCutPayload.TYPE,
			(payload, context) -> context.server().execute(() ->
				SpiderCutManager.handle(context.player())
			)
		);

		ServerPlayNetworking.registerGlobalReceiver(
			SukunaSlashProjectilePayload.TYPE,
			(payload, context) -> context.server().execute(() ->
				SukunaSlashProjectileManager.handle(context.player())
			)
		);

		ServerPlayNetworking.registerGlobalReceiver(
			HoldHeartbeatPayload.TYPE,
			(payload, context) -> context.server().execute(() -> {
				ServerPlayer player = context.player();
				if (payload.holding() && !player.isSpectator()) {
					ChannelWatchdog.beat(player);
				}
			})
		);

		ServerTickEvents.START_SERVER_TICK.register(server -> {
			DomainExpansionManager.beginTick(server);
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			CombatVitalityManager.tick(server);
			DomainExpansionManager.endTick(server);
			MalevolentShrineManager.tick(server);
			HitstunManager.tick(server);
			GojoSkillManager.tick(server);
			SukunaSlashManager.tick(server);
			FugaManager.tick(server);
			LimitlessHoldManager.tick(server, PLAYER_COOLDOWN_UNTIL);
			GiantBlueOrbManager.tick(server, PLAYER_COOLDOWN_UNTIL);
			HollowPurpleManager.tick(server, PLAYER_COOLDOWN_UNTIL);
			EagleAttackManager.tick(server);
			EagleFlightManager.tick(server);
			BlackKnifeManager.tick(server);
			BlackKnifeStarManager.tick(server);
			tickDashFallProtection(server);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer joining = handler.getPlayer();
			PlayerCharacterManager.syncToPlayer(joining);
			PlayerCharacterManager.syncAllToPlayer(joining);
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
			PlayerCharacterManager.syncToPlayer(newPlayer, !alive)
		);

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			UUID playerId = player.getUUID();
			FugaManager.clear(playerId);
			BlackKnifeStarManager.clear(playerId);
			HitstunManager.clear(server, playerId);
			GuardManager.clear(playerId);
			GojoSkillManager.stopForPlayer(player);
			LimitlessHoldManager.stopForPlayer(player);
			GiantBlueOrbManager.stopForPlayer(player);
			HollowPurpleManager.stopForPlayer(player);
			EagleAttackManager.stopForPlayer(player);
			EagleFlightManager.stopForPlayer(player);
			DomainExpansionManager.stopForPlayer(player);
			MalevolentShrineManager.stopForPlayer(player);
			ChannelWatchdog.forget(playerId);
			OrbSafety.discardOwnedBy(playerId);
			PlayerCharacterManager.broadcastDisconnected(player);
			PlayerCharacterManager.forget(playerId);
			CombatVitalityManager.clear(playerId);
			PLAYER_COOLDOWN_UNTIL.remove(playerId);
			PLAYER_CURVE_SIGN.remove(playerId);
			DASH_FALL_IMMUNE_UNTIL.remove(playerId);
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			SukunaSlashManager.clearPending();
			FugaManager.clearAll();
			BlackKnifeStarManager.clearAll();
			HitstunManager.stopAll(server);
			GojoSkillManager.stopAll(server);
			LimitlessHoldManager.stopAll(server);
			EagleAttackManager.stopAll(server);
			EagleFlightManager.stopAll(server);
			DomainExpansionManager.stopAll(server);
			MalevolentShrineManager.stopAll(server);
			GiantBlueOrbManager.clearAll();
			HollowPurpleManager.clearAll();
			OrbSafety.discardAll();
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			FugaManager.clearAll();
			HitstunManager.clearAll();
			GuardManager.clearAll();
			GojoSkillManager.clearAll();
			LimitlessHoldManager.clearAll();
			EagleAttackManager.clearAll();
			EagleFlightManager.clearAll();
			DomainExpansionManager.clearAll();
			MalevolentShrineManager.clearAll();
			GiantBlueOrbManager.clearAll();
			HollowPurpleManager.clearAll();
			ChannelWatchdog.clearAll();
			OrbSafety.forgetAll();
			PlayerCharacterManager.clearAll();
			CombatVitalityManager.clearAll();
			PLAYER_COOLDOWN_UNTIL.clear();
			PLAYER_CURVE_SIGN.clear();
			DASH_FALL_IMMUNE_UNTIL.clear();
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(buildAnimeCommand());
			dispatcher.register(
				Commands.literal("summon")
					.then(
						Commands.literal("azure_orb")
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
						Commands.literal("crimson_orb")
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
					.then(
						Commands.literal("void_sphere")
							.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
							.executes(context -> {
								CommandSourceStack source = context.getSource();
								Vec3 base = source.getPosition();
								return summonHollowPurple(source, new Vec3(base.x, base.y + 1.5, base.z));
							})
					)
			);
		});

		LOGGER.info("Anime Powers mod initialized.");
	}

	private static LiteralArgumentBuilder<CommandSourceStack> buildAnimeCommand() {
		return Commands.literal("anime")
			.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
			.then(
				Commands.literal("power")
					.then(
						Commands.argument("power", StringArgumentType.word())
							.suggests((context, builder) ->
								SharedSuggestionProvider.suggest(List.of("infinity", "slash", "eagle", "74", "black_knife", "empty"), builder)
							)
							.executes(context -> setJjkCharacter(
								context.getSource(),
								StringArgumentType.getString(context, "power"),
								List.of(context.getSource().getPlayerOrException())
							))
							.then(
								Commands.argument("targets", EntityArgument.players())
									.executes(context -> setJjkCharacter(
										context.getSource(),
										StringArgumentType.getString(context, "power"),
										EntityArgument.getPlayers(context, "targets")
									))
							)
					)
			)
			.then(
				Commands.literal("domain")
					.then(
						Commands.literal("stop")
							.executes(context -> stopTestDomains(context.getSource()))
					)
					.then(
						Commands.literal("infinity")
							.executes(context -> startTestDomain(context.getSource(), false, context.getSource().getPosition()))
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> startTestDomain(
										context.getSource(), false, Vec3Argument.getVec3(context, "pos")
									))
							)
					)
					.then(
						Commands.literal("slash")
							.executes(context -> startTestDomain(context.getSource(), true, context.getSource().getPosition()))
							.then(
								Commands.argument("pos", Vec3Argument.vec3())
									.executes(context -> startTestDomain(
										context.getSource(), true, Vec3Argument.getVec3(context, "pos")
									))
							)
					)
			);
	}

	private static int setJjkCharacter(
		CommandSourceStack source,
		String rawCharacter,
		Collection<ServerPlayer> targets
	) {
		JjkCharacter character = JjkCharacter.fromId(rawCharacter);
		if (character == null) {
			source.sendFailure(Component.translatable("commands.jjkcraft.jjk.unknown", rawCharacter));
			return 0;
		}
		for (ServerPlayer target : targets) {
			PlayerCharacterManager.setCharacter(target, character, PLAYER_COOLDOWN_UNTIL);
		}
		if (targets.size() == 1) {
			ServerPlayer target = targets.iterator().next();
			source.sendSuccess(
				() -> Component.translatable(
					"commands.jjkcraft.jjk.success.single",
					target.getDisplayName(),
					Component.translatable(character.translationKey())
				),
				true
			);
		} else {
			source.sendSuccess(
				() -> Component.translatable(
					"commands.jjkcraft.jjk.success.multiple",
					targets.size(),
					Component.translatable(character.translationKey())
				),
				true
			);
		}
		return targets.size();
	}

	private static void tickDashFallProtection(net.minecraft.server.MinecraftServer server) {
		if (DASH_FALL_IMMUNE_UNTIL.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Long>> it = DASH_FALL_IMMUNE_UNTIL.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Long> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				it.remove();
				continue;
			}
			long nowTick = player.level().getGameTime();
			if (nowTick > entry.getValue()) {
				it.remove();
				continue;
			}
			player.resetFallDistance();
		}
	}

	private static void handleSpellCast(ServerPlayer player, JjkCharacter character, int slot, boolean leftClick, @Nullable Vec3 aimDirection) {
		if (DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		CombatSpell spell = CombatSpell.byCharacterAndSlot(character, slot);
		if (spell == null || spell.isLegacyDisabled() || spell == CombatSpell.SUKUNA_SLASH_PROJECTILE
			|| spell == CombatSpell.SUKUNA_CUTTING_DASH
			|| spell == CombatSpell.SUKUNA_SPIDER_CUT) {
			return; // Slash Projectile et Cutting Dash passent par leur propre paquet
		}
		ServerLevel level = player.level();
		long nowTick = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), nowTick)) {
			return;
		}
		long[] cooldowns = PLAYER_COOLDOWN_UNTIL.computeIfAbsent(player.getUUID(), ignored -> new long[11]);
		boolean isDomainSpell = spell == CombatSpell.DOMAIN_EXPANSION || spell == CombatSpell.SUKUNA_DOMAIN;
		boolean isEagleManeuver = spell == CombatSpell.EAGLE_X || spell == CombatSpell.EAGLE_C || spell == CombatSpell.EAGLE_V;
		if (isEagleManeuver && EagleAttackManager.hasActiveAction(player)) {
			return;
		}
		if (nowTick < cooldowns[slot] && !isDomainSpell) {
			return;
		}
		// Machine à états d'action : refuse un sort qui chevauche l'action en cours (le cooldown n'est pas consommé).
		if (!ActionManager.tryStart(player, spell, nowTick)) {
			return;
		}
		if (!isDomainSpell && spell != CombatSpell.EAGLE_Z && spell != CombatSpell.EAGLE_FLIGHT) {
			int cd = spell.cooldownTicks(leftClick);
			if (DomainExpansionManager.isOwnerInActiveDomain(player.getUUID())) {
				cd = Math.max(2, cd / 2);
			}
			cooldowns[slot] = nowTick + cd;
		}
		Vec3 look = player.getLookAngle();
		Vec3 spawnPos = player.getEyePosition().add(look.scale(1.1)).subtract(0.0, 0.25, 0.0);

		switch (spell) {
			case RED_REPULSE -> GojoSkillManager.startRedRepulse(player);
			case BLUE_GRASP -> GojoSkillManager.startBlueGrasp(player, cooldowns, slot);
			case INFINITY_FLASH -> GojoSkillManager.startInfinityFlash(player);
			case RED_DETONATION -> GojoSkillManager.startRedDetonation(player);
			case BLUE_SINGULARITY -> GojoSkillManager.startBlueSingularity(player);
			case CRIMSON_ORBIT -> GojoSkillManager.startCrimsonOrbit(player);
			case HOLLOW_PURPLE -> GojoSkillManager.startHollowPurple(player);
			case DOMAIN_EXPANSION -> {
				if (DomainExpansionManager.isOwnerInActiveDomain(player.getUUID()) || nowTick >= cooldowns[slot]) {
					DomainExpansionManager.tryActivate(player, PLAYER_COOLDOWN_UNTIL);
				}
			}
			case SUKUNA_DISMANTLE -> {
				if (leftClick) {
					SukunaSlashManager.castCrossX(player);
				}
			}
			case SUKUNA_CLEAVE -> SukunaSlashManager.castCleave(player);
			case SUKUNA_REALITY_SLASH -> SukunaSlashManager.castRealitySlash(player);
			case SUKUNA_FUGA -> FugaManager.startFuga(player);
			case SUKUNA_WORLD_SLASH -> SukunaSlashManager.castWorldCuttingSlash(player);
			case SUKUNA_DOMAIN -> {
				if (MalevolentShrineManager.isOwnerInActiveDomain(player.getUUID()) || nowTick >= cooldowns[slot]) {
					MalevolentShrineManager.tryActivate(player, PLAYER_COOLDOWN_UNTIL);
				}
			}
			case EAGLE_Z -> EagleAttackManager.castFeatherShot(player);
			case EAGLE_X -> EagleAttackManager.castVortex(player);
			case EAGLE_C -> EagleAttackManager.castClawSlam(player);
			case EAGLE_V -> EagleAttackManager.castSupersonicDash(player);
			case EAGLE_FLIGHT -> EagleFlightManager.toggleFlight(player);
			case BLACK_KNIFE_STAR -> BlackKnifeStarManager.startStarAttack(player, aimDirection);
		}
	}

	private static int startTestDomain(CommandSourceStack source, boolean sukuna, Vec3 pos) {
		boolean ok;
		if (sukuna) {
			float yaw = source.getEntity() != null ? source.getEntity().getYRot() : 0.0f;
			ok = MalevolentShrineManager.activateOwnerless(source.getLevel(), pos, yaw);
		} else {
			ok = DomainExpansionManager.activateOwnerless(source.getLevel(), pos);
		}
		if (!ok) {
			source.sendFailure(Component.translatable("commands.jjkcraft.domain.failed"));
			return 0;
		}
		source.sendSuccess(
			() -> Component.translatable(sukuna ? "commands.jjkcraft.domain.started_sukuna" : "commands.jjkcraft.domain.started"),
			true
		);
		return Command.SINGLE_SUCCESS;
	}

	private static int stopTestDomains(CommandSourceStack source) {
		int stopped = DomainExpansionManager.stopOwnerless() + MalevolentShrineManager.stopOwnerless();
		source.sendSuccess(() -> Component.translatable("commands.jjkcraft.domain.stopped", stopped), true);
		return stopped;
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

	private static int summonHollowPurple(CommandSourceStack source, Vec3 pos) {
		ServerLevel level = source.getLevel();
		HollowPurpleEntity orb = new HollowPurpleEntity(ModEntityTypes.HOLLOW_PURPLE, level);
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
