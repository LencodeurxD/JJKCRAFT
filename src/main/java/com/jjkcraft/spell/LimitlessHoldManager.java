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
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gère le maintien côté serveur du Sort 1 (Contrôle Infini) :
 * - Maintien clic droit : orbe bleue entre les mains, attire doucement les mobs vers le joueur.
 * - Maintien clic gauche : orbe rouge entre les mains, repousse les mobs loin du joueur.
 * - Maintien clic gauche devant un bloc de feu (feu, feu des âmes, feu de camp allumé) :
 *   l'orbe rouge propulse les flammes vers l'avant en un Lance-Flamme continu !
 */
public final class LimitlessHoldManager {
	private static final double EFFECT_RADIUS = 10.0;
	private static final double BLUE_STOP_DISTANCE = 1.75;
	private static final double BLUE_PULL_STRENGTH = 0.07;
	private static final double RED_PUSH_STRENGTH = 0.155;
	private static final double FOV_MIN_DOT = 0.65;
	private static final double FALL_SPEED_REF = 1.0;
	private static final double BLUE_FALL_RESIST = 0.5;
	private static final double RED_AIR_DOWNFORCE = 0.06;

	// Constantes Lance-Flamme (Orbe Rouge devant un bloc de feu)
	private static final double FIRE_DETECT_MIN_DIST = 0.4;
	private static final double FIRE_DETECT_MAX_DIST = 2.8;
	private static final double FLAME_RANGE = 11.5;
	private static final double FLAME_CONE_MIN_DOT = 0.86;
	private static final double FLAME_PUSH_STRENGTH = 0.095;
	private static final float FLAME_DAMAGE_PER_HIT = 2.5f;
	private static final float SOUL_FLAME_DAMAGE_PER_HIT = 3.5f;
	private static final DustParticleOptions RED_FLAME_CORE_DUST = new DustParticleOptions(0xFF3A1E, 1.4f);

	private static final Map<UUID, ChannelSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();

	private LimitlessHoldManager() {
	}

	private enum FireKind {
		NONE,
		NORMAL,
		SOUL
	}

	private static final class ChannelSession {
		boolean redMode;
		boolean flamethrowerActive;
		int ticksActive;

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
				long nowTick = player.level().getGameTime();
				long[] cooldowns = cooldownMap.computeIfAbsent(playerId, ignored -> new long[9]);
				cooldowns[slotIndex] = nowTick + spell.cooldownTicks(removed.redMode);
				broadcastState(player, false, false);
				Vec3 handPos = computeHandOrbPos(player);
				player.level().playSound(
						null,
						handPos.x,
						handPos.y,
						handPos.z,
						removed.redMode ? ModSounds.RED_HOLD_CLOSE : ModSounds.BLUE_CLOSE,
						SoundSource.PLAYERS,
						0.75f,
						1.25f
				);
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
					leftClick ? ModSounds.RED_HOLD_OPEN : ModSounds.BLUE_OPEN,
					SoundSource.PLAYERS,
					0.8f,
					leftClick ? 1.2f : 1.25f
			);
		} else if (existing.redMode != leftClick) {
			existing.redMode = leftClick;
			existing.flamethrowerActive = false;
			existing.ticksActive = 0;
			broadcastState(player, true, leftClick);
			Vec3 handPos = computeHandOrbPos(player);
			player.level().playSound(
					null,
					handPos.x,
					handPos.y,
					handPos.z,
					leftClick ? ModSounds.RED_HOLD_OPEN : ModSounds.BLUE_OPEN,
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
					broadcastState(player, false, false);
				}
				it.remove();
				continue;
			}

			// Plus aucun signe de vie du joueur (message d'arrêt perdu, Alt-Tab...) : on coupe le pouvoir
			if (ChannelWatchdog.isSilent(player)) {
				broadcastState(player, false, false);
				it.remove();
				continue;
			}

			ChannelSession session = entry.getValue();
			session.ticksActive++;
			ServerLevel level = player.level();
			Vec3 playerCenter = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
			Vec3 eyePos = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			Vec3 handPos = computeHandOrbPos(player);

			if (session.redMode) {
				FireKind fireKind = findFireInFrontOfRedOrb(level, eyePos, look, handPos);
				if (fireKind != FireKind.NONE) {
					if (!session.flamethrowerActive) {
						session.flamethrowerActive = true;
						level.playSound(
								null,
								handPos.x,
								handPos.y,
								handPos.z,
								SoundEvents.FIRECHARGE_USE,
								SoundSource.PLAYERS,
								0.95f,
								1.15f
						);
						player.sendOverlayMessage(Component.translatable(
								fireKind == FireKind.SOUL
										? "hud.jjkcraft.channel_red_soul_flamethrower"
										: "hud.jjkcraft.channel_red_flamethrower"
						));
					}
					applyRedFlamethrower(player, level, playerCenter, eyePos, look, handPos, session, fireKind == FireKind.SOUL);
				} else {
					if (session.flamethrowerActive) {
						session.flamethrowerActive = false;
						player.sendOverlayMessage(Component.translatable("hud.jjkcraft.channel_red"));
					}
					applyRedPush(player, level, playerCenter, eyePos, look, handPos, session);
				}
			} else {
				session.flamethrowerActive = false;
				applyBluePull(player, level, playerCenter, eyePos, look, handPos, session);
			}
		}
	}

	/**
	 * Détecte si un bloc de feu (feu normal, feu des âmes, feu de camp allumé) se trouve
	 * juste devant l'orbe rouge (entre les mains et ~2.8 blocs dans la direction du regard).
	 */
	private static FireKind findFireInFrontOfRedOrb(
			ServerLevel level,
			Vec3 eyePos,
			Vec3 look,
			Vec3 handPos
	) {
		FireKind found = classifyFireAround(level, BlockPos.containing(handPos));
		if (found != FireKind.NONE) {
			return found;
		}

		for (double d = FIRE_DETECT_MIN_DIST; d <= FIRE_DETECT_MAX_DIST; d += 0.45) {
			Vec3 sample = eyePos.add(look.scale(d));
			BlockPos center = BlockPos.containing(sample);
			FireKind kind = classifyFireAround(level, center);
			if (kind != FireKind.NONE) {
				return kind;
			}
		}
		return FireKind.NONE;
	}

	private static FireKind classifyFireAround(ServerLevel level, BlockPos center) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos pos = center.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (state.is(Blocks.SOUL_FIRE)) {
						return FireKind.SOUL;
					}
					if (state.is(Blocks.SOUL_CAMPFIRE) && CampfireBlock.isLitCampfire(state)) {
						return FireKind.SOUL;
					}
					if (state.is(Blocks.FIRE) || state.is(BlockTags.FIRE)) {
						return FireKind.NORMAL;
					}
					if (state.is(Blocks.CAMPFIRE) && CampfireBlock.isLitCampfire(state)) {
						return FireKind.NORMAL;
					}
				}
			}
		}
		return FireKind.NONE;
	}

	/**
	 * Lance-Flamme : l'orbe rouge propulse un cône de flammes, enflamme les cibles
	 * dans le faisceau, inflige des dégâts continus et repousse légèrement les mobs.
	 */
	private static void applyRedFlamethrower(
			ServerPlayer caster,
			ServerLevel level,
			Vec3 playerCenter,
			Vec3 eyePos,
			Vec3 look,
			Vec3 handPos,
			ChannelSession session,
			boolean soulFlame
	) {
		RandomSource rng = level.getRandom();
		ParticleOptions flameParticle = soulFlame ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME;

		// 1. Jet de flammes directionnel depuis l'orbe rouge
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0e-4) {
			right = new Vec3(1.0, 0.0, 0.0);
		} else {
			right = right.normalize();
		}
		Vec3 up = right.cross(look).normalize();

		for (int i = 0; i < 12; i++) {
			double spreadX = (rng.nextDouble() - 0.5) * 0.24;
			double spreadY = (rng.nextDouble() - 0.5) * 0.24;
			Vec3 dir = look.add(right.scale(spreadX)).add(up.scale(spreadY)).normalize();
			double speed = 0.62 + rng.nextDouble() * 0.52;
			Vec3 origin = handPos.add(look.scale(0.25));
			level.sendParticles(flameParticle, origin.x, origin.y, origin.z, 0, dir.x, dir.y, dir.z, speed);
		}

		if (session.ticksActive % 2 == 0) {
			level.sendParticles(RED_FLAME_CORE_DUST, handPos.x, handPos.y, handPos.z, 2, 0.14, 0.14, 0.14, 0.03);
			Vec3 tip = handPos.add(look.scale(3.2));
			level.sendParticles(ParticleTypes.SMOKE, tip.x, tip.y, tip.z, 2, 0.35, 0.25, 0.35, 0.04);
		}
		if (!soulFlame && session.ticksActive % 3 == 0) {
			Vec3 emberOrigin = handPos.add(look.scale(1.1));
			level.sendParticles(ParticleTypes.LAVA, emberOrigin.x, emberOrigin.y, emberOrigin.z, 1, 0.18, 0.12, 0.18, 0.02);
		}

		// 2. Dégâts, embrasement et recul sur les cibles dans le cône (sans traverser les murs)
		List<Entity> targets = findMobTargets(level, caster, playerCenter, FLAME_RANGE);
		DamageSource fireDamage = level.damageSources().indirectMagic(caster, caster);

		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 toTarget = targetCenter.subtract(eyePos);
			double dist = toTarget.length();
			if (dist > FLAME_RANGE) {
				continue;
			}
			Vec3 dir = dist > 1.0e-4 ? toTarget.scale(1.0 / dist) : look;
			if (look.dot(dir) < FLAME_CONE_MIN_DOT) {
				continue;
			}

			// Ligne de vue : les murs bloquent le lance-flamme
			BlockHitResult wallCheck = level.clip(new ClipContext(
					eyePos,
					targetCenter,
					ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE,
					caster
			));
			if (wallCheck.getType() == HitResult.Type.BLOCK
					&& wallCheck.getLocation().distanceToSqr(eyePos) < toTarget.lengthSqr() - 0.35) {
				continue;
			}

			target.igniteForSeconds(soulFlame ? 7.0f : 5.0f);

			if (session.ticksActive % 4 == 0 && target instanceof LivingEntity living) {
				float falloff = (float) Math.max(0.45, 1.0 - (dist / (FLAME_RANGE + 1.0)));
				float dmg = (soulFlame ? SOUL_FLAME_DAMAGE_PER_HIT : FLAME_DAMAGE_PER_HIT) * falloff;
				living.hurtServer(level, fireDamage, dmg);
			}

			double pushFalloff = Math.max(0.35, 1.0 - (dist / (FLAME_RANGE + 0.5)));
			double power = FLAME_PUSH_STRENGTH * pushFalloff;
			Vec3 vel = target.getDeltaMovement();
			target.setDeltaMovement(
					vel.x * 0.8 + look.x * power,
					Math.max(vel.y * 0.85, 0.03),
					vel.z * 0.8 + look.z * power
			);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
		}

		// 3. Enflammer légèrement la surface touchée devant le jet (tous les 5 ticks)
		if (session.ticksActive % 5 == 0) {
			igniteFlamethrowerSurface(caster, level, eyePos, look, soulFlame);
		}

		// 4. Audio continu du lance-flamme + boucle de l'orbe rouge
		if (session.ticksActive % 6 == 1) {
			level.playSound(
					null,
					handPos.x,
					handPos.y,
					handPos.z,
					SoundEvents.BLAZE_SHOOT,
					SoundSource.PLAYERS,
					0.45f,
					1.25f + rng.nextFloat() * 0.2f
			);
		}
		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.RED_HOLD_LOOP, SoundSource.PLAYERS, 0.55f, 1.3f);
		}
	}

	private static void igniteFlamethrowerSurface(
			ServerPlayer caster,
			ServerLevel level,
			Vec3 eyePos,
			Vec3 look,
			boolean soulFlame
	) {
		Vec3 rayStart = eyePos.add(look.scale(FIRE_DETECT_MAX_DIST));
		Vec3 rayEnd = eyePos.add(look.scale(FLAME_RANGE));
		BlockHitResult hit = level.clip(new ClipContext(
				rayStart,
				rayEnd,
				ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE,
				caster
		));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		BlockPos placePos = hit.getBlockPos().relative(hit.getDirection());
		if (!level.getBlockState(placePos).isAir()) {
			return;
		}
		if (BaseFireBlock.canBePlacedAt(level, placePos, hit.getDirection())) {
			BlockState fireState = soulFlame
					? Blocks.SOUL_FIRE.defaultBlockState()
					: BaseFireBlock.getState(level, placePos);
			level.setBlock(placePos, fireState, 11);
		}
	}

	private static void applyBluePull(
			ServerPlayer caster,
			ServerLevel level,
			Vec3 playerCenter,
			Vec3 eyePos,
			Vec3 look,
			Vec3 handPos,
			ChannelSession session
	) {
		List<Entity> targets = findMobTargets(level, caster, playerCenter, EFFECT_RADIUS);
		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (!isInFieldOfView(eyePos, look, targetCenter)) {
				continue;
			}
			Vec3 toPlayer = playerCenter.subtract(targetCenter);
			double dist = toPlayer.length();
			if (dist > EFFECT_RADIUS) {
				continue;
			}

			Vec3 vel = target.getDeltaMovement();
			double fall = fallFactor(vel.y);
			if (dist > BLUE_STOP_DISTANCE) {
				Vec3 pullDir = toPlayer.scale(1.0 / dist);
				double strength = BLUE_PULL_STRENGTH * Math.min(1.4, 0.65 + dist * 0.08);
				double pullY = pullDir.y * strength;
				if (pullY > 0.0) {
					pullY *= 1.0 - BLUE_FALL_RESIST * fall;
				}
				target.setDeltaMovement(
						vel.x * 0.82 + pullDir.x * strength,
						vel.y * dampY(vel.y, 0.82, fall) + pullY + 0.01 * (1.0 - fall),
						vel.z * 0.82 + pullDir.z * strength
				);
			} else {
				target.setDeltaMovement(
						vel.x * 0.65,
						vel.y * dampY(vel.y, 0.65, fall),
						vel.z * 0.65
				);
			}
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.BLUE_LOOP, SoundSource.PLAYERS, 0.65f, 1.25f);
		}
	}

	private static void applyRedPush(
			ServerPlayer caster,
			ServerLevel level,
			Vec3 playerCenter,
			Vec3 eyePos,
			Vec3 look,
			Vec3 handPos,
			ChannelSession session
	) {
		List<Entity> targets = findMobTargets(level, caster, playerCenter, EFFECT_RADIUS);
		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			if (!isInFieldOfView(eyePos, look, targetCenter)) {
				continue;
			}
			Vec3 awayFromPlayer = targetCenter.subtract(playerCenter);
			double dist = awayFromPlayer.length();
			if (dist > EFFECT_RADIUS) {
				continue;
			}

			Vec3 pushDir = dist > 1.0e-4 ? awayFromPlayer.scale(1.0 / dist) : look;
			double falloff = Math.max(0.35, 1.0 - (dist / (EFFECT_RADIUS + 0.5)));
			double power = RED_PUSH_STRENGTH * falloff;

			Vec3 vel = target.getDeltaMovement();
			double fall = fallFactor(vel.y);
			double pushY;
			if (target.onGround()) {
				pushY = Math.max(0.025, pushDir.y * power + 0.04 * falloff);
			} else {
				pushY = pushDir.y * power - RED_AIR_DOWNFORCE * falloff * (1.0 + fall);
			}

			target.setDeltaMovement(
					vel.x * 0.75 + pushDir.x * power,
					vel.y * dampY(vel.y, 0.75, fall) + pushY,
					vel.z * 0.75 + pushDir.z * power
			);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		if (session.ticksActive % 38 == 2) {
			level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.RED_HOLD_LOOP, SoundSource.PLAYERS, 0.65f, 1.25f);
		}
	}

	private static double fallFactor(double velY) {
		if (velY >= 0.0) {
			return 0.0;
		}
		return Math.min(1.0, -velY / FALL_SPEED_REF);
	}

	private static double dampY(double velY, double baseDamp, double fall) {
		if (velY >= 0.0) {
			return baseDamp;
		}
		return baseDamp + (1.0 - baseDamp) * fall;
	}

	private static boolean isInFieldOfView(Vec3 eyePos, Vec3 look, Vec3 targetCenter) {
		Vec3 toTarget = targetCenter.subtract(eyePos);
		double lenSq = toTarget.lengthSqr();
		if (lenSq < 1.0e-5) {
			return true;
		}
		Vec3 dir = toTarget.scale(1.0 / Math.sqrt(lenSq));
		return look.dot(dir) >= FOV_MIN_DOT;
	}

	private static List<Entity> findMobTargets(ServerLevel level, ServerPlayer caster, Vec3 center, double radius) {
		AABB searchBox = new AABB(
				center.x - radius, center.y - radius, center.z - radius,
				center.x + radius, center.y + radius, center.z + radius
		);
		return level.getEntities(
				caster,
				searchBox,
				e -> e != caster
						&& e instanceof LivingEntity
						&& !(e instanceof BlueOrbEntity)
						&& !(e instanceof RedOrbEntity)
						&& !e.isSpectator()
		);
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
