package com.jjkcraft.entity;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Orbes lancées par le sort Infinite Projectile (rouge et bleue). */
public interface SpellOrb {
	@Nullable
	UUID getOwnerUuid();

	boolean isSpellMode();
}
