package com.jjkcraft.combat;

import com.jjkcraft.ability.SpiderCutManager;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SukunaSlashEntity;
import com.jjkcraft.network.SukunaM1SyncPayload;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Slash Projectile" de Sukuna (touche [1]), gere par le serveur.
 *
 * Deux coups de pied tournants (le 2e coup du M1, puis le meme coup inverse), separes par une pause
 * de 0,2 s. Chaque coup de pied lance un slash en projectile. Les slashs coupent visuellement les blocs
 * (entailles), mais aucun bloc n'est detruit : l'entaille se referme et les blocs restent solides.
 */
public final class SukunaSlashProjectileManager {
	private static final class State {
		boolean active;
		long startTick = -1000L;
		long cooldownUntil = 0L;
		boolean firstFired;
		boolean secondStarted;
		boolean secondFired;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private SukunaSlashProjectileManager() {}

	/** Vrai pendant la sequence : le M1 est alors bloque. */
	public static boolean isBusy(ServerPlayer player) {
		State state = STATES.get(player.getUUID());
		return state != null && state.active;
	}

	public static void handle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) return;
		if (CuttingDashManager.isBusy(player) || SpiderCutManager.isBusy(player)) return;

		State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
		if (state.active || now < state.cooldownUntil) return;

		state.active = true;
		state.startTick = now;
		state.cooldownUntil = now + SukunaSlashProjectileTiming.COOLDOWN_TICKS;
		state.firstFired = false;
		state.secondStarted = false;
		state.secondFired = false;

		// Le joueur local lance deja sa propre animation du 1er coup de pied : on ne previent que les autres.
		broadcastKick(player, SukunaSlashProjectileTiming.ANIM_KICK, false);
		playKickSound(level, player, 0.80f);
	}

	public static void tick(MinecraftServer server) {
		if (STATES.isEmpty()) return;
		for (Map.Entry<UUID, State> entry : STATES.entrySet()) {
			State state = entry.getValue();
			if (!state.active) continue;
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) {
				state.active = false;
				continue;
			}
			long now = player.level().getGameTime();
			if (HitstunManager.isStunned(player.getUUID(), now)
				|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
				// Interrompu par un coup subi : la suite de la sequence est annulee.
				state.active = false;
				continue;
			}
			long elapsed = now - state.startTick;

			if (!state.firstFired && elapsed >= SukunaSlashProjectileTiming.HIT_TICK) {
				state.firstFired = true;
				fireSlash(player, false);
			}
			if (!state.secondStarted && elapsed >= SukunaSlashProjectileTiming.SECOND_KICK_START) {
				state.secondStarted = true;
				broadcastKick(player, SukunaSlashProjectileTiming.ANIM_KICK_MIRRORED, true);
				playKickSound(player.level(), player, 0.80f);
			}
			if (!state.secondFired
				&& elapsed >= SukunaSlashProjectileTiming.SECOND_KICK_START + SukunaSlashProjectileTiming.HIT_TICK) {
				state.secondFired = true;
				fireSlash(player, true);
			}
			if (elapsed >= SukunaSlashProjectileTiming.TOTAL_TICKS) {
				state.active = false;
			}
		}
	}

	private static void broadcastKick(ServerPlayer player, int animIndex, boolean includeSelf) {
		SukunaM1SyncPayload sync = new SukunaM1SyncPayload(
			player.getId(), animIndex, SukunaSlashProjectileTiming.KICK_TICKS);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, sync);
		}
		if (includeSelf) {
			ServerPlayNetworking.send(player, sync);
		}
	}

	private static void playKickSound(ServerLevel level, ServerPlayer player, float volume) {
		SoundEvent sound = ModSounds.SUKUNA_SWING_2;
		float pitch = 0.96f + level.getRandom().nextFloat() * 0.10f;
		level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
	}

	/**
	 * Lance un slash projectile. Le 1er (sens du M1-2) balaie de gauche a droite, le 2e (inverse) de droite a gauche.
	 * Le slash coupe visuellement les blocs mais les laisse intacts ; il ne peut pas etre traverse par les blocs (il s'arrete au mur).
	 */
	private static void fireSlash(ServerPlayer player, boolean mirrored) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition().add(look.scale(1.35)).subtract(0.0, 0.25, 0.0);
		float roll = mirrored ? 0.10f : 0.10f + (float) Math.PI;

		SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
		slash.setPos(origin.x, origin.y, origin.z);
		slash.configure(player, SukunaSlashEntity.MODE_PROJECTILE, look, roll, 0);
		slash.setClosing(true);
		level.addFreshEntity(slash);

		level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.PLAYER_ATTACK_SWEEP,
			SoundSource.PLAYERS, 1.0f, mirrored ? 1.75f : 1.60f);
	}

	public static void clear(UUID playerId) {
		STATES.remove(playerId);
	}

	public static void clearAll() {
		STATES.clear();
	}
}
