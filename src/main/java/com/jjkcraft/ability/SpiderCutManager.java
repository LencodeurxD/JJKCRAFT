package com.jjkcraft.ability;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.combat.CuttingDashManager;
import com.jjkcraft.combat.HitstunManager;
import com.jjkcraft.combat.SukunaSlashProjectileManager;
import com.jjkcraft.effect.SpiderCutStunEffect;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.entity.SpiderCutFxEntity;
import com.jjkcraft.network.ActionRejectPayload;
import com.jjkcraft.network.SukunaM1SyncPayload;
import com.jjkcraft.parameter.SukunaParameters;
import com.jjkcraft.sound.ModSounds;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestionnaire serveur du Pouvoir 3 de Sukuna : Spider Cut (touche [3]).
 */
public final class SpiderCutManager {
	private static final List<ActiveCast> ACTIVE_CASTS = new ArrayList<>();
	private static final Map<UUID, Long> COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static boolean registered = false;

	private record ActiveCast(ServerLevel level, UUID casterId, SpiderCutAbility ability, @Nullable SpiderCutFxEntity fx) {}

	private SpiderCutManager() {}

	public static void register() {
		if (registered) return;
		registered = true;

		if (SpiderCutStunEffect.HOLDER == null) {
			SpiderCutStunEffect.HOLDER = Registry.registerForHolder(
				BuiltInRegistries.MOB_EFFECT,
				Identifier.fromNamespaceAndPath("jjkcraft", "spider_cut_stun"),
				new SpiderCutStunEffect()
			);
		}

		ServerTickEvents.END_LEVEL_TICK.register(SpiderCutManager::tickLevel);
	}

	/** Vrai pendant la frappe du pied (ticks 0..10) : évite de superposer M1 / [1] / [2]. */
	public static boolean isBusy(ServerPlayer player) {
		UUID id = player.getUUID();
		for (ActiveCast cast : ACTIVE_CASTS) {
			if (cast.casterId().equals(id) && cast.ability().getTick() < SukunaParameters.SPIDER_CUT_BUSY_TICKS) {
				return true;
			}
		}
		return false;
	}

	/** Reçoit la touche [3] côté serveur. */
	public static void handle(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()
			|| PlayerCharacterManager.getCharacter(player) != JjkCharacter.SUKUNA
			|| DomainExpansionManager.isCapturedVictim(player.getUUID())) {
			return;
		}
		ServerLevel level = player.level();
		long now = level.getGameTime();
		if (HitstunManager.isStunned(player.getUUID(), now)
			|| SukunaSlashProjectileManager.isBusy(player)
			|| CuttingDashManager.isBusy(player)
			|| isBusy(player)) {
			ServerPlayNetworking.send(player, new ActionRejectPayload(CombatSpell.SUKUNA_SPIDER_CUT.slotIndex()));
			return;
		}
		long cdUntil = COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
		if (now < cdUntil) {
			return;
		}

		COOLDOWN_UNTIL.put(player.getUUID(), now + SukunaParameters.SPIDER_CUT_COOLDOWN);

		// Ancrage léger pendant la préparation du coup de pied
		Vec3 vel = player.getDeltaMovement();
		player.setDeltaMovement(vel.x * 0.25, Math.min(vel.y, 0.0), vel.z * 0.25);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));

		SpiderCutFxEntity fx = new SpiderCutFxEntity(ModEntityTypes.SPIDER_CUT_FX, level);
		fx.configure(player, player.position());
		level.addFreshEntity(fx);

		ACTIVE_CASTS.add(new ActiveCast(level, player.getUUID(), new SpiderCutAbility(player.position()), fx));

		// Synchronisation de l'animation de frappe du pied pour les autres joueurs
		SukunaM1SyncPayload sync = new SukunaM1SyncPayload(
			player.getId(), SpiderCutAbility.ANIM_SPIDER_CUT, SpiderCutAbility.TOTAL_TICKS);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(watcher, sync);
		}

		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			ModSounds.SUKUNA_SWING_1, SoundSource.PLAYERS, 0.65f, 0.85f);
	}

	/** Déclenchement direct (API utilitaire). */
	public static void trigger(ServerLevel level, LivingEntity sukuna) {
		SpiderCutFxEntity fx = new SpiderCutFxEntity(ModEntityTypes.SPIDER_CUT_FX, level);
		if (sukuna instanceof ServerPlayer sp) {
			fx.configure(sp, sukuna.position());
		} else {
			fx.setPos(sukuna.getX(), sukuna.getY(), sukuna.getZ());
		}
		level.addFreshEntity(fx);
		ACTIVE_CASTS.add(new ActiveCast(level, sukuna.getUUID(), new SpiderCutAbility(sukuna.position()), fx));
	}

	private static void tickLevel(ServerLevel level) {
		if (ACTIVE_CASTS.isEmpty()) return;

		long now = level.getGameTime();
		Iterator<ActiveCast> it = ACTIVE_CASTS.iterator();
		while (it.hasNext()) {
			ActiveCast cast = it.next();
			if (cast.level() != level) continue;

			Entity entity = level.getEntity(cast.casterId());
			if (!(entity instanceof LivingEntity sukuna) || !sukuna.isAlive()) {
				it.remove();
				continue;
			}

			// Interruption uniquement si Sukuna est étourdi/capturé avant l'impact du pied
			if (cast.ability().getTick() < SpiderCutAbility.TICK_STOMP_IMPACT
				&& (HitstunManager.isStunned(cast.casterId(), now) || DomainExpansionManager.isCapturedVictim(cast.casterId()))) {
				if (cast.fx() != null && !cast.fx().isRemoved()) {
					cast.fx().discard();
				}
				it.remove();
				continue;
			}

			// Tant que le pied n'a pas encore frappé, la toile suit la position finale d'impact
			if (cast.ability().getTick() < SpiderCutAbility.TICK_STOMP_IMPACT) {
				Vec3 pos = sukuna.position();
				cast.ability().setOrigin(pos);
				if (cast.fx() != null && !cast.fx().isRemoved()) {
					cast.fx().setPos(pos.x, pos.y, pos.z);
				}
			}

			cast.ability().onServerTick(level, sukuna);
			if (cast.ability().isFinished()) {
				it.remove();
			}
		}
	}

	public static void clear(UUID playerId) {
		COOLDOWN_UNTIL.remove(playerId);
		Iterator<ActiveCast> it = ACTIVE_CASTS.iterator();
		while (it.hasNext()) {
			ActiveCast cast = it.next();
			if (cast.casterId().equals(playerId)) {
				if (cast.fx() != null && !cast.fx().isRemoved() && cast.ability().getTick() < SpiderCutAbility.TICK_STOMP_IMPACT) {
					cast.fx().discard();
				}
				it.remove();
			}
		}
	}

	public static void clearAll() {
		ACTIVE_CASTS.clear();
		COOLDOWN_UNTIL.clear();
	}
}
