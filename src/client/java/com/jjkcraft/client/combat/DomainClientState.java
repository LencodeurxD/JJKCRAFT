package com.jjkcraft.client.combat;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.network.DomainStatePayload;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DomainClientState {
	private static boolean localDomainActive = false;
	private static boolean localHandSignActive = false;
	private static int localDomainPhase = DomainExpansionEntity.PHASE_HAND_SIGN;
	private static float localSignBlend = 0.0f;
	private static int localSignTicks = 0;
	private static int localWarpTicks = 0;
	/** Ticks depuis l'ouverture du Territoire (-1 = pas de titre à afficher). */
	private static int titleTicks = -1;
	private static final Map<Integer, RemoteSign> REMOTE_SIGNS = new HashMap<>();
	private static final Set<Integer> CAPTURED_ENTITY_IDS = new HashSet<>();

	public static final class RemoteSign {
		public boolean active;
		public float blend;
		public int ticks;
	}

	private DomainClientState() {}

	public static void onPayload(DomainStatePayload payload) {
		Minecraft mc = Minecraft.getInstance();
		int localId = mc.player != null ? mc.player.getId() : -1;
		if (payload.casterEntityId() == localId) {
			localHandSignActive = payload.handSignActive();
			localDomainActive = payload.domainActive();
			localDomainPhase = payload.phase();
			if (payload.handSignActive()) {
				localSignTicks = 0;
			}
			if (payload.phase() == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
				localWarpTicks = 0;
			}
		} else {
			RemoteSign sign = REMOTE_SIGNS.computeIfAbsent(payload.casterEntityId(), ignored -> new RemoteSign());
			sign.active = payload.handSignActive();
			if (payload.handSignActive()) {
				sign.ticks = 0;
			}
		}
		if (payload.phase() == DomainExpansionEntity.PHASE_IMPACT && payload.domainActive()) {
			titleTicks = 0;
		}
		CAPTURED_ENTITY_IDS.clear();
		List<Integer> ids = payload.capturedEntityIds();
		if (ids != null) {
			CAPTURED_ENTITY_IDS.addAll(ids);
		}
	}

	public static void tick() {
		if (titleTicks >= 0) {
			titleTicks++;
			if (titleTicks > 100) {
				titleTicks = -1;
			}
		}
		if (localHandSignActive) {
			localSignBlend = Math.min(1.0f, localSignBlend + 0.18f);
			localSignTicks++;
		} else {
			localSignBlend = Math.max(0.0f, localSignBlend - 0.18f);
			if (localSignBlend == 0.0f) {
				localSignTicks = 0;
			}
		}
		if (localDomainPhase == DomainExpansionEntity.PHASE_WARP_TRANSITION) {
			localWarpTicks++;
		} else {
			localWarpTicks = 0;
		}
		REMOTE_SIGNS.values().removeIf(sign -> {
			if (sign.active) {
				sign.blend = Math.min(1.0f, sign.blend + 0.18f);
				sign.ticks++;
			} else {
				sign.blend = Math.max(0.0f, sign.blend - 0.18f);
			}
			return !sign.active && sign.blend <= 0.0f;
		});
	}

	public static int getTitleTicks() { return titleTicks; }
	public static boolean isLocalDomainActive() { return localDomainActive; }
	public static boolean isWarpTransitionActive() { return localDomainPhase == DomainExpansionEntity.PHASE_WARP_TRANSITION; }
	public static int getLocalWarpTicks() { return localWarpTicks; }
	public static boolean isLocalHandSignVisible() { return localSignBlend > 0.02f; }
	public static float getLocalSignBlend() { return localSignBlend; }
	public static int getLocalSignTicks() { return localSignTicks; }
	public static RemoteSign getRemoteSign(int entityId) { return REMOTE_SIGNS.get(entityId); }
	public static Set<Integer> getCapturedEntityIds() { return CAPTURED_ENTITY_IDS; }
	public static boolean isEntityCaptured(int entityId) { return CAPTURED_ENTITY_IDS.contains(entityId); }

	public static void reset() {
		localDomainActive = false;
		localHandSignActive = false;
		localDomainPhase = DomainExpansionEntity.PHASE_HAND_SIGN;
		localSignBlend = 0.0f;
		localSignTicks = 0;
		localWarpTicks = 0;
		titleTicks = -1;
		REMOTE_SIGNS.clear();
		CAPTURED_ENTITY_IDS.clear();
	}
}
