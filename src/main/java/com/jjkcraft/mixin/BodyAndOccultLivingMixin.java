package com.jjkcraft.mixin;

import com.jjkcraft.skilltree.BodyCombatMechanics;
import com.jjkcraft.skilltree.OccultEnergyMechanics;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Applique automatiquement :
 * - Black Flash (×3 dégâts + particules/son + +15 CE) lorsque l'attaquant est un joueur
 * - Résistance (+10%/30%/50%), Parade Sorcerer Combat, Adrénaline & Contrôle CE lorsque la cible est un joueur
 */
@Mixin(LivingEntity.class)
public abstract class BodyAndOccultLivingMixin {
	@ModifyArgs(
		method = "hurtServer",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)V"
		),
		require = 0
	)
	private void jjkcraft$scaleBodyAndOccultDamage(Args args) {
		LivingEntity self = (LivingEntity) (Object) this;
		DamageSource source = args.get(1);
		float scaled = args.get(2);

		if (source != null && source.getEntity() instanceof ServerPlayer attacker) {
			scaled = OccultEnergyMechanics.onMeleeAttackDamage(attacker, self, scaled);
		}
		if (self instanceof ServerPlayer victim && source != null) {
			scaled *= BodyCombatMechanics.computeIncomingDamageMultiplier(victim, source);
		}
		args.set(2, scaled);
	}
}
