package com.jjkcraft.client.character;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.cloth.Gown74ClothSimulation;
import com.jjkcraft.client.combat.AbilityState;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.EagleClientState;
import com.jjkcraft.client.combat.GojoIntroState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.render.EagleWingKinematics;
import com.jjkcraft.client.render.GojoAnimationHelper;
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
		if (current != JjkCharacter.GOJO) {
			ClientSpellChannelState.reset();
			SixEyesState.reset();
		}
		if (current != JjkCharacter.SUKUNA) {
			SukunaDragState.reset();
			ClientSukunaAnimState.reset();
		}
		if (current != JjkCharacter.EAGLE) {
			EagleClientState.reset();
		}
		if (previous != current || !current.hasCombatPowers()) {
			DomainClientState.reset();
			AbilityState.reset();
		}
	}

	public static void setEntityCharacter(int entityId, JjkCharacter next) {
		JjkCharacter resolved = next != null ? next : JjkCharacter.EMPTY;
		if (resolved == JjkCharacter.EMPTY) {
			ENTITY_CHARACTERS.remove(entityId);
			Gown74ClothSimulation.forget(entityId);
			EagleWingKinematics.forget(entityId);
			GojoAnimationHelper.forget(entityId);
			EagleClientState.setRemoteFlying(entityId, false);
		} else {
			JjkCharacter prev = ENTITY_CHARACTERS.put(entityId, resolved);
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

	/** Identifiants de toutes les entites (hors joueur local) que le serveur a annoncees comme etant Gojo. */
	public static List<Integer> getOtherGojoEntityIds() {
		List<Integer> ids = new ArrayList<>();
		for (Map.Entry<Integer, JjkCharacter> entry : ENTITY_CHARACTERS.entrySet()) {
			if (entry.getValue() == JjkCharacter.GOJO) {
				ids.add(entry.getKey());
			}
		}
		return ids;
	}

	public static boolean isEagle(int entityId, boolean isLocalPlayer) {
		JjkCharacter known = ENTITY_CHARACTERS.get(entityId);
		if (known != null) {
			return known == JjkCharacter.EAGLE;
		}
		return isLocalPlayer && current == JjkCharacter.EAGLE;
	}

	public static void reset() {
		current = JjkCharacter.EMPTY;
		GojoIntroState.reset();
		ENTITY_CHARACTERS.clear();
		Gown74ClothSimulation.clearAll();
		EagleWingKinematics.clearAll();
		GojoAnimationHelper.clearAll();
		EagleClientState.reset();
		AbilityState.reset();
		DomainClientState.reset();
		SukunaDragState.reset();
		ClientSukunaAnimState.reset();
	}
}
