package com.jjkcraft.combat;

import com.jjkcraft.ability.SpiderCutManager;
import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SukunaSlashEntity;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Combo M1 de Sukuna en quatre coups, gere par le serveur.
 *
 * Nouveautes de cette version (degats et recul inchanges, sauf portee legerement augmentee) :
 * - enchainement par annulation : on peut lancer le coup suivant avant la fin de l'animation
 * - elan automatique vers la cible (Sukuna "glisse" vers l'ennemi au lieu de rester sur place)
 * - sons de souffle + sons d'impact dedies, particules d'impact, coupures visuelles a chaque coup
 * - secousse de camera a l'impact (attaquant et victime)
 */
public final class SukunaM1Manager {
	private static final int[] DURATIONS = SukunaM1Timing.DURATIONS;
	private static final int[] HIT_FRAMES = SukunaM1Timing.HIT_FRAMES;
	private static final int[] CHAIN_FROM = SukunaM1Timing.CHAIN_FROM;

	private static final double REACH = SukunaParameters.M1_REACH;
	private static final float[] DAMAGE = SukunaParameters.M1_DAMAGE;

	/** Vitesse de base de l'elan par coup (sans cible en vue, on fait juste un petit pas). */
	private static final double[] LUNGE_SPEED = SukunaParameters.M1_LUNGE_SPEED;
	/** Hop vertical au demarrage (coup de pied tournant et salto). */
	private static final double[] HOP = SukunaParameters.M1_HOP;
	private static final float[] SHAKE = SukunaParameters.M1_CAMERA_SHAKE;

	private static final class State {
		int nextIndex;
		int activeIndex;
		long lastStartTick = -1000L;
		long pendingHitTick = -1L;
		int pendingIndex;
	}

	private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

	private SukunaM1Manager() {}

	public static void handle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)) return;
		if (SukunaSlashProjectileManager.isBusy(player) || CuttingDashManager.isBusy(player) || SpiderCutManager.isBusy(player)) return;

		State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
		long sinceLast = now - state.lastStartTick;
		// On peut enchainer des que la fenetre d'annulation du coup en cours est ouverte.
		if (sinceLast >= 0 && sinceLast < CHAIN_FROM[state.activeIndex] - SukunaM1Timing.SERVER_SLACK_TICKS) return;

		int index = sinceLast > SukunaM1Timing.COMBO_RESET_TICKS ? 0 : state.nextIndex;
		state.activeIndex = index;
		state.pendingIndex = index;
		state.nextIndex = (index + 1) % DURATIONS.length;
		state.lastStartTick = now;
		state.pendingHitTick = now + HIT_FRAMES[index];

		SukunaM1SyncPayload sync = new SukunaM1SyncPayload(player.getId(), index, DURATIONS[index]);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, sync);
		}

		playSwingSound(level, player, index);
		applyLunge(player, index);
	}

	public static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, State> entry : STATES.entrySet()) {
			State state = entry.getValue();
			if (state.pendingHitTick < 0L) continue;
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive()) {
				state.pendingHitTick = -1L;
				continue;
			}
			if (SukunaSlashProjectileManager.isBusy(player) || CuttingDashManager.isBusy(player) || SpiderCutManager.isBusy(player)) {
				state.pendingHitTick = -1L;
				continue;
			}
			long now = player.level().getGameTime();
			if (now < state.pendingHitTick) continue;
			state.pendingHitTick = -1L;
			if (HitstunManager.isStunned(player.getUUID(), now)) continue;
			resolveHit(player, state.pendingIndex);
		}
		long gameTime = server.overworld().getGameTime();
		if (gameTime % 200L == 0L) {
			STATES.entrySet().removeIf(e -> e.getValue().pendingHitTick < 0L
				&& gameTime - e.getValue().lastStartTick > 1200L);
		}
	}

	// ------------------------------------------------------------------
	// Elan vers la cible
	// ------------------------------------------------------------------

	private static void applyLunge(ServerPlayer player, int index) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		if (flat.lengthSqr() < 1.0e-4) return;
		flat = flat.normalize();

		boolean grounded = player.onGround();
		double hop = grounded ? HOP[index] : 0.0;
		// Distance parcourue ~ vitesse x facteur (frottement au sol court, en l'air beaucoup plus long).
		double travelFactor = (grounded && hop <= 0.0) ? 2.2 : (grounded ? 6.0 : 5.0);
		double maxSpeed = (grounded && hop <= 0.0) ? 0.95 : 0.36;

		double targetDistance = nearestTargetDistance(player, flat, 6.5);
		double speed;
		if (targetDistance < 0.0) {
			speed = LUNGE_SPEED[index] * (grounded ? 0.55 : 0.25);
		} else {
			// On vise a s'arreter a ~1,5 bloc de la cible, jamais a travers elle.
			speed = Mth.clamp((targetDistance - 1.5) / travelFactor, 0.0, maxSpeed);
		}
		if (!grounded) speed *= 0.5;

		Vec3 velocity = player.getDeltaMovement();
		double vx = flat.x * speed + velocity.x * 0.25;
		double vz = flat.z * speed + velocity.z * 0.25;
		double vy = hop > 0.0 ? Math.max(hop, velocity.y) : velocity.y;
		player.setDeltaMovement(vx, vy, vz);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	/** Distance horizontale jusqu'a l'ennemi le plus proche devant le joueur, ou -1 s'il n'y en a pas. */
	private static double nearestTargetDistance(ServerPlayer player, Vec3 flatLook, double range) {
		ServerLevel level = player.level();
		List<Entity> candidates = level.getEntities(player, player.getBoundingBox().inflate(range, 2.0, range),
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		double best = -1.0;
		for (Entity entity : candidates) {
			Vec3 delta = new Vec3(entity.getX() - player.getX(), 0.0, entity.getZ() - player.getZ());
			double dist = delta.length();
			if (dist < 1.0e-3 || dist > range) continue;
			if (delta.scale(1.0 / dist).dot(flatLook) < 0.55) continue;
			if (best < 0.0 || dist < best) best = dist;
		}
		return best;
	}

	// ------------------------------------------------------------------
	// Sons
	// ------------------------------------------------------------------

	private static void playSwingSound(ServerLevel level, ServerPlayer player, int index) {
		SoundEvent sound = switch (index) {
			case 0 -> ModSounds.SUKUNA_SWING_1;
			case 1 -> ModSounds.SUKUNA_SWING_2;
			case 2 -> ModSounds.SUKUNA_SWING_3;
			default -> ModSounds.SUKUNA_SWING_FINISHER;
		};
		float pitch = 0.96f + level.getRandom().nextFloat() * 0.10f;
		level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS,
			index == 3 ? 0.95f : 0.75f, pitch);
	}

	// ------------------------------------------------------------------
	// Impact
	// ------------------------------------------------------------------

	private static void resolveHit(ServerPlayer player, int index) {
		ServerLevel level = player.level();
		spawnSlashes(player, index);
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		double reach = index == 3 ? 3.0 : REACH;
		List<Entity> candidates = level.getEntities(player, player.getBoundingBox().inflate(reach + 0.6),
			e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
		candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));

		for (Entity entity : candidates) {
			LivingEntity target = (LivingEntity) entity;
			Vec3 center = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 delta = center.subtract(eye);
			double distance = delta.length();
			if (distance > reach + target.getBbWidth() * 0.5) continue;
			Vec3 direction = distance > 1.0e-4 ? delta.scale(1.0 / distance) : look;
			if (look.dot(direction) < 0.30) continue;
			HitResult obstruction = level.clip(new ClipContext(
				eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (obstruction.getType() == HitResult.Type.BLOCK
				&& obstruction.getLocation().distanceToSqr(eye) < delta.lengthSqr() - 0.20) continue;

			if (CombatHit.hit(level, player, target, DAMAGE[index], direction,
				SukunaParameters.M1_KNOCKBACK[index], SukunaParameters.M1_KNOCKBACK_UP[index], SukunaParameters.M1_STUN_TICKS[index])) {
				impactEffects(level, player, target, direction, index);
			}
			return;
		}
	}

	private static void impactEffects(ServerLevel level, ServerPlayer player, LivingEntity target, Vec3 direction, int index) {
		Vec3 c = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
		boolean finisher = index == 3;

		level.playSound(null, c.x, c.y, c.z,
			finisher ? ModSounds.SUKUNA_HIT_HEAVY : ModSounds.SUKUNA_HIT_LIGHT, SoundSource.PLAYERS,
			finisher ? 1.0f : 0.80f, finisher ? 0.92f : 0.95f + index * 0.05f);

		// Gerbe d'etincelles dans la direction du coup
		level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, finisher ? 22 : 9 + index * 3,
			0.22, 0.22, 0.22, finisher ? 0.55 : 0.38);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, finisher ? 16 : 7,
			0.12, 0.12, 0.12, finisher ? 0.65 : 0.45);
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
		if (finisher) {
			level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0.0, 0.0, 0.0, 0.0);
		}

		SukunaM1ImpactPayload shake = new SukunaM1ImpactPayload(SHAKE[index]);
		ServerPlayNetworking.send(player, shake);
		if (target instanceof ServerPlayer victim) {
			ServerPlayNetworking.send(victim, new SukunaM1ImpactPayload(SHAKE[index] * 0.8f));
		}
	}

	/**
	 * Coupures visuelles : une lame fine differente par coup (diagonale, horizontale, verticale),
	 * puis un grand X pour le finisseur. Ce sont uniquement des effets visuels (aucun degat, aucun bloc coupe).
	 */
	private static void spawnSlashes(ServerPlayer player, int index) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition().add(look.scale(1.25)).add(0.0, -0.18, 0.0);
		float[] angles;
		float scale;
		switch (index) {
			case 0 -> { angles = new float[] { -0.62f }; scale = 0.70f; }
			case 1 -> { angles = new float[] { 0.10f + (float) Math.PI }; scale = 0.80f; } // +PI : la coupe va de gauche a droite
			case 2 -> { angles = new float[] { 1.38f }; scale = 0.85f; }
			default -> { angles = new float[] { (float) (Math.PI * 0.25), (float) (-Math.PI * 0.25) }; scale = 1.0f; }
		}
		for (int i = 0; i < angles.length; i++) {
			SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
			slash.setPos(origin.x, origin.y, origin.z);
			slash.configure(player, SukunaSlashEntity.MODE_M1_X, look, angles[i], i, scale);
			level.addFreshEntity(slash);
		}
	}

	public static void clear(UUID playerId) {
		STATES.remove(playerId);
	}

	public static void clearAll() {
		STATES.clear();
	}
}
