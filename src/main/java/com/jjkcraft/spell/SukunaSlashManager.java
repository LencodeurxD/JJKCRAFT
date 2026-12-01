package com.jjkcraft.spell;

import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SeveredCorpseEntity;
import com.jjkcraft.entity.SukunaSlashEntity;
import com.jjkcraft.network.SukunaAnimPayload;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Premier pouvoir de Sukuna — Lacération (Dismantle).
 * - Clic droit (toujours) : 2 coupures en X animées devant le joueur (5 dégâts), sans projection.
 * - Clic gauche maintenu (curseur libre) + mouvement rapide de la souris : coupure projetée à 200 blocs/s (200 blocs max),
 *   coupant jusqu'à 5 blocs avant entaille d'arrêt ou entaille > 100 blocs.
 * - Synchronise les animations 1ère/3ème personne via SukunaAnimPayload.
 */
public final class SukunaSlashManager {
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

	private static void spawnSeveredCorpse(ServerLevel level, LivingEntity target) {
		SeveredCorpseEntity corpse = new SeveredCorpseEntity(ModEntityTypes.SEVERED_CORPSE, level);
		corpse.setPos(target.getX(), target.getY(), target.getZ());
		String mobKey = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
		corpse.configure(mobKey, target.yBodyRot, target.getBbWidth(), target.getBbHeight());
		level.addFreshEntity(corpse);
	}
}
