package com.jjkcraft.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.character.PlayerCharacterManager;
import com.jjkcraft.spell.DomainExpansionManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Garde de Gojo : tant que le joueur maintient le clic droit, il peut bouger et les attaques qui viennent
 * de devant lui sont reduites de moitie.
 *
 * Le client envoie un message a chaque debut/fin de garde, puis un rappel toutes les quelques ticks.
 * Sans rappel pendant {@link #GUARD_TIMEOUT_TICKS} ticks, la garde s'arrete toute seule (securite).
 */
public final class GuardManager {
	/** Part des degats qui passe quand la garde est efficace (0.5 = 50 % de reduction). */
	public static final float DAMAGE_MULTIPLIER = 0.5f;
	public static final int GUARD_TIMEOUT_TICKS = 10;

	private static final Map<UUID, Long> GUARD_UNTIL = new ConcurrentHashMap<>();
	private static final ThreadLocal<Boolean> REAPPLYING = ThreadLocal.withInitial(() -> false);

	private GuardManager() {
	}

	/** Appele quand le client signale qu'il garde (true) ou qu'il a relache (false). */
	public static void setGuarding(ServerPlayer player, boolean guarding) {
		UUID id = player.getUUID();
		if (!guarding) {
			GUARD_UNTIL.remove(id);
			return;
		}
		if (!canGuard(player)) {
			GUARD_UNTIL.remove(id);
			return;
		}
		GUARD_UNTIL.put(id, player.level().getGameTime() + GUARD_TIMEOUT_TICKS);
	}

	public static boolean isGuarding(ServerPlayer player) {
		Long until = GUARD_UNTIL.get(player.getUUID());
		if (until == null) {
			return false;
		}
		long now = player.level().getGameTime();
		if (now >= until || !canGuard(player)) {
			GUARD_UNTIL.remove(player.getUUID());
			return false;
		}
		return true;
	}

	private static boolean canGuard(ServerPlayer player) {
		return player.isAlive()
			&& !player.isSpectator()
			&& (PlayerCharacterManager.getCharacter(player) == JjkCharacter.GOJO
				|| PlayerCharacterManager.getCharacter(player) == JjkCharacter.SUKUNA)
			&& !HitstunManager.isStunned(player.getUUID(), player.level().getGameTime())
			&& !DomainExpansionManager.isCapturedVictim(player.getUUID());
	}

	public static void clear(UUID playerId) {
		GUARD_UNTIL.remove(playerId);
	}

	public static void clearAll() {
		GUARD_UNTIL.clear();
	}

	/** Branche la reduction des degats : on annule le coup d'origine et on en applique la moitie. */
	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
			if (REAPPLYING.get()) {
				return true;
			}
			if (!(victim instanceof ServerPlayer player) || amount <= 0.0f) {
				return true;
			}
			if (!isGuarding(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				return true;
			}
			if (!comesFromFront(player, source)) {
				return true;
			}
			REAPPLYING.set(true);
			try {
				player.hurtServer(player.level(), source, amount * DAMAGE_MULTIPLIER);
			} finally {
				REAPPLYING.set(false);
			}
			return false;
		});
	}

	/** Vrai si l'attaque vient de la moitie avant du joueur (selon la direction dans laquelle il regarde). */
	private static boolean comesFromFront(ServerPlayer player, DamageSource source) {
		Vec3 from = source.getSourcePosition();
		if (from == null) {
			return false;
		}
		double dx = from.x - player.getX();
		double dz = from.z - player.getZ();
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0e-4) {
			return false;
		}
		double yaw = Math.toRadians(player.getYRot());
		double lookX = -Math.sin(yaw);
		double lookZ = Math.cos(yaw);
		double dot = (lookX * dx + lookZ * dz) / len;
		return dot > 0.0;
	}
}
