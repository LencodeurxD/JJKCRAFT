package com.jjkcraft.spell;

/**
 * Repères de montage du Sanctuaire des Malveillances, en secondes depuis l'activation
 * (même horloge que sukuna_domain.ogg, 39,93 s).
 *
 * Mesurés sur le fichier audio (pics d'attaque et coups graves). La piste est un bourdon
 * assez constant : pour changer le rythme du domaine, il suffit d'éditer ce tableau.
 * Chaque ligne = { temps en secondes, force entre 0 et 1 }.
 */
public final class DomainCues {
	public static final float[][] CUES = {
		{ 3.67f, 1.00f },
		{ 9.91f, 0.80f },
		{ 12.07f, 0.90f },
		{ 14.05f, 0.70f },
		{ 18.19f, 0.80f },
		{ 20.21f, 1.00f },
		{ 22.34f, 0.70f },
		{ 24.94f, 0.90f },
		{ 26.15f, 0.90f },
		{ 28.54f, 0.60f },
		{ 30.60f, 0.60f },
		{ 32.68f, 0.80f },
		{ 35.79f, 0.80f },
		{ 36.54f, 1.00f }
	};

	/** Durée pendant laquelle une rafale de coupures suit un repère. */
	public static final float BURST_SECONDS = 1.2f;

	private DomainCues() {}

	/** Intensité (0..1) d'une rafale de coupures à cet instant : forte juste après un repère, puis décroissante. */
	public static float burstAt(double sec) {
		float best = 0.0f;
		for (float[] cue : CUES) {
			double dt = sec - cue[0];
			if (dt >= 0.0 && dt < BURST_SECONDS) {
				float k = 1.0f - (float) (dt / BURST_SECONDS);
				float v = cue[1] * k * k;
				if (v > best) {
					best = v;
				}
			}
		}
		return best;
	}
}
