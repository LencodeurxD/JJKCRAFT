package com.jjkcraft.mixin;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Réduit de façon permanente les dégâts de chute par 3 lorsque le joueur possède le pouvoir Eagle.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFallDamageMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float jjkcraft$reduceEagleFallDamage(float amount, ServerLevel level, DamageSource source) {
		if ((Object) this instanceof ServerPlayer player
				&& PlayerCharacterManager.getCharacter(player) == JjkCharacter.EAGLE
				&& source.is(DamageTypeTags.IS_FALL)
				&& amount > 0.0f) {
			return amount / 3.0f;
		}
		return amount;
	}
}
