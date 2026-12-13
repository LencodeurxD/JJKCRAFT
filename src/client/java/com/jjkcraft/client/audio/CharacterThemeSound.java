package com.jjkcraft.client.audio;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Musique de fond d'un joueur (Gojo ou Sukuna) : boucle, suit le joueur, volume 30 %.
 * Tout joueur proche (ami ou ennemi) l'entend, et elle s'affaiblit avec la distance.
 * S'arrete des que le joueur n'est plus ce personnage, meurt ou disparait.
 */
public final class CharacterThemeSound extends AbstractTickableSoundInstance {
	public static final float VOLUME = 0.30f;

	private final int entityId;
	private final JjkCharacter character;

	public CharacterThemeSound(int entityId, JjkCharacter character, SoundEvent event, double startX, double startY, double startZ) {
		super(event, SoundSource.RECORDS, RandomSource.create());
		this.entityId = entityId;
		this.character = character;
		this.looping = true;
		this.delay = 0;
		this.relative = false;
		this.attenuation = SoundInstance.Attenuation.LINEAR;
		this.volume = VOLUME;
		this.pitch = 1.0f;
		this.x = startX;
		this.y = startY;
		this.z = startZ;
	}

	public int getEntityId() {
		return entityId;
	}

	public JjkCharacter getCharacter() {
		return character;
	}

	/** Arrete la musique (stop() est protege : cette methode permet de l'appeler depuis l'exterieur). */
	public void requestStop() {
		this.stop();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		Entity entity = mc.level != null ? mc.level.getEntity(entityId) : null;
		boolean isLocal = mc.player != null && mc.player.getId() == entityId;
		if (entity == null || !entity.isAlive() || ClientCharacterState.getEntityCharacter(entityId, isLocal) != character) {
			this.stop();
			return;
		}
		this.x = entity.getX();
		this.y = entity.getY();
		this.z = entity.getZ();
	}
}
