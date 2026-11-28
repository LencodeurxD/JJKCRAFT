package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.combat.CombatHotbarHud;
import com.jjkcraft.client.combat.CombatModeState;
import com.jjkcraft.client.combat.ImpactFrameHud;
import com.jjkcraft.client.combat.ImpactFrameState;
import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.RedOrbEntityRenderer;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.spell.CombatSpell;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class JjkcraftClient implements ClientModInitializer {
	public static final KeyMapping.Category JJK_CATEGORY =
		KeyMapping.Category.register(JjkcraftMod.id("combat"));

	private static KeyMapping toggleCombatKey;

	@Override
	public void onInitializeClient() {
		EntityRenderers.register(ModEntityTypes.BLUE_ORB, BlueOrbEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.RED_ORB, RedOrbEntityRenderer::new);

		toggleCombatKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.jjkcraft.toggle_combat_mode",
			InputConstants.Type.KEYBOARD,
			InputConstants.KEY_R,
			JJK_CATEGORY
		));

		// Réception des Impact Frames envoyées par le serveur lors de l'explosion d'Infinie Ball
		ClientPlayNetworking.registerGlobalReceiver(
			ImpactFramePayload.TYPE,
			(payload, context) -> context.client().execute(() -> ImpactFrameState.trigger(payload.intensity()))
		);

		// Overlay Impact Frames plein écran après les effets de caméra vanilla
		HudElementRegistry.attachElementAfter(
			VanillaHudElements.MISC_OVERLAYS,
			JjkcraftMod.id("impact_frame"),
			ImpactFrameHud::render
		);

		// Remplace la hotbar vanilla en Mode Combat (sans Mixin)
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

		// Mode Combat : 1-9 et la molette déplacent le carré de sélection,
		// clic gauche = orbe rouge, clic droit = orbe bleue (sort Infinite Projectile)
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (client.player == null || client.player.isSpectator() || !CombatModeState.isCombatModeActive()) {
				CombatModeState.releaseVanillaSlot();
				return;
			}

			Inventory inventory = client.player.getInventory();
			if (client.gui.screen() != null) {
				// Écran ouvert : on resynchronise le slot vanilla pour ne pas confondre avec un coup de molette
				CombatModeState.lockVanillaSlot(inventory.getSelectedSlot());
				return;
			}

			// Molette : vanilla change le slot de la barre d'objets, on convertit ça en déplacement du
			// carré de sélection puis on remet le slot vanilla (l'objet tenu ne change jamais).
			// Fonctionne sans Mixin, donc ne dépend pas du chargement de jjkcraft.mixins.json.
			int vanillaSlotToRestore = CombatModeState.absorbVanillaHotbarChange(inventory.getSelectedSlot());
			if (vanillaSlotToRestore >= 0) {
				inventory.setSelectedSlot(vanillaSlotToRestore);
			}

			// 1-9 : on déplace seulement le carré de sélection (sans lancer le sort)
			for (int i = 0; i < client.options.keyHotbarSlots.length; i++) {
				boolean triggered = false;
				while (client.options.keyHotbarSlots[i].consumeClick()) {
					triggered = true;
				}
				if (triggered) {
					CombatModeState.selectSlot(i);
				}
			}

			// Clic gauche : orbe rouge
			while (client.options.keyAttack.consumeClick()) {
				castSelectedSpell(client, true);
			}
			// En Mode Combat le clic gauche ne frappe ni ne casse de bloc : on coupe aussi le maintien
			client.options.keyAttack.setDown(false);

			// Clic droit : orbe bleue
			while (client.options.keyUse.consumeClick()) {
				castSelectedSpell(client, false);
			}
		});

		// En Mode Combat, le clic droit sert aux sorts : on bloque l'utilisation vanilla
		// (poser un bloc, utiliser un objet, interagir avec une entité)
		UseBlockCallback.EVENT.register((player, level, hand, hitResult) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);

		// Quitter une partie : plus de Mode Combat, de cooldown ni de sélection qui traînent
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> CombatModeState.reset());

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

	/** Vrai uniquement côté client, en Mode Combat (le serveur n'est jamais touché). */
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
