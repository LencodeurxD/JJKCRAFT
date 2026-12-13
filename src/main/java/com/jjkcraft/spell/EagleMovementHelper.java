package com.jjkcraft.spell;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Helpers géométriques partagés client/serveur pour les déplacements rapides d'Eagle :
 * garantit zéro clipping dans les murs, plafonds ou sols et une trajectoire identique des deux côtés.
 */
public final class EagleMovementHelper {
	public static final float FEATHER_SHOT_COST = 6.0f;

	// X : Vortex Écarlate (2 secondes = 40 ticks, rayon 2.0 = zone 4x4 blocs)
	public static final int VORTEX_DURATION_TICKS = 40;
	public static final double VORTEX_RADIUS = 2.0;
	public static final float VORTEX_ANGULAR_SPEED = 1.35f; // ~4.3 tours / seconde
	public static final float VORTEX_DAMAGE_PER_SEC = 4.0f;

	// C : Serres Célestes (5 blocs avant -> ascension -> écrasement)
	public static final int CLAW_LUNGE_TICKS = 6;
	public static final double CLAW_LUNGE_TOTAL_DIST = 5.0;
	public static final int CLAW_ASCENT_TICKS = 8;
	public static final double CLAW_ASCENT_STEP_Y = 0.82;
	public static final int CLAW_MAX_SLAM_TICKS = 14;
	public static final double CLAW_SLAM_STEP_Y = -1.28;
	public static final float CLAW_SLAM_DAMAGE = 7.0f;

	// V : Piqué Foudroyant (20 blocs en 0.5 seconde = 10 ticks à 2.0 blocs/tick)
	public static final int PIERCE_DURATION_TICKS = 10;
	public static final double PIERCE_TOTAL_DISTANCE = 20.0;
	public static final double PIERCE_STEP_PER_TICK = PIERCE_TOTAL_DISTANCE / PIERCE_DURATION_TICKS; // 2.0
	public static final float PIERCE_DAMAGE = 10.0f;

	private static final double WALL_MARGIN = 0.55;

	private EagleMovementHelper() {
	}

	/**
	 * Calcule un vecteur de déplacement sûr en testant la collision au niveau des pieds et de la poitrine.
	 * Évite le blocage sur les rebords de 1 bloc tout en empêchant de traverser les murs.
	 */
	public static Vec3 computeClippedStep(Level level, Entity entity, Vec3 unitDir, double desiredDist) {
		if (desiredDist <= 1.0e-4 || unitDir.lengthSqr() < 1.0e-6) {
			return Vec3.ZERO;
		}
		Vec3 dir = unitDir.normalize();
		Vec3 base = entity.position();
		Vec3 chest = base.add(0.0, entity.getBbHeight() * 0.65, 0.0);
		Vec3 foot = base.add(0.0, 0.28, 0.0);

		double probeDist = desiredDist + WALL_MARGIN;
		BlockHitResult chestHit = level.clip(new ClipContext(
			chest, chest.add(dir.scale(probeDist)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity
		));
		BlockHitResult footHit = level.clip(new ClipContext(
			foot, foot.add(dir.scale(probeDist)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity
		));

		// Si seulement les pieds touchent une marche de 1 bloc alors que la tête/poitrine est libre, élève légèrement
		if (footHit.getType() == HitResult.Type.BLOCK
				&& chestHit.getType() == HitResult.Type.MISS
				&& dir.y >= -0.35) {
			Vec3 elevatedStart = base.add(0.0, 1.05, 0.0);
			BlockHitResult headClear = level.clip(new ClipContext(
				elevatedStart, elevatedStart.add(dir.scale(probeDist)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity
			));
			if (headClear.getType() == HitResult.Type.MISS) {
				return new Vec3(dir.x * desiredDist, Math.max(dir.y * desiredDist, 0.42), dir.z * desiredDist);
			}
		}

		double allowed = desiredDist;
		if (chestHit.getType() == HitResult.Type.BLOCK) {
			double hitDist = chestHit.getLocation().distanceTo(chest);
			allowed = Math.min(allowed, Math.max(0.0, hitDist - WALL_MARGIN));
		}
		if (footHit.getType() == HitResult.Type.BLOCK) {
			double hitDist = footHit.getLocation().distanceTo(foot);
			allowed = Math.min(allowed, Math.max(0.0, hitDist - WALL_MARGIN));
		}
		return dir.scale(allowed);
	}

	/**
	 * Calcule la position d'orbite sûre dans le rayon 4x4 autour du centre du Vortex X
	 * en réduisant dynamiquement le rayon si un mur est adjacent.
	 */
	public static Vec3 computeSafeOrbitPos(Level level, Entity entity, Vec3 center, float angleRad) {
		Vec3 radial = new Vec3(Mth.cos(angleRad), 0.0, Mth.sin(angleRad));
		Vec3 probeOrigin = center.add(0.0, 0.9, 0.0);
		BlockHitResult hit = level.clip(new ClipContext(
			probeOrigin,
			probeOrigin.add(radial.scale(VORTEX_RADIUS + WALL_MARGIN)),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			entity
		));
		double safeR = VORTEX_RADIUS;
		if (hit.getType() == HitResult.Type.BLOCK) {
			double hitDist = hit.getLocation().distanceTo(probeOrigin);
			safeR = Math.max(0.20, hitDist - WALL_MARGIN);
		}
		return center.add(radial.scale(safeR));
	}

	/**
	 * Vérifie le dégagement au plafond pour éviter de rentrer dans des blocs pendant l'ascension de C.
	 */
	public static double computeSafeAscentY(Level level, Entity entity, double desiredDy) {
		Vec3 top = entity.position().add(0.0, entity.getBbHeight(), 0.0);
		BlockHitResult ceilHit = level.clip(new ClipContext(
			top,
			top.add(0.0, desiredDy + 0.35, 0.0),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			entity
		));
		if (ceilHit.getType() == HitResult.Type.BLOCK) {
			double gap = ceilHit.getLocation().y - top.y - 0.15;
			return Math.max(0.0, Math.min(desiredDy, gap));
		}
		return desiredDy;
	}

	/**
	 * Calcule une position sûre hors des blocs pour une victime portée par Serres Célestes (C).
	 */
	public static Vec3 computeSafeCarryPos(Level level, Entity caster, Vec3 desiredWorldPos) {
		Vec3 eye = caster.position().add(0.0, caster.getBbHeight() * 0.6, 0.0);
		BlockHitResult hit = level.clip(new ClipContext(
			eye,
			desiredWorldPos.add(0.0, 0.45, 0.0),
			ClipContext.Block.COLLIDER,
			ClipContext.Fluid.NONE,
			caster
		));
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 delta = hit.getLocation().subtract(eye);
			double len = delta.length();
			if (len > 0.4) {
				Vec3 safe = eye.add(delta.scale((len - 0.4) / len));
				return new Vec3(safe.x, Math.max(caster.getY() - 0.2, safe.y - 0.45), safe.z);
			}
			return caster.position();
		}
		return desiredWorldPos;
	}
}
