package com.jjkcraft.combat;

import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Empeche certaines creatures d'attaquer :
 * - un monstre etourdi (hitstun) ne peut plus frapper au corps a corps ;
 * - dans l'espace d'un Domain Expansion actif (apres la transition), seul le lanceur peut attaquer.
 */
public final class AttackBlocker {
	private AttackBlocker() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
			// 1. Monstre etourdi : son coup direct est annule
			Entity direct = source.getDirectEntity();
			if (direct instanceof Mob attacker
					&& HitstunManager.isStunned(attacker.getUUID(), attacker.level().getGameTime())) {
				return false;
			}

			// 2. Domaine actif : aucune creature (sauf le lanceur) ne peut attaquer a l'interieur
			Entity cause = source.getEntity();
			if (cause instanceof LivingEntity && DomainExpansionManager.isAttackBlockedByDomain(cause)) {
				return false;
			}
			return true;
		});
	}
}
