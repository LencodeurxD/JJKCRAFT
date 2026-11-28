package com.jjkcraft.spell;

import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gère le maintien côté serveur du Sort 1 (Contrôle Infini) :
 * - Maintien clic droit : petite sphère bleue dans les mains, attire entités et blocs vers le regard du joueur.
 * - Maintien clic gauche : petite sphère rouge dans les mains, repousse entités et blocs dans le regard du joueur.
 */
public final class LimitlessHoldManager {
	private static final double EFFECT_RADIUS = 9.0;
	private static final double BLUE_FOCAL_DISTANCE = 3.4;
	private static final double BLUE_PULL_STRENGTH = 0.24;
	private static final double RED_PUSH_STRENGTH = 0.56;
	private static final double BLOCK_GRAB_RADIUS = 3.2;
	private static final int MAX_HELD_BLOCKS = 8;

	private static final DustParticleOptions BLUE_HAND_DUST = new DustParticleOptions(0x38BDF8, 1.05f);
	private static final DustParticleOptions RED_HAND_DUST = new DustParticleOptions(0xFF2848, 1.15f);

	private static final Map<UUID, ChannelSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();

	private LimitlessHoldManager() {
	}

	private static final class ChannelSession {
		boolean redMode;
		int ticksActive;
		final Set<UUID> heldBlockIds = new HashSet<>();

		ChannelSession(boolean redMode) {
			this.redMode = redMode;
		}
	}

	public static void handleChannelPacket(
		ServerPlayer player,
		int slotIndex,
		boolean active,
		boolean leftClick,
		Map<UUID, long[]> cooldownMap
	) {
		CombatSpell spell = CombatSpell.bySlot(slotIndex);
		if (spell == null || !spell.isChanneled()) {
			stopForPlayer(player);
			return;
		}

		UUID playerId = player.getUUID();
		if (!active) {
			ChannelSession removed = ACTIVE_SESSIONS.remove(playerId);
			if (removed != null) {
				releaseSessionBlocks(player.level(), removed);
				long nowTick = player.level().getGameTime();
				long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
				cooldowns[slotIndex] = nowTick + spell.cooldownTicks(removed.redMode);
				broadcastState(player, false, false);
				if (!removed.redMode) {
					Vec3 handPos = computeHandOrbPos(player);
					player.level().playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.BLUE_CLOSE, SoundSource.PLAYERS, 0.75f, 1.25f);
				}
			}
			return;
		}

		ChannelSession existing = ACTIVE_SESSIONS.get(playerId);
		if (existing == null) {
			long nowTick = player.level().getGameTime();
			long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
			if (nowTick < cooldowns[slotIndex]) {
				return;
			}
			ChannelSession created = new ChannelSession(leftClick);
			ACTIVE_SESSIONS.put(playerId, created);
			broadcastState(player, true, leftClick);
			Vec3 handPos = computeHandOrbPos(player);
			player.level().playSound(
				null,
				handPos.x,
				handPos.y,
				handPos.z,
				leftClick ? ModSounds.RED_LAUNCH : ModSounds.BLUE_OPEN,
				SoundSource.PLAYERS,
				0.8f,
				leftClick ? 1.2f : 1.25f
			);
		} else if (existing.redMode != leftClick) {
			existing.redMode = leftClick;
			existing.ticksActive = 0;
			broadcastState(player, true, leftClick);
			Vec3 handPos = computeHandOrbPos(player);
			player.level().playSound(
				null,
				handPos.x,
				handPos.y,
				handPos.z,
				leftClick ? ModSounds.RED_LAUNCH : ModSounds.BLUE_OPEN,
				SoundSource.PLAYERS,
				0.75f,
				1.2f
			);
		}
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE_SESSIONS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ChannelSession>> it = ACTIVE_SESSIONS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ChannelSession> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive() || player.isSpectator()) {
				if (player != null) {
					releaseSessionBlocks(player.level(), entry.getValue());
					broadcastState(player, false, false);
				}
				it.remove();
				continue;
			}

			ChannelSession session = entry.getValue();
			session.ticksActive++;
			ServerLevel level = player.level();
			Vec3 eyePos = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			Vec3 handPos = computeHandOrbPos(player);

			if (session.redMode) {
				applyRedPush(level, player, eyePos, look, handPos, session);
			} else {
				applyBluePull(level, player, eyePos, look, handPos, session);
			}
		}
	}

	private static void applyBluePull(
		ServerLevel level,
		ServerPlayer caster,
		Vec3 eyePos,
		Vec3 look,
		Vec3 handPos,
		ChannelSession session
	) {
		// Point focal devant le joueur dans la direction exacte de son regard
		Vec3 focalPoint = eyePos.add(look.scale(BLUE_FOCAL_DISTANCE));
		AABB searchBox = new AABB(
			caster.getX() - EFFECT_RADIUS, caster.getY() - EFFECT_RADIUS, caster.getZ() - EFFECT_RADIUS,
			caster.getX() + EFFECT_RADIUS, caster.getY() + EFFECT_RADIUS, caster.getZ() + EFFECT_RADIUS
		).minmax(new AABB(
			focalPoint.x - EFFECT_RADIUS, focalPoint.y - EFFECT_RADIUS, focalPoint.z - EFFECT_RADIUS,
			focalPoint.x + EFFECT_RADIUS, focalPoint.y + EFFECT_RADIUS, focalPoint.z + EFFECT_RADIUS
		));

		List<Entity> targets = level.getEntities(
			caster,
			searchBox,
			e -> e != caster
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof RedOrbEntity)
				&& !e.isSpectator()
		);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			double distToPlayer = targetCenter.distanceTo(eyePos);
			double distToFocal = targetCenter.distanceTo(focalPoint);
			if (distToPlayer > EFFECT_RADIUS && distToFocal > EFFECT_RADIUS) {
				continue;
			}

			if (target instanceof FallingBlockEntity fb) {
				fb.dropItem = false;
				fb.setNoGravity(true);
				session.heldBlockIds.add(fb.getUUID());
			}

			Vec3 toFocal = focalPoint.subtract(targetCenter);
			double len = toFocal.length();
			if (len > 0.15) {
				Vec3 pullDir = toFocal.scale(1.0 / len);
				// Ajoute un léger mouvement tourbillonnant autour de l'axe de visée
				Vec3 tangent = look.cross(pullDir);
				Vec3 desired = pullDir.scale(BLUE_PULL_STRENGTH * Math.min(1.5, 0.55 + len * 0.16))
					.add(tangent.scale(0.04));
				target.setDeltaMovement(target.getDeltaMovement().scale(0.68).add(desired));
			} else {
				target.setDeltaMovement(target.getDeltaMovement().scale(0.55));
			}

			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		// Attire progressivement quelques blocs exposés près du point de visée
		if (session.ticksActive % 4 == 0 && session.heldBlockIds.size() < MAX_HELD_BLOCKS) {
			grabNearbyBlock(level, focalPoint, session, true);
		}

		// Particules d'aspiration entre la main et le point focal
		level.sendParticles(BLUE_HAND_DUST, handPos.x, handPos.y, handPos.z, 2, 0.14, 0.14, 0.14, 0.01);
		level.sendParticles(BLUE_HAND_DUST, focalPoint.x, focalPoint.y, focalPoint.z, 3, 0.55, 0.55, 0.55, 0.02);

		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 0.65f, 1.25f);
		}
	}

	private static void applyRedPush(
		ServerLevel level,
		ServerPlayer caster,
		Vec3 eyePos,
		Vec3 look,
		Vec3 handPos,
		ChannelSession session
	) {
		AABB searchBox = new AABB(
			caster.getX() - EFFECT_RADIUS, caster.getY() - EFFECT_RADIUS, caster.getZ() - EFFECT_RADIUS,
			caster.getX() + EFFECT_RADIUS, caster.getY() + EFFECT_RADIUS, caster.getZ() + EFFECT_RADIUS
		);

		List<Entity> targets = level.getEntities(
			caster,
			searchBox,
			e -> e != caster
				&& !(e instanceof BlueOrbEntity)
				&& !(e instanceof RedOrbEntity)
				&& !e.isSpectator()
		);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 fromHands = targetCenter.subtract(handPos);
			double dist = fromHands.length();
			if (dist > EFFECT_RADIUS) {
				continue;
			}

			if (target instanceof FallingBlockEntity fb) {
				fb.dropItem = false;
				fb.setNoGravity(false);
			}

			double falloff = Math.max(0.35, 1.0 - (dist / (EFFECT_RADIUS + 0.5)));
			Vec3 radial = dist > 1.0e-4 ? fromHands.scale(1.0 / dist) : look;
			// Pousse fortement dans la direction du regard du joueur (+ légère dispersion radiale)
			Vec3 pushDir = look.scale(0.82).add(radial.scale(0.18)).normalize();
			double power = RED_PUSH_STRENGTH * falloff;
			target.setDeltaMovement(
				target.getDeltaMovement().scale(0.55).add(
					pushDir.x * power,
					Math.max(0.08, pushDir.y * power + 0.14 * falloff),
					pushDir.z * power
				)
			);

			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		// Propulse quelques blocs exposés devant le joueur
		if (session.ticksActive % 6 == 1) {
			Vec3 frontPos = eyePos.add(look.scale(2.8));
			FallingBlockEntity pushed = grabNearbyBlock(level, frontPos, session, false);
			if (pushed != null) {
				pushed.setNoGravity(false);
				pushed.setDeltaMovement(look.scale(0.95).add(0.0, 0.35, 0.0));
			}
		}

		Vec3 burstPos = handPos.add(look.scale(0.9));
		level.sendParticles(RED_HAND_DUST, handPos.x, handPos.y, handPos.z, 3, 0.16, 0.16, 0.16, 0.03);
		level.sendParticles(RED_HAND_DUST, burstPos.x, burstPos.y, burstPos.z, 3, 0.35, 0.35, 0.35, 0.06);
	}

	private static FallingBlockEntity grabNearbyBlock(
		ServerLevel level,
		Vec3 center,
		ChannelSession session,
		boolean disableGravity
	) {
		BlockPos base = BlockPos.containing(center);
		RandomSource rng = level.getRandom();
		int r = (int) Math.ceil(BLOCK_GRAB_RADIUS);
		for (int attempt = 0; attempt < 18; attempt++) {
			BlockPos bp = base.offset(
				rng.nextInt(r * 2 + 1) - r,
				rng.nextInt(r * 2 + 1) - r,
				rng.nextInt(r * 2 + 1) - r
			);
			BlockState state = level.getBlockState(bp);
			if (!isMovableBlock(level, bp, state)) {
				continue;
			}
			FallingBlockEntity fb = FallingBlockEntity.fall(level, bp, state);
			fb.dropItem = false;
			fb.setNoGravity(disableGravity);
			if (disableGravity) {
				session.heldBlockIds.add(fb.getUUID());
			}
			return fb;
		}
		return null;
	}

	private static boolean isMovableBlock(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
			return false;
		}
		if (state.is(Blocks.LIGHT)
			|| state.is(Blocks.BEDROCK)
			|| state.is(Blocks.OBSIDIAN)
			|| state.is(Blocks.CRYING_OBSIDIAN)
			|| state.is(Blocks.BARRIER)
			|| state.is(Blocks.END_PORTAL_FRAME)) {
			return false;
		}
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0f || hardness > 6.0f) {
			return false;
		}
		for (Direction dir : Direction.values()) {
			if (level.getBlockState(pos.relative(dir)).isAir()) {
				return true;
			}
		}
		return false;
	}

	private static void releaseSessionBlocks(ServerLevel level, ChannelSession session) {
		for (UUID id : session.heldBlockIds) {
			Entity entity = level.getEntity(id);
			if (entity instanceof FallingBlockEntity fb && !fb.isRemoved()) {
				fb.setNoGravity(false);
			}
		}
		session.heldBlockIds.clear();
	}

	private static Vec3 computeHandOrbPos(ServerPlayer player) {
		Vec3 look = player.getLookAngle().normalize();
		return player.getEyePosition().add(look.scale(0.75)).subtract(0.0, 0.22, 0.0);
	}

	private static void broadcastState(ServerPlayer player, boolean active, boolean redMode) {
		PlayerSpellChannelPayload payload = new PlayerSpellChannelPayload(player.getId(), active, redMode);
		ServerPlayNetworking.send(player, payload);
		for (ServerPlayer tracker : PlayerLookup.tracking(player)) {
			if (tracker != player) {
				ServerPlayNetworking.send(tracker, payload);
			}
		}
	}

	public static void stopForPlayer(ServerPlayer player) {
		ChannelSession removed = ACTIVE_SESSIONS.remove(player.getUUID());
		if (removed != null) {
			releaseSessionBlocks(player.level(), removed);
			broadcastState(player, false, false);
		}
	}

	public static void stopAll(MinecraftServer server) {
		for (UUID id : List.copyOf(ACTIVE_SESSIONS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				stopForPlayer(player);
			}
		}
		ACTIVE_SESSIONS.clear();
	}

	public static void clearAll() {
		ACTIVE_SESSIONS.clear();
	}
}
