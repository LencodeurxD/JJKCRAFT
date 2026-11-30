package com.jjkcraft.client.combat;

import com.jjkcraft.network.ImpactFramePayload;

public final class ImpactFrameState {

	public enum Phase {
		IDLE,
		KA,
		FREEZE,
		BOOM,
		AFTERSHOCK
	}

	private static final long KA_DURATION_NANOS = 48_000_000L;
	private static final long FREEZE_SAFETY_TIMEOUT_NANOS = 230_000_000L;
	private static final long PURPLE_FREEZE_DURATION_NANOS = 500_000_000L;
	private static final long DOMAIN_INVERT_DURATION_NANOS = 150_000_000L;
	private static final long DOMAIN_EYE_DURATION_NANOS = 250_000_000L;
	private static final long DOMAIN_BURST_DURATION_NANOS = 200_000_000L;
	private static final long BOOM_DURATION_NANOS = 135_000_000L;
	private static final long AFTERSHOCK_DURATION_NANOS = 160_000_000L;

	private static Phase currentPhase = Phase.IDLE;
	private static long sequenceStartNanos = 0L;
	private static long boomStartNanos = 0L;
	private static float intensity = 1.0f;
	private static boolean purpleFreezeMode = false;
	private static boolean domainMode = false;

	private ImpactFrameState() {
	}

	public static void trigger(float impactIntensity) {
		trigger(impactIntensity, ImpactFramePayload.PHASE_FULL);
	}

	public static void trigger(float impactIntensity, byte packetPhase) {
		long now = System.nanoTime();
		float clamped = Math.max(0.15f, Math.min(1.0f, impactIntensity));

		if (packetPhase == ImpactFramePayload.PHASE_DOMAIN_INVERT) {
			domainMode = true;
			purpleFreezeMode = false;
			intensity = 1.0f;
			sequenceStartNanos = now;
			boomStartNanos = 0L;
			currentPhase = Phase.KA;
			return;
		}
		if (packetPhase == ImpactFramePayload.PHASE_DOMAIN_EYE) {
			domainMode = true;
			purpleFreezeMode = false;
			intensity = 1.0f;
			sequenceStartNanos = now;
			currentPhase = Phase.FREEZE;
			return;
		}
		if (packetPhase == ImpactFramePayload.PHASE_DOMAIN_BURST) {
			domainMode = true;
			purpleFreezeMode = false;
			intensity = 1.0f;
			boomStartNanos = now;
			currentPhase = Phase.BOOM;
			return;
		}

		domainMode = false;
		if (packetPhase == ImpactFramePayload.PHASE_PURPLE_FREEZE) {
			purpleFreezeMode = true;
			intensity = 1.0f;
			sequenceStartNanos = now;
			boomStartNanos = 0L;
			currentPhase = Phase.FREEZE;
			return;
		}
		if (packetPhase == ImpactFramePayload.PHASE_PURPLE_BOOM) {
			purpleFreezeMode = true;
			intensity = 1.0f;
			boomStartNanos = now;
			currentPhase = Phase.BOOM;
			return;
		}
		purpleFreezeMode = false;
		if (packetPhase == ImpactFramePayload.PHASE_BOOM) {
			intensity = Math.max(intensity, clamped);
			if (currentPhase == Phase.IDLE) {
				sequenceStartNanos = now;
			}
			boomStartNanos = now;
			currentPhase = Phase.BOOM;
			return;
		}
		intensity = clamped;
		sequenceStartNanos = now;
		boomStartNanos = 0L;
		currentPhase = Phase.KA;
	}

	public static void reset() {
		currentPhase = Phase.IDLE;
		sequenceStartNanos = 0L;
		boomStartNanos = 0L;
		intensity = 1.0f;
		purpleFreezeMode = false;
		domainMode = false;
	}

	public static boolean isDomainMode() {
		return domainMode;
	}

	public static boolean isPurpleFreezeMode() {
		return purpleFreezeMode;
	}

	public static boolean isPurpleFreezeActive() {
		return purpleFreezeMode && getPhase() == Phase.FREEZE;
	}

	public static boolean isActive() {
		updatePhase();
		return currentPhase != Phase.IDLE;
	}

	public static Phase getPhase() {
		updatePhase();
		return currentPhase;
	}

	public static float getIntensity() {
		return intensity;
	}

	public static float getPhaseProgress() {
		updatePhase();
		long now = System.nanoTime();
		if (domainMode) {
			return switch (currentPhase) {
				case IDLE -> 1.0f;
				case KA -> clamp01((now - sequenceStartNanos) / (double) DOMAIN_INVERT_DURATION_NANOS);
				case FREEZE -> clamp01((now - sequenceStartNanos) / (double) DOMAIN_EYE_DURATION_NANOS);
				case BOOM -> clamp01((now - boomStartNanos) / (double) DOMAIN_BURST_DURATION_NANOS);
				case AFTERSHOCK -> clamp01((now - (boomStartNanos + DOMAIN_BURST_DURATION_NANOS)) / (double) AFTERSHOCK_DURATION_NANOS);
			};
		}
		double scale = purpleFreezeMode ? 1.0 : (0.72 + 0.28 * intensity);
		return switch (currentPhase) {
			case IDLE -> 1.0f;
			case KA -> clamp01((now - sequenceStartNanos) / (KA_DURATION_NANOS * scale));
			case FREEZE -> {
				if (purpleFreezeMode) {
					yield clamp01((now - sequenceStartNanos) / (double) PURPLE_FREEZE_DURATION_NANOS);
				}
				long kaEnd = sequenceStartNanos + (long) (KA_DURATION_NANOS * scale);
				yield clamp01((now - kaEnd) / (FREEZE_SAFETY_TIMEOUT_NANOS * scale));
			}
			case BOOM -> clamp01((now - boomStartNanos) / (BOOM_DURATION_NANOS * scale));
			case AFTERSHOCK -> {
				long afterStart = boomStartNanos + (long) (BOOM_DURATION_NANOS * scale);
				yield clamp01((now - afterStart) / (AFTERSHOCK_DURATION_NANOS * scale));
			}
		};
	}

	public static float getShakeOffsetX(int screenWidth) {
		Phase phase = getPhase();
		if (phase == Phase.IDLE || phase == Phase.FREEZE) {
			return 0.0f;
		}
		float p = getPhaseProgress();
		float baseAmp = Math.max(4.0f, screenWidth * 0.011f) * intensity;
		float amp = switch (phase) {
			case KA -> baseAmp * 0.55f * (1.0f - p * 0.4f);
			case BOOM -> baseAmp * 1.15f * (float) Math.pow(1.0f - p, 1.5);
			case AFTERSHOCK -> baseAmp * 0.25f * (1.0f - p);
			default -> 0.0f;
		};
		double tMs = (System.nanoTime() - sequenceStartNanos) / 1_000_000.0;
		return (float) ((Math.sin(tMs * 0.43) * 0.65 + Math.cos(tMs * 0.97) * 0.35) * amp);
	}

	public static float getShakeOffsetY(int screenHeight) {
		Phase phase = getPhase();
		if (phase == Phase.IDLE || phase == Phase.FREEZE) {
			return 0.0f;
		}
		float p = getPhaseProgress();
		float baseAmp = Math.max(3.0f, screenHeight * 0.014f) * intensity;
		float amp = switch (phase) {
			case KA -> baseAmp * 0.55f * (1.0f - p * 0.4f);
			case BOOM -> baseAmp * 1.15f * (float) Math.pow(1.0f - p, 1.5);
			case AFTERSHOCK -> baseAmp * 0.25f * (1.0f - p);
			default -> 0.0f;
		};
		double tMs = (System.nanoTime() - sequenceStartNanos) / 1_000_000.0;
		return (float) ((Math.cos(tMs * 0.59) * 0.60 + Math.sin(tMs * 1.13) * 0.40) * amp);
	}

	private static void updatePhase() {
		if (currentPhase == Phase.IDLE) {
			return;
		}
		long now = System.nanoTime();
		if (domainMode) {
			if (currentPhase == Phase.KA && now >= sequenceStartNanos + DOMAIN_INVERT_DURATION_NANOS) {
				sequenceStartNanos = now;
				currentPhase = Phase.FREEZE;
			} else if (currentPhase == Phase.FREEZE && now >= sequenceStartNanos + DOMAIN_EYE_DURATION_NANOS) {
				boomStartNanos = now;
				currentPhase = Phase.BOOM;
			} else if (currentPhase == Phase.BOOM && now >= boomStartNanos + DOMAIN_BURST_DURATION_NANOS) {
				currentPhase = Phase.AFTERSHOCK;
			} else if (currentPhase == Phase.AFTERSHOCK && now >= boomStartNanos + DOMAIN_BURST_DURATION_NANOS + AFTERSHOCK_DURATION_NANOS) {
				reset();
			}
			return;
		}
		if (purpleFreezeMode) {
			if (currentPhase == Phase.FREEZE) {
				if (now >= sequenceStartNanos + PURPLE_FREEZE_DURATION_NANOS) {
					boomStartNanos = now;
					currentPhase = Phase.BOOM;
				}
			}
			if (currentPhase == Phase.BOOM) {
				if (now >= boomStartNanos + BOOM_DURATION_NANOS) {
					currentPhase = Phase.AFTERSHOCK;
				}
			}
			if (currentPhase == Phase.AFTERSHOCK) {
				if (now >= boomStartNanos + BOOM_DURATION_NANOS + AFTERSHOCK_DURATION_NANOS) {
					reset();
				}
			}
			return;
		}
		double scale = 0.72 + 0.28 * intensity;
		if (currentPhase == Phase.KA) {
			long kaEnd = sequenceStartNanos + (long) (KA_DURATION_NANOS * scale);
			if (now >= kaEnd) {
				currentPhase = Phase.FREEZE;
			}
		}
		if (currentPhase == Phase.FREEZE) {
			long freezeDeadline = sequenceStartNanos + (long) ((KA_DURATION_NANOS + FREEZE_SAFETY_TIMEOUT_NANOS) * scale);
			if (now >= freezeDeadline) {
				boomStartNanos = now;
				currentPhase = Phase.BOOM;
			}
		}
		if (currentPhase == Phase.BOOM) {
			long boomEnd = boomStartNanos + (long) (BOOM_DURATION_NANOS * scale);
			if (now >= boomEnd) {
				currentPhase = Phase.AFTERSHOCK;
			}
		}
		if (currentPhase == Phase.AFTERSHOCK) {
			long afterEnd = boomStartNanos + (long) ((BOOM_DURATION_NANOS + AFTERSHOCK_DURATION_NANOS) * scale);
			if (now >= afterEnd) {
				reset();
			}
		}
	}

	private static float clamp01(double value) {
		return (float) Math.max(0.0, Math.min(1.0, value));
	}
}
