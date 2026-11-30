package com.jjkcraft.spell;

import com.jjkcraft.entity.HollowPurpleEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HollowPurpleManager {
	private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

	private static final class Session {
		UUID entityId;
		boolean leftHeld;
		boolean rightHeld;
		boolean fired;
	}

	private HollowPurpleManager() {}

	public static void handleInput(
		ServerPlayer player,
		boolean leftHeld,
		boolean rightHeld,
		boolean clientMoving,
		Map<UUID, long[]> cooldownMap
	) {
		UUID playerId = player.getUUID();
		ServerLevel level = player.level();
		Session session = SESSIONS.get(playerId);

		if (session == null) {
			if (!leftHeld && !rightHeld) return;
			long nowTick = level.getGameTime();
			long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
			if (nowTick < cooldowns[CombatSpell.HOLLOW_PURPLE.slotIndex()]) return;

			HollowPurpleEntity entity = new HollowPurpleEntity(ModEntityTypes.HOLLOW_PURPLE, level);
			entity.initCaster(player, leftHeld, rightHeld);
			level.addFreshEntity(entity);

			session = new Session();
			session.entityId = entity.getUUID();
			session.leftHeld = leftHeld;
			session.rightHeld = rightHeld;
			session.fired = false;
			SESSIONS.put(playerId, session);

			if (leftHeld && !rightHeld) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 0.55f, 1.05f);
			} else if (rightHeld && !leftHeld) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 0.55f, 1.05f);
			}
			return;
		}

		if (session != null) {
			Entity rawCheck = level.getEntity(session.entityId);
			if (!(rawCheck instanceof HollowPurpleEntity existing) || existing.isRemoved() || existing.isFired()) {
				SESSIONS.remove(playerId);
				session = null;
			}
		}

		if (session == null) {
			if (!leftHeld && !rightHeld) return;
			long nowTick = level.getGameTime();
			long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
			if (nowTick + 4L < cooldowns[CombatSpell.HOLLOW_PURPLE.slotIndex()]) return;

			HollowPurpleEntity entity = new HollowPurpleEntity(ModEntityTypes.HOLLOW_PURPLE, level);
			entity.initCaster(player, leftHeld, rightHeld);
			level.addFreshEntity(entity);

			session = new Session();
			session.entityId = entity.getUUID();
			session.leftHeld = leftHeld;
			session.rightHeld = rightHeld;
			session.fired = false;
			SESSIONS.put(playerId, session);

			if (leftHeld && !rightHeld) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.RED_HOLD_OPEN, SoundSource.PLAYERS, 0.55f, 1.05f);
			} else if (rightHeld && !leftHeld) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.BLUE_OPEN, SoundSource.PLAYERS, 0.55f, 1.05f);
			}
			return;
		}

		Entity raw = level.getEntity(session.entityId);
		if (!(raw instanceof HollowPurpleEntity purple) || purple.isRemoved()) {
			SESSIONS.remove(playerId);
			return;
		}

		// Sphère Mauve déjà formée et prête : reste au joueur tant que les clics sont tenus, tire au relâchement !
		if (purple.isReadyHold()) {
			session.leftHeld = leftHeld;
			session.rightHeld = rightHeld;
			if (!leftHeld && !rightHeld) {
				long nowTick = level.getGameTime();
				long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
				cooldowns[CombatSpell.HOLLOW_PURPLE.slotIndex()] =
					nowTick + CombatSpell.HOLLOW_PURPLE.cooldownTicks(true);
				purple.releaseToFire();
				// Détacher immédiatement la session pour ne jamais bloquer le prochain lancer
				SESSIONS.remove(playerId);
			}
			return;
		}

		// Pendant la convergence ou l'émergence : continuer tant qu'au moins un clic est tenu
		if (purple.isFusing()) {
			if (!leftHeld && !rightHeld) {
				purple.discard();
				SESSIONS.remove(playerId);
				return;
			}
			session.leftHeld = leftHeld;
			session.rightHeld = rightHeld;
			return;
		}

		// Maintien simple (Rouge ou Bleu seul) : déplacement libre, annule seulement si on relâche le clic
		boolean singleHoldReleased =
			(session.leftHeld && !session.rightHeld && !leftHeld) ||
			(session.rightHeld && !session.leftHeld && !rightHeld);

		if (singleHoldReleased || (!leftHeld && !rightHeld)) {
			purple.discard();
			SESSIONS.remove(playerId);
			return;
		}

		session.leftHeld = leftHeld;
		session.rightHeld = rightHeld;
		purple.updateHoldInputs(leftHeld, rightHeld);
	}

	public static void tick(MinecraftServer server, Map<UUID, long[]> cooldownMap) {
		Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Session> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive() || player.isSpectator()) {
				it.remove();
				continue;
			}
			ServerLevel level = player.level();
			Session session = entry.getValue();
			Entity raw = level.getEntity(session.entityId);
			if (!(raw instanceof HollowPurpleEntity purple) || purple.isRemoved() || purple.isFired()) {
				it.remove();
				continue;
			}
			// Plus aucun signe de vie du joueur (message d'arrêt perdu, Alt-Tab...) : on annule la sphère
			if (ChannelWatchdog.isSilent(player)) {
				purple.discard();
				it.remove();
			}
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		Session s = SESSIONS.remove(player.getUUID());
		if (s != null) {
			Entity e = player.level().getEntity(s.entityId);
			if (e instanceof HollowPurpleEntity purple && !purple.isFired()) {
				purple.discard();
			}
		}
	}

	public static void clearAll() {
		SESSIONS.clear();
	}
}