package com.jjkcraft.combat;

import com.jjkcraft.ability.SpiderCutManager;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.network.GojoM1SyncPayload;
import com.jjkcraft.parameter.GojoParameters;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chaîne M1 (clic gauche) : combo de 3 coups (Bim -> Bam -> Boum), le 3e est un finisseur plus puissant avec cooldown de 0,5 s.
 * Valeurs provisoires, à régler en jeu.
 */
public final class M1Manager {
	private static final int COMBO_LENGTH = GojoParameters.M1_COMBO_LENGTH;
	/** Après le démarrage d'un coup, on a ce délai pour lancer le suivant sans retomber au coup 1. */
	private static final int COMBO_WINDOW_TICKS = GojoParameters.M1_COMBO_WINDOW_TICKS;
	private static final double REACH = GojoParameters.M1_REACH;
	private static final double MIN_DOT = GojoParameters.M1_MIN_DOT;
	private static final int MAX_TARGETS = GojoParameters.M1_MAX_TARGETS;
	private static final double LUNGE = GojoParameters.M1_LUNGE;

	private static final float DAMAGE = GojoParameters.M1_DAMAGE;
	private static final float FINISHER_DAMAGE = GojoParameters.M1_FINISHER_DAMAGE;
	private static final double KB = GojoParameters.M1_KNOCKBACK;
	private static final double KB_UP = GojoParameters.M1_KNOCKBACK_UP;
	private static final int STUN = GojoParameters.M1_STUN_TICKS;
	private static final double FINISHER_KB = GojoParameters.M1_FINISHER_KNOCKBACK;
	private static final double FINISHER_KB_UP = GojoParameters.M1_FINISHER_KNOCKBACK_UP;
	private static final int FINISHER_STUN = GojoParameters.M1_FINISHER_STUN_TICKS;

	private static final class State {
		int nextIndex = 0;
		long lastStartTick = -1000L;
		long pendingHitTick = -1L;
		int pendingIndex = 0;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private M1Manager() {}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(M1Manager::tick);
		ServerTickEvents.END_SERVER_TICK.register(SukunaM1Manager::tick);
		ServerTickEvents.END_SERVER_TICK.register(BlackKnifeM1Manager::tick);
		BlackKnifeM1Manager.register();
		ServerTickEvents.END_SERVER_TICK.register(SukunaSlashProjectileManager::tick);
		ServerTickEvents.END_SERVER_TICK.register(CuttingDashManager::tick);
	}

	/** Clic gauche reçu du client. */
	public static void handle(ServerPlayer player) {
		JjkCharacter character = PlayerCharacterManager.getCharacter(player);
		if (character == JjkCharacter.SUKUNA) {
			SukunaM1Manager.handle(player);
			return;
		}
		if (character == JjkCharacter.BLACK_KNIFE) {
			BlackKnifeM1Manager.handle(player);
			return;
		}
		if (player.isSpectator() || !player.isAlive()
			|| character != JjkCharacter.GOJO
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) {
			return;
		}
		State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
		int upcomingIndex = (now - state.lastStartTick > COMBO_WINDOW_TICKS) ? 0 : state.nextIndex;
		ActionDef m1Def = (upcomingIndex == COMBO_LENGTH - 1) ? ActionDefs.M1_FINISHER : ActionDefs.M1;
		if (!ActionManager.tryStart(player, m1Def, -1, now)) {
			return;
		}
		state.pendingIndex = upcomingIndex;
		state.nextIndex = (upcomingIndex + 1) % COMBO_LENGTH;
		state.lastStartTick = now;
		state.pendingHitTick = now + m1Def.startupTicks();

		GojoM1SyncPayload syncPayload = new GojoM1SyncPayload(player.getId(), upcomingIndex, m1Def.totalTicks());
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, syncPayload);
		}

		// Petit pas en avant : le M1 "colle" à la cible
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		if (flat.lengthSqr() > 1.0e-6) {
			flat = flat.normalize().scale(LUNGE);
			Vec3 vel = player.getDeltaMovement();
			player.setDeltaMovement(vel.x + flat.x, vel.y, vel.z + flat.z);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.15f + 0.08f * state.pendingIndex);
	}

	public static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, State> entry : STATES.entrySet()) {
			State state = entry.getValue();
			if (state.pendingHitTick < 0) {
				continue;
			}
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) {
				state.pendingHitTick = -1L;
				continue;
			}
			long now = player.level().getGameTime();
			if (now < state.pendingHitTick) {
				continue;
			}
			state.pendingHitTick = -1L;
			if (HitstunManager.isStunned(player.getUUID(), now)) {
				continue; // frappé pendant le démarrage : le coup est annulé
			}
			resolveHit(player, state.pendingIndex);
		}
		long gameTime = server.overworld().getGameTime();
		if (gameTime % 200L == 0L) {
			HitstunManager.prune(gameTime);
		}
	}

	private static void resolveHit(ServerPlayer player, int index) {
		ServerLevel level = player.level();
		boolean finisher = index == COMBO_LENGTH - 1;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();

		List<Entity> candidates = level.getEntities(
			player,
			player.getBoundingBox().inflate(REACH + 1.0),
			e -> e instanceof LivingEntity
				&& e.isAlive()
				&& !e.isSpectator()
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof RedOrbEntity)
		);
		candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));

		int hits = 0;
		for (Entity candidate : candidates) {
			if (hits >= MAX_TARGETS) {
				break;
			}
			LivingEntity target = (LivingEntity) candidate;
			Vec3 center = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 toTarget = center.subtract(eye);
			double dist = toTarget.length();
			if (dist > REACH + target.getBbWidth() * 0.5) {
				continue;
			}
			Vec3 dir = dist > 1.0e-4 ? toTarget.scale(1.0 / dist) : look;
			if (look.dot(dir) < MIN_DOT) {
				continue;
			}
			BlockHitResult wall = level.clip(new ClipContext(
				eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
			));
			if (wall.getType() == HitResult.Type.BLOCK
				&& wall.getLocation().distanceToSqr(eye) < toTarget.lengthSqr() - 0.35) {
				continue;
			}

			boolean landed = finisher
				? CombatHit.hit(level, player, target, FINISHER_DAMAGE, dir, FINISHER_KB, FINISHER_KB_UP, FINISHER_STUN)
				: CombatHit.hit(level, player, target, DAMAGE, dir, KB, KB_UP, STUN);
			if (!landed) {
				continue;
			}
			hits++;
			level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
				finisher ? 14 : 6, 0.25, 0.3, 0.25, 0.25);
			if (finisher) {
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
		if (hits > 0) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
				finisher ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_STRONG,
				SoundSource.PLAYERS, finisher ? 1.0f : 0.8f, 1.0f);
		}
	}

	public static void clear(UUID playerId) {
		STATES.remove(playerId);
		SukunaM1Manager.clear(playerId);
		BlackKnifeM1Manager.clear(playerId);
		SukunaSlashProjectileManager.clear(playerId);
		CuttingDashManager.clear(playerId);
		SpiderCutManager.clear(playerId);
	}

	public static void clearAll() {
		STATES.clear();
		SukunaM1Manager.clearAll();
		BlackKnifeM1Manager.clearAll();
		SukunaSlashProjectileManager.clearAll();
		CuttingDashManager.clearAll();
		SpiderCutManager.clearAll();
	}
}
