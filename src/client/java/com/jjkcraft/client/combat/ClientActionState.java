package com.jjkcraft.client.combat;

import com.jjkcraft.combat.ActionDef;
import com.jjkcraft.combat.ActionDefs;
import com.jjkcraft.combat.ActionTimeline;
import com.jjkcraft.spell.CombatSpell;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prédiction client de l'action en cours + tampon d'entrée (input buffer).
 * Gère le combo M1 à 3 coups (Bim -> Bam -> Boum) en local et pour les joueurs distants.
 */
public final class ClientActionState {
	public static final int BUFFER_TICKS = 4;
	public static final int M1_SLOT = 100;
	private static final int M1_COMBO_LENGTH = 3;
	private static final long M1_COMBO_WINDOW_TICKS = 22L;

	private static final class RemoteM1 {
		long startTick;
		int comboIndex;
		int totalTicks;
	}

	private static final ActionTimeline TIMELINE = new ActionTimeline();
	private static final Map<Integer, RemoteM1> REMOTE_M1 = new ConcurrentHashMap<>();
	private static long now = 0L;
	private static int bufferedSlot = -1;
	private static boolean bufferedAlt = false;
	private static long bufferExpireTick = 0L;
	private static long m1StartTick = -1000L;
	private static int m1NextIndex = 0;
	private static int m1ActiveIndex = 0;
	private static ActionDef m1ActiveDef = ActionDefs.M1;

	private ClientActionState() {}

	public static void tick() {
		now++;
		if (bufferedSlot >= 0 && now > bufferExpireTick) {
			clearBuffer();
		}
	}

	public static void buffer(int slot, boolean alt) {
		bufferedSlot = slot;
		bufferedAlt = alt;
		bufferExpireTick = now + BUFFER_TICKS;
	}

	public static boolean hasBuffered() {
		return bufferedSlot >= 0;
	}

	public static int bufferedSlot() {
		return bufferedSlot;
	}

	public static boolean bufferedAlt() {
		return bufferedAlt;
	}

	public static void clearBuffer() {
		bufferedSlot = -1;
		bufferedAlt = false;
	}

	public static boolean tryStart(CombatSpell spell) {
		ActionDef def = ActionDefs.of(spell);
		if (def == null) {
			return true;
		}
		if (!TIMELINE.canStart(def, now, 0)) {
			return false;
		}
		TIMELINE.start(def, now);
		return true;
	}

	/** @return true si un coup du combo 3 coups (0=Bim, 1=Bam, 2=Boum) peut démarrer. */
	public static boolean tryStartM1() {
		int upcoming = (now - m1StartTick > M1_COMBO_WINDOW_TICKS) ? 0 : m1NextIndex;
		ActionDef def = (upcoming == M1_COMBO_LENGTH - 1) ? ActionDefs.M1_FINISHER : ActionDefs.M1;
		if (!TIMELINE.canStart(def, now, 0)) {
			return false;
		}
		TIMELINE.start(def, now);
		m1ActiveIndex = upcoming;
		m1ActiveDef = def;
		m1NextIndex = (upcoming + 1) % M1_COMBO_LENGTH;
		m1StartTick = now;
		return true;
	}

	public static float getLocalM1Progress(float partialTick) {
		float elapsed = (now - m1StartTick) + partialTick;
		float total = m1ActiveDef.totalTicks();
		if (elapsed < 0.0f || elapsed >= total) {
			return -1.0f;
		}
		return elapsed / total;
	}

	public static int getLocalM1ComboIndex() {
		return m1ActiveIndex;
	}

	public static void onRemoteM1(int entityId, int comboIndex, int totalTicks) {
		RemoteM1 remote = new RemoteM1();
		remote.startTick = now;
		remote.comboIndex = comboIndex;
		remote.totalTicks = Math.max(1, totalTicks);
		REMOTE_M1.put(entityId, remote);
	}

	public static float getRemoteM1Progress(int entityId, float partialTick) {
		RemoteM1 remote = REMOTE_M1.get(entityId);
		if (remote == null) {
			return -1.0f;
		}
		float elapsed = (now - remote.startTick) + partialTick;
		if (elapsed < 0.0f || elapsed >= remote.totalTicks) {
			return -1.0f;
		}
		return elapsed / remote.totalTicks;
	}

	public static int getRemoteM1ComboIndex(int entityId) {
		RemoteM1 remote = REMOTE_M1.get(entityId);
		return remote != null ? remote.comboIndex : 0;
	}

	public static ActionTimeline.Phase phase() {
		return TIMELINE.phase(now);
	}

	public static void onServerReject() {
		TIMELINE.clear();
		clearBuffer();
		m1StartTick = -1000L;
		m1NextIndex = 0;
		m1ActiveIndex = 0;
		m1ActiveDef = ActionDefs.M1;
	}

	public static void reset() {
		TIMELINE.clear();
		clearBuffer();
		REMOTE_M1.clear();
		m1StartTick = -1000L;
		m1NextIndex = 0;
		m1ActiveIndex = 0;
		m1ActiveDef = ActionDefs.M1;
	}
}
