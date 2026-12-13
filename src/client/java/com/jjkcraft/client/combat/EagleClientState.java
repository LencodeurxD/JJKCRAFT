package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.entity.EagleVfxEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.spell.EagleMovementHelper;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * État client du pouvoir Eagle :
 * - Suit le vol actif [F] et la jauge "Feather" (0..100%) du joueur local.
 * - Suit l'état de vol et les manœuvres (X Vortex, C Serres, V Piqué) en local et multijoueur.
 * - Gère la caméra ancrée pendant le Vortex [X] et le masquage du modèle solide pour n'afficher que les traînées.
 */
public final class EagleClientState {
	public static final RenderStateDataKey<Boolean> EAGLE_VORTEX_HIDE_KEY =
		RenderStateDataKey.create(() -> "jjkcraft:eagle_vortex_hide");

	private static final class ActionTrack {
		int actionMode;
		int phase;
		int durationTicks;
		int ticksRemaining;
		int elapsedTicks;
		Vec3 anchor;
		Vec3 direction;
		float orbitAngle;
	}

	private static boolean flying = false;
	private static float feather = 100.0f;
	private static final Map<Integer, Boolean> REMOTE_FLYING = new ConcurrentHashMap<>();
	private static final Map<Integer, ActionTrack> ACTIVE_ACTIONS = new ConcurrentHashMap<>();

	private static EagleVfxEntity vortexCameraAnchor = null;
	private static ClientLevel vortexCameraLevel = null;
	private static boolean wasMotionControlled = false;
	private static Method setOldPosAndRotMethod = null;
	private static boolean setOldLookupDone = false;

	private EagleClientState() {
	}

	public static boolean isFlying() {
		return flying;
	}

	public static boolean isLocalEagleFlying() {
		return ClientCharacterState.get() == JjkCharacter.EAGLE && flying;
	}

	public static float getFeather() {
		return feather;
	}

	public static void setLocalState(boolean nextFlying, float nextFeather) {
		flying = nextFlying;
		feather = Math.max(0.0f, Math.min(100.0f, nextFeather));
	}

	public static void setRemoteFlying(int entityId, boolean nextFlying) {
		if (nextFlying) {
			REMOTE_FLYING.put(entityId, Boolean.TRUE);
		} else {
			REMOTE_FLYING.remove(entityId);
		}
	}

	public static boolean isEntityFlying(int entityId, boolean isLocalPlayer) {
		if (isLocalPlayer) {
			return isLocalEagleFlying();
		}
		return Boolean.TRUE.equals(REMOTE_FLYING.get(entityId));
	}

	public static void onActionPayload(EagleActionPayload payload) {
		if (payload.actionMode() == EagleActionPayload.ACTION_NONE) {
			ACTIVE_ACTIONS.remove(payload.entityId());
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null && payload.entityId() == mc.player.getId()) {
				restoreCameraIfNeeded(mc);
			}
			return;
		}
		ActionTrack track = ACTIVE_ACTIONS.computeIfAbsent(payload.entityId(), ignored -> new ActionTrack());
		boolean modeChanged = track.actionMode != payload.actionMode();
		track.actionMode = payload.actionMode();
		track.phase = payload.phase();
		track.durationTicks = Math.max(1, payload.durationTicks());
		track.ticksRemaining = track.durationTicks;
		track.elapsedTicks = 0;
		track.anchor = payload.anchor();
		track.direction = payload.direction();
		if (modeChanged) {
			track.orbitAngle = 0.0f;
		}
	}

	private static ActionTrack getLocalTrack() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return null;
		}
		return ACTIVE_ACTIONS.get(mc.player.getId());
	}

	public static int getLocalActionMode() {
		ActionTrack track = getLocalTrack();
		return track != null ? track.actionMode : EagleActionPayload.ACTION_NONE;
	}

	public static int getEntityActionMode(int entityId, boolean isLocalPlayer) {
		if (isLocalPlayer && ClientCharacterState.get() != JjkCharacter.EAGLE) {
			return EagleActionPayload.ACTION_NONE;
		}
		ActionTrack track = ACTIVE_ACTIONS.get(entityId);
		return track != null ? track.actionMode : EagleActionPayload.ACTION_NONE;
	}

	public static boolean isActionLocked() {
		return getLocalActionMode() != EagleActionPayload.ACTION_NONE;
	}

	public static boolean isActionMotionControlled() {
		int mode = getLocalActionMode();
		return ClientCharacterState.get() == JjkCharacter.EAGLE && mode != EagleActionPayload.ACTION_NONE;
	}

	public static boolean isLocalVortexActive() {
		return getLocalActionMode() == EagleActionPayload.ACTION_VORTEX_X;
	}

	public static boolean isEntityVortexHidden(int entityId) {
		ActionTrack track = ACTIVE_ACTIONS.get(entityId);
		return track != null && track.actionMode == EagleActionPayload.ACTION_VORTEX_X;
	}

	public static boolean consumeWasMotionControlled() {
		boolean prev = wasMotionControlled;
		wasMotionControlled = isActionMotionControlled();
		return prev && !wasMotionControlled;
	}

	/**
	 * Calcule et avance d'un tick le déplacement client sans clipping pour X, C et V.
	 */
	public static Vec3 consumeLocalActionStep(LocalPlayer player) {
		ActionTrack track = ACTIVE_ACTIONS.get(player.getId());
		if (track == null || ClientCharacterState.get() != JjkCharacter.EAGLE) {
			return Vec3.ZERO;
		}

		if (track.actionMode == EagleActionPayload.ACTION_VORTEX_X) {
			if (track.elapsedTicks >= track.durationTicks) {
				return Vec3.ZERO;
			}
			track.elapsedTicks++;
			track.orbitAngle += EagleMovementHelper.VORTEX_ANGULAR_SPEED;
			Vec3 targetPos = EagleMovementHelper.computeSafeOrbitPos(
				player.level(),
				player,
				track.anchor,
				track.orbitAngle
			);
			return targetPos.subtract(player.position());
		}

		if (track.actionMode == EagleActionPayload.ACTION_CLAW_C) {
			if (track.phase == EagleActionPayload.CLAW_PHASE_LUNGE) {
				if (track.elapsedTicks >= track.durationTicks) {
					return Vec3.ZERO;
				}
				track.elapsedTicks++;
				double step = EagleMovementHelper.CLAW_LUNGE_TOTAL_DIST / (double) EagleMovementHelper.CLAW_LUNGE_TICKS;
				return EagleMovementHelper.computeClippedStep(player.level(), player, track.direction, step);
			}
			if (track.phase == EagleActionPayload.CLAW_PHASE_ASCENT) {
				if (track.elapsedTicks >= track.durationTicks) {
					return Vec3.ZERO;
				}
				track.elapsedTicks++;
				double dy = EagleMovementHelper.computeSafeAscentY(
					player.level(),
					player,
					EagleMovementHelper.CLAW_ASCENT_STEP_Y
				);
				return new Vec3(track.direction.x * 0.14, dy, track.direction.z * 0.14);
			}
			// CLAW_PHASE_SLAM
			if (track.elapsedTicks >= track.durationTicks) {
				return Vec3.ZERO;
			}
			track.elapsedTicks++;
			return new Vec3(track.direction.x * 0.08, EagleMovementHelper.CLAW_SLAM_STEP_Y, track.direction.z * 0.08);
		}

		if (track.actionMode == EagleActionPayload.ACTION_PIERCE_V) {
			if (track.elapsedTicks >= track.durationTicks) {
				return Vec3.ZERO;
			}
			track.elapsedTicks++;
			return EagleMovementHelper.computeClippedStep(
				player.level(),
				player,
				track.direction,
				EagleMovementHelper.PIERCE_STEP_PER_TICK
			);
		}

		return Vec3.ZERO;
	}

	public static void tick(Minecraft client) {
		Iterator<Map.Entry<Integer, ActionTrack>> it = ACTIVE_ACTIONS.entrySet().iterator();
		while (it.hasNext()) {
			ActionTrack track = it.next().getValue();
			track.ticksRemaining--;
			if (track.ticksRemaining < -18) {
				it.remove();
			}
		}

		ActionTrack local = getLocalTrack();
		if (client == null || client.player == null || client.level == null
				|| !client.player.isAlive() || ClientCharacterState.get() != JjkCharacter.EAGLE
				|| local == null || local.actionMode != EagleActionPayload.ACTION_VORTEX_X
				|| DomainWorldTour.isActive()) {
			restoreCameraIfNeeded(client);
			return;
		}

		updateVortexCamera(client, local);
	}

	private static void updateVortexCamera(Minecraft mc, ActionTrack track) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (vortexCameraAnchor == null || vortexCameraLevel != mc.level) {
			vortexCameraAnchor = new EagleVfxEntity(ModEntityTypes.EAGLE_VFX, mc.level);
			vortexCameraLevel = mc.level;
		}
		double camEyeY = track.anchor.y + mc.player.getEyeHeight();
		double feetY = camEyeY - vortexCameraAnchor.getEyeHeight();
		float yaw = mc.player.getYRot();
		float pitch = mc.player.getXRot();
		vortexCameraAnchor.setPos(track.anchor.x, feetY, track.anchor.z);
		vortexCameraAnchor.setYRot(yaw);
		vortexCameraAnchor.setXRot(pitch);
		syncOldPosAndRot(vortexCameraAnchor, track.anchor.x, feetY, track.anchor.z, yaw, pitch);
		if (mc.getCameraEntity() != vortexCameraAnchor) {
			mc.setCameraEntity(vortexCameraAnchor);
		}
	}

	private static void restoreCameraIfNeeded(Minecraft mc) {
		EagleVfxEntity prev = vortexCameraAnchor;
		vortexCameraAnchor = null;
		vortexCameraLevel = null;
		if (prev != null && mc != null && mc.player != null && mc.getCameraEntity() == prev) {
			mc.setCameraEntity(mc.player);
		}
	}

	private static void syncOldPosAndRot(Entity e, double x, double y, double z, float yaw, float pitch) {
		if (!setOldLookupDone) {
			setOldLookupDone = true;
			try {
				Method m = Entity.class.getDeclaredMethod("setOldPosAndRot");
				m.setAccessible(true);
				setOldPosAndRotMethod = m;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		if (setOldPosAndRotMethod != null) {
			try {
				setOldPosAndRotMethod.invoke(e);
				return;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		setField(e, "xo", x);
		setField(e, "yo", y);
		setField(e, "zo", z);
		setField(e, "yRotO", yaw);
		setField(e, "xRotO", pitch);
	}

	private static void setField(Entity e, String name, Object value) {
		try {
			Field f = Entity.class.getDeclaredField(name);
			f.setAccessible(true);
			if (f.getType() == double.class) {
				f.setDouble(e, ((Number) value).doubleValue());
			} else if (f.getType() == float.class) {
				f.setFloat(e, ((Number) value).floatValue());
			}
		} catch (Throwable ignored) {
		}
	}

	public static void reset() {
		flying = false;
		feather = 100.0f;
		wasMotionControlled = false;
		REMOTE_FLYING.clear();
		ACTIVE_ACTIONS.clear();
		restoreCameraIfNeeded(Minecraft.getInstance());
	}
}
