package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.entity.SpellOrb;
import com.jjkcraft.network.MugenStatePayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Barrière passive Infinity (anciennement Mugen) :
 * - Activée automatiquement dès que le joueur équipe le pouvoir Infinity (/anime power infinity).
 * - Jauge Infinity (0..100%) affichée au-dessus du panneau de techniques :
 *   * Encaisser un coup bloque les dégâts mais réduit la jauge proportionnellement à l'attaque.
 *   * Attaquer un mob ne consomme jamais la jauge Infinity.
 *   * Si la jauge > 0 et < 100 : recharge de +10% toutes les 20 secondes (400 ticks) par paliers.
 *   * Si la jauge atteint 0 : la barrière se brise, le joueur devient vulnérable pendant 4 minutes
 *     (4800 ticks), puis elle redevient immédiatement pleine (100%) et active.
 */
public final class MugenManager {
	public static final float MAX_GAUGE = 100.0f;
	public static final float RECHARGE_STEP = 10.0f;
	public static final int RECHARGE_INTERVAL_TICKS = 20 * 20; // 20 secondes
	public static final int BROKEN_DURATION_TICKS = 4 * 60 * 20; // 4 minutes (4800 ticks)

	private static final long INCOMING_DRAIN_COOLDOWN_TICKS = 10L;

	/** Rayon du champ en blocs, mesuré depuis la surface du joueur. */
	public static final double FIELD_RADIUS = 2.0;
	/** Courbe du ralentissement : fraction de déplacement conservée = (écart / rayon) ^ SLOW_EXPONENT. */
	private static final double SLOW_EXPONENT = 1.5;
	/** Même chose pour la vitesse des projectiles/objets. Plus doux, car cette réduction se cumule à chaque tick. */
	private static final double VELOCITY_EXPONENT = 0.75;
	/** Marge de recherche autour du champ pour ne pas rater les grosses créatures. */
	private static final double SEARCH_MARGIN = 2.0;
	private static final double MIN_VELOCITY_SQR = 1.0e-6;
	/** Règle de Zénon : à chaque tick, une chose ne peut avancer vers le joueur que de cette fraction de la distance restante. */
	private static final double ZENO_FRACTION = 0.5;
	/** Distance de sécurité (en blocs) : les choses s'arrêtent « presque » au contact, jamais plus près que ça. */
	private static final double SAFETY_MARGIN = 0.6;
	/** Un projectile / bloc doit bouger au moins un peu (vitesse en blocs/tick) pour être suspendu (évite les flèches plantées). */
	private static final double MIN_SUSPEND_SPEED_SQR = 0.05 * 0.05;
	/** Repoussement : en dessous de cet écart (en blocs) entre les corps, une créature est poussée quand le joueur avance sur elle. */
	private static final double PUSH_RANGE = SAFETY_MARGIN + 0.4;
	/** Repoussement : la créature est poussée un peu plus vite que le joueur n'avance, pour qu'elle s'éloigne. */
	private static final double PUSH_FACTOR = 1.25;
	/** Si les pieds du joueur sont à moins de cette distance sous le haut de la créature, il est « dessus » : pas de poussée. */
	private static final double STAND_TOLERANCE = 0.25;

	private static final class ShieldState {
		float gauge = MAX_GAUGE;
		int rechargeTicks = 0;
		int brokenRemainingTicks = 0;
		long lastIncomingDrainTick = -100L;
	}

	private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
	private static final Map<UUID, ShieldState> SHIELD_STATES = new ConcurrentHashMap<>();
	/** Instantané du tick en cours (rempli par beginTick, vidé par endTick). Thread serveur uniquement. */
	private static final Map<UUID, Tracked> TRACKED = new HashMap<>();
	/** Dernière position connue de chaque joueur en Mugen (début du tick précédent). */
	private static final Map<UUID, Vec3> OWNER_LAST_POS = new HashMap<>();
	/** Entités dont on a coupé la gravité (pour la leur rendre quand elles sortent du champ). */
	private static final Map<UUID, Entity> SUSPENDED = new HashMap<>();

	private record Tracked(
		Entity entity, Vec3 startPos, double ratio, Vec3 towardDir, double allowedToward, ServerPlayer owner, Vec3 ownerMove
	) {
	}

	private static final ThreadLocal<Boolean> BYPASS_MUGEN_DAMAGE = ThreadLocal.withInitial(() -> false);

	private MugenManager() {
	}

	public static boolean isActive(Entity entity) {
		return entity != null && ACTIVE.contains(entity.getUUID());
	}

	/** Exécute une attaque spatiale capable de trancher à travers la barrière Infinity (ex. Tranchant Mondial). */
	public static void runBypassingMugen(Runnable action) {
		boolean prev = BYPASS_MUGEN_DAMAGE.get();
		BYPASS_MUGEN_DAMAGE.set(true);
		try {
			action.run();
		} finally {
			BYPASS_MUGEN_DAMAGE.set(prev);
		}
	}

	/** Branche l'immunité aux dégâts et le drain de la jauge Infinity (uniquement sur coups reçus). */
	public static void registerDamageProtection() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			// 1. Dégâts reçus par un porteur d'Infinity
			if (entity instanceof ServerPlayer defender
					&& PlayerCharacterManager.getCharacter(defender) == JjkCharacter.GOJO
					&& ACTIVE.contains(defender.getUUID())) {
				if (BYPASS_MUGEN_DAMAGE.get() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
					return true;
				}
				long nowTick = defender.level().getGameTime();
				ShieldState state = SHIELD_STATES.computeIfAbsent(defender.getUUID(), ignored -> new ShieldState());
				if (amount > 0.0f && nowTick - state.lastIncomingDrainTick >= INCOMING_DRAIN_COOLDOWN_TICKS) {
					state.lastIncomingDrainTick = nowTick;
					float drain = computeIncomingDrain(amount);
					drainShield(defender, state, drain);
				}
				return false;
			}

			return true;
		});
	}

	private static float computeIncomingDrain(float amount) {
		return Math.max(3.5f, Math.min(28.0f, amount * 1.4f));
	}

	private static void drainShield(ServerPlayer player, ShieldState state, float drain) {
		if (state.brokenRemainingTicks > 0 || drain <= 0.0f) {
			return;
		}
		state.gauge = Math.max(0.0f, state.gauge - drain);
		if (state.gauge <= 0.0f) {
			state.gauge = 0.0f;
			state.rechargeTicks = 0;
			state.brokenRemainingTicks = BROKEN_DURATION_TICKS;
			ACTIVE.remove(player.getUUID());
			disableFlightIfNeeded(player);
			notifyOwner(player, false, 0.0f, BROKEN_DURATION_TICKS);
		} else {
			notifyOwner(player, true, state.gauge, 0);
		}
	}

	/** Synchronise la barrière Infinity avec le pouvoir équipé du joueur (actif par défaut pour Infinity). */
	public static void syncForCharacter(ServerPlayer player, JjkCharacter character, boolean resetBrokenState) {
		UUID id = player.getUUID();
		if (character != JjkCharacter.GOJO) {
			if (ACTIVE.remove(id)) {
				disableFlightIfNeeded(player);
			}
			notifyOwner(player, false, 0.0f, 0);
			return;
		}
		ShieldState state = SHIELD_STATES.computeIfAbsent(id, ignored -> new ShieldState());
		if (resetBrokenState) {
			state.gauge = MAX_GAUGE;
			state.rechargeTicks = 0;
			state.brokenRemainingTicks = 0;
			state.lastIncomingDrainTick = -100L;
		}
		if (state.brokenRemainingTicks > 0 || state.gauge <= 0.0f) {
			ACTIVE.remove(id);
			disableFlightIfNeeded(player);
			notifyOwner(player, false, 0.0f, state.brokenRemainingTicks);
		} else {
			ACTIVE.add(id);
			enableFlight(player);
			notifyOwner(player, true, state.gauge, 0);
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		UUID id = player.getUUID();
		if (ACTIVE.remove(id)) {
			disableFlightIfNeeded(player);
		}
		notifyOwner(player, false, 0.0f, 0);
	}

	public static void forgetPlayer(UUID playerId) {
		ACTIVE.remove(playerId);
		SHIELD_STATES.remove(playerId);
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : java.util.List.copyOf(ACTIVE)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		ACTIVE.clear();
		SHIELD_STATES.clear();
		TRACKED.clear();
		OWNER_LAST_POS.clear();
		releaseAllSuspended();
	}

	public static void clearAll() {
		ACTIVE.clear();
		SHIELD_STATES.clear();
		TRACKED.clear();
		OWNER_LAST_POS.clear();
		releaseAllSuspended();
	}

	private static void notifyOwner(ServerPlayer player, boolean active, float gauge, int brokenTicks) {
		ServerPlayNetworking.send(player, new MugenStatePayload(active, gauge, brokenTicks));
	}

	private static void enableFlight(ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		Abilities abilities = player.getAbilities();
		if (!abilities.mayfly) {
			abilities.mayfly = true;
			player.onUpdateAbilities();
		}
	}

	private static void disableFlightIfNeeded(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		Abilities abilities = player.getAbilities();
		if (abilities.mayfly || abilities.flying) {
			abilities.mayfly = false;
			abilities.flying = false;
			player.onUpdateAbilities();
		}
	}

	/** START_SERVER_TICK : avant que les entités ne bougent. */
	public static void beginTick(MinecraftServer server) {
		TRACKED.clear();
		OWNER_LAST_POS.keySet().retainAll(ACTIVE);

		if (!ACTIVE.isEmpty()) {
			for (UUID id : ACTIVE) {
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				if (player == null || !player.isAlive() || player.isSpectator()) {
					continue;
				}
				collect(player);
			}
		}

		releaseUntracked();

		for (Tracked tracked : TRACKED.values()) {
			if (!(tracked.entity() instanceof LivingEntity) && !(tracked.entity() instanceof ServerPlayer)) {
				suspendGravity(tracked.entity());
				limitVelocity(tracked);
			}
		}
	}

	private static void collect(ServerPlayer owner) {
		ServerLevel level = owner.level();
		Vec3 ownerCenter = centerOf(owner);
		double reach = FIELD_RADIUS + SEARCH_MARGIN;
		AABB box = new AABB(
			ownerCenter.x - reach, ownerCenter.y - reach, ownerCenter.z - reach,
			ownerCenter.x + reach, ownerCenter.y + reach, ownerCenter.z + reach
		);

		Vec3 ownerNow = owner.position();
		Vec3 ownerLast = OWNER_LAST_POS.put(owner.getUUID(), ownerNow);
		Vec3 ownerMove = ownerLast == null ? Vec3.ZERO : ownerNow.subtract(ownerLast);
		if (ownerMove.lengthSqr() > 4.0) {
			ownerMove = Vec3.ZERO;
		}

		AABB ownerBox = owner.getBoundingBox();

		for (Entity target : level.getEntities(owner, box, e -> canSlow(e, owner))) {
			AABB targetBox = target.getBoundingBox();
			double gap = boxDistance(targetBox, ownerBox);
			if (gap >= FIELD_RADIUS) {
				continue;
			}
			double ratio = gap / FIELD_RADIUS;
			Vec3 towardDir = directionToward(targetBox, ownerBox, ownerCenter);
			double allowedToward = Math.max(0.0, gap - SAFETY_MARGIN) * ZENO_FRACTION;
			Tracked previous = TRACKED.get(target.getUUID());
			if (previous == null || ratio < previous.ratio()) {
				TRACKED.put(target.getUUID(), new Tracked(target, target.position(), ratio, towardDir, allowedToward, owner, ownerMove));
			}
		}
	}

	private static double boxDistance(AABB a, AABB b) {
		double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
		double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
		double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static Vec3 directionToward(AABB targetBox, AABB ownerBox, Vec3 ownerCenter) {
		double cx = (targetBox.minX + targetBox.maxX) * 0.5;
		double cy = (targetBox.minY + targetBox.maxY) * 0.5;
		double cz = (targetBox.minZ + targetBox.maxZ) * 0.5;
		Vec3 toward = new Vec3(
			Math.max(ownerBox.minX, Math.min(cx, ownerBox.maxX)) - cx,
			Math.max(ownerBox.minY, Math.min(cy, ownerBox.maxY)) - cy,
			Math.max(ownerBox.minZ, Math.min(cz, ownerBox.maxZ)) - cz
		);
		if (toward.lengthSqr() < 1.0e-8) {
			toward = new Vec3(ownerCenter.x - cx, ownerCenter.y - cy, ownerCenter.z - cz);
		}
		return toward.lengthSqr() < 1.0e-8 ? Vec3.ZERO : toward.normalize();
	}

	private static Vec3 capToward(Vec3 movement, Vec3 towardDir, double allowedToward) {
		double toward = movement.dot(towardDir);
		if (toward <= allowedToward) {
			return movement;
		}
		return movement.subtract(towardDir.scale(toward - allowedToward));
	}

	private static boolean canSlow(Entity e, ServerPlayer owner) {
		if (e == owner || !e.isAlive() || e.isSpectator()) {
			return false;
		}
		if (e.isPassenger() || e.getRootVehicle() == owner.getRootVehicle()) {
			return false;
		}
		if (e instanceof SpellOrb) {
			return false;
		}
		if (e instanceof Projectile projectile && projectile.getOwner() == owner) {
			return false;
		}
		return !(e instanceof ServerPlayer other && ACTIVE.contains(other.getUUID()));
	}

	/** END_SERVER_TICK : ralentissement + gestion recharge 10%/20s et bris 4min de la jauge Infinity. */
	public static void endTick(MinecraftServer server) {
		for (Tracked tracked : TRACKED.values()) {
			apply(tracked);
		}
		TRACKED.clear();

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			if (PlayerCharacterManager.getCharacter(player) != JjkCharacter.GOJO) {
				if (ACTIVE.remove(id)) {
					disableFlightIfNeeded(player);
					notifyOwner(player, false, 0.0f, 0);
				}
				continue;
			}

			ShieldState state = SHIELD_STATES.computeIfAbsent(id, ignored -> new ShieldState());
			if (!player.isAlive() || player.isSpectator()) {
				if (ACTIVE.remove(id)) {
					disableFlightIfNeeded(player);
					notifyOwner(player, false, state.gauge, state.brokenRemainingTicks);
				}
				continue;
			}

			if (state.brokenRemainingTicks > 0) {
				state.brokenRemainingTicks--;
				if (ACTIVE.remove(id)) {
					disableFlightIfNeeded(player);
				}
				if (state.brokenRemainingTicks == 0) {
					state.gauge = MAX_GAUGE;
					state.rechargeTicks = 0;
					ACTIVE.add(id);
					enableFlight(player);
					notifyOwner(player, true, state.gauge, 0);
				} else if (state.brokenRemainingTicks % 20 == 0) {
					// Synchronise chaque seconde le décompte sur le HUD
					notifyOwner(player, false, 0.0f, state.brokenRemainingTicks);
				}
				continue;
			}

			if (!ACTIVE.contains(id) && state.gauge > 0.0f) {
				ACTIVE.add(id);
				enableFlight(player);
				notifyOwner(player, true, state.gauge, 0);
			}

			if (state.gauge < MAX_GAUGE) {
				state.rechargeTicks++;
				if (state.rechargeTicks >= RECHARGE_INTERVAL_TICKS) {
					state.rechargeTicks = 0;
					state.gauge = Math.min(MAX_GAUGE, state.gauge + RECHARGE_STEP);
					notifyOwner(player, true, state.gauge, 0);
				}
			} else {
				state.rechargeTicks = 0;
			}

			enableFlight(player);
			player.setRemainingFireTicks(0);
			player.resetFallDistance();
			if (player.getAbilities().flying || isStandingOnEntity(player)) {
				player.connection.resetFlyingTicks();
			}
		}
	}

	private static void apply(Tracked tracked) {
		Entity entity = tracked.entity();
		if (entity.isRemoved() || !entity.isAlive()) {
			return;
		}
		entity.resetFallDistance();

		if (entity instanceof ServerPlayer) {
			Vec3 velocity = entity.getDeltaMovement().scale(Math.pow(tracked.ratio(), SLOW_EXPONENT));
			setVelocityAndSync(entity, capToward(velocity, tracked.towardDir(), tracked.allowedToward()));
		} else {
			Vec3 start = tracked.startPos();
			Vec3 moved = entity.position().subtract(start);
			if (moved.lengthSqr() > 1.0e-10) {
				if (entity instanceof LivingEntity) {
					moved = moved.scale(Math.pow(tracked.ratio(), SLOW_EXPONENT));
				}
				moved = capToward(moved, tracked.towardDir(), tracked.allowedToward());
				Vec3 slowed = start.add(moved);
				entity.setPos(slowed.x, slowed.y, slowed.z);
			}
		}

		pushAway(tracked);
	}

	private static void pushAway(Tracked tracked) {
		Entity entity = tracked.entity();
		if (!(entity instanceof LivingEntity) || entity.isRemoved()) {
			return;
		}
		Vec3 toward = tracked.towardDir();
		Vec3 away = new Vec3(-toward.x, 0.0, -toward.z);
		if (away.lengthSqr() < 1.0e-6) {
			return;
		}
		away = away.normalize();

		ServerPlayer owner = tracked.owner();
		AABB ownerBox = owner.getBoundingBox();
		AABB entityBox = entity.getBoundingBox();
		if (ownerBox.minY >= entityBox.maxY - STAND_TOLERANCE || entityBox.minY >= ownerBox.maxY) {
			return;
		}
		if (boxDistance(entityBox, ownerBox) > PUSH_RANGE) {
			return;
		}

		double advance = tracked.ownerMove().dot(away);
		if (advance <= 1.0e-4) {
			return;
		}
		Vec3 shove = away.scale(advance * PUSH_FACTOR);
		if (entity instanceof ServerPlayer) {
			setVelocityAndSync(entity, entity.getDeltaMovement().add(shove));
		} else {
			entity.move(MoverType.SELF, shove);
		}
	}

	public static boolean canWalkOn(Entity walker, Entity other) {
		return other != walker
			&& other instanceof LivingEntity
			&& other.isAlive()
			&& !other.isSpectator()
			&& other.getRootVehicle() != walker.getRootVehicle();
	}

	private static boolean isStandingOnEntity(ServerPlayer player) {
		AABB below = player.getBoundingBox().expandTowards(0.0, -0.6, 0.0);
		return !player.level().getEntities(player, below, other -> canWalkOn(player, other)).isEmpty();
	}

	private static void limitVelocity(Tracked tracked) {
		Entity entity = tracked.entity();
		Vec3 velocity = entity.getDeltaMovement();
		if (velocity.lengthSqr() < MIN_VELOCITY_SQR) {
			return;
		}
		Vec3 slowed = velocity.scale(Math.pow(tracked.ratio(), VELOCITY_EXPONENT));
		slowed = capToward(slowed, tracked.towardDir(), tracked.allowedToward());
		setVelocityAndSync(entity, slowed);
	}

	private static void setVelocityAndSync(Entity entity, Vec3 velocity) {
		if (velocity.equals(entity.getDeltaMovement())) {
			return;
		}
		entity.setDeltaMovement(velocity);
		ClientboundSetEntityMotionPacket packet = new ClientboundSetEntityMotionPacket(entity);
		if (entity instanceof ServerPlayer serverPlayer) {
			serverPlayer.connection.send(packet);
		}
		for (ServerPlayer tracker : PlayerLookup.tracking(entity)) {
			tracker.connection.send(packet);
		}
	}

	private static void suspendGravity(Entity entity) {
		if (SUSPENDED.containsKey(entity.getUUID()) || entity.isNoGravity()) {
			return;
		}
		if (!(entity instanceof FallingBlockEntity) && !(entity instanceof Projectile)) {
			return;
		}
		if (entity.getDeltaMovement().lengthSqr() < MIN_SUSPEND_SPEED_SQR) {
			return;
		}
		entity.setNoGravity(true);
		SUSPENDED.put(entity.getUUID(), entity);
	}

	private static void releaseUntracked() {
		if (SUSPENDED.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Entity>> it = SUSPENDED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Entity> entry = it.next();
			Entity entity = entry.getValue();
			if (entity.isRemoved()) {
				it.remove();
			} else if (!TRACKED.containsKey(entry.getKey())) {
				entity.setNoGravity(false);
				it.remove();
			}
		}
	}

	private static void releaseAllSuspended() {
		for (Entity entity : SUSPENDED.values()) {
			if (!entity.isRemoved()) {
				entity.setNoGravity(false);
			}
		}
		SUSPENDED.clear();
	}

	private static Vec3 centerOf(Entity entity) {
		return entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
	}
}
