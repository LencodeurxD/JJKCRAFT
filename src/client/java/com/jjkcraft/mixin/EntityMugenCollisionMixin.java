package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.MugenClientState;
import com.jjkcraft.spell.MugenManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mugen : le joueur local peut marcher SUR les créatures.
 * Le mouvement du joueur est calculé par son client ; il suffit donc que, pour lui seul et seulement quand son
 * Mugen est actif, les créatures comptent comme des surfaces solides (comme un bateau). Le reste est vanilla :
 * il se tient dessus, saute depuis, etc. Les autres joueurs et le serveur ne sont pas touchés.
 */
@Mixin(Entity.class)
public abstract class EntityMugenCollisionMixin {
	@Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$mugenWalkOnEntities(Entity other, CallbackInfoReturnable<Boolean> cir) {
		if (!MugenClientState.isActive()) {
			return;
		}
		Entity self = (Entity) (Object) this;
		if (Minecraft.getInstance().player != self) {
			return;
		}
		if (MugenManager.canWalkOn(self, other)) {
			cir.setReturnValue(true);
		}
	}
}
