package com.jjkcraft.parameter;

/** Point central des valeurs d'equilibrage du pouvoir Black Knife (Roaring Knight). */
public final class BlackKnifeParameters {
	private BlackKnifeParameters() {}

	/** Soin de 1 point de vie tous les N ticks (20 ticks = 1 seconde). */
	public static final int HEALTH_REGEN_INTERVAL_TICKS = 100;

	// Look du joueur : epaisseur du contour blanc exterieur, en pixels de skin (1 px = 1/16 de bloc).
	public static final float OUTLINE_THICKNESS_PX = 1.4f;
}
