package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.audio.CombatMusicEngine;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.CombatHotbarHud;
import com.jjkcraft.client.combat.CombatModeState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.DomainWorldTour;
import com.jjkcraft.client.combat.ImpactFrameHud;
import com.jjkcraft.client.combat.ImpactFrameState;
import com.jjkcraft.client.combat.MugenClientState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.DomainExpansionEntityRenderer;
import com.jjkcraft.client.render.DomainSlicedBlockClient;
import com.jjkcraft.client.render.GashedBlockEntityRenderer;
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
import com.jjkcraft.client.skilltree.InventoryTabsHandler;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.network.ChannelCombatSlotPayload;
import com.jjkcraft.network.ChannelHollowPurplePayload;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.HoldHeartbeatPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.MugenStatePayload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.spell.CombatSpell;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class JjkcraftClient implements ClientModInitializer {
	public static final KeyMapping.Category JJK_CATEGORY =
		KeyMapping.Category.register(JjkcraftMod.id("combat"));

	private static KeyMapping toggleCombatKey;
	private static boolean giantBlueHolding = false;
	private static boolean giantBlueWaitRelease = false;
	private static int giantBlueHoldTicks = 0;
	private static boolean purpleSentLeft = false;
	private static boolean purpleSentRight = false;
	private static boolean purpleFusionStarted = false;
	private static int purpleFusionTicks = 0;
	private static final int HOLD_HEARTBEAT_PERIOD_TICKS = 4;
	private static int holdHeartbeatTicks = 0;
	private static boolean leftArmed = false;
	private static boolean rightArmed = false;
	private static int lastHoldSlot = -1;
	private static Object lastLocalPlayer = null;

	private static void resetHoldLatches() {
		leftArmed = false;
		rightArmed = false;
		lastHoldSlot = -1;
		holdHeartbeatTicks = 0;
	}

	private static void forceStopAllHolds() {
		ClientSpellChannelState.stopLocal();
		stopGiantBlueHold(false);
		stopHollowPurpleChannel();
		giantBlueWaitRelease = false;
		resetHoldLatches();
	}

	private static void stopGiantBlueHold(boolean applyCooldown) {
		if (!giantBlueHolding) {
			return;
		}
		giantBlueHolding = false;
		giantBlueHoldTicks = 0;
		ClientPlayNetworking.send(new ChannelCombatSlotPayload(CombatSpell.LIMITLESS_MAXIMUM.slotIndex(), false, false));
		if (applyCooldown) {
			CombatModeState.applyChannelReleaseCooldown(CombatSpell.LIMITLESS_MAXIMUM.slotIndex(), false);
		}
	}

	private static void stopHollowPurpleChannel() {
		if (!purpleSentLeft && !purpleSentRight) {
			purpleFusionStarted = false;
			purpleFusionTicks = 0;
			return;
		}
		purpleSentLeft = false;
		purpleSentRight = false;
		purpleFusionStarted = false;
		purpleFusionTicks = 0;
		ClientPlayNetworking.send(new ChannelHollowPurplePayload(false, false, false));
	}

	@Override
	public void onInitializeClient() {
		JjkcraftDomainPipelines.init();
		InventoryTabsHandler.register();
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

		LivingEntityRenderLayerRegistrationCallback.EVENT.register(
			(entityType, entityRenderer, registrationHelper, context) -> {
				if (entityType == EntityTypes.PLAYER
						&& entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
					@SuppressWarnings("unchecked")
					LivingEntityRenderer<?, AvatarRenderState, PlayerModel> typedRenderer =
						(LivingEntityRenderer<?, AvatarRenderState, PlayerModel>)
						(LivingEntityRenderer<?, ?, ?>) avatarRenderer;
					registrationHelper.register(new HandOrbRenderLayer(typedRenderer));
				}
			}
		);

		toggleCombatKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.jjkcraft.toggle_combat_mode",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_R,
			JJK_CATEGORY
		));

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
				boolean wasActive = MugenClientState.isActive();
				MugenClientState.setActive(payload.active());
				if (payload.active() != wasActive && context.client().player != null) {
					context.client().player.sendOverlayMessage(Component.translatable(
						payload.active() ? "hud.jjkcraft.mugen_on" : "hud.jjkcraft.mugen_off"
					));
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

		HudElementRegistry.replaceElement(
			VanillaHudElements.HOTBAR,
			originalHotbar -> (graphics, deltaTracker) -> {
				if (CombatModeState.isCombatModeActive()) {
					CombatHotbarHud.render(graphics, deltaTracker);
				} else {
					originalHotbar.extractRenderState(graphics, deltaTracker);
				}
			}
		);

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (client.player != lastLocalPlayer) {
				lastLocalPlayer = client.player;
				if (client.player != null) {
					forceStopAllHolds();
				}
			}
			if (client.player != null && DomainClientState.isLocalParalyzed()) {
				// Victime du Vide Illimite : completement paralysee
				DomainClientState.applyParalysis(client);
				forceStopAllHolds();
				return;
			}
			if (client.player == null || client.player.isSpectator() || !CombatModeState.isCombatModeActive()
					|| !ClientCharacterState.hasCombatPowers() || !client.player.isAlive() || !client.isWindowActive()) {
				if (CombatModeState.isCombatModeActive() && !ClientCharacterState.hasCombatPowers()) {
					CombatModeState.setCombatModeActive(false);
				}
				SukunaDragState.tick(client, false, 0);
				CombatModeState.releaseVanillaSlot();
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(false);
				stopHollowPurpleChannel();
				giantBlueWaitRelease = false;
				resetHoldLatches();
				return;
			}

			Inventory inventory = client.player.getInventory();
			if (client.gui.screen() != null) {
				CombatModeState.lockVanillaSlot(inventory.getSelectedSlot());
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(true);
				stopHollowPurpleChannel();
				giantBlueWaitRelease = false;
				resetHoldLatches();
				return;
			}

			if (giantBlueHolding || ClientSpellChannelState.isLocalChanneling() || purpleSentLeft || purpleSentRight) {
				if (++holdHeartbeatTicks >= HOLD_HEARTBEAT_PERIOD_TICKS) {
					holdHeartbeatTicks = 0;
					ClientPlayNetworking.send(new HoldHeartbeatPayload(true));
				}
			} else {
				holdHeartbeatTicks = 0;
			}

			int vanillaSlotToRestore = CombatModeState.absorbVanillaHotbarChange(inventory.getSelectedSlot());
			if (vanillaSlotToRestore >= 0) {
				inventory.setSelectedSlot(vanillaSlotToRestore);
			}

			for (int i = 0; i < client.options.keyHotbarSlots.length; i++) {
				boolean triggered = false;
				while (client.options.keyHotbarSlots[i].consumeClick()) {
					triggered = true;
				}
				if (triggered) {
					CombatModeState.selectSlot(i);
				}
			}

			int slot = CombatModeState.getSelectedSpellSlot();
			CombatSpell selectedSpell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slot);
			int leftClicks = 0;
			while (client.options.keyAttack.consumeClick()) {
				leftClicks++;
			}
			int rightClicks = 0;
			while (client.options.keyUse.consumeClick()) {
				rightClicks++;
			}

			if (slot != lastHoldSlot) {
				lastHoldSlot = slot;
				leftArmed = false;
				rightArmed = false;
			}
			boolean leftDown = client.mouseHandler.isLeftPressed() || client.options.keyAttack.isDown();
			boolean rightDown = client.mouseHandler.isRightPressed() || client.options.keyUse.isDown();
			if (leftClicks > 0) {
				leftArmed = true;
			}
			if (rightClicks > 0) {
				rightArmed = true;
			}
			boolean heldLeft = leftDown && leftArmed;
			boolean heldRight = rightDown && rightArmed;
			if (!leftDown) {
				leftArmed = false;
			}
			if (!rightDown) {
				rightArmed = false;
			}

			if (selectedSpell == CombatSpell.SUKUNA_DISMANTLE) {
				stopHollowPurpleChannel();
				stopGiantBlueHold(true);
				ClientSpellChannelState.stopLocal();
				SukunaDragState.tick(client, leftDown, rightClicks);
				client.options.keyAttack.setDown(false);
				client.options.keyUse.setDown(false);
				return;
			}
			SukunaDragState.tick(client, false, 0);

			if (selectedSpell == CombatSpell.HOLLOW_PURPLE) {
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(true);
				giantBlueWaitRelease = false;
				if (ImpactFrameState.isPurpleFreezeActive() && client.player != null) {
					client.player.setDeltaMovement(0.0, 0.0, 0.0);
					client.player.setPos(client.player.xo, client.player.yo, client.player.zo);
				}
				boolean holdingLeft = heldLeft;
				boolean holdingRight = heldRight;
				client.options.keyAttack.setDown(false);
				client.options.keyUse.setDown(false);

				if ((holdingLeft || holdingRight) && CombatModeState.isSlotOnCooldown(slot) && !purpleSentLeft && !purpleSentRight) {
					float sec = CombatModeState.getSlotCooldownTicks(slot) / 20.0f;
					client.player.sendOverlayMessage(
						Component.translatable("hud.jjkcraft.cooldown", String.format("%.1f", sec))
					);
					return;
				}

				if (purpleFusionStarted && (holdingLeft || holdingRight)) {
					purpleFusionTicks++;
				}

				if (holdingLeft != purpleSentLeft || holdingRight != purpleSentRight) {
					purpleSentLeft = holdingLeft;
					purpleSentRight = holdingRight;
					ClientPlayNetworking.send(new ChannelHollowPurplePayload(holdingLeft, holdingRight, false));
					if (holdingLeft && holdingRight && !purpleFusionStarted) {
						purpleFusionStarted = true;
						purpleFusionTicks = 0;
						CombatMusicEngine.notifyOffensiveSpell(true);
						client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.purple_fusion"));
					} else if (holdingLeft && !holdingRight && !purpleFusionStarted) {
						client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.purple_red"));
					} else if (holdingRight && !holdingLeft && !purpleFusionStarted) {
						client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.purple_blue"));
					} else if (!holdingLeft && !holdingRight) {
						if (purpleFusionStarted && purpleFusionTicks >= (com.jjkcraft.entity.HollowPurpleEntity.CONVERGE_TICKS + com.jjkcraft.entity.HollowPurpleEntity.EMERGE_TICKS)) {
							CombatModeState.activateSlot(slot, true);
						}
						purpleFusionStarted = false;
						purpleFusionTicks = 0;
					}
				}
			} else if (selectedSpell == CombatSpell.LIMITLESS_MAXIMUM) {
				stopHollowPurpleChannel();
				ClientSpellChannelState.stopLocal();
				boolean holdingRight = heldRight;
				for (int i = 0; i < leftClicks; i++) {
					if (!giantBlueHolding) {
						castSelectedSpell(client, true);
					}
				}
				client.options.keyAttack.setDown(false);
				client.options.keyUse.setDown(false);
				if (!holdingRight) {
					giantBlueWaitRelease = false;
					if (giantBlueHolding) {
						stopGiantBlueHold(true);
					}
				} else if (!giantBlueWaitRelease) {
					if (!giantBlueHolding) {
						if (CombatModeState.isSlotOnCooldown(slot)) {
							float sec = CombatModeState.getSlotCooldownTicks(slot) / 20.0f;
							client.player.sendOverlayMessage(
								Component.translatable("hud.jjkcraft.cooldown", String.format("%.1f", sec))
							);
							giantBlueWaitRelease = true;
						} else {
							giantBlueHolding = true;
							giantBlueHoldTicks = 0;
							ClientPlayNetworking.send(new ChannelCombatSlotPayload(slot, true, false));
							CombatMusicEngine.notifyOffensiveSpell(false);
							client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.giant_blue"));
						}
					} else {
						giantBlueHoldTicks++;
						if (giantBlueHoldTicks >= BlueOrbEntity.GIANT_MAX_HOLD_TICKS) {
							stopGiantBlueHold(true);
							giantBlueWaitRelease = true;
						}
					}
				}
			} else if (selectedSpell != null && selectedSpell.isChanneled()) {
				stopHollowPurpleChannel();
				stopGiantBlueHold(true);
				giantBlueWaitRelease = false;
				boolean holdingLeft = heldLeft;
				boolean holdingRight = heldRight;
				if (holdingLeft || holdingRight) {
					boolean redMode = holdingLeft;
					if (!ClientSpellChannelState.isLocalChanneling() && CombatModeState.isSlotOnCooldown(slot)) {
						float sec = CombatModeState.getSlotCooldownTicks(slot) / 20.0f;
						client.player.sendOverlayMessage(
							Component.translatable("hud.jjkcraft.cooldown", String.format("%.1f", sec))
						);
					} else {
						ClientSpellChannelState.startOrUpdateLocal(slot, redMode);
						client.player.sendOverlayMessage(Component.translatable(
							redMode ? "hud.jjkcraft.channel_red" : "hud.jjkcraft.channel_blue"
						));
					}
				} else {
					ClientSpellChannelState.stopLocal();
				}
				client.options.keyAttack.setDown(false);
				client.options.keyUse.setDown(false);
			} else {
				stopHollowPurpleChannel();
				stopGiantBlueHold(true);
				giantBlueWaitRelease = false;
				ClientSpellChannelState.stopLocal();
				for (int i = 0; i < leftClicks; i++) {
					castSelectedSpell(client, true);
				}
				client.options.keyAttack.setDown(false);
				for (int i = 0; i < rightClicks; i++) {
					castSelectedSpell(client, false);
				}
			}
		});

		UseBlockCallback.EVENT.register((player, level, hand, hitResult) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);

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

		// pas de contour de bloc dans le domaine, ni dans le monde d'ailleurs (le contour serait celui du bloc vise par le joueur)
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outlineRenderState) ->
			!DomainClientState.isViewerInsideVoidDomain() && !DomainWorldTour.isActive());

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			giantBlueHolding = false;
			giantBlueWaitRelease = false;
			giantBlueHoldTicks = 0;
			purpleSentLeft = false;
			purpleSentRight = false;
			purpleFusionStarted = false;
			resetHoldLatches();
			lastLocalPlayer = null;
			CombatModeState.reset();
			MugenClientState.reset();
			DomainClientState.reset();
			DomainSlicedBlockClient.clear();
			ImpactFrameState.reset();
			SixEyesState.reset();
			ClientCharacterState.reset();
			ClientSukunaAnimState.reset();
			CombatMusicEngine.reset(client);
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			DomainClientState.syncVoidDomainView(client);
			SixEyesState.tick(client);
			CombatModeState.tick();
			ClientSukunaAnimState.tick();
			DomainClientState.tick();

			while (toggleCombatKey.consumeClick()) {
				if (!ClientCharacterState.hasCombatPowers()) {
					CombatModeState.setCombatModeActive(false);
					if (client.player != null) {
						client.player.sendOverlayMessage(Component.translatable("hud.jjkcraft.no_powers_empty"));
					}
					continue;
				}
				CombatModeState.toggleCombatMode();
				if (client.player != null) {
					String key = CombatModeState.isCombatModeActive()
						? "hud.jjkcraft.combat_enabled"
						: "hud.jjkcraft.combat_disabled";
					client.player.sendOverlayMessage(Component.translatable(key));
				}
			}
			CombatMusicEngine.tick(client);
		});
	}

	private static boolean blocksVanillaUse(Player player, Level level) {
		return level.isClientSide() && !player.isSpectator()
			&& (DomainClientState.isLocalParalyzed() || CombatModeState.isCombatModeActive());
	}

	private static void castSelectedSpell(Minecraft client, boolean leftClick) {
		int slot = CombatModeState.getSelectedSpellSlot();
		CombatSpell spell = CombatSpell.byCharacterAndSlot(ClientCharacterState.get(), slot);
		boolean isDomainSpell = spell == CombatSpell.DOMAIN_EXPANSION || spell == CombatSpell.SUKUNA_DOMAIN;
		if (isDomainSpell && DomainClientState.isLocalDomainActive()) {
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, leftClick));
			return;
		}
		boolean casted = CombatModeState.activateSlot(slot, leftClick);
		if (spell == null) {
			client.player.sendOverlayMessage(
				Component.translatable("hud.jjkcraft.empty_slot", slot + 1)
			);
		} else if (!casted) {
			float sec = CombatModeState.getSlotCooldownTicks(slot) / 20.0f;
			client.player.sendOverlayMessage(
				Component.translatable("hud.jjkcraft.cooldown", String.format("%.1f", sec))
			);
		} else {
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, leftClick));
			if (spell == CombatSpell.SUKUNA_CLEAVE) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_CROSS_X, 0.0f);
			} else if (spell == CombatSpell.SUKUNA_WORLD_SLASH) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_PROJECTILE, (float) (Math.PI * 0.5));
			}
			if (!isDomainSpell && spell != CombatSpell.MUGEN && spell != CombatSpell.LIMITLESS_MOBILITY) {
				CombatMusicEngine.notifyOffensiveSpell(spell.isDualInputSpell());
			}
			client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
		}
	}
}
