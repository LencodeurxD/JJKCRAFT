package com.jjkcraft.client.character;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.ClientSukunaAnimState;
import com.jjkcraft.client.combat.CombatModeState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.MugenClientState;
import com.jjkcraft.client.combat.SukunaDragState;
import com.jjkcraft.client.sixeyes.SixEyesState;

public final class ClientCharacterState {
	private static JjkCharacter current = JjkCharacter.EMPTY;

	private ClientCharacterState() {}

	public static JjkCharacter get() { return current; }
	public static boolean hasSixEyes() { return current.hasSixEyes(); }
	public static boolean hasCombatPowers() { return current.hasCombatPowers(); }

	public static void setCharacter(JjkCharacter next) {
		JjkCharacter previous = current;
		current = next != null ? next : JjkCharacter.EMPTY;
		if (current != JjkCharacter.GOJO) {
			ClientSpellChannelState.reset();
			MugenClientState.reset();
			SixEyesState.reset();
		}
		if (current != JjkCharacter.SUKUNA) {
			SukunaDragState.reset();
			ClientSukunaAnimState.reset();
		}
		if (previous != current || !current.hasCombatPowers()) {
			DomainClientState.reset();
		}
		if (!current.hasCombatPowers()) {
			CombatModeState.reset();
		}
	}

	public static void reset() {
		current = JjkCharacter.EMPTY;
		DomainClientState.reset();
		SukunaDragState.reset();
		ClientSukunaAnimState.reset();
	}
}
