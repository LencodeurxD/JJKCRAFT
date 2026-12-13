package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Caméra "Battleground" : 3e personne dos au joueur (légèrement décalée sur le côté et surélevée, voir
 * CameraShoulderMixin), imposée tant qu'un perso en mode Battleground (Gojo et Sukuna) est en jeu. Le regard passe par les yeux du joueur : la visée des sorts (qui part des yeux) est donc
 * exactement alignée avec le réticule du centre de l'écran, sans calcul supplémentaire.
 *
 * La vue d'origine du joueur est rétablie dès qu'on quitte le mode.
 */
public final class BattleCameraController {
	/**
	 * Décalage de la caméra sur le côté, en blocs.
	 * Négatif (-0.75) : le joueur apparaît à DROITE de l'écran. Positif (0.75) : il apparaît à GAUCHE.
	 * 0 : la caméra revient pile derrière le joueur.
	 */
	public static final float SHOULDER_OFFSET = -0.75f;
	/** Hauteur de la caméra au-dessus de sa position normale, en blocs (0 = pas de changement). */
	public static final float CAMERA_HEIGHT_OFFSET = 0.45f;
	/**
	 * Distance (en blocs) à laquelle le centre de l'écran (réticule) retombe exactement sur la ligne de visée du
	 * joueur. Plus la cible est proche ou loin de cette distance, plus le sort peut dévier légèrement du réticule.
	 */
	public static final float AIM_CONVERGENCE_DISTANCE = 20.0f;
	/** Angle (en degrés) dont la caméra est tournée de côté vers la ligne de visée pour compenser le décalage. */
	public static final float CONVERGENCE_YAW_DEGREES =
		(float) Math.toDegrees(Math.atan2(SHOULDER_OFFSET, AIM_CONVERGENCE_DISTANCE));
	/** Angle (en degrés) dont la caméra est inclinée vers le bas pour compenser sa hauteur. */
	public static final float CONVERGENCE_PITCH_DEGREES =
		(float) Math.toDegrees(Math.atan2(CAMERA_HEIGHT_OFFSET, AIM_CONVERGENCE_DISTANCE));

	private static CameraType previous = null;

	private BattleCameraController() {}

	public static boolean isActive(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			return false;
		}
		LocalPlayer player = mc.player;
		JjkCharacter active = ClientCharacterState.get();
		return (active == JjkCharacter.GOJO || active == JjkCharacter.SUKUNA)
			&& player.isAlive()
			&& !player.isSpectator()
			&& !DomainWorldTour.isActive()
			&& mc.getCameraEntity() == player;
	}

	/** Fin de tick client : après les touches (F5 compris), avant l'affichage de l'image suivante. */
	public static void tick(Minecraft mc) {
		if (!isActive(mc)) {
			restore(mc);
			return;
		}
		if (previous == null) {
			previous = mc.options.getCameraType();
		}
		if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}

		// Le corps fait toujours face à la caméra (comme un perso de Battleground), sauf nage / vol / sommeil
		LocalPlayer player = mc.player;
		if (!player.isSwimming() && !player.isFallFlying() && !player.isSleeping()) {
			player.setYBodyRot(player.getYRot());
		}
	}

	public static void restore(Minecraft mc) {
		if (previous != null && mc != null && mc.options != null) {
			mc.options.setCameraType(previous);
		}
		previous = null;
	}

	public static void reset(Minecraft mc) {
		restore(mc);
	}
}
