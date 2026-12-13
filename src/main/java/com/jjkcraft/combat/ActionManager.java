package com.jjkcraft.combat;

import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.spell.CombatSpell;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Autorité serveur sur l'action en cours de chaque joueur. */
public final class ActionManager {
	/** Marge pour la gigue réseau : le paquet du 2e sort peut arriver un peu "trop tôt". */
	public static final int SERVER_TOLERANCE_TICKS = 2;

	private static final Map<UUID, ActionTimeline> TIMELINES = new ConcurrentHashMap<>();

	private ActionManager() {}

	/** @return true si le sort peut démarrer (et démarre l'action), false s'il est refusé (le client est resynchronisé). */
	public static boolean tryStart(ServerPlayer player, CombatSpell spell, long nowTick) {
		ActionDef def = ActionDefs.of(spell);
		if (def == null) {
			return true;
		}
		return tryStart(player, def, spell.slotIndex(), nowTick);
	}

	/** Version générique (M1, futures actions) ; rejectSlot = slot à resynchroniser côté client, -1 si aucun. */
	public static boolean tryStart(ServerPlayer player, ActionDef def, int rejectSlot, long nowTick) {
		ActionTimeline timeline = TIMELINES.computeIfAbsent(player.getUUID(), id -> new ActionTimeline());
		if (!timeline.canStart(def, nowTick, SERVER_TOLERANCE_TICKS)) {
			ServerPlayNetworking.send(player, new ActionRejectPayload(rejectSlot));
			return false;
		}
		timeline.start(def, nowTick);
		return true;
	}

	public static void clear(UUID playerId) {
		TIMELINES.remove(playerId);
	}

	public static void clearAll() {
		TIMELINES.clear();
	}
}
