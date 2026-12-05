package com.jjkcraft.spell;

import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SeveredCorpseEntity;
import com.jjkcraft.entity.SukunaSlashEntity;
import com.jjkcraft.network.ImpactFramePayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Pouvoirs tranchants de Sukuna :
 * - Dismantle : coupure en X ou projectile lancé au mouvement de souris.
 * - Cleave : coupe instantanément 40 % de la vie de la cible regardée (bloqué par Mugen).
 * - World Cutting Slash : immense lame verticale de 200 m qui tranche tout (y compris Bedrock)
 *   et perce l'Infini (Mugen) de Gojo.
 */
public final class SukunaSlashManager {
	private static final double CLEAVE_RANGE = 22.0;
	private static final float CLEAVE_HEALTH_FRACTION = 0.40f;

	private SukunaSlashManager() {}

	public static void castCrossX(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 center = player.getEyePosition().add(look.scale(2.3));
		float[] angles = { (float) (Math.PI * 0.25), (float) (-Math.PI * 0.25) };
		int[] delays = { 0, 2 };
		for (int i = 0; i < angles.length; i++) {
			SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
			slash.setPos(center.x, center.y, center.z);
			slash.configure(player, SukunaSlashEntity.MODE_CROSS_X, look, angles[i], delays[i]);
			level.addFreshEntity(slash);
		}
		level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.35f);
		broadcastAnim(player, SukunaAnimPayload.MODE_CROSS_X, 0.0f, false);

		AABB hitBox = new AABB(center, center).inflate(1.9, 1.6, 1.9);
		List<LivingEntity> targets = level.getEntitiesOfClass(
			LivingEntity.class, hitBox,
			e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(player.getUUID())
		);
		for (LivingEntity target : targets) {
			applySlashDamage(level, player, target, SukunaSlashEntity.SLASH_DAMAGE);
		}
	}

	public static void castDraggedProjectile(
		ServerPlayer player,
		float ndcX,
		float ndcY,
		float rollAngle
	) {
		ServerLevel level = player.level();
		Vec3 fwd = player.getLookAngle().normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = fwd.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(fwd).normalize();

		float clampedX = Mth.clamp(ndcX, -0.95f, 0.95f);
		float clampedY = Mth.clamp(ndcY, -0.95f, 0.95f);
		Vec3 spawnPos = player.getEyePosition()
			.add(fwd.scale(1.35))
			.add(camRight.scale(clampedX * 1.65))
			.add(camUp.scale(clampedY * 1.05));

		SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
		slash.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		slash.configure(player, SukunaSlashEntity.MODE_PROJECTILE, fwd, rollAngle, 0);
		level.addFreshEntity(slash);
		level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.6f);
		broadcastAnim(player, SukunaAnimPayload.MODE_PROJECTILE, rollAngle, false);
	}

	/**
	 * Cleave : verrouille l'entité que regarde le joueur (jusqu'à 22 blocs) et coupe directement
	 * 40 % de sa vie maximale (respecte le bouclier Mugen de Gojo).
	 */
	public static void castCleave(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 maxEnd = eye.add(look.scale(CLEAVE_RANGE));

		HitResult blockHit = level.clip(new ClipContext(
			eye, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
		));
		double maxDist = blockHit.getType() != HitResult.Type.MISS
			? blockHit.getLocation().distanceTo(eye)
			: CLEAVE_RANGE;

		Vec3 searchEnd = eye.add(look.scale(maxDist));
		AABB searchBox = new AABB(eye, searchEnd).inflate(1.2);
		List<LivingEntity> candidates = level.getEntitiesOfClass(
			LivingEntity.class,
			searchBox,
			e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(player.getUUID())
		);

		LivingEntity bestTarget = null;
		double bestDist = maxDist;
		for (LivingEntity candidate : candidates) {
			AABB box = candidate.getBoundingBox().inflate(0.45);
			Optional<Vec3> hit = box.clip(eye, searchEnd);
			if (hit.isPresent()) {
				double d = hit.get().distanceTo(eye);
				if (d < bestDist) {
					bestDist = d;
					bestTarget = candidate;
				}
			}
		}

		broadcastAnim(player, SukunaAnimPayload.MODE_CROSS_X, 0.0f, false);

		if (bestTarget == null) {
			Vec3 missPos = eye.add(look.scale(Math.min(2.2, maxDist)));
			level.playSound(null, missPos.x, missPos.y, missPos.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7f, 1.5f);
			player.sendOverlayMessage(Component.translatable("hud.jjkcraft.cleave_no_target"));
			return;
		}

		Vec3 targetCenter = bestTarget.getBoundingBox().getCenter();
		Vec3 worldUp = Math.abs(look.y) > 0.96 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 camRight = look.cross(worldUp).normalize();
		Vec3 camUp = camRight.cross(look).normalize();
		float targetScale = Mth.clamp(
			Math.max(bestTarget.getBbWidth() * 1.15f, bestTarget.getBbHeight() * 0.62f),
			0.78f,
			2.25f
		);

		float[] angles = {
			(float) (Math.PI * 0.25),
			(float) (-Math.PI * 0.25),
			0.0f,
			(float) (Math.PI * 0.5)
		};
		int[] delays = { 0, 1, 2, 2 };
		float[] offRight = { 0.0f, 0.0f, 0.12f, -0.12f };
		float[] offUp = { 0.0f, 0.16f, -0.14f, 0.04f };
		for (int i = 0; i < angles.length; i++) {
			Vec3 p = targetCenter
				.add(camRight.scale(offRight[i] * targetScale))
				.add(camUp.scale(offUp[i] * targetScale));
			SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
			slash.setPos(p.x, p.y, p.z);
			slash.configure(player, SukunaSlashEntity.MODE_CLEAVE, look, angles[i], delays[i], targetScale);
			level.addFreshEntity(slash);
		}

		level.playSound(null, targetCenter.x, targetCenter.y, targetCenter.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.05f, 1.48f);
		level.playSound(null, targetCenter.x, targetCenter.y, targetCenter.z, ModSounds.RED_HOLD_CLOSE, SoundSource.PLAYERS, 0.60f, 1.68f);

		float cutDamage = Math.max(2.0f, bestTarget.getMaxHealth() * CLEAVE_HEALTH_FRACTION);
		applyDirectPercentCut(level, player, bestTarget, cutDamage);
	}

	/**
	 * World Cutting Slash : déchaîne un slash vertical colossal de 200 m qui coupe tous les blocs
	 * (Bedrock incluse), toutes les entités, et perce le bouclier Mugen de Gojo.
	 */
	public static void castWorldCuttingSlash(ServerPlayer player) {
		ServerLevel level = player.level();
		// Direction HORIZONTALE (seulement le yaw) : la lame reste toujours bien verticale,
		// même si le joueur regarde vers le haut ou vers le bas.
		double yawRad = Math.toRadians(player.getYRot());
		Vec3 fwd = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
		Vec3 spawnPos = player.getEyePosition().add(fwd.scale(2.2));
		float verticalRoll = (float) (Math.PI * 0.5);

		SukunaSlashEntity slash = new SukunaSlashEntity(ModEntityTypes.SUKUNA_SLASH, level);
		slash.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
		slash.configure(player, SukunaSlashEntity.MODE_WORLD_CUTTING, fwd, verticalRoll, 0);
		level.addFreshEntity(slash);

		level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, ModSounds.DOMAIN_WARP, SoundSource.PLAYERS, 1.30f, 0.86f);
		level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.20f, 0.50f);

		broadcastAnim(player, SukunaAnimPayload.MODE_PROJECTILE, verticalRoll, false);

		ImpactFramePayload flashKa = new ImpactFramePayload(0.88f, ImpactFramePayload.PHASE_KA);
		ServerPlayNetworking.send(player, flashKa);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			if (watcher.distanceToSqr(player) <= 2304.0) {
				ServerPlayNetworking.send(watcher, flashKa);
			}
		}
	}

	public static void broadcastHold(ServerPlayer player, boolean holding, float rollAngle) {
		broadcastAnim(player, SukunaAnimPayload.MODE_HOLD, rollAngle, holding);
	}

	private static void broadcastAnim(ServerPlayer player, int animMode, float rollAngle, boolean holding) {
		SukunaAnimPayload payload = new SukunaAnimPayload(player.getId(), animMode, rollAngle, holding);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, payload);
		}
	}

	public static void applySlashDamage(
		ServerLevel level,
		@Nullable ServerPlayer attacker,
		LivingEntity target,
		float damage
	) {
		if (!target.isAlive() || target.isSpectator()) {
			return;
		}
		DamageSource source = attacker != null
			? level.damageSources().playerAttack(attacker)
			: level.damageSources().magic();
		boolean wouldKill = (target.getHealth() - damage) <= 0.0f;
		if (wouldKill && !(target instanceof ServerPlayer)) {
			spawnSeveredCorpse(level, target);
			target.discard();
			return;
		}
		target.hurtServer(level, source, damage);
		if (target.isDeadOrDying() && !(target instanceof ServerPlayer)) {
			spawnSeveredCorpse(level, target);
			target.discard();
		}
	}

	private static void applyDirectPercentCut(
		ServerLevel level,
		@Nullable ServerPlayer attacker,
		LivingEntity target,
		float cutDamage
	) {
		if (!target.isAlive() || target.isSpectator()) {
			return;
		}
		DamageSource source = attacker != null
			? level.damageSources().playerAttack(attacker)
			: level.damageSources().magic();

		float hpBefore = target.getHealth();
		float remaining = hpBefore - cutDamage;
		if (remaining <= 0.0f) {
			boolean hurt = target.hurtServer(level, source, 50000.0f);
			if (!hurt) {
				return;
			}
			if (!(target instanceof ServerPlayer)) {
				spawnSeveredCorpse(level, target);
				target.discard();
			}
			return;
		}

		boolean hurt = target.hurtServer(level, source, cutDamage);
		if (!hurt) {
			return;
		}
		if (!target.isAlive()) {
			if (!(target instanceof ServerPlayer)) {
				spawnSeveredCorpse(level, target);
				target.discard();
			}
			return;
		}

		target.setHealth(Math.min(target.getHealth(), remaining));
	}

	public static void applyWorldCuttingDamage(
		ServerLevel level,
		@Nullable ServerPlayer attacker,
		LivingEntity target,
		float damage
	) {
		if (!target.isAlive() || target.isSpectator()) {
			return;
		}
		DamageSource source = attacker != null
			? level.damageSources().playerAttack(attacker)
			: level.damageSources().magic();

		MugenManager.runBypassingMugen(() -> {
			float hpBefore = target.getHealth();
			float remaining = hpBefore - damage;
			if (remaining <= 0.0f) {
				boolean hurt = target.hurtServer(level, source, 50000.0f);
				if (!hurt) {
					return;
				}
				if (!(target instanceof ServerPlayer)) {
					spawnSeveredCorpse(level, target);
					target.discard();
				}
				return;
			}

			boolean hurt = target.hurtServer(level, source, damage);
			if (!hurt) {
				return;
			}
			if (!target.isAlive()) {
				if (!(target instanceof ServerPlayer)) {
					spawnSeveredCorpse(level, target);
					target.discard();
				}
				return;
			}

			target.setHealth(Math.min(target.getHealth(), remaining));
		});
	}

	private static void spawnSeveredCorpse(ServerLevel level, LivingEntity target) {
		SeveredCorpseEntity corpse = new SeveredCorpseEntity(ModEntityTypes.SEVERED_CORPSE, level);
		corpse.setPos(target.getX(), target.getY(), target.getZ());
		String mobKey = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
		corpse.configure(mobKey, target.yBodyRot, target.getBbWidth(), target.getBbHeight());
		level.addFreshEntity(corpse);
	}
}
