package com.jjkcraft.client;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.audio.CharacterThemeClient;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.AbilityState;
import com.jjkcraft.client.combat.BattleCameraController;
import com.jjkcraft.client.combat.BattleReticleHud;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.client.combat.BloxFruitsHud;
import com.jjkcraft.client.combat.ClientActionState;
import com.jjkcraft.client.combat.ClientBlackKnifeState;
import com.jjkcraft.client.combat.GojoIntroHud;
import com.jjkcraft.client.combat.GojoIntroState;
import com.jjkcraft.client.combat.GuardClientState;
import com.jjkcraft.client.combat.ClientGojoActionState;
import com.jjkcraft.client.combat.ClientHitstunState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.DomainWorldTour;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.combat.ImpactFrameHud;
import com.jjkcraft.client.combat.ImpactFrameState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.combat.SukunaIntroState;
import com.jjkcraft.client.render.BlueOrbEntityRenderer;
import com.jjkcraft.client.render.BlackKnifeAnimationHelper;
import com.jjkcraft.client.render.BlackKnifePipelines;
import com.jjkcraft.client.render.BlackKnifeConeRenderer;
import com.jjkcraft.client.render.BlackKnifeRenderLayer;
import com.jjkcraft.client.render.BlackKnifeShardRenderer;
import com.jjkcraft.client.render.BlackKnifeStarRenderer;
import com.jjkcraft.client.render.Character74GownRenderLayer;
import com.jjkcraft.client.render.DomainExpansionEntityRenderer;
import com.jjkcraft.client.render.DomainSlicedBlockClient;
import com.jjkcraft.client.render.EagleFeatherEntityRenderer;
import com.jjkcraft.client.render.EagleVfxEntityRenderer;
import com.jjkcraft.client.render.FugaArrowEntityRenderer;
import com.jjkcraft.client.render.EagleWingKinematics;
import com.jjkcraft.client.render.EagleWingsRenderLayer;
import com.jjkcraft.client.render.GashedBlockEntityRenderer;
import com.jjkcraft.client.render.GojoAnimationHelper;
import com.jjkcraft.client.render.HandOrbRenderLayer;
import com.jjkcraft.client.render.HollowPurpleEntityRenderer;
import com.jjkcraft.client.render.JjkcraftDomainPipelines;
import com.jjkcraft.client.render.MalevolentShrineEntityRenderer;
import com.jjkcraft.client.render.RedOrbEntityRenderer;
import com.jjkcraft.client.render.SeveredCorpseEntityRenderer;
import com.jjkcraft.client.render.SlicedBlockEntityRenderer;
import com.jjkcraft.client.render.SukunaAnimationHelper;
import com.jjkcraft.client.render.SukunaDomainSlashEntityRenderer;
import com.jjkcraft.client.render.SukunaHeianRenderLayer;
import com.jjkcraft.client.render.SukunaSlashEntityRenderer;
import com.jjkcraft.client.sixeyes.SixEyesHud;
import com.jjkcraft.client.sixeyes.SixEyesState;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.network.BlackKnifeM1SyncPayload;
import com.jjkcraft.network.BlackKnifeStarAnimPayload;
import com.jjkcraft.network.CastCombatSlotPayload;
import com.jjkcraft.network.CharacterStatePayload;
import com.jjkcraft.network.DomainBlockCutPayload;
import com.jjkcraft.network.DomainStatePayload;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.network.EagleStatePayload;
import com.jjkcraft.network.EntityCharacterStatePayload;
import com.jjkcraft.network.EntityEagleFlightPayload;
import com.jjkcraft.network.GojoM1SyncPayload;
import com.jjkcraft.network.GojoSkillAnimPayload;
import com.jjkcraft.network.HitstunPayload;
import com.jjkcraft.network.HoldHeartbeatPayload;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.M1Payload;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.network.SukunaM1SyncPayload;
import com.jjkcraft.network.SukunaSlashProjectilePayload;
import com.jjkcraft.network.CuttingDashPayload;
import com.jjkcraft.network.SpiderCutPayload;
import com.jjkcraft.network.CuttingDashCutPayload;
import com.jjkcraft.client.combat.CuttingDashFlashHud;
import com.jjkcraft.client.render.CuttingDashFxEntityRenderer;
import com.jjkcraft.client.render.SpiderCutFxEntityRenderer;
import com.jjkcraft.combat.SukunaSlashProjectileTiming;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.EagleMovementHelper;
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
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

public class JjkcraftClient implements ClientModInitializer {
	public static final KeyMapping.Category ANIME_CATEGORY =
		KeyMapping.Category.register(JjkcraftMod.id("powers"));

	private static final int LEGACY_MOVE_COUNT = 5; // Z, X, C, V, F pour Sukuna et Eagle
	private static final int GOJO_SKILL_COUNT = 8;  // Touches 1..8 exclusivement pour Gojo
	private static final int HOLD_THRESHOLD_TICKS = 3;
	private static final int HOLD_HEARTBEAT_PERIOD_TICKS = 4;

	private static final KeyMapping[] moveKeys = new KeyMapping[LEGACY_MOVE_COUNT];
	private static KeyMapping altKey;
	private static final boolean[] keyArmed = new boolean[LEGACY_MOVE_COUNT];
	private static final int[] keyHoldTicks = new int[LEGACY_MOVE_COUNT];
	private static final boolean[] keyHoldTriggered = new boolean[LEGACY_MOVE_COUNT];
	private static final int[] gojoHotbarClicks = new int[GOJO_SKILL_COUNT];

	private static boolean slashDragHolding = false;
	private static int sukunaProjectileClicks = 0; // clics sur [1] (Slash Projectile)
	private static int sukunaDashClicks = 0; // clics sur [2] (Cutting Dash)
	private static int sukunaSpiderCutClicks = 0; // clics sur [3] (Spider Cut)
	private static int sukunaCleaveClicks = 0; // clics sur [4] (Cleave)
	private static int sukunaRealitySlashClicks = 0; // clics sur [5] (Reality Slash)
	private static int sukunaFugaClicks = 0; // clics sur [6] (Fuga)
	private static int sukunaDomainClicks = 0; // clics sur [7] (Malevolent Shrine)
	private static boolean sukunaPrevAttackDown = false;
	private static int blackKnifeStarClicks = 0; // clics sur [1] (Star Attack)
	private static boolean blackKnifePrevAttackDown = false;
	private static int holdHeartbeatTicks = 0;
	private static Object lastLocalPlayer = null;

	public static String getMoveKeyLabel(int slotIndex, String fallback) {
		if (ClientCharacterState.get() == JjkCharacter.GOJO || ClientCharacterState.get() == JjkCharacter.BLACK_KNIFE) {
			if (slotIndex >= 0 && slotIndex < GOJO_SKILL_COUNT) {
				return String.valueOf(slotIndex + 1);
			}
			return fallback;
		}
		if (slotIndex < 0 || slotIndex >= LEGACY_MOVE_COUNT || moveKeys[slotIndex] == null) {
			return fallback;
		}
		String label = moveKeys[slotIndex].getTranslatedKeyMessage().getString();
		if (label == null || label.isBlank()) {
			return fallback;
		}
		return label.toUpperCase(Locale.ROOT);
	}

	private static void resetKeyLatches() {
		for (int i = 0; i < LEGACY_MOVE_COUNT; i++) {
			keyArmed[i] = false;
			keyHoldTicks[i] = 0;
			keyHoldTriggered[i] = false;
		}
		for (int i = 0; i < GOJO_SKILL_COUNT; i++) {
			gojoHotbarClicks[i] = 0;
		}
		sukunaPrevAttackDown = false;
		blackKnifePrevAttackDown = false;
		sukunaProjectileClicks = 0;
		sukunaDashClicks = 0;
		sukunaSpiderCutClicks = 0;
		sukunaCleaveClicks = 0;
		sukunaRealitySlashClicks = 0;
		sukunaFugaClicks = 0;
		sukunaDomainClicks = 0;
		blackKnifeStarClicks = 0;
		holdHeartbeatTicks = 0;
		ClientActionState.clearBuffer();
	}

	private static void forceStopAllHolds() {
		ClientSpellChannelState.stopLocal();
		slashDragHolding = false;
		resetKeyLatches();
	}

	@Override
	public void onInitializeClient() {
		JjkcraftDomainPipelines.init();
		BlackKnifePipelines.init();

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
		EntityRenderers.register(ModEntityTypes.CUTTING_DASH_FX, CuttingDashFxEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.SPIDER_CUT_FX, SpiderCutFxEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.FUGA_ARROW, FugaArrowEntityRenderer::new);
		EntityRenderers.register(ModEntityTypes.BLACK_KNIFE_CONE, BlackKnifeConeRenderer::new);
		EntityRenderers.register(ModEntityTypes.BLACK_KNIFE_STAR, BlackKnifeStarRenderer::new);
		EntityRenderers.register(ModEntityTypes.BLACK_KNIFE_SHARD, BlackKnifeShardRenderer::new);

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
					registrationHelper.register(new SukunaHeianRenderLayer(typedRenderer));
					registrationHelper.register(new BlackKnifeRenderLayer(typedRenderer));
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
		for (int i = 0; i < LEGACY_MOVE_COUNT; i++) {
			moveKeys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				keyNames[i],
				InputConstants.Type.KEYBOARD,
				defaultKeys[i],
				ANIME_CATEGORY
			));
		}

		// Conservé pour compatibilité Sukuna/Eagle uniquement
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
				if (payload.slotIndex() == CombatSpell.SUKUNA_SPIDER_CUT.slotIndex()) {
					ClientSukunaAnimState.clearSpiderCutCooldown();
				}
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
				ClientCharacterState.setEntityCharacter(payload.entityId(), character != null ? character : JjkCharacter.EMPTY, payload.intro());
			})
		);

		ClientPlayNetworking.registerGlobalReceiver(
			ImpactFramePayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ImpactFrameState.trigger(payload.intensity(), payload.phase())
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			GojoM1SyncPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientActionState.onRemoteM1(payload.entityId(), payload.comboIndex(), payload.totalTicks())
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			SukunaM1SyncPayload.TYPE,
			(payload, context) -> context.client().execute(() -> {
				Minecraft mc = context.client();
				if (mc.player != null && payload.entityId() == mc.player.getId()) {
					// Le 2e coup de pied (inverse) du Slash Projectile, envoye par le serveur au lanceur
					ClientSukunaAnimState.startLocalKick(payload.comboIndex() == SukunaSlashProjectileTiming.ANIM_KICK_MIRRORED);
				} else {
					ClientSukunaAnimState.onRemoteM1(payload.entityId(), payload.comboIndex(), payload.duration());
				}
			})
		);

		ClientPlayNetworking.registerGlobalReceiver(
			BlackKnifeM1SyncPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientBlackKnifeState.onRemoteM1(payload.entityId(), payload.comboIndex(), payload.duration())
			)
		);
		ClientPlayNetworking.registerGlobalReceiver(
			BlackKnifeStarAnimPayload.TYPE,
			(payload, context) -> context.client().execute(() -> {
				Minecraft mc = context.client();
				if (mc.player != null && payload.entityId() == mc.player.getId()) {
					ClientBlackKnifeState.beginLocalStarAttack(payload.durationTicks());
				} else {
					ClientBlackKnifeState.onRemoteStarAttack(payload.entityId(), payload.durationTicks());
				}
			})
		);

		ClientPlayNetworking.registerGlobalReceiver(
			CuttingDashCutPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				CuttingDashFlashHud.trigger(payload.x(), payload.y(), payload.z(), payload.halfLength())
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			SukunaM1ImpactPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientGojoActionState.addCameraShake(payload.strength())
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			GojoSkillAnimPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientGojoActionState.onPayload(payload)
			)
		);

		ClientPlayNetworking.registerGlobalReceiver(
			SukunaAnimPayload.TYPE,
			(payload, context) -> context.client().execute(() -> {
				ClientSukunaAnimState.onRemoteAnim(payload.entityId(), payload.animMode(), payload.rollAngle(), payload.holding());
				if (context.client().player != null
					&& context.client().player.getId() == payload.entityId()
					&& (payload.animMode() == SukunaAnimPayload.MODE_REALITY_RELEASE
						|| payload.animMode() == SukunaAnimPayload.MODE_FUGA_RELEASE)) {
					ClientSukunaAnimState.triggerLocalSlash(payload.animMode(), payload.rollAngle());
				}
			})
		);

		ClientPlayNetworking.registerGlobalReceiver(
			PlayerSpellChannelPayload.TYPE,
			(payload, context) -> context.client().execute(() ->
				ClientSpellChannelState.onRemoteState(payload.entityId(), payload.active(), payload.redMode())
			)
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
			JjkcraftMod.id("gojo_intro"),
			GojoIntroHud::render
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

		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, deltaTracker) -> {
			if (!BattleCameraController.isActive(Minecraft.getInstance())) {
				renderOriginalHudElement(original, graphics, deltaTracker);
			}
		});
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
			GuardClientState.tick(client);
			if (client.player != lastLocalPlayer) {
				lastLocalPlayer = client.player;
				if (client.player != null) {
					forceStopAllHolds();
				}
			}

			// Entree de Gojo / Black Knife : le joueur ne bouge pas et ne tourne pas la camera pendant la mise en scene
			if (client.player != null && (GojoIntroState.applyLock(client) || BlackKnifeIntroState.applyLock(client))) {
				SukunaDragState.tick(client, false);
				forceStopAllHolds();
				return;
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
				slashDragHolding = false;
				resetKeyLatches();
				return;
			}

			if (ClientSpellChannelState.isLocalChanneling()) {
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
				for (int slot = 0; slot < LEGACY_MOVE_COUNT; slot++) {
					KeyMapping key = moveKeys[slot];
					int clicks = 0;
					while (key.consumeClick()) {
						clicks++;
					}
					boolean down = key.isDown();
					CombatSpell spell = CombatSpell.byCharacterAndSlot(activeChar, slot);

					if (spell == null || spell.isLegacyDisabled() || spell == CombatSpell.SUKUNA_SLASH_PROJECTILE
						|| spell == CombatSpell.SUKUNA_CUTTING_DASH || spell == CombatSpell.SUKUNA_SPIDER_CUT) {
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

			if (activeChar == JjkCharacter.SUKUNA) {
				if (sukunaProjectileClicks > 0) {
					sukunaProjectileClicks = 0;
					trySlashProjectile(client);
				}
				if (sukunaDashClicks > 0) {
					sukunaDashClicks = 0;
					tryCuttingDash(client);
				}
				if (sukunaSpiderCutClicks > 0) {
					sukunaSpiderCutClicks = 0;
					trySpiderCut(client);
				}
				if (sukunaCleaveClicks > 0) {
					sukunaCleaveClicks = 0;
					trySukunaCleave(client);
				}
				if (sukunaRealitySlashClicks > 0) {
					sukunaRealitySlashClicks = 0;
					trySukunaRealitySlash(client);
				}
				if (sukunaFugaClicks > 0) {
					sukunaFugaClicks = 0;
					trySukunaFuga(client);
				}
				if (sukunaDomainClicks > 0) {
					sukunaDomainClicks = 0;
					castSpell(client, CombatSpell.SUKUNA_DOMAIN, true);
				}
				boolean attackDown = client.options.keyAttack.isDown();
				if (attackDown && !sukunaPrevAttackDown) {
					// Le clic est garde en memoire quelques ticks : un clic un peu en avance part tout seul.
					ClientSukunaAnimState.queueLocalM1();
				}
				if (ClientSukunaAnimState.pollLocalM1()) {
					ClientPlayNetworking.send(new M1Payload());
				}
				sukunaPrevAttackDown = attackDown;
				blackKnifePrevAttackDown = false;
			} else if (activeChar == JjkCharacter.BLACK_KNIFE) {
				sukunaPrevAttackDown = false;
				sukunaProjectileClicks = 0;
				sukunaDashClicks = 0;
				sukunaSpiderCutClicks = 0;
				sukunaCleaveClicks = 0;
				sukunaRealitySlashClicks = 0;
				sukunaFugaClicks = 0;
				sukunaDomainClicks = 0;
				if (blackKnifeStarClicks > 0) {
					blackKnifeStarClicks = 0;
					tryBlackKnifeStar(client);
				}
				int attackClicks = 0;
				while (client.options.keyAttack.consumeClick()) {
					attackClicks++;
				}
				boolean attackDown = client.options.keyAttack.isDown();
				if (!ClientHitstunState.isStunned()) {
					if (attackClicks > 0 || (attackDown && !blackKnifePrevAttackDown)) {
						ClientBlackKnifeState.queueLocalM1();
					}
					if (ClientBlackKnifeState.pollLocalM1()) {
						ClientPlayNetworking.send(new M1Payload());
					}
				}
				blackKnifePrevAttackDown = attackDown;
			} else {
				sukunaPrevAttackDown = false;
				blackKnifePrevAttackDown = false;
				blackKnifeStarClicks = 0;
				sukunaProjectileClicks = 0;
				sukunaDashClicks = 0;
				sukunaSpiderCutClicks = 0;
				sukunaCleaveClicks = 0;
				sukunaRealitySlashClicks = 0;
				sukunaFugaClicks = 0;
				sukunaDomainClicks = 0;
			}
			SukunaDragState.tick(client, slashDragHolding);
		});

		UseBlockCallback.EVENT.register((player, level, hand, hitResult) ->
			blocksVanillaUse(player, level) || blocksBuildingInBattle(level)
				? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) ->
			blocksVanillaUse(player, level) || blocksBuildingInBattle(level)
				? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) ->
			blocksVanillaUse(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
			level.isClientSide() && BattleCameraController.isActive(Minecraft.getInstance())
				? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (level.isClientSide() && DomainClientState.isLocalParalyzed()) {
				return InteractionResult.FAIL;
			}
			if (level.isClientSide() && player == Minecraft.getInstance().player
					&& ClientCharacterState.get() == JjkCharacter.BLACK_KNIFE) {
				return InteractionResult.FAIL;
			}
			if (level.isClientSide() && player == Minecraft.getInstance().player
					&& ClientCharacterState.get() == JjkCharacter.SUKUNA) {
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});

		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outlineRenderState) ->
			!DomainClientState.isViewerInsideVoidDomain() && !DomainWorldTour.isActive());

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			slashDragHolding = false;
			resetKeyLatches();
			lastLocalPlayer = null;
			BattleCameraController.reset(client);
			AbilityState.reset();
			ClientActionState.reset();
			ClientGojoActionState.reset();
			ClientHitstunState.reset();
			GuardClientState.reset();
			EagleClientState.reset();
			EagleWingKinematics.clearAll();
			GojoAnimationHelper.clearAll();
			SukunaAnimationHelper.clearAll();
			BlackKnifeAnimationHelper.clearAll();
			DomainClientState.reset();
			DomainSlicedBlockClient.clear();
			ImpactFrameState.reset();
			SixEyesState.reset();
			ClientCharacterState.reset();
			ClientSukunaAnimState.reset();
			ClientBlackKnifeState.reset();
			BlackKnifeIntroState.reset();
			CuttingDashFlashHud.reset();
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			BattleCameraController.tick(client);
			DomainClientState.syncVoidDomainView(client);
			EagleClientState.tick(client);
			SixEyesState.tick(client);
			AbilityState.tick();
			ClientGojoActionState.tick(client);
			ClientSukunaAnimState.tick();
			ClientBlackKnifeState.tick();
			ClientBlackKnifeState.lockMovementTick(client);
			CuttingDashFlashHud.tick();
			DomainClientState.tick();
			GojoIntroState.tick(client);
			SukunaIntroState.tick(client);
			BlackKnifeIntroState.tick(client);
			CharacterThemeClient.tick(client);
		});
	}

	/**
	 * Entrées de Gojo : exclusivement les touches numériques 1 à 8 + clic gauche M1.
	 * Les anciennes touches Z/X/C/V/F/Alt sont volontairement neutralisées pour Gojo.
	 */
	private static void tickBattleInput(Minecraft client) {
		// Neutralise Z, X, C, V, F pour Gojo (aucun sort ni variante sur ces touches)
		for (int i = 0; i < LEGACY_MOVE_COUNT; i++) {
			while (moveKeys[i].consumeClick()) {
			}
		}

		if (ClientHitstunState.isStunned()) {
			while (client.options.keyAttack.consumeClick()) {
			}
			for (int i = 0; i < GOJO_SKILL_COUNT; i++) {
				gojoHotbarClicks[i] = 0;
			}
			ClientActionState.clearBuffer();
			return;
		}

		// Lecture des touches 1..8 enregistrées depuis lockInventoryAndHotbar
		for (int slot = 0; slot < GOJO_SKILL_COUNT; slot++) {
			int clicks = gojoHotbarClicks[slot];
			gojoHotbarClicks[slot] = 0;
			if (clicks > 0 && CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, slot) != null) {
				ClientActionState.buffer(slot, false);
			}
		}

		int attackClicks = 0;
		while (client.options.keyAttack.consumeClick()) {
			attackClicks++;
		}
		if (attackClicks > 0) {
			ClientActionState.buffer(ClientActionState.M1_SLOT, false);
		}

		if (!ClientActionState.hasBuffered()) {
			return;
		}
		int slot = ClientActionState.bufferedSlot();
		if (slot == ClientActionState.M1_SLOT) {
			if (!ClientActionState.tryStartM1()) {
				return;
			}
			ClientActionState.clearBuffer();
			ClientPlayNetworking.send(new M1Payload());
			InteractionHand swingHand = ClientActionState.getLocalM1ComboIndex() == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
			client.player.swing(swingHand, SwingAnimation.DEFAULT, true);
			return;
		}

		CombatSpell spell = CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, slot);
		if (spell == null) {
			ClientActionState.clearBuffer();
			return;
		}
		boolean domainSpell = spell == CombatSpell.DOMAIN_EXPANSION;
		if (!domainSpell && AbilityState.isSlotOnCooldown(slot)) {
			if (AbilityState.getSlotCooldownTicks(slot) > ClientActionState.BUFFER_TICKS) {
				notifyCooldown(client, slot);
				ClientActionState.clearBuffer();
			}
			return;
		}
		if (!ClientActionState.tryStart(spell)) {
			return;
		}
		ClientActionState.clearBuffer();
		castSpell(client, spell, true);
	}

	/** Touche [1] de Sukuna : Slash Projectile (deux coups de pied tournants, deux slashs). */
	private static void trySlashProjectile(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()) {
			return;
		}
		if (!ClientSukunaAnimState.canStartKickSequence()) {
			return;
		}
		int slot = CombatSpell.SUKUNA_SLASH_PROJECTILE.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.beginLocalKickSequence();
		ClientPlayNetworking.send(new SukunaSlashProjectilePayload());
		client.player.sendOverlayMessage(Component.translatable("spell.jjkcraft.slash_projectile"));
	}

	/** Touche [3] de Sukuna : Spider Cut (frappe au sol, toile d'araignée 6x6 puis lames de guillotine). */
	private static void trySpiderCut(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()) {
			return;
		}
		if (!ClientSukunaAnimState.canStartSpiderCut()) {
			return;
		}
		int slot = CombatSpell.SUKUNA_SPIDER_CUT.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.beginLocalSpiderCut();
		ClientPlayNetworking.send(new SpiderCutPayload());
		client.player.sendOverlayMessage(Component.translatable("spell.jjkcraft.spider_cut"));
	}

	/** Touche [2] de Sukuna : Cutting Dash (dash de 10 blocs, griffures qui tranchent la realite). */
	private static void tryCuttingDash(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()) {
			return;
		}
		if (!ClientSukunaAnimState.canStartDash()) {
			return;
		}
		int slot = CombatSpell.SUKUNA_CUTTING_DASH.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.beginLocalDash();
		ClientPlayNetworking.send(new CuttingDashPayload());
		client.player.sendOverlayMessage(Component.translatable("spell.jjkcraft.cutting_dash"));
	}

	/** Touche [4] de Sukuna : claquement de doigts puis Cleave sur la cible visee. */
	private static void trySukunaCleave(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()) {
			return;
		}
		CombatSpell spell = CombatSpell.SUKUNA_CLEAVE;
		int slot = spell.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_CLEAVE_SNAP, 0.0f);
		ClientPlayNetworking.send(new CastCombatSlotPayload(slot, true));
		client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
	}

	/** Touche [5] de Sukuna : charge Reality Slash avec ses quatre bras, puis libere la lame. */
	private static void trySukunaRealitySlash(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()
			|| !ClientSukunaAnimState.canStartRealitySlash()) {
			return;
		}
		CombatSpell spell = CombatSpell.SUKUNA_REALITY_SLASH;
		int slot = spell.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_REALITY_CHARGE, 0.0f);
		ClientPlayNetworking.send(new CastCombatSlotPayload(slot, true));
		client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
	}

	/** Touche [6] de Sukuna : arc de feu chargé deux secondes puis flèche Fuga. */
	/** Touche [1] de Black Knife : Roaring Knight Star Attack (cône, étoiles -> rouge -> éclats). */
	private static void tryBlackKnifeStar(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()
			|| !ClientBlackKnifeState.canStartStarAttack()) {
			return;
		}
		CombatSpell spell = CombatSpell.BLACK_KNIFE_STAR;
		int slot = spell.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientBlackKnifeState.beginLocalStarAttack(com.jjkcraft.parameter.BlackKnifeParameters.STAR_TOTAL_TICKS);
		ClientPlayNetworking.send(new CastCombatSlotPayload(slot, true, cursorDirection(client)));
		client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
	}

	private static void trySukunaFuga(Minecraft client) {
		if (client.player == null || ClientHitstunState.isStunned()
			|| !ClientSukunaAnimState.canStartRealitySlash()) {
			return;
		}
		CombatSpell spell = CombatSpell.SUKUNA_FUGA;
		int slot = spell.slotIndex();
		if (!AbilityState.activateSlot(slot, true)) {
			notifyCooldown(client, slot);
			return;
		}
		ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_FUGA_CHARGE, 0.0f);
		ClientPlayNetworking.send(new CastCombatSlotPayload(slot, true));
		client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
	}

	/** Direction exacte du centre du curseur, incluant l'angle de convergence de la caméra d'épaule. */
	private static Vec3 cursorDirection(Minecraft client) {
		float yaw = client.player.getYRot() - BattleCameraController.CONVERGENCE_YAW_DEGREES;
		float pitch = Math.max(-89.5f, Math.min(89.5f,
			client.player.getXRot() + BattleCameraController.CONVERGENCE_PITCH_DEGREES));
		return Vec3.directionFromRotation(pitch, yaw).normalize();
	}

	private static void onHoldStart(Minecraft client, CombatSpell spell) {
		if (spell == CombatSpell.SUKUNA_DISMANTLE) {
			slashDragHolding = true;
		}
	}

	private static void onHoldTick(Minecraft client, CombatSpell spell) {
		// Seul Sukuna utilise le maintien sur moveKeys
	}

	private static void onHoldRelease(Minecraft client, CombatSpell spell) {
		if (spell == CombatSpell.SUKUNA_DISMANTLE) {
			slashDragHolding = false;
		}
	}

	private static boolean blocksBuildingInBattle(Level level) {
		return level.isClientSide() && BattleCameraController.isActive(Minecraft.getInstance());
	}

	private static int lockedHotbarSlot = -1;

	/**
	 * Verrouille la hotbar/inventaire de Gojo tout en capturant les clics 1..8 pour ses 8 techniques.
	 */
	private static void lockInventoryAndHotbar(Minecraft client) {
		if (!BattleCameraController.isActive(client)) {
			lockedHotbarSlot = -1;
			for (int i = 0; i < GOJO_SKILL_COUNT; i++) {
				gojoHotbarClicks[i] = 0;
			}
			sukunaProjectileClicks = 0;
			sukunaDashClicks = 0;
			sukunaSpiderCutClicks = 0;
			sukunaCleaveClicks = 0;
			sukunaRealitySlashClicks = 0;
			sukunaFugaClicks = 0;
			sukunaDomainClicks = 0;
			blackKnifeStarClicks = 0;
			return;
		}
		while (client.options.keyInventory.consumeClick()) {
		}
		while (client.options.keySwapOffhand.consumeClick()) {
		}
		while (client.options.keyDrop.consumeClick()) {
		}
		boolean canCaptureGojo = ClientCharacterState.get() == JjkCharacter.GOJO
			&& client.gui.screen() == null
			&& client.isWindowActive()
			&& !DomainClientState.isLocalParalyzed();
		boolean canCaptureSukuna = ClientCharacterState.get() == JjkCharacter.SUKUNA
			&& client.gui.screen() == null
			&& client.isWindowActive()
			&& !DomainClientState.isLocalParalyzed();
		boolean canCaptureBlackKnife = ClientCharacterState.get() == JjkCharacter.BLACK_KNIFE
			&& client.gui.screen() == null
			&& client.isWindowActive()
			&& !DomainClientState.isLocalParalyzed()
			&& !BlackKnifeIntroState.isInputLocked();
		for (int i = 0; i < client.options.keyHotbarSlots.length; i++) {
			int clicks = 0;
			while (client.options.keyHotbarSlots[i].consumeClick()) {
				clicks++;
			}
			if (canCaptureGojo && i < GOJO_SKILL_COUNT && clicks > 0) {
				gojoHotbarClicks[i] += clicks;
			}
			if (canCaptureSukuna && i == 0 && clicks > 0) {
				sukunaProjectileClicks += clicks;
			}
			if (canCaptureSukuna && i == 1 && clicks > 0) {
				sukunaDashClicks += clicks;
			}
			if (canCaptureSukuna && i == 2 && clicks > 0) {
				sukunaSpiderCutClicks += clicks;
			}
			if (canCaptureSukuna && i == 3 && clicks > 0) {
				sukunaCleaveClicks += clicks;
			}
			if (canCaptureSukuna && i == 4 && clicks > 0) {
				sukunaRealitySlashClicks += clicks;
			}
			if (canCaptureSukuna && i == 5 && clicks > 0) {
				sukunaFugaClicks += clicks;
			}
			if (canCaptureSukuna && i == 6 && clicks > 0) {
				sukunaDomainClicks += clicks;
			}
			if (canCaptureBlackKnife && i == 0 && clicks > 0) {
				blackKnifeStarClicks += clicks;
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
			// Ignore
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
		if (spell.isLegacyDisabled() || spell == CombatSpell.SUKUNA_SLASH_PROJECTILE
			|| spell == CombatSpell.SUKUNA_CUTTING_DASH
			|| spell == CombatSpell.SUKUNA_SPIDER_CUT
			|| spell == CombatSpell.SUKUNA_REALITY_SLASH) {
			return;
		}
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
		if (isDomainSpell && (DomainClientState.isLocalDomainActive()
			|| (spell == CombatSpell.SUKUNA_DOMAIN && DomainClientState.isLocalHandSignVisible()))) {
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, shortTapRed));
			return;
		}
		boolean casted = AbilityState.activateSlot(slot, shortTapRed);
		if (!casted) {
			notifyCooldown(client, slot);
		} else {
			if (spell == CombatSpell.SUKUNA_DOMAIN) {
				DomainClientState.startLocalSukunaDomainMusic();
			}
			ClientPlayNetworking.send(new CastCombatSlotPayload(slot, shortTapRed));
			if (spell == CombatSpell.SUKUNA_CLEAVE) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_CROSS_X, 0.0f);
			} else if (spell == CombatSpell.SUKUNA_WORLD_SLASH) {
				ClientSukunaAnimState.triggerLocalSlash(SukunaAnimPayload.MODE_PROJECTILE, (float) (Math.PI * 0.5));
			}
			if (spell != CombatSpell.EAGLE_FLIGHT && spell != CombatSpell.EAGLE_Z) {
				client.player.sendOverlayMessage(Component.translatable(spell.translationKey()));
			}
		}
	}
}
