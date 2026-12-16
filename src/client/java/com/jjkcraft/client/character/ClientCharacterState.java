package com.jjkcraft.client.character;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.cloth.Gown74ClothSimulation;
import com.jjkcraft.client.combat.AbilityState;
import com.jjkcraft.client.combat.BlackKnifeIntroState;
import com.jjkcraft.client.combat.ClientBlackKnifeState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.combat.GojoIntroState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.combat.SukunaIntroState;
import com.jjkcraft.client.render.BlackKnifeAnimationHelper;
import com.jjkcraft.client.render.BlackKnifeRenderLayer;
import com.jjkcraft.client.render.EagleWingKinematics;
import com.jjkcraft.client.render.GojoAnimationHelper;
import com.jjkcraft.client.render.SukunaAnimationHelper;
import com.jjkcraft.client.sixeyes.SixEyesState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientCharacterState {
	private static JjkCharacter current = JjkCharacter.EMPTY;
	private static final Map<Integer, JjkCharacter> ENTITY_CHARACTERS = new ConcurrentHashMap<>();

	private ClientCharacterState() {}

	public static JjkCharacter get() { return current; }
	public static boolean hasSixEyes() { return current.hasSixEyes(); }
	public static boolean hasCombatPowers() { return current.hasCombatPowers(); }

	public static void setCharacter(JjkCharacter next) {
		JjkCharacter previous = current;
		current = next != null ? next : JjkCharacter.EMPTY;
		GojoIntroState.onCharacterSet(previous, current);
		SukunaIntroState.onCharacterSet(previous, current);
		BlackKnifeIntroState.onCharacterSet(previous, current);
		if (current != JjkCharacter.GOJO) {
			ClientSpellChannelState.reset();
			SixEyesState.reset();
		}
		if (current != JjkCharacter.SUKUNA) {
			SukunaDragState.reset();
			ClientSukunaAnimState.reset();
		}
		if (current != JjkCharacter.BLACK_KNIFE) {
			ClientBlackKnifeState.reset();
		}
		if (current != JjkCharacter.EAGLE) {
			EagleClientState.reset();
		}
		if (previous != current || !current.hasCombatPowers()) {
			DomainClientState.reset();
			AbilityState.reset();
		}
	}

	/**
	 * @param intro vrai si le serveur annonce un VRAI changement de personnage (et non une simple synchronisation) :
	 *              l'animation d'entree est alors jouee, y compris pour les autres joueurs en multijoueur.
	 */
	public static void setEntityCharacter(int entityId, JjkCharacter next, boolean intro) {
		JjkCharacter resolved = next != null ? next : JjkCharacter.EMPTY;
		if (resolved == JjkCharacter.EMPTY) {
			ENTITY_CHARACTERS.remove(entityId);
			GojoIntroState.forgetRemote(entityId);
			BlackKnifeIntroState.forgetRemote(entityId);
			Gown74ClothSimulation.forget(entityId);
			EagleWingKinematics.forget(entityId);
			GojoAnimationHelper.forget(entityId);
			SukunaIntroState.forget(entityId);
			SukunaAnimationHelper.forget(entityId);
			BlackKnifeAnimationHelper.forget(entityId);
			BlackKnifeRenderLayer.forget(entityId);
			EagleClientState.setRemoteFlying(entityId, false);
		} else {
			JjkCharacter prev = ENTITY_CHARACTERS.put(entityId, resolved);
			SukunaIntroState.onEntityCharacterSet(entityId, prev, resolved, intro);
			GojoIntroState.onEntityCharacterSet(entityId, prev, resolved, intro);
			BlackKnifeIntroState.onEntityCharacterSet(entityId, prev, resolved, intro);
			if (prev == JjkCharacter.CHARACTER_74 && resolved != JjkCharacter.CHARACTER_74) {
				Gown74ClothSimulation.forget(entityId);
			}
			if (prev == JjkCharacter.EAGLE && resolved != JjkCharacter.EAGLE) {
				EagleWingKinematics.forget(entityId);
				EagleClientState.setRemoteFlying(entityId, false);
			}
			if (prev == JjkCharacter.GOJO && resolved != JjkCharacter.GOJO) {
				GojoAnimationHelper.forget(entityId);
			}
			if (prev == JjkCharacter.SUKUNA && resolved != JjkCharacter.SUKUNA) {
				SukunaAnimationHelper.forget(entityId);
			}
			if (prev == JjkCharacter.BLACK_KNIFE && resolved != JjkCharacter.BLACK_KNIFE) {
				BlackKnifeAnimationHelper.forget(entityId);
				BlackKnifeRenderLayer.forget(entityId);
			}
		}
	}

	public static boolean isCharacter74(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.CHARACTER_74;
		}
		return isLocalPlayer && current == JjkCharacter.CHARACTER_74;
	}

	public static boolean isGojo(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.GOJO;
		}
		return isLocalPlayer && current == JjkCharacter.GOJO;
	}

	public static boolean isSukuna(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.SUKUNA;
		}
		return isLocalPlayer && current == JjkCharacter.SUKUNA;
	}

	/** Identifiants de toutes les entites (hors joueur local) que le serveur a annoncees comme incarnant ce personnage. */
	public static List<Integer> getOtherEntityIds(JjkCharacter character) {
		List<Integer> ids = new ArrayList<>();
		for (Map.Entry<Integer, JjkCharacter> entry : ENTITY_CHARACTERS.entrySet()) {
			if (entry.getValue() == character) {
				ids.add(entry.getKey());
			}
		}
		return ids;
	}

	/** Ancien nom, conserve pour compatibilite avec l'ancien GojoThemeClient (remplace par CharacterThemeClient). */
	@Deprecated
	public static List<Integer> getOtherGojoEntityIds() {
		return getOtherEntityIds(JjkCharacter.GOJO);
	}

	/** Personnage d'une entite (le joueur local utilise son propre etat tant que le serveur n'a rien annonce). */
	public static JjkCharacter getEntityCharacter(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known;
		}
		return isLocalPlayer ? current : JjkCharacter.EMPTY;
	}

	public static boolean isEagle(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.EAGLE;
		}
		return isLocalPlayer && current == JjkCharacter.EAGLE;
	}

	public static boolean isBlackKnife(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.BLACK_KNIFE;
		}
		return isLocalPlayer && current == JjkCharacter.BLACK_KNIFE;
	}

	public static void reset() {
		current = JjkCharacter.EMPTY;
		GojoIntroState.reset();
		SukunaIntroState.reset();
		BlackKnifeIntroState.reset();
		ENTITY_CHARACTERS.clear();
		Gown74ClothSimulation.clearAll();
		EagleWingKinematics.clearAll();
		GojoAnimationHelper.clearAll();
		SukunaAnimationHelper.clearAll();
		BlackKnifeAnimationHelper.clearAll();
		BlackKnifeRenderLayer.clearAll();
		EagleClientState.reset();
		AbilityState.reset();
		DomainClientState.reset();
		SukunaDragState.reset();
		ClientSukunaAnimState.reset();
		ClientBlackKnifeState.reset();
	}
}
