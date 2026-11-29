package com.jjkcraft.client.combat;

public final class ImpactFrameState {
	private static long durationNanos = 220_000_000L;
	private static long triggeredAtNanos = 0L;
	private static float intensity = 1.0f;

	private ImpactFrameState() {
	}

	public static void trigger(float impactIntensity) {
		triggeredAtNanos = System.nanoTime();
		intensity = Math.max(0.15f, Math.min(1.0f, impactIntensity));
		durationNanos = (long) (150_000_000.0 + 115_000_000.0 * intensity);
	}

	public static boolean isActive() {
		if (triggeredAtNanos == 0L) {
			return false;
		}
		return (System.nanoTime() - triggeredAtNanos) < durationNanos;
	}

	public static float getProgress() {
		if (triggeredAtNanos == 0L) {
			return 1.0f;
		}
		long elapsed = System.nanoTime() - triggeredAtNanos;
		if (elapsed <= 0L) {
			return 0.0f;
		}
		if (elapsed >= durationNanos) {
			return 1.0f;
		}
		return elapsed / (float) durationNanos;
	}

	public static float getIntensity() {
		return intensity;
	}
}
