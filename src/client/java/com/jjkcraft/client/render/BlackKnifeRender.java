package com.jjkcraft.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.resources.Identifier;

/** Informations transportees dans l'etat de rendu d'un joueur Black Knife (Roaring Knight). */
public final class BlackKnifeRender {
	/** Vrai si ce joueur incarne Black Knife (et est visible). */
	public static final RenderStateDataKey<Boolean> ACTIVE_KEY =
		RenderStateDataKey.create(() -> "jjkcraft:black_knife_active");
	/** Texture du skin du joueur, reutilisee par la couche sombre. */
	public static final RenderStateDataKey<Identifier> SKIN_KEY =
		RenderStateDataKey.create(() -> "jjkcraft:black_knife_skin");

	private BlackKnifeRender() {}
}
