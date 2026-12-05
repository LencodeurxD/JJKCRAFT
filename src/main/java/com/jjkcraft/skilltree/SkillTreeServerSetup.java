package com.jjkcraft.skilltree;

import com.jjkcraft.network.SkillTreePayloads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Point d'entrée serveur Fabric (chargé automatiquement via fabric.mod.json ou appelé depuis JjkcraftMod.onInitialize()).
 */
public final class SkillTreeServerSetup implements ModInitializer {
	private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

	public SkillTreeServerSetup() {}

	@Override
	public void onInitialize() {
		initialize();
	}

	public static void initialize() {
		if (!INITIALIZED.compareAndSet(false, true)) {
			return;
		}
		// 1. Enregistrement des paquets Fabric 26.3
		SkillTreePayloads.registerAll();

		// 2. Receivers serveur
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.UnlockSkillNodePayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> PlayerSkillTreeManager.tryUnlock(ctx.player(), payload.categoryId(), payload.nodeId()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.BodyDashPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> BodyCombatMechanics.handleDash(ctx.player(), payload.nearWall()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.BodyBlockPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> BodyCombatMechanics.setBlocking(ctx.player(), payload.blocking()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.BodyPunchSweepPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> BodyCombatMechanics.handlePunchSweep(ctx.player()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.BodyShockwavePayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> BodyCombatMechanics.handleShockwaveInput(ctx.player(), payload.slamDown()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.ToggleOccultControlPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> OccultEnergyMechanics.toggleControl(ctx.player()))
		);
		ServerPlayNetworking.registerGlobalReceiver(SkillTreePayloads.ToggleSimpleDomainPayload.TYPE, (payload, ctx) ->
			ctx.server().execute(() -> OccultEnergyMechanics.toggleSimpleDomain(ctx.player()))
		);

		// 3. Événements & Boucle serveur
		BodyCombatMechanics.registerEvents();

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			BodyCombatMechanics.tickServer(server);
			OccultEnergyMechanics.tickServer(server);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			PlayerSkillTreeManager.ensureInitialized(player.getUUID());
			BodyCombatMechanics.refreshAttributes(player);
			OccultEnergyMechanics.refreshAttributes(player);
			PlayerSkillTreeManager.syncToPlayer(player);
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			BodyCombatMechanics.refreshAttributes(newPlayer);
			OccultEnergyMechanics.refreshAttributes(newPlayer);
			PlayerSkillTreeManager.syncToPlayer(newPlayer);
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (damageSource.getEntity() instanceof ServerPlayer killer) {
				PlayerSkillTreeManager.grantPoints(killer, 1);
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			BodyCombatMechanics.forget(handler.getPlayer().getUUID());
		});
	}
}
