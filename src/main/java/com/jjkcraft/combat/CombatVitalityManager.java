package com.jjkcraft.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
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
		JjkCharacter character = PlayerCharacterManager.getCharacter(player);
		return character == JjkCharacter.GOJO || character == JjkCharacter.SUKUNA;
	}

	public static void tick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			if (!usesCustomVitality(player) || !player.isAlive() || player.isSpectator()) {
				NEXT_HEAL_TICK.remove(id);
				continue;
			}

			int interval = PlayerCharacterManager.getCharacter(player) == JjkCharacter.GOJO
				? GojoParameters.HEALTH_REGEN_INTERVAL_TICKS
				: SukunaParameters.HEALTH_REGEN_INTERVAL_TICKS;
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
