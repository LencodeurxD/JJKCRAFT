package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.DomainClientState;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pendant Muryokusho, coupe toutes les particules d'ambiance des blocs du monde exterieur
 * (feuilles qui tombent, flammes de torches, gouttes, etc.) : on ne doit voir que l'espace infini.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelVoidDomainMixin {
	@Inject(method = "animateTick(III)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jjkcraft$noAmbientParticlesInVoidDomain(int x, int y, int z, CallbackInfo ci) {
		if (DomainClientState.isViewerInsideVoidDomain()) {
			ci.cancel();
		}
	}
}
