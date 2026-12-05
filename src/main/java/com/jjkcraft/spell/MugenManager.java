package com.jjkcraft.spell;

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
 * Sort 6 — Mugen (l'Infini).
 *
 * ON / OFF. Tant qu'il est actif :
 * - tout ce qui s'approche du joueur ralentit de façon continue, de plus en plus, sans jamais atteindre
 *   le joueur : ce n'est pas un mur, c'est un vrai ralentissement (le temps se dilate près de lui) ;
 * - les créatures très proches sont repoussées quand le joueur avance sur elles (voir {@link #pushAway}) ;
 * - le joueur peut marcher SUR les créatures (la collision est ajoutée côté client, voir {@link #canWalkOn}) ;
 * - le joueur peut voler en survie comme en créatif ({@code abilities.mayfly = true}) ;
 * - aucun dégât ne l'atteint (seuls /kill et le vide passent encore, pour qu'un admin garde la main) ;
 * - AUCUN signe visible : pas de particule, pas de son, pas d'aura, rien n'est envoyé aux autres joueurs.
 *   Seul le propriétaire reçoit un petit paquet pour son propre HUD (voir {@link MugenStatePayload}).
 *
 * Fonctionnement du ralentissement (une fois par tick serveur) :
 * 1. {@link #beginTick} (avant que les entités ne bougent) : on note la position de chaque entité du champ,
 *    puis, pour les projectiles / blocs qui tombent / objets, on réduit leur vitesse AVANT qu'ils bougent
 *    (sinon un projectile rapide touche le joueur pendant son propre tick, avant qu'on puisse le freiner).
 *    Les projectiles et les blocs qui tombent n'ont plus de gravité tant qu'ils sont dans le champ :
 *    ils restent « suspendus » près du joueur, comme dans un temps figé. La gravité revient dès qu'ils sortent.
 * 2. Les entités font leur tick normalement.
 * 3. {@link #endTick} (après) : on ne garde qu'une fraction du déplacement qu'elles viennent de faire
 *    (créatures), puis, pour TOUT LE MONDE, on applique la règle de Zénon : en un tick, une chose ne peut
 *    parcourir que la moitié de la distance qui la sépare encore du joueur. Un tick après l'autre, la
 *    distance est divisée par deux, encore et encore : elle ne devient jamais zéro. Rien ne touche le joueur.
 */
public final class MugenManager {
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

	private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();
	/** Instantané du tick en cours (rempli par beginTick, vidé par endTick). Thread serveur uniquement. */
	private static final Map<UUID, Tracked> TRACKED = new HashMap<>();
	/** Dernière position connue de chaque joueur en Mugen (début du tick précédent). */
	private static final Map<UUID, Vec3> OWNER_LAST_POS = new HashMap<>();
	/** Entités dont on a coupé la gravité (pour la leur rendre quand elles sortent du champ). */
	private static final Map<UUID, Entity> SUSPENDED = new HashMap<>();

	/**
	 * @param ratio          écart / rayon (0 = au contact, 1 = au bord du champ)
	 * @param towardDir      direction (normalisée) de l'entité vers le corps du joueur
	 * @param allowedToward  avancée maximale vers le joueur autorisée ce tick (règle de Zénon)
	 * @param owner          le joueur en Mugen qui ralentit cette entité
	 * @param ownerMove      déplacement du joueur depuis le tick précédent (ses pas sont appliqués entre deux ticks)
	 */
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

	/** Exécute une attaque spatiale capable de trancher à travers le bouclier Mugen de Gojo (ex. World Cutting Slash). */
	public static void runBypassingMugen(Runnable action) {
		boolean prev = BYPASS_MUGEN_DAMAGE.get();
		BYPASS_MUGEN_DAMAGE.set(true);
		try {
			action.run();
		} finally {
			BYPASS_MUGEN_DAMAGE.set(prev);
		}
	}

	/** Branche l'immunité aux dégâts. À appeler une seule fois depuis onInitialize. */
	public static void registerDamageProtection() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && ACTIVE.contains(player.getUUID())) {
				// false = dégât annulé (ni dégât, ni animation, ni son). World Cutting Slash, /kill et le vide passent.
				return BYPASS_MUGEN_DAMAGE.get() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
			}
			return true;
		});
	}

	/** ON si c'était OFF, OFF si c'était ON. */
	public static void toggle(ServerPlayer player) {
		UUID id = player.getUUID();
		if (ACTIVE.remove(id)) {
			notifyOwner(player, false);
			disableFlightIfNeeded(player);
		} else {
			ACTIVE.add(id);
			notifyOwner(player, true);
			enableFlight(player);
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		if (ACTIVE.remove(player.getUUID())) {
			notifyOwner(player, false);
			disableFlightIfNeeded(player);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : java.util.List.copyOf(ACTIVE)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		ACTIVE.clear();
		TRACKED.clear();
		OWNER_LAST_POS.clear();
		releaseAllSuspended();
	}

	public static void clearAll() {
		ACTIVE.clear();
		TRACKED.clear();
		OWNER_LAST_POS.clear();
		releaseAllSuspended();
	}

	/** Uniquement au propriétaire : les autres joueurs ne reçoivent jamais rien. */
	private static void notifyOwner(ServerPlayer player, boolean active) {
		ServerPlayNetworking.send(player, new MugenStatePayload(active));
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

		// Ce qui n'est plus dans le champ (ou dont le Mugen s'est éteint) retrouve sa gravité.
		releaseUntracked();

		// Projectiles, blocs qui tombent, objets : on les freine AVANT leur déplacement.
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

		// Les pas du joueur sont appliqués par le serveur ENTRE deux ticks : on compare donc avec sa position du tick précédent.
		Vec3 ownerNow = owner.position();
		Vec3 ownerLast = OWNER_LAST_POS.put(owner.getUUID(), ownerNow);
		Vec3 ownerMove = ownerLast == null ? Vec3.ZERO : ownerNow.subtract(ownerLast);
		if (ownerMove.lengthSqr() > 4.0) {
			ownerMove = Vec3.ZERO; // téléportation : ce n'est pas un pas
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
			// Plusieurs joueurs en Mugen : on garde le ralentissement le plus fort.
			if (previous == null || ratio < previous.ratio()) {
				TRACKED.put(target.getUUID(), new Tracked(target, target.position(), ratio, towardDir, allowedToward, owner, ownerMove));
			}
		}
	}

	/** Distance entre deux boîtes (0 si elles se touchent ou se chevauchent). */
	private static double boxDistance(AABB a, AABB b) {
		double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
		double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
		double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Direction du centre de l'entité vers le point le plus proche du corps du joueur (ex. : tout droit vers le bas pour une enclume au-dessus de sa tête). */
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
			// Le centre est déjà dans le corps du joueur : on prend la direction vers son centre.
			toward = new Vec3(ownerCenter.x - cx, ownerCenter.y - cy, ownerCenter.z - cz);
		}
		return toward.lengthSqr() < 1.0e-8 ? Vec3.ZERO : toward.normalize();
	}

	/** Retire de {@code movement} la part qui avance vers le joueur au-delà de {@code allowedToward}. */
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
		// Les passagers suivent leur monture ; la monture du joueur (cheval, bateau...) n'est jamais ralentie.
		if (e.isPassenger() || e.getRootVehicle() == owner.getRootVehicle()) {
			return false;
		}
		// Les orbes des sorts ont leur propre logique de déplacement.
		if (e instanceof SpellOrb) {
			return false;
		}
		// Les projectiles tirés par le joueur lui-même ne sont pas ralentis (il doit pouvoir attaquer).
		if (e instanceof Projectile projectile && projectile.getOwner() == owner) {
			return false;
		}
		// Deux Mugen ne se ralentissent pas entre eux.
		return !(e instanceof ServerPlayer other && ACTIVE.contains(other.getUUID()));
	}

	/** END_SERVER_TICK : après que les entités ont bougé. */
	public static void endTick(MinecraftServer server) {
		if (ACTIVE.isEmpty() && TRACKED.isEmpty()) {
			return;
		}

		for (Tracked tracked : TRACKED.values()) {
			apply(tracked);
		}
		TRACKED.clear();

		Iterator<UUID> it = ACTIVE.iterator();
		while (it.hasNext()) {
			UUID id = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				it.remove();
				continue;
			}
			if (!player.isAlive() || player.isSpectator()) {
				it.remove();
				notifyOwner(player, false);
				disableFlightIfNeeded(player);
				continue;
			}
			// Vol comme en créatif tant que Mugen est actif (même en survie / après changement de dimension).
			enableFlight(player);
			// Rien ne le brûle, et pas de chute (donc pas de bruit de réception non plus).
			player.setRemainingFireTicks(0);
			player.resetFallDistance();
			// En vol ou debout sur une créature : le serveur ne doit pas l'expulser pour vol.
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
		// Ralenti = pas de dégâts de chute accumulés sur des déplacements qui n'ont pas vraiment eu lieu.
		entity.resetFallDistance();

		if (entity instanceof ServerPlayer) {
			// Un autre joueur : sa position est dictée par son client, on ne peut agir que sur sa vitesse.
			Vec3 velocity = entity.getDeltaMovement().scale(Math.pow(tracked.ratio(), SLOW_EXPONENT));
			setVelocityAndSync(entity, capToward(velocity, tracked.towardDir(), tracked.allowedToward()));
		} else {
			Vec3 start = tracked.startPos();
			Vec3 moved = entity.position().subtract(start);
			if (moved.lengthSqr() > 1.0e-10) {
				if (entity instanceof LivingEntity) {
					moved = moved.scale(Math.pow(tracked.ratio(), SLOW_EXPONENT));
				}
				// Règle de Zénon : jamais plus de la moitié de la distance restante en un tick.
				moved = capToward(moved, tracked.towardDir(), tracked.allowedToward());
				Vec3 slowed = start.add(moved);
				entity.setPos(slowed.x, slowed.y, slowed.z);
			}
		}

		pushAway(tracked);
	}

	/**
	 * Quand le joueur avance sur une créature toute proche, elle est repoussée (un zombie s'éloigne de lui).
	 * Pas de poussée si le joueur est debout SUR elle, ni si elle est au-dessus de lui.
	 */
	private static void pushAway(Tracked tracked) {
		Entity entity = tracked.entity();
		if (!(entity instanceof LivingEntity) || entity.isRemoved()) {
			return;
		}
		Vec3 toward = tracked.towardDir();
		Vec3 away = new Vec3(-toward.x, 0.0, -toward.z);
		if (away.lengthSqr() < 1.0e-6) {
			return; // pile au-dessus ou en dessous du joueur : pas de direction horizontale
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

		// De combien le joueur vient-il d'avancer vers la créature (à l'horizontale) depuis le tick précédent ?
		double advance = tracked.ownerMove().dot(away);
		if (advance <= 1.0e-4) {
			return;
		}
		Vec3 shove = away.scale(advance * PUSH_FACTOR);
		if (entity instanceof ServerPlayer) {
			setVelocityAndSync(entity, entity.getDeltaMovement().add(shove));
		} else {
			// move() respecte les murs : la créature ne finit jamais dans un bloc.
			entity.move(MoverType.SELF, shove);
		}
	}

	/** Vrai si {@code walker} (le joueur en Mugen) peut marcher sur {@code other}. Utilisé par le serveur et par le client. */
	public static boolean canWalkOn(Entity walker, Entity other) {
		return other != walker
			&& other instanceof LivingEntity
			&& other.isAlive()
			&& !other.isSpectator()
			&& other.getRootVehicle() != walker.getRootVehicle();
	}

	/** Vrai si une créature est juste sous les pieds du joueur (il marche dessus). */
	private static boolean isStandingOnEntity(ServerPlayer player) {
		AABB below = player.getBoundingBox().expandTowards(0.0, -0.6, 0.0);
		return !player.level().getEntities(player, below, other -> canWalkOn(player, other)).isEmpty();
	}

	/** Freine un projectile / bloc / objet avant son déplacement : vitesse réduite, et jamais plus que la règle de Zénon. */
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

	/**
	 * Dans le champ, les projectiles et les blocs qui tombent n'ont plus de gravité : ils restent suspendus près du joueur
	 * au lieu de continuer à tomber (la gravité s'ajoutait à chaque tick et les faisait traverser le joueur).
	 */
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
