package com.jjkcraft.client.combat;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Overlay 2D desactive : le Warp de Gojo est desormais rendu physiquement en 3D
 * dans DomainExpansionEntityRenderer (sans aucun effet 2D ni flash blanc sur l'ecran).
 */
public final class DomainWarpOverlayHud {
    private DomainWarpOverlayHud() {}

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        // Intentionnellement vide : rendu 100% 3D physique dans le monde.
    }
}
