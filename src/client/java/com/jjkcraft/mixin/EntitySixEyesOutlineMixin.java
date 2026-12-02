package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.sixeyes.SixEyesState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Six Yeux : les créatures cachées derrière un mur gardent leur contour visible.
 * On utilise l'effet « lueur » du jeu (celui de la potion de luminescence), qui se voit à travers les blocs.
 * Uniquement côté client, pour le joueur local : le serveur et les autres joueurs ne voient rien de différent.
 */
@Mixin(Entity.class)
public abstract class EntitySixEyesOutlineMixin {
	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$sixEyesOutlineThroughWalls(CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (!self.level().isClientSide()) {
			return;
		}
		if (DomainClientState.isViewerInsideVoidDomain()
				&& !DomainClientState.isInsideVoidDomainBounds(self.getX(), self.getY(), self.getZ())) {
			cir.setReturnValue(false);
			return;
		}
		if (SixEyesState.isOutlined(self)) {
			cir.setReturnValue(true);
		}
	}
}
