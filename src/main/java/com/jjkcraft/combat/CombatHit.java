package com.jjkcraft.combat;

import com.jjkcraft.mixin.EntityInvulnerabilityAccessor;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Point d'entrée UNIQUE d'un coup Battleground : dégâts sans i-frames vanilla (les enchaînements passent),
 * knockback maîtrisé, hitstun. Les futurs sorts d'Infinity passeront par ici.
 */
public final class CombatHit {
	private CombatHit() {}

	/**
	 * @param horizDir direction horizontale du knockback (normalisée ici, l'axe Y est ignoré)
	 * @return true si le coup a touché (pas annulé)
	 */
	public static boolean hit(
		ServerLevel level,
		ServerPlayer attacker,
		LivingEntity target,
		float damage,
		Vec3 horizDir,
		double horizontalKb,
		double upwardKb,
		int hitstunTicks
	) {
		((EntityInvulnerabilityAccessor) target).jjkcraft$setInvulnerableTime(0);
		DamageSource source = level.damageSources().playerAttack(attacker);
		if (!target.hurtServer(level, source, damage)) {
			return false;
		}

		// Super armure (Cutting Dash de Sukuna) : les degats passent, mais ni recul ni stun.
		if (CuttingDashManager.hasSuperArmor(target)) {
			return true;
		}

		Vec3 flat = new Vec3(horizDir.x, 0.0, horizDir.z);
		if (flat.lengthSqr() > 1.0e-6) {
			flat = flat.normalize();
		}
		target.setDeltaMovement(flat.x * horizontalKb, upwardKb, flat.z * horizontalKb);
		if (target instanceof ServerPlayer victim) {
			victim.connection.send(new ClientboundSetEntityMotionPacket(victim));
		}
		HitstunManager.apply(target, hitstunTicks, level.getGameTime());
		return true;
	}
}
