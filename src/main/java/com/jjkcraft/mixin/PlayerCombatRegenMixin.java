package com.jjkcraft.mixin;

import com.jjkcraft.combat.CombatVitalityManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Empêche la guérison de difficulté Paisible pour les combattants à regen personnalisée. */
@Mixin(Player.class)
public abstract class PlayerCombatRegenMixin {
	@Inject(method = "tickRegeneration", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$disablePeacefulRegen(CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player && CombatVitalityManager.usesCustomVitality(player)) {
			ci.cancel();
		}
	}
}
