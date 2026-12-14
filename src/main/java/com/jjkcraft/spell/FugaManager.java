package com.jjkcraft.spell;

import com.jjkcraft.entity.FugaArrowEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.parameter.SukunaParameters;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Charge de 2 secondes puis tir et jaillissement de feu de Fuga. */
public final class FugaManager {
	private static final DustParticleOptions BOW_GOLD = new DustParticleOptions(0xFFFFBE55, 1.15f);
	private static final DustParticleOptions BOW_CRIMSON = new DustParticleOptions(0xFFFF3D1E, 1.05f);
	private record Pending(long startTick, long releaseTick, Vec3 aimDirection) {}
	private static final Map<UUID, Pending> PENDING = new HashMap<>();

	private FugaManager() {}

	public static void startFuga(ServerPlayer player, @Nullable Vec3 aimDirection) {
		long now = player.level().getGameTime();
		if (PENDING.containsKey(player.getUUID())) return;
		Vec3 aim = validAim(aimDirection) ? aimDirection.normalize() : player.getLookAngle().normalize();
		PENDING.put(player.getUUID(), new Pending(now, now + SukunaParameters.FUGA_CHARGE_TICKS, aim));
		broadcast(player, SukunaAnimPayload.MODE_FUGA_CHARGE);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.BLAZE_AMBIENT, SoundSource.PLAYERS, 0.75f, 0.65f);
	}

	public static void tick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		var iterator = PENDING.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player != null && !player.isRemoved()) {
				emitChargeVfx(player, now - entry.getValue().startTick());
			}
			if (now < entry.getValue().releaseTick()) continue;
			iterator.remove();
			if (player == null || player.isRemoved() || !(player.level() instanceof ServerLevel level)) continue;

			Vec3 direction = entry.getValue().aimDirection();
			Vec3 origin = player.getEyePosition().add(direction.scale(1.25)).subtract(0, 0.15, 0);
			FugaArrowEntity arrow = new FugaArrowEntity(ModEntityTypes.FUGA_ARROW, level);
			arrow.launch(player, origin, direction);
			level.addFreshEntity(arrow);
			level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BLAZE_SHOOT,
				SoundSource.PLAYERS, 1.35f, 0.55f);
			broadcast(player, SukunaAnimPayload.MODE_FUGA_RELEASE);
		}
	}

	public static void clear(UUID playerId) {
		PENDING.remove(playerId);
	}

	public static void clearAll() {
		PENDING.clear();
	}

	private static void broadcast(ServerPlayer player, int mode) {
		SukunaAnimPayload payload = new SukunaAnimPayload(player.getId(), mode, 0.0f, false);
		ServerPlayNetworking.send(player, payload);
		for (ServerPlayer watcher : PlayerLookup.tracking(player)) ServerPlayNetworking.send(watcher, payload);
	}

	/** Arc enflammé qui se condense entre les mains pendant la visée. */
	private static void emitChargeVfx(ServerPlayer player, long chargeAge) {
		if (!(player.level() instanceof ServerLevel level) || chargeAge % 2 != 0) return;
		Vec3 forward = player.getLookAngle().normalize();
		Vec3 up = new Vec3(0, 1, 0);
		Vec3 right = forward.cross(up);
		if (right.lengthSqr() < 1.0e-5) right = new Vec3(1, 0, 0);
		right = right.normalize();
		Vec3 center = player.getEyePosition().add(forward.scale(1.0)).add(up.scale(-0.05));
		float gather = Math.min(1.0f, chargeAge / (float) SukunaParameters.FUGA_CHARGE_TICKS);
		int points = 5;
		for (int i = 0; i < points; i++) {
			double t = (i + ((chargeAge / 2) % 2) * 0.5) / points;
			double arc = (t - 0.5) * Math.PI * 1.08;
			double radius = 0.25 + gather * 0.42;
			Vec3 pos = center.add(right.scale(Math.sin(arc) * radius)).add(up.scale(Math.cos(arc) * radius * 0.70));
			level.sendParticles(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME,
				pos.x, pos.y, pos.z, 1, 0.035, 0.035, 0.035, 0.015);
			level.sendParticles(i % 2 == 0 ? BOW_GOLD : BOW_CRIMSON,
				pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.005);
		}
		if (chargeAge > 24 && chargeAge % 6 == 0) {
			level.sendParticles(ParticleTypes.LAVA, center.x, center.y, center.z, 1, 0.12, 0.12, 0.12, 0.01);
		}
	}

	private static boolean validAim(@Nullable Vec3 aim) {
		return aim != null && Double.isFinite(aim.x) && Double.isFinite(aim.y) && Double.isFinite(aim.z)
			&& aim.lengthSqr() > 1.0e-6;
	}
}
