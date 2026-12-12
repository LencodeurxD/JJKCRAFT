package com.jjkcraft.client.combat;

import com.jjkcraft.network.ChannelCombatSlotPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit l'état du maintien du Sort [Z] côté client pour le joueur local et les joueurs distants,
 * afin de piloter les animations 1ère/3ème personne et la sphère en main.
 */
public final class ClientSpellChannelState {
	private static final Map<Integer, EntityChannelVisual> ENTITY_STATES = new ConcurrentHashMap<>();
	private static boolean localChanneling = false;
	private static boolean localRedMode = false;
	private static int localSlot = -1;
	private static float localBlend = 0.0f;
	private static int localTicks = 0;

	private ClientSpellChannelState() {
	}

	public static final class EntityChannelVisual {
		public boolean active;
		public boolean redMode;
		public float blend;
		public int ticks;
	}

	public static void startOrUpdateLocal(int slotIndex, boolean redMode) {
		if (!localChanneling || localRedMode != redMode || localSlot != slotIndex) {
			localChanneling = true;
			localRedMode = redMode;
			localSlot = slotIndex;
			if (localBlend < 0.25f) {
				localBlend = 0.25f;
			}
			ClientPlayNetworking.send(new ChannelCombatSlotPayload(slotIndex, true, redMode));
		}
	}

	public static void stopLocal() {
		if (!localChanneling) {
			return;
		}
		int prevSlot = localSlot >= 0 ? localSlot : 0;
		boolean prevRed = localRedMode;
		localChanneling = false;
		localSlot = -1;
		ClientPlayNetworking.send(new ChannelCombatSlotPayload(prevSlot, false, prevRed));
		AbilityState.applyChannelReleaseCooldown(prevSlot, !prevRed);
	}

	public static void onRemoteState(int entityId, boolean active, boolean redMode) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId() && !active && localChanneling) {
			int prevSlot = localSlot >= 0 ? localSlot : 0;
			boolean prevRed = localRedMode;
			localChanneling = false;
			localSlot = -1;
			AbilityState.applyChannelReleaseCooldown(prevSlot, !prevRed);
		}
		EntityChannelVisual state = ENTITY_STATES.computeIfAbsent(entityId, ignored -> new EntityChannelVisual());
		state.active = active;
		state.redMode = redMode;
		if (active && state.blend < 0.25f) {
			state.blend = 0.25f;
		}
		if (active && state.ticks == 0) {
			state.ticks = 1;
		}
	}

	public static void tick() {
		float targetLocal = localChanneling ? 1.0f : 0.0f;
		localBlend = Mth.lerp(0.32f, localBlend, targetLocal);
		if (!localChanneling && localBlend < 0.02f) {
			localBlend = 0.0f;
			localTicks = 0;
		} else if (localChanneling) {
			localTicks++;
		}

		ENTITY_STATES.entrySet().removeIf(entry -> {
			EntityChannelVisual st = entry.getValue();
			float target = st.active ? 1.0f : 0.0f;
			st.blend = Mth.lerp(0.32f, st.blend, target);
			if (st.active) {
				st.ticks++;
			} else if (st.blend < 0.01f) {
				return true;
			}
			return false;
		});
	}

	public static boolean isLocalChanneling() {
		return localChanneling;
	}

	public static boolean isLocalVisible() {
		return localChanneling || localBlend > 0.02f;
	}

	public static boolean isLocalRedMode() {
		return localRedMode;
	}

	public static float getLocalBlend() {
		return localBlend;
	}

	public static int getLocalTicks() {
		return localTicks;
	}

	@Nullable
	public static EntityChannelVisual getEntityVisual(int entityId) {
		return ENTITY_STATES.get(entityId);
	}

	public static void reset() {
		localChanneling = false;
		localRedMode = false;
		localSlot = -1;
		localBlend = 0.0f;
		localTicks = 0;
		ENTITY_STATES.clear();
	}
}
