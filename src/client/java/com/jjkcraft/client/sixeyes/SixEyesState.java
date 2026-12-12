package com.jjkcraft.client.sixeyes;

import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.client.combat.DomainClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Les Six Yeux : pouvoir de base, passif, 100 % côté client (rien à envoyer au serveur).
 *
 * Une fois par tick, on repère :
 * - la créature que le joueur regarde (même derrière un bloc) : on affiche sa vie ;
 * - les créatures cachées derrière un mur : leur contour reste visible (effet « lueur » du jeu, voir le mixin
 *   EntitySixEyesOutlineMixin) ;
 * - les menaces dirigées vers le joueur : projectiles qui vont l'atteindre, archers qui le visent,
 *   créatures agressives à portée de coup, creepers tout près.
 *
 * {@link SixEyesHud} affiche ensuite le résultat à des positions FIXES de l'écran (autour du viseur) :
 * rien n'est projeté depuis le monde, donc rien ne bouge avec le balancement de la caméra.
 */
public final class SixEyesState {
	/** Portée pour repérer la créature regardée (en blocs). */
	private static final double FOCUS_RANGE = 32.0;
	/** Marge autour de la boîte de la créature pour qu'elle reste facile à viser. */
	private static final double FOCUS_MARGIN = 0.2;
	/** Ticks pendant lesquels on garde la dernière créature regardée quand le viseur la quitte un instant (anti-clignotement). */
	private static final int FOCUS_HOLD_TICKS = 8;

	/** Portée (en blocs) jusqu'où on garde visible le contour des créatures cachées derrière un mur. */
	private static final double OUTLINE_RANGE = 32.0;
	/** Points testés sur le corps d'une créature (fraction de sa hauteur) pour savoir si on la voit : milieu, tête, pieds. */
	private static final double[] BODY_SAMPLES = {0.5, 0.85, 0.15};

	/** Portée de détection des projectiles et des archers (en blocs). */
	private static final double THREAT_RANGE = 40.0;
	private static final int PATH_STEPS = 30;
	/** Un projectile est une menace si sa trajectoire passe à moins de cette distance du corps du joueur. */
	private static final double PATH_HIT_RADIUS = 1.4;
	private static final double MIN_PROJECTILE_SPEED_SQR = 0.08 * 0.08;

	private static final double MELEE_WARN_RANGE = 3.6;
	private static final double CREEPER_WARN_RANGE = 5.0;
	private static final double MELEE_MIN_FACING_DOT = 0.5;
	private static final double AIM_MIN_FACING_DOT = 0.8;

	/** Menace : d'où elle vient (position dans le monde) et son urgence, de 0 à 1. */
	public record Threat(Vec3 origin, float urgency) {
	}

	private static LivingEntity focus = null;
	private static int focusMissTicks = 0;
	private static List<Threat> threats = List.of();
	/** Numéros (id) des créatures cachées derrière un mur : elles reçoivent un contour visible à travers les blocs. */
	private static Set<Integer> outlined = Set.of();
	private static int outlineScanTick = 0;
	/** Vitesse de chaque projectile au tick précédent : sert à deviner son accélération (gravité, frottement). */
	private static final Map<Integer, Vec3> LAST_VELOCITY = new HashMap<>();
	private static final Set<Integer> SEEN_PROJECTILES = new HashSet<>();

	private SixEyesState() {
	}

	/** Pouvoir de base : toujours actif. Point d'entrée unique si on veut un jour le conditionner. */
	public static boolean isEnabled() {
		return ClientCharacterState.hasSixEyes();
	}

	/** La créature que le joueur regarde, ou null. */
	public static LivingEntity focus() {
		return focus;
	}

	public static List<Threat> threats() {
		return threats;
	}

	/** Cette créature doit-elle avoir son contour visible à travers les murs ? (appelé à chaque image : très léger) */
	public static boolean isOutlined(Entity entity) {
		return !outlined.isEmpty() && outlined.contains(entity.getId());
	}

	public static void reset() {
		focus = null;
		focusMissTicks = 0;
		threats = List.of();
		outlined = Set.of();
		outlineScanTick = 0;
		LAST_VELOCITY.clear();
		SEEN_PROJECTILES.clear();
	}

	public static void tick(Minecraft mc) {
		Player me = mc.player;
		Level level = mc.level;
		if (!isEnabled() || me == null || level == null || me.isSpectator()) {
			reset();
			return;
		}

		Vec3 eye = me.getEyePosition();
		Vec3 body = me.position().add(0.0, me.getBbHeight() * 0.5, 0.0);

		// 1. Créature regardée (traverse les blocs : c'est le principe des Six Yeux)
		Vec3 rayEnd = eye.add(me.getLookAngle().normalize().scale(FOCUS_RANGE));
		LivingEntity looked = null;
		double lookedDist = Double.MAX_VALUE;
		List<LivingEntity> nearby = level.getEntitiesOfClass(
			LivingEntity.class,
			me.getBoundingBox().inflate(FOCUS_RANGE),
			e -> isTrackable(me, e)
		);
		for (LivingEntity e : nearby) {
			AABB box = e.getBoundingBox().inflate(FOCUS_MARGIN);
			double dist;
			if (box.contains(eye)) {
				dist = 0.0;
			} else {
				Optional<Vec3> hit = box.clip(eye, rayEnd);
				if (hit.isEmpty()) {
					continue;
				}
				dist = hit.get().distanceToSqr(eye);
			}
			if (dist < lookedDist) {
				lookedDist = dist;
				looked = e;
			}
		}
		if (looked != null) {
			focus = looked;
			focusMissTicks = 0;
		} else if (focus != null) {
			focusMissTicks++;
			if (focusMissTicks > FOCUS_HOLD_TICKS || !isTrackable(me, focus)) {
				focus = null;
				focusMissTicks = 0;
			}
		}

		// 1b. Créatures cachées derrière un mur (rafraîchi toutes les 2 ticks pour limiter les raycasts)
		if ((outlineScanTick++ & 1) == 0) {
			Set<Integer> hidden = new HashSet<>();
			double outlineRangeSqr = OUTLINE_RANGE * OUTLINE_RANGE;
			for (LivingEntity e : nearby) {
				if (e.distanceToSqr(me) <= outlineRangeSqr && isHiddenFromEye(level, me, eye, e)) {
					hidden.add(e.getId());
				}
			}
			outlined = hidden;
		}

		List<Threat> newThreats = new ArrayList<>();

		// 2. Créatures qui s'apprêtent à attaquer
		for (LivingEntity e : nearby) {
			if (!(e instanceof Mob mob)) {
				continue;
			}
			Vec3 center = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
			Vec3 toMe = body.subtract(center);
			double dist = toMe.length();
			if (dist < 1.0e-4) {
				continue;
			}
			Vec3 dirToMe = toMe.scale(1.0 / dist);
			double facing = e.getLookAngle().normalize().dot(dirToMe);

			// Corps à corps : agressif, me fait face, à portée de coup
			if (mob.isAggressive() && facing > MELEE_MIN_FACING_DOT && dist < MELEE_WARN_RANGE) {
				newThreats.add(new Threat(center, (float) (1.0 - dist / MELEE_WARN_RANGE)));
			}
			// Creeper tout près : risque d'explosion
			if (e.getType() == EntityTypes.CREEPER && dist < CREEPER_WARN_RANGE) {
				newThreats.add(new Threat(center, (float) Math.max(0.25, 1.0 - dist / CREEPER_WARN_RANGE)));
			}
			// Archer / arbalétrier qui bande son arme dans ma direction
			boolean ranged = e.getMainHandItem().is(Items.BOW) || e.getMainHandItem().is(Items.CROSSBOW);
			if (ranged && e.isUsingItem() && dist < THREAT_RANGE && facing > AIM_MIN_FACING_DOT && me.hasLineOfSight(e)) {
				newThreats.add(new Threat(e.getEyePosition(), 0.7f));
			}
		}

		// 3. Projectiles qui vont vers moi
		SEEN_PROJECTILES.clear();
		for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, me.getBoundingBox().inflate(THREAT_RANGE))) {
			if (projectile.getOwner() == me) {
				continue;
			}
			Vec3 velocity = projectile.getDeltaMovement();
			Vec3 previous = LAST_VELOCITY.put(projectile.getId(), velocity);
			SEEN_PROJECTILES.add(projectile.getId());
			if (velocity.lengthSqr() < MIN_PROJECTILE_SPEED_SQR) {
				continue; // planté dans un bloc / suspendu : pas une menace
			}

			Vec3 pos = projectile.position();
			Vec3 toPlayer = body.subtract(pos);
			// Ignore les projectiles qui s'éloignent nettement du joueur (évite 30 raycasts inutiles)
			if (toPlayer.lengthSqr() > 9.0 && velocity.dot(toPlayer) <= 0.0) {
				continue;
			}

			// Accélération estimée (gravité + frottement), supposée constante sur la suite du trajet
			Vec3 accel = previous == null ? Vec3.ZERO : velocity.subtract(previous);
			if (accel.lengthSqr() > 0.25) {
				accel = Vec3.ZERO; // saut de vitesse (paquet serveur) : on ne s'y fie pas
			}
			Vec3 v = velocity;
			double best = Double.MAX_VALUE;
			int bestStep = 0;
			for (int i = 0; i < PATH_STEPS; i++) {
				Vec3 next = pos.add(v);
				BlockHitResult hit = level.clip(
					new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile)
				);
				boolean blocked = hit.getType() == HitResult.Type.BLOCK;
				if (blocked) {
					next = hit.getLocation();
				}
				double d = next.distanceTo(body);
				if (d < best) {
					best = d;
					bestStep = i;
				}
				if (blocked) {
					break;
				}
				pos = next;
				v = v.add(accel);
			}

			if (best < PATH_HIT_RADIUS) {
				float urgency = (float) Math.max(0.35, 1.0 - bestStep / (double) PATH_STEPS);
				newThreats.add(new Threat(projectile.position(), urgency));
			}
		}
		LAST_VELOCITY.keySet().retainAll(SEEN_PROJECTILES);

		threats = newThreats;
	}

	/** Vrai si aucun des points testés du corps n'est visible en ligne droite depuis les yeux du joueur (un bloc gêne). */
	private static boolean isHiddenFromEye(Level level, Player me, Vec3 eye, LivingEntity e) {
		Vec3 feet = e.position();
		double height = e.getBbHeight();
		for (double fraction : BODY_SAMPLES) {
			Vec3 target = new Vec3(feet.x, feet.y + height * fraction, feet.z);
			BlockHitResult hit = level.clip(
				new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me)
			);
			if (hit.getType() == HitResult.Type.MISS) {
				return false; // un point au moins est dégagé : on voit la créature
			}
		}
		return true;
	}

	/** Mob / Player vivant, autre que le joueur local (évite les supports d'armure, etc.). */
	private static boolean isTrackable(Player me, LivingEntity e) {
		if (DomainClientState.isViewerInsideVoidDomain()
				&& !DomainClientState.isInsideVoidDomainBounds(e.getX(), e.getY(), e.getZ())) {
			return false;
		}
		return e != me && e.isAlive() && !e.isSpectator() && (e instanceof Mob || e instanceof Player);
	}
}
