package com.jjkcraft.mixin;

import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.entity.DomainExpansionEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cache toutes les entites exterieures au domaine (mobs, animaux, bateaux, items au sol)
 * ainsi que les ItemEntity parasites pendant Muryokusho.
 */
@Mixin(Entity.class)
public abstract class EntityVoidDomainMixin {
	@Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
	private void jjkcraft$hideEntitiesOutsideVoidDomain(double distSqr, CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		if (!self.level().isClientSide() || self instanceof DomainExpansionEntity) {
			return;
		}
		if (!DomainClientState.isViewerInsideVoidDomain()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (self == mc.player) {
			return;
		}
		if (self instanceof ItemEntity) {
			cir.setReturnValue(false);
			return;
		}
		if (!DomainClientState.isInsideVoidDomainBounds(self.getX(), self.getY(), self.getZ())) {
			cir.setReturnValue(false);
		}
	}
}
