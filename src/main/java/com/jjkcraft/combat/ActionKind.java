package com.jjkcraft.combat;

/**
 * Catégorie d'une action de combat. Sert aux règles d'annulation (cancel) entre actions.
 * GUARD sera ajouté avec le système de garde (Infini).
 */
public enum ActionKind {
	M1,
	SPELL,
	MOBILITY,
	ULTIMATE
}
