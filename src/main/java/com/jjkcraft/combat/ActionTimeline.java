package com.jjkcraft.combat;

import org.jetbrains.annotations.Nullable;

/**
 * Action en cours d'un joueur. Logique pure, partagée client (prédiction) et serveur (autorité).
 */
public final class ActionTimeline {
	public enum Phase { IDLE, STARTUP, ACTIVE, RECOVERY }

	@Nullable
	private ActionDef current;
	private long startTick;

	public boolean canStart(ActionDef next, long nowTick, int toleranceTicks) {
		if (current == null) {
			return true;
		}
		long elapsed = nowTick - startTick + toleranceTicks;
		return current.allowsNext(next.kind(), (int) Math.max(0L, elapsed));
	}

	public void start(ActionDef next, long nowTick) {
		current = next;
		startTick = nowTick;
	}

	public Phase phase(long nowTick) {
		if (current == null) {
			return Phase.IDLE;
		}
		long elapsed = nowTick - startTick;
		if (elapsed >= current.totalTicks()) {
			return Phase.IDLE;
		}
		if (elapsed < current.startupTicks()) {
			return Phase.STARTUP;
		}
		if (elapsed < current.startupTicks() + current.activeTicks()) {
			return Phase.ACTIVE;
		}
		return Phase.RECOVERY;
	}

	@Nullable
	public ActionDef current() {
		return current;
	}

	public void clear() {
		current = null;
	}
}
