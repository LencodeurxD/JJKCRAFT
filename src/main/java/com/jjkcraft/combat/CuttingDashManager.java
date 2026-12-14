package com.jjkcraft.combat;

import com.jjkcraft.ability.SpiderCutManager;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.CuttingDashFxEntity;
import com.jjkcraft.entity.ModEntityTypes;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import com.jjkcraft.network.CuttingDashCutPayload;
import com.jjkcraft.network.SukunaM1ImpactPayload;
import com.jjkcraft.network.SukunaM1SyncPayload;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Cutting Dash" de Sukuna (touche [2]), gere par le serveur.
 *
 * 1) Dash de 10 blocs devant lui en 0,3 s (direction horizontale = ou il regarde). Il ne monte jamais dans les airs,
 *    mais retombe normalement dans un trou ; un obstacle d'un bloc de haut est monte automatiquement.
 *    Premiere sequence de degats : tout ce qu'il traverse est touche (une seule fois).
 * 2) A 0,5 s, les griffures tracees pendant le dash coupent la realite : seconde sequence de degats sur tout le couloir.
 *
	 * Sukuna est invulnerable pendant le dash et 0,2 s apres son arrivee.
 */
public final class CuttingDashManager {
	private static final class State {
		boolean active;
		long startTick = -1000L;
		long cooldownUntil = 0L;
		Vec3 origin = Vec3.ZERO;
		Vec3 dir = new Vec3(0.0, 0.0, 1.0);
		Vec3 lastPos = Vec3.ZERO;
		double minY;
		double maxY;
		boolean dashStopped;
		boolean slashDone;
		final Set<UUID> dashHit = new HashSet<>();
		CuttingDashFxEntity fx;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();
	private static final int ARRIVAL_INVULNERABILITY_TICKS = 4;

	private CuttingDashManager() {}

	/** Vrai pendant toute la sequence : le M1 et les autres attaques de Sukuna sont bloques. */
	public static boolean isBusy(ServerPlayer player) {
		State state = STATES.get(player.getUUID());
		return state != null && state.active;
	}

	/** Pas de recul ni de stun pour Sukuna du debut du dash jusqu'au tranchage (0,5 s). */
	public static boolean hasSuperArmor(LivingEntity entity) {
		if (!(entity instanceof ServerPlayer player)) {
			return false;
		}
		State state = STATES.get(player.getUUID());
		if (state == null || !state.active) {
			return false;
		}
		long elapsed = player.level().getGameTime() - state.startTick;
		return elapsed <= CuttingDashTiming.SLASH_TICK;
	}

	public static boolean isInvulnerable(LivingEntity entity) {
		if (!(entity instanceof ServerPlayer player)) {
			return false;
		}
		State state = STATES.get(player.getUUID());
		if (state == null || !state.active) {
			return false;
		}
		long elapsed = player.level().getGameTime() - state.startTick;
		return elapsed >= 0 && elapsed < CuttingDashTiming.DASH_TICKS + ARRIVAL_INVULNERABILITY_TICKS;
	}

	public static void registerDamageImmunity() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
			!isInvulnerable(victim));
	}

	public static void handle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) {
			return;
		}
		if (SukunaSlashProjectileManager.isBusy(player) || SpiderCutManager.isBusy(player)) {
			return;
		}
		State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
		if (state.active || now < state.cooldownUntil) {
			return;
		}

		double yawRad = Math.toRadians(player.getYRot());
		Vec3 dir = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));

		state.active = true;
		state.startTick = now;
		state.cooldownUntil = now + CuttingDashTiming.COOLDOWN_TICKS;
		state.origin = player.position();
		state.lastPos = player.position();
		state.dir = dir;
		state.minY = player.getY();
		state.maxY = player.getY();
		state.dashStopped = false;
		state.slashDone = false;
		state.dashHit.clear();

		CuttingDashFxEntity fx = new CuttingDashFxEntity(ModEntityTypes.CUTTING_DASH_FX, level);
		fx.configure(player, state.origin, dir);
		fx.setEnd(state.origin);
		level.addFreshEntity(fx);
		state.fx = fx;

		// Le joueur local lance deja sa propre animation : on ne previent que les autres.
		SukunaM1SyncPayload sync = new SukunaM1SyncPayload(
			player.getId(), CuttingDashTiming.ANIM_DASH, CuttingDashTiming.TOTAL_TICKS);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, sync);
		}

		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			ModSounds.SUKUNA_SWING_3, SoundSource.PLAYERS, 0.95f, 1.15f);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.45f);
	}

	public static void tick(MinecraftServer server) {
		if (STATES.isEmpty()) return;
		for (Map.Entry<UUID, State> entry : STATES.entrySet()) {
			State state = entry.getValue();
			if (!state.active) continue;
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) {
				finish(state);
				continue;
			}
			if (DomainExpansionManager.isCapturedVictim(player.getUUID())) {
				finish(state);
				continue;
			}
			ServerLevel level = player.level();
			long elapsed = level.getGameTime() - state.startTick;

			if (elapsed < CuttingDashTiming.DASH_TICKS) {
				dashStep(level, player, state);
			} else if (!state.dashStopped) {
				state.dashStopped = true;
				Vec3 v = player.getDeltaMovement();
				player.setDeltaMovement(0.0, Math.min(v.y, 0.0), 0.0);
				player.connection.send(new ClientboundSetEntityMotionPacket(player));
				updateTrack(player, state);
			}

			if (!state.slashDone && elapsed >= CuttingDashTiming.SLASH_TICK) {
				state.slashDone = true;
				cutReality(level, player, state);
			}
			if (elapsed >= CuttingDashTiming.TOTAL_TICKS) {
				finish(state);
			}
		}
	}

	private static void finish(State state) {
		state.active = false;
		state.fx = null;
	}

	// ------------------------------------------------------------------
	// 1) Le dash
	// ------------------------------------------------------------------

	private static void dashStep(ServerLevel level, ServerPlayer player, State state) {
		Vec3 prev = player.position();

		// Un bloc de haut devant : on le monte automatiquement (jamais plus d'un bloc, jamais en l'air).
		AABB box = player.getBoundingBox();
		Vec3 ahead = state.dir.scale(0.75);
		if (player.onGround()
			&& !level.noCollision(player, box.move(ahead.x, 0.0, ahead.z))
			&& level.noCollision(player, box.move(0.0, 1.0, 0.0))
			&& level.noCollision(player, box.move(ahead.x, 1.0, ahead.z))) {
			player.teleportTo(level, player.getX(), player.getY() + 1.0, player.getZ(),
				Set.<Relative>of(), player.getYRot(), player.getXRot(), false);
		}

		// Vitesse horizontale fixe ; jamais de vitesse vers le haut (il retombe s'il n'y a plus de sol).
		Vec3 vel = player.getDeltaMovement();
		player.setDeltaMovement(
			state.dir.x * CuttingDashTiming.DASH_SPEED,
			Math.min(vel.y, 0.0),
			state.dir.z * CuttingDashTiming.DASH_SPEED);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));

		updateTrack(player, state);

		// Premiere sequence de degats : tout ce que le dash traverse.
		Vec3 cur = player.position();
		AABB sweep = new AABB(prev, cur).inflate(1.3, 0.4, 1.3).expandTowards(0.0, 1.8, 0.0);
		List<Entity> candidates = level.getEntities(player, sweep,
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		for (Entity entity : candidates) {
			LivingEntity target = (LivingEntity) entity;
			if (!state.dashHit.add(target.getUUID())) continue;
			if (CombatHit.hit(level, player, target, CuttingDashTiming.DASH_DAMAGE, state.dir,
				SukunaParameters.CUTTING_DASH_KNOCKBACK, SukunaParameters.CUTTING_DASH_KNOCKBACK_UP, SukunaParameters.CUTTING_DASH_STUN_TICKS)) {
				Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				level.playSound(null, c.x, c.y, c.z, ModSounds.SUKUNA_HIT_LIGHT, SoundSource.PLAYERS, 0.9f, 1.05f);
				level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 10, 0.25, 0.25, 0.25, 0.4);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}
	}

	private static void updateTrack(ServerPlayer player, State state) {
		Vec3 pos = player.position();
		state.lastPos = pos;
		state.minY = Math.min(state.minY, pos.y);
		state.maxY = Math.max(state.maxY, pos.y);
		if (state.fx != null && !state.fx.isRemoved()) {
			state.fx.setEnd(pos);
		}
	}

	// ------------------------------------------------------------------
	// 2) La realite est tranchee
	// ------------------------------------------------------------------

	private static void cutReality(ServerLevel level, ServerPlayer player, State state) {
		Vec3 a = state.origin;
		Vec3 b = state.lastPos;
		Vec3 mid = a.add(b).scale(0.5).add(0.0, 1.2, 0.0);
		float halfLen = (float) (a.distanceTo(b) * 0.5);

		// Secousse + eclat blanc + decalage de couleurs pour tous ceux qui voient la coupure.
		CuttingDashCutPayload cut = new CuttingDashCutPayload(mid.x, mid.y, mid.z, halfLen);
		double reach = 64.0 + halfLen;
		for (ServerPlayer watcher : level.players()) {
			if (watcher.distanceToSqr(mid.x, mid.y, mid.z) <= reach * reach) {
				ServerPlayNetworking.send(watcher, cut);
			}
		}
		ServerPlayNetworking.send(player, new SukunaM1ImpactPayload(0.9f));

		level.playSound(null, mid.x, mid.y, mid.z, ModSounds.DOMAIN_WARP, SoundSource.PLAYERS, 1.0f, 1.55f);
		level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.65f);
		level.playSound(null, mid.x, mid.y, mid.z, ModSounds.SUKUNA_HIT_HEAVY, SoundSource.PLAYERS, 0.8f, 1.2f);

		// Etincelles le long des deux traces.
		int samples = Math.max(4, (int) Math.ceil(a.distanceTo(b)));
		for (int i = 0; i <= samples; i++) {
			Vec3 p = a.lerp(b, i / (double) samples).add(0.0, 1.3, 0.0);
			level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.5, 0.45, 0.5, 0.05);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 2, 0.6, 0.5, 0.6, 0.3);
		}

		// Degats : tout le couloir du dash.
		double hw = CuttingDashTiming.CORRIDOR_HALF_WIDTH;
		AABB zone = new AABB(a, b).inflate(hw + 1.0, 3.0, hw + 1.0)
			.expandTowards(0.0, 3.0, 0.0);
		List<Entity> candidates = level.getEntities(player, zone,
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		for (Entity entity : candidates) {
			LivingEntity target = (LivingEntity) entity;
			if (!inCorridor(target, a, b, state, hw)) continue;
			Vec3 away = new Vec3(target.getX() - nearestOnSegment(a, b, target.position()).x, 0.0,
				target.getZ() - nearestOnSegment(a, b, target.position()).z);
			if (away.lengthSqr() < 1.0e-4) {
				away = new Vec3(-state.dir.z, 0.0, state.dir.x);
			}
			if (CombatHit.hit(level, player, target, CuttingDashTiming.SLASH_DAMAGE, away,
				SukunaParameters.CUTTING_DASH_SLASH_KNOCKBACK, SukunaParameters.CUTTING_DASH_SLASH_KNOCKBACK_UP, SukunaParameters.CUTTING_DASH_SLASH_STUN_TICKS)) {
				Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
				level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 14, 0.3, 0.3, 0.3, 0.5);
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
				if (target instanceof ServerPlayer victim) {
					ServerPlayNetworking.send(victim, new SukunaM1ImpactPayload(0.9f));
				}
			}
		}
	}

	private static Vec3 nearestOnSegment(Vec3 a, Vec3 b, Vec3 p) {
		double dx = b.x - a.x;
		double dz = b.z - a.z;
		double len2 = dx * dx + dz * dz;
		if (len2 < 1.0e-6) {
			return new Vec3(a.x, p.y, a.z);
		}
		double t = ((p.x - a.x) * dx + (p.z - a.z) * dz) / len2;
		t = Math.max(0.0, Math.min(1.0, t));
		return new Vec3(a.x + dx * t, p.y, a.z + dz * t);
	}

	private static boolean inCorridor(LivingEntity target, Vec3 a, Vec3 b, State state, double halfWidth) {
		Vec3 near = nearestOnSegment(a, b, target.position());
		double dx = target.getX() - near.x;
		double dz = target.getZ() - near.z;
		double reach = halfWidth + target.getBbWidth() * 0.5;
		if (dx * dx + dz * dz > reach * reach) {
			return false;
		}
		AABB bb = target.getBoundingBox();
		return bb.maxY >= state.minY - 1.0 && bb.minY <= state.maxY + 2.6;
	}

	public static void clear(UUID playerId) {
		STATES.remove(playerId);
	}

	public static void clearAll() {
		STATES.clear();
	}
}
