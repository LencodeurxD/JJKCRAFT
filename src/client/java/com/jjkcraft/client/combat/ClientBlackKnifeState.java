package com.jjkcraft.client.combat;

import com.jjkcraft.combat.BlackKnifeM1Timing;
import com.jjkcraft.parameter.BlackKnifeParameters;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit cote client les animations M1 et Star Attack [1] de Black Knife,
 * et bloque le deplacement du lanceur pendant toute la canalisation de l'attaque.
 */
public final class ClientBlackKnifeState {
	public static final int COMBO_LENGTH = BlackKnifeM1Timing.COMBO_LENGTH;
	private static final int[] M1_DURATIONS = BlackKnifeM1Timing.DURATIONS;
	private static final int[] M1_CHAIN_FROM = BlackKnifeM1Timing.CHAIN_FROM;

	private static final Map<Integer, RemoteM1Anim> REMOTE_M1 = new ConcurrentHashMap<>();

	private static final class RemoteM1Anim {
		long startTick;
		int comboIndex;
		int duration;
	}

	private static long clockTick = 0L;
	private static long localM1StartTick = -1000L;
	private static int localM1Index = 0;
	private static int localM1NextIndex = 0;
	private static int localM1Duration = M1_DURATIONS[0];
	private static long localM1BufferUntil = -1L;

	private static long localStarStartTick = -1000L;
	private static int localStarDuration = BlackKnifeParameters.STAR_TOTAL_TICKS;
	private static final Map<Integer, RemoteStarAnim> REMOTE_STAR = new ConcurrentHashMap<>();

	private static final class RemoteStarAnim {
		long startTick;
		int duration;
	}

	private ClientBlackKnifeState() {}

	public static void queueLocalM1() {
		if (BlackKnifeIntroState.isInputLocked() || isLocalMovementLocked()) {
			return;
		}
		localM1BufferUntil = clockTick + BlackKnifeM1Timing.INPUT_BUFFER_TICKS;
	}

	public static boolean pollLocalM1() {
		if (localM1BufferUntil < 0L) {
			return false;
		}
		if (clockTick > localM1BufferUntil) {
			localM1BufferUntil = -1L;
			return false;
		}
		if (triggerLocalM1()) {
			localM1BufferUntil = -1L;
			return true;
		}
		return false;
	}

	public static boolean triggerLocalM1() {
		if (BlackKnifeIntroState.isInputLocked() || isLocalMovementLocked()) {
			return false;
		}
		long sinceLast = clockTick - localM1StartTick;
		if (sinceLast >= 0L && sinceLast < M1_CHAIN_FROM[localM1Index]) {
			return false;
		}
		int idx = localM1NextIndex % COMBO_LENGTH;
		localM1Index = idx;
		localM1NextIndex = (idx + 1) % COMBO_LENGTH;
		localM1StartTick = clockTick;
		localM1Duration = M1_DURATIONS[idx];
		return true;
	}

	public static float getLocalM1Progress(float partialTick) {
		float elapsed = (clockTick - localM1StartTick) + partialTick;
		if (elapsed < 0.0f || elapsed >= localM1Duration) {
			return -1.0f;
		}
		return elapsed / localM1Duration;
	}

	public static int getLocalM1ComboIndex() {
		return localM1Index;
	}

	public static void onRemoteM1(int entityId, int comboIndex, int duration) {
		RemoteM1Anim anim = new RemoteM1Anim();
		anim.startTick = clockTick;
		anim.comboIndex = Mth.clamp(comboIndex, 0, COMBO_LENGTH - 1);
		anim.duration = Math.max(1, duration);
		REMOTE_M1.put(entityId, anim);
	}

	public static float getRemoteM1Progress(int entityId, float partialTick) {
		RemoteM1Anim anim = REMOTE_M1.get(entityId);
		if (anim == null) {
			return -1.0f;
		}
		float elapsed = (clockTick - anim.startTick) + partialTick;
		if (elapsed >= anim.duration) {
			REMOTE_M1.remove(entityId, anim);
			return -1.0f;
		}
		return Math.max(0.0f, elapsed / anim.duration);
	}

	public static int getRemoteM1ComboIndex(int entityId) {
		RemoteM1Anim anim = REMOTE_M1.get(entityId);
		return anim != null ? anim.comboIndex : 0;
	}

	public static boolean canStartStarAttack() {
		if (BlackKnifeIntroState.isInputLocked() || isLocalMovementLocked()) {
			return false;
		}
		float p = getLocalStarProgress(0.0f);
		return p < 0.0f || p >= 0.85f;
	}

	public static void beginLocalStarAttack(int durationTicks) {
		localStarStartTick = clockTick;
		localStarDuration = Math.max(1, durationTicks);
	}

	public static boolean isLocalMovementLocked() {
		long elapsed = clockTick - localStarStartTick;
		return elapsed >= 0L && elapsed < BlackKnifeParameters.STAR_CASTER_FREEZE_TICKS;
	}

	public static void lockMovementTick(Minecraft client) {
		if (!isLocalMovementLocked() || client.player == null) {
			return;
		}
		client.options.keyUp.setDown(false);
		client.options.keyDown.setDown(false);
		client.options.keyLeft.setDown(false);
		client.options.keyRight.setDown(false);
		client.options.keyJump.setDown(false);
		client.options.keyShift.setDown(false);
		client.options.keySprint.setDown(false);
		client.player.setSprinting(false);
		client.player.setDeltaMovement(Vec3.ZERO);
	}

	public static float getLocalStarProgress(float partialTick) {
		float elapsed = (clockTick - localStarStartTick) + partialTick;
		if (elapsed < 0.0f || elapsed >= localStarDuration) {
			return -1.0f;
		}
		return elapsed / localStarDuration;
	}

	public static void onRemoteStarAttack(int entityId, int durationTicks) {
		RemoteStarAnim anim = new RemoteStarAnim();
		anim.startTick = clockTick;
		anim.duration = Math.max(1, durationTicks);
		REMOTE_STAR.put(entityId, anim);
	}

	public static float getRemoteStarProgress(int entityId, float partialTick) {
		RemoteStarAnim anim = REMOTE_STAR.get(entityId);
		if (anim == null) {
			return -1.0f;
		}
		float elapsed = (clockTick - anim.startTick) + partialTick;
		if (elapsed >= anim.duration) {
			REMOTE_STAR.remove(entityId, anim);
			return -1.0f;
		}
		return Math.max(0.0f, elapsed / anim.duration);
	}

	public static void tick() {
		clockTick++;
		REMOTE_M1.entrySet().removeIf(entry -> clockTick - entry.getValue().startTick >= entry.getValue().duration);
		REMOTE_STAR.entrySet().removeIf(entry -> clockTick - entry.getValue().startTick >= entry.getValue().duration);
	}

	public static void reset() {
		localM1StartTick = -1000L;
		localM1Index = 0;
		localM1NextIndex = 0;
		localM1Duration = M1_DURATIONS[0];
		localM1BufferUntil = -1L;
		localStarStartTick = -1000L;
		localStarDuration = BlackKnifeParameters.STAR_TOTAL_TICKS;
		REMOTE_M1.clear();
		REMOTE_STAR.clear();
	}
}
