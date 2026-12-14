package com.jjkcraft.mixin;

import com.jjkcraft.combat.CombatVitalityManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Désactive le tick nourriture serveur pour Gojo et Sukuna. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerCombatFoodMixin {
	@Redirect(
		method = "doTick",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/food/FoodData;tick(Lnet/minecraft/server/level/ServerPlayer;)V"
		)
	)
	private void jjkcraft$disableCombatFoodTick(FoodData foodData, ServerPlayer player) {
		if (!CombatVitalityManager.usesCustomVitality(player)) {
			foodData.tick(player);
		}
	}
}
