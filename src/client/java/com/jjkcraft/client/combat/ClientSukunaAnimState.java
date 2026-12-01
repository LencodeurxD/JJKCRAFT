package com.jjkcraft.client.combat;

import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaHoldPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit côté client les animations 1ère et 3ème personne de Sukuna (local + joueurs distants) :
 * - Maintien du clic gauche (posture armée, curseur libre)
 * - Double coupure en X au clic droit (mouvement croisé des deux bras)
 * - Coupure rapide orientée selon rollAngle (sens du mouvement de souris)
 */
public final class ClientSukunaAnimState {
	public static final int CROSS_ANIM_TICKS = 10;
	public static final int DRAG_ANIM_TICKS = 8;

	private static final Map<Integer, RemoteSukunaAnim> REMOTE_ANIMS = new ConcurrentHashMap<>();

	private static boolean localHolding = false;
	private static float localHoldRoll = 0.0f;
	private static float localHoldBlend = 0.0f;
	private static int localHoldTicks = 0;
	private static int holdSyncCounter = 0;

	private static int localSlashMode = -1; // -1 none, 0 X-slash, 1 dragged
	private static int localSlashTicks = 0;
	private static int localSlashDuration = CROSS_ANIM_TICKS;
	private static float localSlashRoll = 0.0f;

	private ClientSukunaAnimState() {}

	public static final class RemoteSukunaAnim {
		public boolean holding = false;
		public float holdRoll = 0.0f;
		public float holdBlend = 0.0f;
		public int holdTicks = 0;
		public int slashMode = -1;
		public int slashTicks = 0;
		public int slashDuration = CROSS_ANIM_TICKS;
		public float slashRoll = 0.0f;

		public float getSlashProgress(float partialTick) {
			if (slashMode < 0) return 0.0f;
			return Mth.clamp((slashTicks + partialTick) / slashDuration, 0.0f, 1.0f);
		}

		public float getActiveRoll() {
			return slashMode >= 0 ? slashRoll : holdRoll;
		}
	}

	public static void setLocalHold(boolean holding, float rollAngle) {
		boolean stateChanged = (localHolding != holding);
		localHolding = holding;
		localHoldRoll = rollAngle;
		if (holding && localHoldBlend < 0.25f) {
			localHoldBlend = 0.25f;
		}
		if (stateChanged || (holding && (++holdSyncCounter % 3 == 0))) {
			ClientPlayNetworking.send(new SukunaHoldPayload(holding, rollAngle));
		}
		if (!holding) {
			holdSyncCounter = 0;
		}
	}

	public static void triggerLocalSlash(int mode, float rollAngle) {
		localSlashMode = mode;
		localSlashTicks = 0;
		localSlashDuration = (mode == SukunaAnimPayload.MODE_PROJECTILE) ? DRAG_ANIM_TICKS : CROSS_ANIM_TICKS;
		localSlashRoll = rollAngle;
	}

	public static void onRemoteAnim(int entityId, int animMode, float rollAngle, boolean holding) {
		RemoteSukunaAnim anim = REMOTE_ANIMS.computeIfAbsent(entityId, ignored -> new RemoteSukunaAnim());
		if (animMode == SukunaAnimPayload.MODE_HOLD) {
			anim.holding = holding;
			anim.holdRoll = rollAngle;
			if (holding && anim.holdBlend < 0.25f) {
				anim.holdBlend = 0.25f;
			}
		} else {
			anim.holding = false;
			anim.slashMode = animMode;
			anim.slashTicks = 0;
			anim.slashDuration = (animMode == SukunaAnimPayload.MODE_PROJECTILE) ? DRAG_ANIM_TICKS : CROSS_ANIM_TICKS;
			anim.slashRoll = rollAngle;
		}
	}

	public static void tick() {
		float targetHold = localHolding ? 1.0f : 0.0f;
		localHoldBlend = Mth.lerp(0.36f, localHoldBlend, targetHold);
		if (localHolding) {
			localHoldTicks++;
		} else if (localHoldBlend < 0.02f) {
			localHoldTicks = 0;
		}

		if (localSlashMode >= 0) {
			localSlashTicks++;
			if (localSlashTicks >= localSlashDuration) {
				localSlashMode = -1;
				localSlashTicks = 0;
			}
		}

		REMOTE_ANIMS.entrySet().removeIf(entry -> {
			RemoteSukunaAnim st = entry.getValue();
			st.holdBlend = Mth.lerp(0.36f, st.holdBlend, st.holding ? 1.0f : 0.0f);
			if (st.holding) {
				st.holdTicks++;
			} else if (st.holdBlend < 0.02f) {
				st.holdTicks = 0;
			}
			if (st.slashMode >= 0) {
				st.slashTicks++;
				if (st.slashTicks >= st.slashDuration) {
					st.slashMode = -1;
					st.slashTicks = 0;
				}
			}
			return !st.holding && st.holdBlend < 0.01f && st.slashMode < 0;
		});
	}

	public static boolean isLocalFirstPersonVisible() {
		return localSlashMode >= 0 || localHolding || localHoldBlend > 0.02f;
	}

	public static int getLocalSlashMode() { return localSlashMode; }

	public static float getLocalSlashProgress(float partialTick) {
		if (localSlashMode < 0) return 0.0f;
		return Mth.clamp((localSlashTicks + partialTick) / localSlashDuration, 0.0f, 1.0f);
	}

	public static float getLocalActiveRoll() {
		return localSlashMode >= 0 ? localSlashRoll : localHoldRoll;
	}

	public static float getLocalHoldBlend() { return localHoldBlend; }
	public static int getLocalHoldTicks() { return localHoldTicks; }

	@Nullable
	public static RemoteSukunaAnim getRemote(int entityId) {
		return REMOTE_ANIMS.get(entityId);
	}

	public static void reset() {
		localHolding = false;
		localHoldRoll = 0.0f;
		localHoldBlend = 0.0f;
		localHoldTicks = 0;
		holdSyncCounter = 0;
		localSlashMode = -1;
		localSlashTicks = 0;
		localSlashRoll = 0.0f;
		REMOTE_ANIMS.clear();
	}
}
