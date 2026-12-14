package com.jjkcraft.combat;

import com.jjkcraft.network.HitstunPayload;
import com.jjkcraft.spell.GiantBlueOrbManager;
import com.jjkcraft.spell.HollowPurpleManager;
import com.jjkcraft.spell.LimitlessHoldManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Système unifié de hitstun et de paralysie temporaire contrôlée par ticks serveur
 * (sans jamais bloquer le thread serveur ni provoquer de lag réseau).
 */
public final class HitstunManager {
	private static final Map<UUID, Long> STUNNED_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> PARALYZED_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Vec3> PARALYZED_POS = new ConcurrentHashMap<>();
	private static final Map<UUID, float[]> PARALYZED_LOOK = new ConcurrentHashMap<>();
	private static final Map<UUID, Boolean> MOB_ORIGINAL_NO_AI = new ConcurrentHashMap<>();

	private HitstunManager() {}

	public static void apply(LivingEntity target, int ticks, long nowTick) {
		if (ticks <= 0 || target == null || target.isRemoved()) {
			return;
		}
		if (CuttingDashManager.hasSuperArmor(target)) {
			return;
		}
		STUNNED_UNTIL.merge(target.getUUID(), nowTick + ticks, Math::max);
		if (target instanceof ServerPlayer player) {
			LimitlessHoldManager.stopForPlayer(player);
			GiantBlueOrbManager.stopForPlayer(player);
			HollowPurpleManager.stopForPlayer(player);
			ServerPlayNetworking.send(player, new HitstunPayload(ticks));
		}
	}

	/**
	 * Immobilisation complète temporaire (hitstop, recul ou étourdissement) :
	 * bloque déplacement, saut, attaque et sorts pendant {@code ticks} ticks exacts.
	 */
	public static void applyParalysis(LivingEntity target, int ticks, long nowTick) {
		if (ticks <= 0 || target == null || target.isRemoved() || !target.isAlive()) {
			return;
		}
		UUID id = target.getUUID();
		long until = nowTick + ticks;
		STUNNED_UNTIL.merge(id, until, Math::max);
		PARALYZED_UNTIL.merge(id, until, Math::max);
		PARALYZED_POS.put(id, target.position());
		PARALYZED_LOOK.put(id, new float[] { target.getYRot(), target.getXRot() });

		target.setDeltaMovement(Vec3.ZERO);
		target.resetFallDistance();

		if (target instanceof Mob mob) {
			MOB_ORIGINAL_NO_AI.putIfAbsent(id, mob.isNoAi());
			mob.setNoAi(true);
		} else if (target instanceof ServerPlayer player) {
			LimitlessHoldManager.stopForPlayer(player);
			GiantBlueOrbManager.stopForPlayer(player);
			HollowPurpleManager.stopForPlayer(player);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
			ServerPlayNetworking.send(player, new HitstunPayload(ticks));
		}
	}

	public static void updateParalysisPosition(LivingEntity target, Vec3 newPos) {
		if (target != null) {
			PARALYZED_POS.put(target.getUUID(), newPos);
		}
	}

	public static boolean isStunned(UUID id, long nowTick) {
		Long until = STUNNED_UNTIL.get(id);
		if (until != null) {
			if (nowTick >= until) {
				STUNNED_UNTIL.remove(id);
			} else {
				return true;
			}
		}
		Long para = PARALYZED_UNTIL.get(id);
		return para != null && nowTick < para;
	}

	public static boolean isParalyzed(UUID id, long nowTick) {
		Long until = PARALYZED_UNTIL.get(id);
		return until != null && nowTick < until;
	}

	public static void tick(MinecraftServer server) {
		if (PARALYZED_UNTIL.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Long>> it = PARALYZED_UNTIL.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Long> entry = it.next();
			UUID id = entry.getKey();
			long until = entry.getValue();
			Entity entity = findEntity(server, id);

			if (entity == null || entity.isRemoved() || !entity.isAlive()) {
				restoreAndForgetParalysis(null, id);
				it.remove();
				continue;
			}

			long nowTick = entity.level().getGameTime();
			if (nowTick >= until) {
				restoreAndForgetParalysis(entity, id);
				it.remove();
				continue;
			}

			Vec3 locked = PARALYZED_POS.get(id);
			float[] look = PARALYZED_LOOK.get(id);
			entity.resetFallDistance();
			entity.setDeltaMovement(Vec3.ZERO);
			if (entity instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
				if (locked != null && sp.position().distanceToSqr(locked) > 0.0064) {
					sp.teleportTo(locked.x, locked.y, locked.z);
				}
			} else {
				if (locked != null) {
					entity.setPos(locked.x, locked.y, locked.z);
				}
				if (look != null) {
					entity.setYRot(look[0]);
					entity.setXRot(look[1]);
				}
			}
		}
	}

	private static void restoreAndForgetParalysis(Entity entity, UUID id) {
		Boolean origNoAi = MOB_ORIGINAL_NO_AI.remove(id);
		if (origNoAi != null && entity instanceof Mob mob && !mob.isRemoved()) {
			mob.setNoAi(origNoAi);
		}
		PARALYZED_POS.remove(id);
		PARALYZED_LOOK.remove(id);
	}

	private static Entity findEntity(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			Entity e = level.getEntity(id);
			if (e != null) {
				return e;
			}
		}
		return null;
	}

	/** Nettoie les entrées périmées (mobs notamment). */
	public static void prune(long nowTick) {
		STUNNED_UNTIL.values().removeIf(until -> nowTick >= until);
	}

	public static void clear(UUID id) {
		STUNNED_UNTIL.remove(id);
		PARALYZED_UNTIL.remove(id);
		PARALYZED_POS.remove(id);
		PARALYZED_LOOK.remove(id);
		MOB_ORIGINAL_NO_AI.remove(id);
	}

	public static void clear(MinecraftServer server, UUID id) {
		Entity entity = findEntity(server, id);
		restoreAndForgetParalysis(entity, id);
		PARALYZED_UNTIL.remove(id);
		STUNNED_UNTIL.remove(id);
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : java.util.List.copyOf(PARALYZED_UNTIL.keySet())) {
			clear(server, id);
		}
		clearAll();
	}

	public static void clearAll() {
		STUNNED_UNTIL.clear();
		PARALYZED_UNTIL.clear();
		PARALYZED_POS.clear();
		PARALYZED_LOOK.clear();
		MOB_ORIGINAL_NO_AI.clear();
	}
}
