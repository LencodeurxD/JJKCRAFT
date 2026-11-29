package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.CombatHotbarHud;
import com.jjkcraft.client.combat.CombatModeState;
import com.jjkcraft.client.combat.ImpactFrameHud;
import com.jjkcraft.client.combat.ImpactFrameState;
import com.jjkcraft.client.combat.MugenClientState;
import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.HandOrbRenderLayer;
import com.jjkcraft.client.render.HollowPurpleEntityRenderer;
import com.jjkcraft.client.render.RedOrbEntityRenderer;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.ChannelCombatSlotPayload;
import com.jjkcraft.network.ChannelHollowPurplePayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.MugenStatePayload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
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
		EntityRenderers.register(ModEntityTypes.BLUE_ORB, BlueOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.RED_ORB, RedOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.HOLLOW_PURPLE, HollowPurpleEntityRenderer::new);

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
			ImpactFramePayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ImpactFrameState.trigger(payload.intensity(), payload.phase())
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			PlayerSpellChannelPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientSpellChannelState.onRemoteState(payload.entityId(), payload.active(), payload.redMode())
			)
		);

		// Mugen : l'état n'est envoyé qu'à son propriétaire, pour son propre HUD de combat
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

		HudElementRegistry.attachElementAfter(
			VanillaHudElements.MISC_OVERLAYS,
			JjkcraftMod.id("impact_frame"),
			ImpactFrameHud::render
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
			if (client.player == null || client.player.isSpectator() || !CombatModeState.isCombatModeActive()) {
				CombatModeState.releaseVanillaSlot();
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(false);
				stopHollowPurpleChannel();
				giantBlueWaitRelease = false;
				return;
			}

			Inventory inventory = client.player.getInventory();
			if (client.gui.screen() != null) {
				CombatModeState.lockVanillaSlot(inventory.getSelectedSlot());
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(true);
				stopHollowPurpleChannel();
				giantBlueWaitRelease = false;
				return;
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
			CombatSpell selectedSpell = CombatSpell.bySlot(slot);

			if (selectedSpell == CombatSpell.HOLLOW_PURPLE) {
				ClientSpellChannelState.stopLocal();
				stopGiantBlueHold(true);
				giantBlueWaitRelease = false;

				if (ImpactFrameState.isPurpleFreezeActive() && client.player != null) {
					client.player.setDeltaMovement(0.0, 0.0, 0.0);
					client.player.setPos(client.player.xo, client.player.yo, client.player.zo);
				}

				boolean holdingLeft = client.mouseHandler.isLeftPressed() || client.options.keyAttack.isDown();
				boolean holdingRight = client.mouseHandler.isRightPressed() || client.options.keyUse.isDown();

				while (client.options.keyAttack.consumeClick()) {}
				while (client.options.keyUse.consumeClick()) {}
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
				boolean holdingRight = client.mouseHandler.isRightPressed() || client.options.keyUse.isDown();
				while (client.options.keyUse.consumeClick()) {}
				while (client.options.keyAttack.consumeClick()) {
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
				boolean holdingLeft = client.mouseHandler.isLeftPressed() || client.options.keyAttack.isDown();
				boolean holdingRight = client.mouseHandler.isRightPressed() || client.options.keyUse.isDown();
				while (client.options.keyAttack.consumeClick()) {}
				while (client.options.keyUse.consumeClick()) {}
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
				while (client.options.keyAttack.consumeClick()) {
					castSelectedSpell(client, true);
				}
				client.options.keyAttack.setDown(false);
				while (client.options.keyUse.consumeClick()) {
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

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			giantBlueHolding = false;
			giantBlueWaitRelease = false;
			giantBlueHoldTicks = 0;
			purpleSentLeft = false;
			purpleSentRight = false;
			purpleFusionStarted = false;
			CombatModeState.reset();
			MugenClientState.reset();
			ImpactFrameState.reset();
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			CombatModeState.tick();
			while (toggleCombatKey.consumeClick()) {
				CombatModeState.toggleCombatMode();
				if (client.player != null) {
					String key = CombatModeState.isCombatModeActive()
						? "hud.jjkcraft.combat_enabled"
						: "hud.jjkcraft.combat_disabled";
					client.player.sendOverlayMessage(Component.translatable(key));
				}
			}
		});
	}

	private static boolean blocksVanillaUse(Player player, Level level) {
		return level.isClientSide() && CombatModeState.isCombatModeActive() && !player.isSpectator();
	}

	private static void castSelectedSpell(Minecraft client, boolean leftClick) {
		int slot = CombatModeState.getSelectedSpellSlot();
		boolean casted = CombatModeState.activateSlot(slot, leftClick);
		CombatSpell spell = CombatSpell.bySlot(slot);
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
			client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
		}
	}
}