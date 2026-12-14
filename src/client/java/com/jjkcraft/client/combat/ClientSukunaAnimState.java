package com.jjkcraft.client.combat;

import com.jjkcraft.ability.SpiderCutAbility;
import com.jjkcraft.combat.CuttingDashTiming;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.combat.SukunaM1Timing;
import com.jjkcraft.combat.SukunaSlashProjectileTiming;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.network.SukunaHoldPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit cote client les animations 1ere et 3eme personne de Sukuna (local + joueurs distants) :
 * - Maintien du clic gauche de Demantelement (posture armee, curseur libre)
 * - Double coupure en X au clic droit (mouvement croise des deux bras)
 * - Coupure rapide orientee selon rollAngle (sens du mouvement de souris)
 * - Combo M1 en quatre temps : swing droit, coup de pied tournant, salto double pied, slash X
 */
public final class ClientSukunaAnimState {
	public static final int CROSS_ANIM_TICKS = 10;
	public static final int DRAG_ANIM_TICKS = 8;

	public static final int M1_COMBO_LENGTH = SukunaM1Timing.COMBO_LENGTH;
	/** Variantes d'animation : les 4 coups du combo + le coup de pied inverse du Slash Projectile. */
	public static final int M1_ANIM_VARIANTS = SukunaM1Timing.COMBO_LENGTH + 3;
	private static final int[] M1_DURATIONS = SukunaM1Timing.DURATIONS;
	private static final int[] M1_CHAIN_FROM = SukunaM1Timing.CHAIN_FROM;
	private static final long M1_COMBO_WINDOW_TICKS = SukunaM1Timing.COMBO_RESET_TICKS;

	private static final Map<Integer, RemoteSukunaAnim> REMOTE_ANIMS = new ConcurrentHashMap<>();
	private static final Map<Integer, RemoteM1Anim> REMOTE_M1 = new ConcurrentHashMap<>();

	private static final class RemoteM1Anim {
		long startTick;
		int comboIndex;
		int duration;
	}

	private static boolean localHolding = false;
	private static float localHoldRoll = 0.0f;
	private static float localHoldBlend = 0.0f;
	private static int localHoldTicks = 0;
	private static int holdSyncCounter = 0;

	private static int localSlashMode = -1; // -1 none, 0 X-slash, 1 dragged
	private static int localSlashTicks = 0;
	private static int localSlashDuration = CROSS_ANIM_TICKS;
	private static float localSlashRoll = 0.0f;

	private static long clockTick = 0L;
	private static long localM1StartTick = -1000L;
	private static int localM1Index = 0;
	private static int localM1NextIndex = 0;
	private static int localM1Duration = M1_DURATIONS[0];
	private static long localM1BufferUntil = -1L;
	private static boolean localKickMirrored = false;
	private static long localKickBusyUntil = -1L;
	private static long localKickCooldownUntil = -1L;
	private static boolean localDashAnim = false;
	private static long localDashBusyUntil = -1L;
	private static long localDashCooldownUntil = -1L;
	private static boolean localSpiderCutAnim = false;
	private static long localSpiderCutBusyUntil = -1L;
	private static long localSpiderCutCooldownUntil = -1L;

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
		localSlashDuration = slashDuration(mode);
		localSlashRoll = rollAngle;
	}

	public static boolean canStartRealitySlash() {
		return localSlashMode < 0 && !localHolding && !isAnyActionBusy();
	}

	private static int slashDuration(int mode) {
		return switch (mode) {
			case SukunaAnimPayload.MODE_CLEAVE_SNAP -> SukunaParameters.CLEAVE_ANIMATION_TICKS;
			case SukunaAnimPayload.MODE_REALITY_CHARGE -> SukunaParameters.REALITY_SLASH_ANIMATION_TICKS;
			case SukunaAnimPayload.MODE_REALITY_RELEASE -> SukunaParameters.REALITY_SLASH_RELEASE_TICKS;
			case SukunaAnimPayload.MODE_FUGA_CHARGE -> SukunaParameters.FUGA_CHARGE_TICKS;
			case SukunaAnimPayload.MODE_FUGA_RELEASE -> SukunaParameters.FUGA_RELEASE_ANIMATION_TICKS;
			case SukunaAnimPayload.MODE_PROJECTILE -> DRAG_ANIM_TICKS;
			default -> CROSS_ANIM_TICKS;
		};
	}

	/**
	 * Memorise un clic de M1 : s'il tombe un peu trop tot (pendant la fin du coup precedent),
	 * il sera execute automatiquement des que l'enchainement est possible.
	 */
	public static void queueLocalM1() {
		if (localHolding || localSlashMode >= 0 || isAnyActionBusy()) {
			return;
		}
		localM1BufferUntil = clockTick + SukunaM1Timing.INPUT_BUFFER_TICKS;
	}

	/**
	 * A appeler chaque tick : lance le coup en attente si possible.
	 * @return true si un nouveau coup vient de demarrer (il faut alors prevenir le serveur)
	 */
	public static boolean pollLocalM1() {
		if (localM1BufferUntil < 0L) {
			return false;
		}
		if (clockTick > localM1BufferUntil) {
			localM1BufferUntil = -1L;
			return false;
		}
		if (localHolding || localSlashMode >= 0 || isAnyActionBusy()) {
			localM1BufferUntil = -1L;
			return false;
		}
		if (triggerLocalM1()) {
			localM1BufferUntil = -1L;
			return true;
		}
		return false;
	}

	/**
	 * Declenche l'etape suivante du combo M1 4 coups de Sukuna sans modifier les hitboxes ni les degats.
	 * Le coup suivant peut partir avant la fin du precedent (fenetre d'annulation), pour un enchainement fluide.
	 */
	public static boolean triggerLocalM1() {
		if (localHolding || localSlashMode >= 0 || isAnyActionBusy()) {
			return false;
		}
		long sinceLast = clockTick - localM1StartTick;
		if (sinceLast >= 0 && sinceLast < M1_CHAIN_FROM[localM1Index]) {
			return false;
		}
		int idx = (sinceLast > M1_COMBO_WINDOW_TICKS) ? 0 : localM1NextIndex;
		localKickMirrored = false;
		localDashAnim = false;
		localSpiderCutAnim = false;
		localM1Index = idx;
		localM1NextIndex = (idx + 1) % M1_COMBO_LENGTH;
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
		if (localSpiderCutAnim) {
			return SpiderCutAbility.ANIM_SPIDER_CUT;
		}
		if (localDashAnim) {
			return CuttingDashTiming.ANIM_DASH;
		}
		return localKickMirrored ? SukunaSlashProjectileTiming.ANIM_KICK_MIRRORED : localM1Index;
	}

	/** Vrai pendant la sequence du Slash Projectile : le M1 est bloque. */
	public static boolean isKickSequenceBusy() {
		return clockTick < localKickBusyUntil;
	}

	public static boolean canStartKickSequence() {
		return clockTick >= localKickCooldownUntil && !isAnyActionBusy() && !localHolding && localSlashMode < 0;
	}

	/** Vrai pendant le Cutting Dash (touche [2]) : le M1 est bloque. */
	public static boolean isDashBusy() {
		return clockTick < localDashBusyUntil;
	}

	/** Vrai pendant la frappe du pied de Spider Cut (touche [3]). */
	public static boolean isSpiderCutBusy() {
		return clockTick < localSpiderCutBusyUntil;
	}

	/** Une sequence d'attaque (Slash Projectile, Cutting Dash ou Spider Cut) est en cours. */
	public static boolean isAnyActionBusy() {
		return isKickSequenceBusy() || isDashBusy() || isSpiderCutBusy();
	}

	public static boolean canStartDash() {
		return clockTick >= localDashCooldownUntil && !isAnyActionBusy() && !localHolding && localSlashMode < 0;
	}

	public static void clearSpiderCutCooldown() {
		localSpiderCutBusyUntil = -1L;
		localSpiderCutCooldownUntil = -1L;
		localSpiderCutAnim = false;
	}

	public static boolean canStartSpiderCut() {
		return clockTick >= localSpiderCutCooldownUntil && !isAnyActionBusy() && !localHolding && localSlashMode < 0;
	}

	/** Debut du Cutting Dash : animation (canal M1, index ANIM_DASH) lancee tout de suite pour le joueur local. */
	public static void beginLocalSpiderCut() {
		localSpiderCutBusyUntil = clockTick + SukunaParameters.SPIDER_CUT_BUSY_TICKS;
		localSpiderCutCooldownUntil = clockTick + SukunaParameters.SPIDER_CUT_COOLDOWN;
		localM1BufferUntil = -1L;
		localKickMirrored = false;
		localDashAnim = false;
		localSpiderCutAnim = true;
		localM1StartTick = clockTick;
		localM1Index = SukunaSlashProjectileTiming.ANIM_KICK;
		localM1NextIndex = 0;
		localM1Duration = SpiderCutAbility.TOTAL_TICKS;
	}

	public static void beginLocalDash() {
		localDashBusyUntil = clockTick + CuttingDashTiming.TOTAL_TICKS;
		localDashCooldownUntil = clockTick + CuttingDashTiming.COOLDOWN_TICKS;
		localM1BufferUntil = -1L;
		localKickMirrored = false;
		localSpiderCutAnim = false;
		localDashAnim = true;
		localM1StartTick = clockTick;
		localM1Index = SukunaSlashProjectileTiming.ANIM_KICK; // index "sur" pour les tableaux du combo
		localM1NextIndex = 0;
		localM1Duration = CuttingDashTiming.TOTAL_TICKS;
	}

	/** Debut du Slash Projectile : 1er coup de pied tout de suite (le 2e arrive par synchronisation serveur). */
	public static void beginLocalKickSequence() {
		localKickBusyUntil = clockTick + SukunaSlashProjectileTiming.TOTAL_TICKS;
		localKickCooldownUntil = clockTick + SukunaSlashProjectileTiming.COOLDOWN_TICKS;
		localM1BufferUntil = -1L;
		startLocalKick(false);
	}

	/** Lance le coup de pied tournant du M1-2 (ou son inverse) pour le joueur local. */
	public static void startLocalKick(boolean mirrored) {
		localDashAnim = false;
		localSpiderCutAnim = false;
		localKickMirrored = mirrored;
		localM1StartTick = clockTick;
		localM1Index = SukunaSlashProjectileTiming.ANIM_KICK;
		localM1NextIndex = 0;
		localM1Duration = SukunaSlashProjectileTiming.KICK_TICKS;
	}

	public static void onRemoteM1(int entityId, int comboIndex, int duration) {
		RemoteM1Anim anim = new RemoteM1Anim();
		anim.startTick = clockTick;
		anim.comboIndex = Mth.clamp(comboIndex, 0, M1_ANIM_VARIANTS - 1);
		anim.duration = Math.max(1, duration);
		REMOTE_M1.put(entityId, anim);
	}

	public static float getRemoteM1Progress(int entityId, float partialTick) {
		RemoteM1Anim anim = REMOTE_M1.get(entityId);
		if (anim == null) return -1.0f;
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
			anim.slashDuration = slashDuration(animMode);
			anim.slashRoll = rollAngle;
		}
	}

	public static void tick() {
		clockTick++;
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
		REMOTE_M1.entrySet().removeIf(entry -> clockTick - entry.getValue().startTick >= entry.getValue().duration);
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
		localM1StartTick = -1000L;
		localM1Index = 0;
		localM1NextIndex = 0;
		localM1Duration = M1_DURATIONS[0];
		localM1BufferUntil = -1L;
		localKickMirrored = false;
		localKickBusyUntil = -1L;
		localKickCooldownUntil = -1L;
		localDashAnim = false;
		localDashBusyUntil = -1L;
		localDashCooldownUntil = -1L;
		localSpiderCutAnim = false;
		localSpiderCutBusyUntil = -1L;
		localSpiderCutCooldownUntil = -1L;
		REMOTE_ANIMS.clear();
		REMOTE_M1.clear();
	}
}
