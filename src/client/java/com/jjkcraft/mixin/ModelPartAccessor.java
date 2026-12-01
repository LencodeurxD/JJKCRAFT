package com.jjkcraft.mixin;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Donne accès aux sous-parties directes d'un ModelPart (tête, corps, bras, jambes...).
 * Sert au rendu des membres sectionnés par Sukuna avec le VRAI modèle du mob.
 */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
	@Accessor("children")
	Map<String, ModelPart> jjkcraft$getChildren();
}
