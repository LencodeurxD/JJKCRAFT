package com.jjkcraft.spell;

import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gère le maintien côté serveur du Sort 4 (clic droit) :
 * - Crée une immense orbe bleue (3.5x3.5) près du joueur pilotée par son curseur.
 * - Maintien max de 5 secondes (100 ticks), puis fermeture en portail (ou fermeture immédiate au relâchement).
 */
public final class GiantBlueOrbManager {
	private static final Map<UUID, UUID> ACTIVE_GIANT_ORBS = new ConcurrentHashMap<>();

	private GiantBlueOrbManager() {
	}

	public static void handleChannelPacket(
		ServerPlayer player,
		boolean active,
		Map<UUID, long[]> cooldownMap
	) {
		CombatSpell spell = CombatSpell.LIMITLESS_MAXIMUM;
		UUID playerId = player.getUUID();

		if (!active) {
			closeForPlayer(player, cooldownMap);
			return;
		}

		if (ACTIVE_GIANT_ORBS.containsKey(playerId)) {
			return;
		}

		ServerLevel level = player.level();
		long nowTick = level.getGameTime();
		long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
		if (nowTick < cooldowns[spell.slotIndex()]) {
			return;
		}

		BlueOrbEntity giantOrb = new BlueOrbEntity(ModEntityTypes.BLUE_ORB, level);
		giantOrb.startGiantSingularity(player);
		level.addFreshEntity(giantOrb);
		ACTIVE_GIANT_ORBS.put(playerId, giantOrb.getUUID());

		Vec3 pos = giantOrb.position();
		level.playSound(null, pos.x, pos.y, pos.z, ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 1.35f, 0.72f);
	}

	public static void tick(MinecraftServer server, Map<UUID, long[]> cooldownMap) {
		if (ACTIVE_GIANT_ORBS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, UUID>> it = ACTIVE_GIANT_ORBS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, UUID> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive() || player.isSpectator()) {
				it.remove();
				continue;
			}
			// Plus aucun signe de vie du joueur (message d'arrêt perdu, Alt-Tab...) : on referme l'orbe
			if (ChannelWatchdog.isSilent(player)) {
				closeForPlayer(player, cooldownMap);
				continue;
			}
			ServerLevel level = player.level();
			Entity entity = level.getEntity(entry.getValue());
			if (!(entity instanceof BlueOrbEntity orb) || orb.isRemoved() || orb.isGiantClosing()) {
				long nowTick = level.getGameTime();
				long[] cooldowns = cooldownMap.computeIfAbsent(player.getUUID(), ignored -> new long[9]);
				cooldowns[CombatSpell.LIMITLESS_MAXIMUM.slotIndex()] =
					nowTick + CombatSpell.LIMITLESS_MAXIMUM.cooldownTicks(false);
				it.remove();
			}
		}
	}

	public static void closeForPlayer(ServerPlayer player, Map<UUID, long[]> cooldownMap) {
		UUID orbUuid = ACTIVE_GIANT_ORBS.remove(player.getUUID());
		if (orbUuid == null) {
			return;
		}
		ServerLevel level = player.level();
		Entity entity = level.getEntity(orbUuid);
		if (entity instanceof BlueOrbEntity orb && !orb.isRemoved()) {
			orb.beginGiantPortalClose();
		}
		long nowTick = level.getGameTime();
		long[] cooldowns = cooldownMap.computeIfAbsent(player.getUUID(), ignored -> new long[9]);
		cooldowns[CombatSpell.LIMITLESS_MAXIMUM.slotIndex()] =
			nowTick + CombatSpell.LIMITLESS_MAXIMUM.cooldownTicks(false);
	}

	public static void stopForPlayer(ServerPlayer player) {
		UUID orbUuid = ACTIVE_GIANT_ORBS.remove(player.getUUID());
		if (orbUuid == null) {
			return;
		}
		Entity entity = player.level().getEntity(orbUuid);
		if (entity instanceof BlueOrbEntity orb && !orb.isRemoved()) {
			orb.beginGiantPortalClose();
		}
	}

	public static void clearAll() {
		ACTIVE_GIANT_ORBS.clear();
	}
}
