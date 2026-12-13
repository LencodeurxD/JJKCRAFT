package com.jjkcraft.combat;

import com.jjkcraft.network.HitstunPayload;
import com.jjkcraft.spell.GiantBlueOrbManager;
import com.jjkcraft.spell.HollowPurpleManager;
import com.jjkcraft.spell.LimitlessHoldManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hitstun : après un coup, la cible ne peut ni lancer de sort ni se déplacer pendant quelques ticks.
 * Un coup interrompt aussi ses canalisations (bleu, bleu géant, pourpre).
 */
public final class HitstunManager {
	private static final Map<UUID, Long> STUNNED_UNTIL = new ConcurrentHashMap<>();

	private HitstunManager() {}

	public static void apply(LivingEntity target, int ticks, long nowTick) {
		if (ticks <= 0) {
			return;
		}
		STUNNED_UNTIL.merge(target.getUUID(), nowTick + ticks, Math::max);
		if (target instanceof ServerPlayer player) {
			LimitlessHoldManager.stopForPlayer(player);
			GiantBlueOrbManager.stopForPlayer(player);
			HollowPurpleManager.stopForPlayer(player);
			ServerPlayNetworking.send(player, new HitstunPayload(ticks));
		}
	}

	public static boolean isStunned(UUID id, long nowTick) {
		Long until = STUNNED_UNTIL.get(id);
		if (until == null) {
			return false;
		}
		if (nowTick >= until) {
			STUNNED_UNTIL.remove(id);
			return false;
		}
		return true;
	}

	/** Nettoie les entrées périmées (mobs notamment). */
	public static void prune(long nowTick) {
		STUNNED_UNTIL.values().removeIf(until -> nowTick >= until);
	}

	public static void clear(UUID id) {
		STUNNED_UNTIL.remove(id);
	}

	public static void clearAll() {
		STUNNED_UNTIL.clear();
	}
}
