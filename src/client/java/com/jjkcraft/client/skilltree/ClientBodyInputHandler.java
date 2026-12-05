package com.jjkcraft.client.skilltree;

import com.jjkcraft.client.combat.CombatModeState;
import com.jjkcraft.network.SkillTreePayloads;
import com.jjkcraft.skilltree.BodyCombatMechanics;
import com.jjkcraft.skilltree.OccultEnergyMechanics;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.HitResult;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Détecte les entrées client pour Body & Énergie Occulte :
 * - Double saut en l'air -> Dash / Dash+ / Saut Latéral près d'un mur
 * - Clic droit maintenu à mains nues -> Parade Sorcerer Combat
 * - Clic gauche -> Balayage Sorcerer Combat / Onde de Choc / Onde Massique
 */
public final class ClientBodyInputHandler implements ClientModInitializer {
	private static final AtomicBoolean CLIENT_INITIALIZED = new AtomicBoolean(false);
	private static boolean wasJumpDown = false;
	private static boolean releasedJumpInAir = false;
	private static boolean wasBlocking = false;
	private static boolean wasAttackDown = false;

	public ClientBodyInputHandler() {}

	@Override
	public void onInitializeClient() {
		registerClient();
	}

	public static void registerClient() {
		if (!CLIENT_INITIALIZED.compareAndSet(false, true)) {
			return;
		}
		ClientPlayNetworking.registerGlobalReceiver(
			SkillTreePayloads.SyncSkillTreePayload.TYPE,
			(payload, context) -> context.client().execute(() -> ClientSkillTreeState.applySync(payload))
		);
		ClientTickEvents.END_CLIENT_TICK.register(ClientBodyInputHandler::onClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientSkillTreeState.reset();
			wasJumpDown = false;
			releasedJumpInAir = false;
			wasAttackDown = false;
			wasBlocking = false;
		});
	}

	private static <T extends CustomPacketPayload> void sendSafe(T payload) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc.getConnection() != null && ClientPlayNetworking.canSend(payload.type())) {
				ClientPlayNetworking.send(payload);
			}
		} catch (Throwable ignored) {
		}
	}

	public static void onClientTick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gui.screen() != null) {
			reset();
			return;
		}

		// 1. Double saut dans les airs -> Dash / Dash+ / Saut Latéral
		boolean jumpDown = mc.options.keyJump.isDown();
		if (player.onGround()) {
			releasedJumpInAir = false;
		} else {
			if (!jumpDown && wasJumpDown) {
				releasedJumpInAir = true;
			} else if (jumpDown && !wasJumpDown && releasedJumpInAir
					&& ClientSkillTreeState.hasSkill("body", BodyCombatMechanics.ID_DASH_1)) {
				boolean nearWall = isNearSolidBlock(player);
				sendSafe(new SkillTreePayloads.BodyDashPayload(nearWall));
				releasedJumpInAir = false;
			}
		}
		wasJumpDown = jumpDown;

		// 2. Parade Clic Droit (Sorcerer Combat) à mains nues
		boolean unarmed = player.getMainHandItem().isEmpty();
		boolean wantBlock = mc.options.keyUse.isDown()
			&& unarmed
			&& !CombatModeState.isCombatModeActive()
			&& ClientSkillTreeState.hasSkill("body", BodyCombatMechanics.ID_SORCERER_COMBAT);
		if (wantBlock != wasBlocking) {
			wasBlocking = wantBlock;
			sendSafe(new SkillTreePayloads.BodyBlockPayload(wantBlock));
		}

		// 3. Clic gauche -> Balayage poing + Onde de choc / Onde Massique
		boolean attackDown = mc.options.keyAttack.isDown();
		if (attackDown && !wasAttackDown && unarmed) {
			if (ClientSkillTreeState.hasSkill("body", BodyCombatMechanics.ID_SORCERER_COMBAT)) {
				sendSafe(new SkillTreePayloads.BodyPunchSweepPayload());
			}
			if (ClientSkillTreeState.hasSkill("body", BodyCombatMechanics.ID_SHOCKWAVE)) {
				boolean lookingDown = player.getXRot() > 40.0f;
				boolean hitGround = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK && lookingDown;
				if (!player.onGround() && lookingDown && ClientSkillTreeState.hasSkill("body", BodyCombatMechanics.ID_MASS_WAVE)) {
					sendSafe(new SkillTreePayloads.BodyShockwavePayload(true));
				} else if (hitGround) {
					sendSafe(new SkillTreePayloads.BodyShockwavePayload(false));
				}
			}
		}
		wasAttackDown = attackDown;
	}

	public static void toggleOccultControlFromCombatBar() {
		if (ClientSkillTreeState.hasSkill("occult_energy", OccultEnergyMechanics.ID_CONTROL_1)) {
			sendSafe(new SkillTreePayloads.ToggleOccultControlPayload());
		}
	}

	public static void toggleSimpleDomainFromCombatBar() {
		if (ClientSkillTreeState.hasSkill("occult_energy", OccultEnergyMechanics.ID_SIMPLE_DOMAIN)) {
			sendSafe(new SkillTreePayloads.ToggleSimpleDomainPayload());
		}
	}

	public static boolean hasCurseVision() {
		return ClientSkillTreeState.hasSkill("occult_energy", OccultEnergyMechanics.ID_AWAKENING);
	}

	private static boolean isNearSolidBlock(LocalPlayer player) {
		BlockPos base = player.blockPosition();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 0; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dz == 0) continue;
					BlockPos pos = base.offset(dx, dy, dz);
					if (!player.level().getBlockState(pos).getCollisionShape(player.level(), pos).isEmpty()) {
						return true;
					}
				}
			}
		}
		return false;
	}

	public static void reset() {
		wasJumpDown = false;
		releasedJumpInAir = false;
		wasAttackDown = false;
		if (wasBlocking) {
			wasBlocking = false;
			sendSafe(new SkillTreePayloads.BodyBlockPayload(false));
		}
	}
}
