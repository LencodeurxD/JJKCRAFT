package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.audio.CombatMusicEngine;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.AbilityState;
import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.BattleReticleHud;
import com.jjkcraft.client.combat.BloxFruitsHud;
import com.jjkcraft.client.combat.ClientActionState;
import com.jjkcraft.client.combat.ClientHitstunState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.DomainWorldTour;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.combat.ImpactFrameHud;
import com.jjkcraft.client.combat.ImpactFrameState;
import com.jjkcraft.client.combat.MugenClientState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.DomainExpansionEntityRenderer;
import com.jjkcraft.client.render.DomainSlicedBlockClient;
import com.jjkcraft.client.render.EagleFeatherEntityRenderer;
import com.jjkcraft.client.render.EagleVfxEntityRenderer;
import com.jjkcraft.client.render.EagleWingKinematics;
import com.jjkcraft.client.render.EagleWingsRenderLayer;
import com.jjkcraft.client.render.GashedBlockEntityRenderer;
import com.jjkcraft.client.render.Character74GownRenderLayer;
import com.jjkcraft.client.render.HandOrbRenderLayer;
import com.jjkcraft.client.render.HollowPurpleEntityRenderer;
import com.jjkcraft.client.render.JjkcraftDomainPipelines;
import com.jjkcraft.client.render.MalevolentShrineEntityRenderer;
import com.jjkcraft.client.render.RedOrbEntityRenderer;
import com.jjkcraft.client.render.SeveredCorpseEntityRenderer;
import com.jjkcraft.client.render.SlicedBlockEntityRenderer;
import com.jjkcraft.client.render.SukunaDomainSlashEntityRenderer;
import com.jjkcraft.client.render.SukunaSlashEntityRenderer;
import com.jjkcraft.client.sixeyes.SixEyesHud;
import com.jjkcraft.client.sixeyes.SixEyesState;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.network.HitstunPayload;
import com.jjkcraft.network.M1Payload;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.network.EntityCharacterStatePayload;
import com.jjkcraft.network.ChannelCombatSlotPayload;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.network.EagleStatePayload;
import com.jjkcraft.network.EntityEagleFlightPayload;
import com.jjkcraft.network.HoldHeartbeatPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.MugenStatePayload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.EagleMovementHelper;
import com.jjkcraft.spell.LimitlessHoldManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

public class JjkcraftClient implements ClientModInitializer {
	public static final KeyMapping.Category ANIME_CATEGORY =
			KeyMapping.Category.register(JjkcraftMod.id("powers"));

	private static final int MOVE_COUNT = AbilityState.SLOT_COUNT;
	private static final int HOLD_THRESHOLD_TICKS = 3; // 150 ms : court = Rouge/Gauche, maintien = Bleu/Droit (beaucoup plus rapide)
	private static final int HOLD_HEARTBEAT_PERIOD_TICKS = 4;

	private static final KeyMapping[] moveKeys = new KeyMapping[MOVE_COUNT];
	/** Modificateur (Alt gauche) : touche + Alt = variante bleue, instantanée. Remplace l'ancien maintien de 150 ms. */
	private static KeyMapping altKey;
	/** Slot dont la variante "maintien" est en cours (mode Battleground), -1 si aucun. */
	private static int battleHoldSlot = -1;
	private static final boolean[] keyArmed = new boolean[MOVE_COUNT];
	private static final int[] keyHoldTicks = new int[MOVE_COUNT];
	private static final boolean[] keyHoldTriggered = new boolean[MOVE_COUNT];

	private static int zBlueHoldTicks = 0;
	private static boolean giantBlueHolding = false;
	private static int giantBlueHoldTicks = 0;
	private static boolean slashDragHolding = false;
	private static int holdHeartbeatTicks = 0;
	private static Object lastLocalPlayer = null;

	public static String getMoveKeyLabel(int slotIndex, String fallback) {
		if (slotIndex < 0 || slotIndex >= MOVE_COUNT || moveKeys[slotIndex] == null) {
			return fallback;
		}
		String label = moveKeys[slotIndex].getTranslatedKeyMessage().getString();
		if (label == null || label.isBlank()) {
			return fallback;
		}
		return label.toUpperCase(Locale.ROOT);
	}

	private static void resetKeyLatches() {
		for (int i = 0; i < MOVE_COUNT; i++) {
			keyArmed[i] = false;
			keyHoldTicks[i] = 0;
			keyHoldTriggered[i] = false;
		}
		zBlueHoldTicks = 0;
		holdHeartbeatTicks = 0;
		battleHoldSlot = -1;
		ClientActionState.clearBuffer();
	}

	private static void forceStopAllHolds() {
		ClientSpellChannelState.stopLocal();
		stopGiantBlueHold(false);
		slashDragHolding = false;
		resetKeyLatches();
	}

	private static void stopGiantBlueHold(boolean applyCooldown) {
		if (!giantBlueHolding) {
			return;
		}
		giantBlueHolding = false;
		giantBlueHoldTicks = 0;
		ClientPlayNetworking.send(new ChannelCombatSlotPayload(CombatSpell.LIMITLESS_MAXIMUM.slotIndex(), false, false));
		if (applyCooldown) {
			AbilityState.applyChannelReleaseCooldown(CombatSpell.LIMITLESS_MAXIMUM.slotIndex(), false);
		}
	}

	@Override
	public void onInitializeClient() {
		JjkcraftDomainPipelines.init();

		EntityRenderers.register(ModEntityTypes.BLUE_ORB, BlueOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.RED_ORB, RedOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.HOLLOW_PURPLE, HollowPurpleEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.DOMAIN_EXPANSION, DomainExpansionEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.SUKUNA_SLASH, SukunaSlashEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.SEVERED_CORPSE, SeveredCorpseEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.SLICED_BLOCK, SlicedBlockEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.GASHED_BLOCK, GashedBlockEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.MALEVOLENT_SHRINE, MalevolentShrineEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.SUKUNA_DOMAIN_SLASH, SukunaDomainSlashEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.EAGLE_FEATHER, EagleFeatherEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.EAGLE_VFX, EagleVfxEntityRenderer::new);

		LivingEntityRenderLayerRegistrationCallback.EVENT.register(
				(entityType, entityRenderer, registrationHelper, context) -> {
					if (entityType == EntityTypes.PLAYER
							&& entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
						@SuppressWarnings("unchecked")
						LivingEntityRenderer<?, AvatarRenderState, PlayerModel> typedRenderer =
								(LivingEntityRenderer<?, AvatarRenderState, PlayerModel>)
										(LivingEntityRenderer<?, ?, ?>) avatarRenderer;
						registrationHelper.register(new HandOrbRenderLayer(typedRenderer));
						registrationHelper.register(new Character74GownRenderLayer(typedRenderer));
						registrationHelper.register(new EagleWingsRenderLayer(typedRenderer));
					}
				}
		);

		int[] defaultKeys = {
				InputConstants.KEY_Z,
				InputConstants.KEY_X,
				InputConstants.KEY_C,
				InputConstants.KEY_V,
				InputConstants.KEY_F
		};
		String[] keyNames = {
				"key.jjkcraft.move_z",
				"key.jjkcraft.move_x",
				"key.jjkcraft.move_c",
				"key.jjkcraft.move_v",
				"key.jjkcraft.move_f"
		};
		for (int i = 0; i < MOVE_COUNT; i++) {
			moveKeys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping(
					keyNames[i],
					InputConstants.Type.KEYBOARD,
					defaultKeys[i],
					ANIME_CATEGORY
			));
		}

		// 342 = GLFW_KEY_LEFT_ALT
		altKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.jjkcraft.move_alt",
				InputConstants.Type.KEYBOARD,
				342,
				ANIME_CATEGORY
		));

		ClientPlayNetworking.registerGlobalReceiver(
				ActionRejectPayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					ClientActionState.onServerReject();
					AbilityState.clearSlotCooldown(payload.slotIndex());
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				HitstunPayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					ClientHitstunState.start(payload.ticks());
					forceStopAllHolds();
					ClientActionState.reset();
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				CharacterStatePayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					JjkCharacter character = JjkCharacter.fromId(payload.characterId());
					ClientCharacterState.setCharacter(character != null ? character : JjkCharacter.EMPTY);
					if (!ClientCharacterState.hasCombatPowers()) {
						forceStopAllHolds();
					}
				})
		);
		ClientPlayNetworking.registerGlobalReceiver(
				EntityCharacterStatePayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					JjkCharacter character = JjkCharacter.fromId(payload.characterId());
					ClientCharacterState.setEntityCharacter(payload.entityId(), character != null ? character : JjkCharacter.EMPTY);
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				ImpactFramePayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						ImpactFrameState.trigger(payload.intensity(), payload.phase())
				)
		);

		ClientPlayNetworking.registerGlobalReceiver(
				SukunaAnimPayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						ClientSukunaAnimState.onRemoteAnim(payload.entityId(), payload.animMode(), payload.rollAngle(), payload.holding())
				)
		);

		ClientPlayNetworking.registerGlobalReceiver(
				PlayerSpellChannelPayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						ClientSpellChannelState.onRemoteState(payload.entityId(), payload.active(), payload.redMode())
				)
		);

		ClientPlayNetworking.registerGlobalReceiver(
				MugenStatePayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					boolean wasBroken = MugenClientState.isBroken();
					boolean wasActive = MugenClientState.isActive();
					MugenClientState.setState(payload.active(), payload.gauge(), payload.brokenTicks());
					if (context.client().player != null) {
						if (payload.brokenTicks() > 0 && !wasBroken) {
							context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.mugen_broken"));
						} else if (wasBroken && payload.active() && !wasActive) {
							context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.mugen_on"));
						}
					}
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				DomainStatePayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					boolean wasActive = DomainClientState.isLocalDomainActive();
					DomainClientState.onPayload(payload);
					if (DomainClientState.isLocalDomainActive() && !wasActive && context.client().player != null) {
						String key = DomainClientState.isLocalSukunaDomain()
								? "hud.jjkcraft.sukuna_domain_active"
								: "hud.jjkcraft.domain_active";
						context.client().player.sendOverlayMessage(Component.translatable(key));
					}
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				DomainBlockCutPayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						DomainSlicedBlockClient.enqueueCuts(payload)
				)
		);

		ClientPlayNetworking.registerGlobalReceiver(
				EagleStatePayload.TYPE,
				(payload, context) -> context.client().execute(() -> {
					EagleClientState.setLocalState(payload.flying(), payload.feather());
					if (context.client().player != null) {
						switch (payload.reason()) {
							case EagleStatePayload.REASON_ON ->
									context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.eagle_flight_on"));
							case EagleStatePayload.REASON_OFF ->
									context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.eagle_flight_off"));
							case EagleStatePayload.REASON_LIQUID ->
									context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.eagle_liquid"));
							case EagleStatePayload.REASON_EMPTY ->
									context.client().player.sendOverlayMessage(Component.translatable("hud.jjkcraft.eagle_no_feather"));
							default -> { }
						}
					}
				})
		);

		ClientPlayNetworking.registerGlobalReceiver(
				EntityEagleFlightPayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						EagleClientState.setRemoteFlying(payload.entityId(), payload.flying())
				)
		);

		ClientPlayNetworking.registerGlobalReceiver(
				EagleActionPayload.TYPE,
				(payload, context) -> context.client().execute(() ->
						EagleClientState.onActionPayload(payload)
				)
		);

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				JjkcraftMod.id("six_eyes"),
				SixEyesHud::render
		);

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				JjkcraftMod.id("impact_frame"),
				ImpactFrameHud::render
		);

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				JjkcraftMod.id("domain_frame_reset"),
				(graphics, deltaTracker) -> DomainSlicedBlockClient.beginFrame()
		);

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				JjkcraftMod.id("battle_reticle"),
				BattleReticleHud::render
		);

		// Mode infini : la barre d'objets (hotbar) n'est plus dessinée
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, deltaTracker) -> {
			if (!BattleCameraController.isActive(Minecraft.getInstance())) {
				renderOriginalHudElement(original, graphics, deltaTracker);
			}
		});
		// Mode infini : le petit message au-dessus de la hotbar (nom de l'objet tenu) est caché aussi
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, original -> (graphics, deltaTracker) -> {
			if (!BattleCameraController.isActive(Minecraft.getInstance())) {
				renderOriginalHudElement(original, graphics, deltaTracker);
			}
		});

		HudElementRegistry.attachElementAfter(
				VanillaHudElements.HOTBAR,
				JjkcraftMod.id("blox_fruits_hud"),
				BloxFruitsHud::render
		);

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			lockInventoryAndHotbar(client);
			ClientActionState.tick();
			ClientHitstunState.tick(client);
			if (client.player != lastLocalPlayer) {
				lastLocalPlayer = client.player;
				if (client.player != null) {
					forceStopAllHolds();
				}
			}

			if (client.player != null && DomainClientState.isLocalParalyzed()) {
				DomainClientState.applyParalysis(client);
				SukunaDragState.tick(client, false);
				forceStopAllHolds();
				return;
			}

			if (client.player == null || client.player.isSpectator()
					|| !ClientCharacterState.hasCombatPowers()
					|| !client.player.isAlive() || !client.isWindowActive()) {
				SukunaDragState.tick(client, false);
				forceStopAllHolds();
				return;
			}

			if (client.gui.screen() != null) {
				SukunaDragState.tick(client, false);
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(true);
				slashDragHolding = false;
				resetKeyLatches();
				return;
			}

			if (giantBlueHolding || ClientSpellChannelState.isLocalChanneling()) {
				if (++holdHeartbeatTicks >= HOLD_HEARTBEAT_PERIOD_TICKS) {
					holdHeartbeatTicks = 0;
					ClientPlayNetworking.send(new HoldHeartbeatPayload(true));
				}
			} else {
				holdHeartbeatTicks = 0;
			}

			if (EagleClientState.isLocalEagleFlying()) {
				client.options.keySprint.setDown(false);
				client.player.setSprinting(false);
			}

			JjkCharacter activeChar = ClientCharacterState.get();
			if (activeChar == JjkCharacter.GOJO) {
				tickBattleInput(client);
			} else {
				for (int slot = 0; slot < MOVE_COUNT; slot++) {
					KeyMapping key = moveKeys[slot];
					int clicks = 0;
					while (key.consumeClick()) {
						clicks++;
					}
					boolean down = key.isDown();
					CombatSpell spell = CombatSpell.byCharacterAndSlot(activeChar, slot);

					if (spell == null) {
						keyArmed[slot] = false;
						keyHoldTicks[slot] = 0;
						keyHoldTriggered[slot] = false;
						continue;
					}

					if (!spell.hasHoldVariant()) {
						if (clicks > 0) {
							castSpell(client, spell, true);
						}
						continue;
					}

					if (clicks > 0 && !keyArmed[slot]) {
						keyArmed[slot] = true;
						keyHoldTicks[slot] = 0;
						keyHoldTriggered[slot] = false;
					}

					if (keyArmed[slot]) {
						if (down) {
							keyHoldTicks[slot]++;
							if (!keyHoldTriggered[slot]) {
								if (keyHoldTicks[slot] >= HOLD_THRESHOLD_TICKS) {
									keyHoldTriggered[slot] = true;
									onHoldStart(client, spell);
								}
							} else {
								onHoldTick(client, spell);
							}
						} else {
							if (!keyHoldTriggered[slot]) {
								castSpell(client, spell, true);
							} else {
								onHoldRelease(client, spell);
							}
							keyArmed[slot] = false;
							keyHoldTicks[slot] = 0;
							keyHoldTriggered[slot] = false;
						}
					}
				}

			}

			SukunaDragState.tick(client, slashDragHolding);
		});

		// Mode infini : on ne peut ni poser ni utiliser de blocs / objets (le clic gauche est géré plus bas)
		UseBlockCallback.EVENT.register((player, level, hand, hitResult) ->
				blocksVanillaUse(player, level) || blocksBuildingInBattle(level)
						? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) ->
				blocksVanillaUse(player, level) || blocksBuildingInBattle(level)
						? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) ->
				blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		// Pas de destruction de map en mode Battleground : le clic gauche ne casse plus de blocs
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
				level.isClientSide() && BattleCameraController.isActive(Minecraft.getInstance())
						? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (level.isClientSide() && DomainClientState.isLocalParalyzed()) {
				return InteractionResult.FAIL;
			}
			if (level.isClientSide() && !player.isCreative() && !player.isSpectator()
					&& entity instanceof LivingEntity living && living.isAlive()) {
				CombatMusicEngine.notifyPlayerAttack(living);
			}
			return InteractionResult.PASS;
		});

		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outlineRenderState) ->
				!DomainClientState.isViewerInsideVoidDomain() && !DomainWorldTour.isActive());

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			giantBlueHolding = false;
			giantBlueHoldTicks = 0;
			slashDragHolding = false;
			resetKeyLatches();
			lastLocalPlayer = null;
			BattleCameraController.reset(client);
			AbilityState.reset();
			ClientActionState.reset();
			ClientHitstunState.reset();
			MugenClientState.reset();
			EagleClientState.reset();
			EagleWingKinematics.clearAll();
			DomainClientState.reset();
			DomainSlicedBlockClient.clear();
			ImpactFrameState.reset();
			SixEyesState.reset();
			ClientCharacterState.reset();
			ClientSukunaAnimState.reset();
			CombatMusicEngine.reset(client);
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			BattleCameraController.tick(client);
			DomainClientState.syncVoidDomainView(client);
			EagleClientState.tick(client);
			SixEyesState.tick(client);
			AbilityState.tick();
			ClientSukunaAnimState.tick();
			DomainClientState.tick();
			CombatMusicEngine.tick(client);
		});
	}

	/**
	 * Entrée "Battleground" (Gojo) : plus d'ambiguïté tap/maintien.
	 * Touche seule = variante rouge, instantanée. Alt + touche = variante bleue, instantanée.
	 * Les appuis passent par un tampon de 4 ticks et par la machine à états d'action.
	 */
	private static void tickBattleInput(Minecraft client) {
		if (ClientHitstunState.isStunned()) {
			// Touché : on avale les entrées (le clic gauche aussi, pour qu'il ne reste pas "en attente")
			while (client.options.keyAttack.consumeClick()) {
			}
			for (int i = 0; i < MOVE_COUNT; i++) {
				while (moveKeys[i].consumeClick()) {
				}
			}
			ClientActionState.clearBuffer();
			return;
		}
		// 1. Maintien en cours (canalisation bleue) : suit la touche
		if (battleHoldSlot >= 0) {
			CombatSpell held = CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, battleHoldSlot);
			if (held == null || !moveKeys[battleHoldSlot].isDown()) {
				if (held != null) {
					onHoldRelease(client, held);
				}
				battleHoldSlot = -1;
			} else {
				onHoldTick(client, held);
			}
		}

		// 2. Nouveaux appuis -> tampon
		boolean alt = altKey != null && altKey.isDown();
		for (int slot = 0; slot < MOVE_COUNT; slot++) {
			KeyMapping key = moveKeys[slot];
			int clicks = 0;
			while (key.consumeClick()) {
				clicks++;
			}
			if (clicks > 0 && CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, slot) != null) {
				ClientActionState.buffer(slot, alt);
			}
		}

		// Clic gauche = M1. On le consomme ici avant le jeu : plus d'attaque vanilla (cooldown d'arme, etc.)
		int attackClicks = 0;
		while (client.options.keyAttack.consumeClick()) {
			attackClicks++;
		}
		if (attackClicks > 0) {
			ClientActionState.buffer(ClientActionState.M1_SLOT, false);
		}

		// 3. Exécute l'appui en attente dès que cooldown + machine à états le permettent
		if (!ClientActionState.hasBuffered()) {
			return;
		}
		int slot = ClientActionState.bufferedSlot();
		boolean useAlt = ClientActionState.bufferedAlt();
		if (slot == ClientActionState.M1_SLOT) {
			if (!ClientActionState.tryStartM1()) {
				return; // coup précédent pas encore enchaînable : l'appui reste en attente
			}
			ClientActionState.clearBuffer();
			ClientPlayNetworking.send(new M1Payload());
			client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			return;
		}
		CombatSpell spell = CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, slot);
		if (spell == null) {
			ClientActionState.clearBuffer();
			return;
		}
		boolean holdVariant = useAlt
				&& (spell == CombatSpell.INFINITE_PULSE || spell == CombatSpell.LIMITLESS_MAXIMUM);
		if (holdVariant && battleHoldSlot >= 0) {
			return; // une autre canalisation tient encore : on attend (ou le tampon expire)
		}
		boolean domainSpell = spell == CombatSpell.DOMAIN_EXPANSION;
		if (!domainSpell && AbilityState.isSlotOnCooldown(slot)) {
			if (AbilityState.getSlotCooldownTicks(slot) > ClientActionState.BUFFER_TICKS) {
				notifyCooldown(client, slot);
				ClientActionState.clearBuffer();
			}
			return; // cooldown bientôt fini : l'appui reste en attente
		}
		if (!ClientActionState.tryStart(spell)) {
			return; // action en cours non annulable pour l'instant : l'appui reste en attente
		}
		ClientActionState.clearBuffer();
		if (holdVariant) {
			battleHoldSlot = slot;
			onHoldStart(client, spell);
		} else {
			boolean red = !useAlt || !spell.hasHoldVariant();
			castSpell(client, spell, red);
		}
	}

	private static void onHoldStart(Minecraft client, CombatSpell spell) {
		int slot = spell.slotIndex();
		if (spell == CombatSpell.INFINITE_PULSE) {
			if (AbilityState.isSlotOnCooldown(slot)) {
				notifyCooldown(client, slot);
				return;
			}
			zBlueHoldTicks = 0;
			ClientSpellChannelState.startOrUpdateLocal(slot, false);
			client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.channel_blue"));
		} else if (spell == CombatSpell.INFINITE_PROJECTILE) {
			castSpell(client, spell, false);
		} else if (spell == CombatSpell.LIMITLESS_MAXIMUM) {
			if (AbilityState.isSlotOnCooldown(slot)) {
				notifyCooldown(client, slot);
				return;
			}
			giantBlueHolding = true;
			giantBlueHoldTicks = 0;
			ClientPlayNetworking.send(new ChannelCombatSlotPayload(slot, true, false));
			CombatMusicEngine.notifyOffensiveSpell(false);
			client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.giant_blue"));
		} else if (spell == CombatSpell.LIMITLESS_MOBILITY) {
			castSpell(client, spell, false);
		} else if (spell == CombatSpell.SUKUNA_DISMANTLE) {
			slashDragHolding = true;
		}
	}

	private static void onHoldTick(Minecraft client, CombatSpell spell) {
		if (spell == CombatSpell.INFINITE_PULSE) {
			if (ClientSpellChannelState.isLocalChanneling()) {
				zBlueHoldTicks++;
				if (zBlueHoldTicks >= LimitlessHoldManager.MAX_HOLD_TICKS) {
					ClientSpellChannelState.stopLocal();
					zBlueHoldTicks = 0;
				}
			}
		} else if (spell == CombatSpell.LIMITLESS_MAXIMUM) {
			if (giantBlueHolding) {
				giantBlueHoldTicks++;
				if (giantBlueHoldTicks >= BlueOrbEntity.GIANT_MAX_HOLD_TICKS) {
					stopGiantBlueHold(true);
				}
			}
		}
	}

	private static void onHoldRelease(Minecraft client, CombatSpell spell) {
		if (spell == CombatSpell.INFINITE_PULSE) {
			ClientSpellChannelState.stopLocal();
			zBlueHoldTicks = 0;
		} else if (spell == CombatSpell.LIMITLESS_MAXIMUM) {
			stopGiantBlueHold(true);
		} else if (spell == CombatSpell.SUKUNA_DISMANTLE) {
			slashDragHolding = false;
		}
	}

	/** Vrai en mode infini : plus de pose de blocs ni d'utilisation d'objets (côté client). */
	private static boolean blocksBuildingInBattle(Level level) {
		return level.isClientSide() && BattleCameraController.isActive(Minecraft.getInstance());
	}

	/** Slot de la hotbar figé tant que le mode infini est actif, -1 sinon. */
	private static int lockedHotbarSlot = -1;

	/**
	 * Mode infini : inventaire et hotbar désactivés.
	 * Les touches (inventaire, 1 à 9, échange de main, jeter) sont avalées, et la molette est annulée
	 * en remettant le slot d'origine à chaque tick.
	 */
	private static void lockInventoryAndHotbar(Minecraft client) {
		if (!BattleCameraController.isActive(client)) {
			lockedHotbarSlot = -1;
			return;
		}
		while (client.options.keyInventory.consumeClick()) {
		}
		while (client.options.keySwapOffhand.consumeClick()) {
		}
		while (client.options.keyDrop.consumeClick()) {
		}
		for (KeyMapping key : client.options.keyHotbarSlots) {
			while (key.consumeClick()) {
			}
		}
		Inventory inventory = client.player.getInventory();
		if (lockedHotbarSlot < 0) {
			lockedHotbarSlot = inventory.getSelectedSlot();
		} else if (inventory.getSelectedSlot() != lockedHotbarSlot) {
			inventory.setSelectedSlot(lockedHotbarSlot);
		}
	}

	private static Method hudElementRenderMethod;

	/**
	 * Dessine l'élément de HUD d'origine du jeu. On retrouve sa méthode par réflexion (HudElement n'en a
	 * qu'une) pour ne pas dépendre de son nom, qui change selon les versions de Fabric.
	 */
	private static void renderOriginalHudElement(HudElement original, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		try {
			if (hudElementRenderMethod == null) {
				for (Method method : HudElement.class.getMethods()) {
					if (Modifier.isAbstract(method.getModifiers())) {
						hudElementRenderMethod = method;
						break;
					}
				}
			}
			if (hudElementRenderMethod != null) {
				hudElementRenderMethod.invoke(original, graphics, deltaTracker);
			}
		} catch (ReflectiveOperationException e) {
			// En cas d'échec, on n'affiche simplement pas la hotbar plutôt que de planter le jeu
		}
	}

	private static boolean blocksVanillaUse(Player player, Level level) {
		return level.isClientSide() && !player.isSpectator() && DomainClientState.isLocalParalyzed();
	}

	private static void notifyCooldown(Minecraft client, int slot) {
		float sec = AbilityState.getSlotCooldownTicks(slot) / 20.0f;
		client.player.sendOverlayMessage(
				Component.translatable("hud.jjkcraft.cooldown", String.format(Locale.ROOT, "%.1f", sec))
		);
	}

	private static void castSpell(Minecraft client, CombatSpell spell, boolean shortTapRed) {
		int slot = spell.slotIndex();
		if (spell == CombatSpell.EAGLE_Z && EagleClientState.getFeather() < EagleMovementHelper.FEATHER_SHOT_COST) {
			client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.eagle_no_feather"));
			return;
		}
		if ((spell == CombatSpell.EAGLE_X || spell == CombatSpell.EAGLE_C
				|| spell == CombatSpell.EAGLE_V || spell == CombatSpell.EAGLE_FLIGHT)
				&& EagleClientState.isActionLocked()) {
			return;
		}
		boolean isDomainSpell = spell == CombatSpell.DOMAIN_EXPANSION || spell == CombatSpell.SUKUNA_DOMAIN;
		if (isDomainSpell && DomainClientState.isLocalDomainActive()) {
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, shortTapRed));
			return;
		}
		boolean casted = AbilityState.activateSlot(slot, shortTapRed);
		if (!casted) {
			notifyCooldown(client, slot);
		} else {
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, shortTapRed));
			if (spell == CombatSpell.SUKUNA_CLEAVE) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_CROSS_X, 0.0f);
			} else if (spell == CombatSpell.SUKUNA_WORLD_SLASH) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_PROJECTILE, (float) (Math.PI * 0.5));
			}
			if (!isDomainSpell && spell != CombatSpell.LIMITLESS_MOBILITY && spell != CombatSpell.EAGLE_FLIGHT) {
				CombatMusicEngine.notifyOffensiveSpell(false);
			}
			if (spell != CombatSpell.EAGLE_FLIGHT && spell != CombatSpell.EAGLE_Z) {
				client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
			}
		}
	}
}