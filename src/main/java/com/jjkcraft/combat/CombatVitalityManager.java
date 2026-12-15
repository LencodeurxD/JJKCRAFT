package com.jjkcraft.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.parameter.SukunaParameters;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Regeneration personnalisee et suivi de la faim des combattants Gojo/Sukuna. */
public final class CombatVitalityManager {
	private static final Map<UUID, Long> NEXT_HEAL_TICK = new ConcurrentHashMap<>();

	private CombatVitalityManager() {}

	public static boolean usesCustomVitality(ServerPlayer player) {
		return PlayerCharacterManager.getCharacter(player).usesBattleMode();
	}

	public static void tick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			if (!usesCustomVitality(player) || !player.isAlive() || player.isSpectator()) {
				NEXT_HEAL_TICK.remove(id);
				continue;
			}

			int interval = switch (PlayerCharacterManager.getCharacter(player)) {
				case GOJO -> GojoParameters.HEALTH_REGEN_INTERVAL_TICKS;
				case BLACK_KNIFE -> BlackKnifeParameters.HEALTH_REGEN_INTERVAL_TICKS;
				default -> SukunaParameters.HEALTH_REGEN_INTERVAL_TICKS;
			};
			long nextHeal = NEXT_HEAL_TICK.computeIfAbsent(id, ignored -> now + interval);
			if (now >= nextHeal) {
				if (player.getHealth() < player.getMaxHealth()) {
					player.heal(1.0F);
				}
				NEXT_HEAL_TICK.put(id, now + interval);
			}
		}
	}

	public static void clear(UUID playerId) {
		NEXT_HEAL_TICK.remove(playerId);
	}

	public static void clearAll() {
		NEXT_HEAL_TICK.clear();
	}
}
