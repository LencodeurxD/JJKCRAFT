package com.jjkcraft.spell;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.entity.BlueOrbEntity;
import com.jjkcraft.entity.RedOrbEntity;
import com.jjkcraft.network.PlayerSpellChannelPayload;
import com.jjkcraft.sound.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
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
 * Gère le Sort [Z] (Onde & Attraction) d'Infinity :
 * - Appui court [Z] : impulsion rouge instantanée et très puissante qui repousse d'un seul coup tous les mobs devant le joueur.
 * - Maintien [Z] : orbe bleue entre les mains, max 3 secondes (60 ticks), attraction beaucoup plus puissante.
 */
public final class LimitlessHoldManager {
	public static final int MAX_HOLD_TICKS = 60; // 3.0 secondes max
	private static final double EFFECT_RADIUS = 14.0;
	private static final double BLUE_STOP_DISTANCE = 1.65;
	private static final double BLUE_PULL_STRENGTH = 0.19;
	private static final double RED_PUSH_STRENGTH = 0.22;
	private static final double FOV_MIN_DOT = 0.50;
	private static final double FALL_SPEED_REF = 1.0;
	private static final double BLUE_FALL_RESIST = 0.5;
	private static final double RED_AIR_DOWNFORCE = 0.06;

	// Impulsion courte instantanée [Z] court
	private static final double CRIMSON_BURST_RADIUS = 12.5;
	private static final double CRIMSON_BURST_MIN_DOT = 0.42;
	private static final double CRIMSON_BURST_HORIZ = 2.25;
	private static final double CRIMSON_BURST_LIFT = 0.56;

	// Constantes Lance-Flamme (si orbe rouge maintenue devant un bloc de feu)
	private static final double FIRE_DETECT_MIN_DIST = 0.4;
	private static final double FIRE_DETECT_MAX_DIST = 2.8;
	private static final double FLAME_RANGE = 11.5;
	private static final double FLAME_CONE_MIN_DOT = 0.86;
	private static final double FLAME_PUSH_STRENGTH = 0.095;
	private static final float FLAME_DAMAGE_PER_HIT = 2.5f;
	private static final float SOUL_FLAME_DAMAGE_PER_HIT = 3.5f;
	private static final DustParticleOptions RED_FLAME_CORE_DUST = new DustParticleOptions(0xFF3A1E, 1.4f);
	private static final DustParticleOptions CRIMSON_BLAST_DUST = new DustParticleOptions(0xFF2848, 1.85f);

	private static final Map<UUID, ChannelSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();

	private LimitlessHoldManager() {
	}

	private enum FireKind {
		NONE,
		NORMAL,
		SOUL
	}

	private static final class ChannelSession {
		int slotIndex;
		boolean redMode;
		boolean flamethrowerActive;
		int ticksActive;

		ChannelSession(int slotIndex, boolean redMode) {
			this.slotIndex = slotIndex;
			this.redMode = redMode;
		}
	}

	/**
	 * Appui court [Z] : repoussage rapide, instantané et très puissant en un seul coup
	 * de toutes les créatures devant le joueur.
	 */
	public static void castCrimsonConePush(ServerPlayer caster) {
		ServerLevel level = caster.level();
		Vec3 playerCenter = caster.position().add(0.0, caster.getBbHeight() * 0.5, 0.0);
		Vec3 eyePos = caster.getEyePosition();
		Vec3 look = caster.getLookAngle().normalize();
		Vec3 handPos = computeHandOrbPos(caster);

		List<Entity> targets = findMobTargets(level, caster, playerCenter, CRIMSON_BURST_RADIUS);
		for (Entity target : targets) {
			Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
			Vec3 toTarget = targetCenter.subtract(eyePos);
			double dist = toTarget.length();
			if (dist > CRIMSON_BURST_RADIUS) {
				continue;
			}
			// Les cibles très proches (< 2.6 blocs) sont toujours repoussées, sinon dans le cône frontal
			if (dist >= 2.6 && look.dot(toTarget.scale(1.0 / dist)) < CRIMSON_BURST_MIN_DOT) {
				continue;
			}
			Vec3 away = targetCenter.subtract(playerCenter);
			Vec3 horizDir = new Vec3(away.x, 0.0, away.z);
			if (horizDir.lengthSqr() < 1.0e-4) {
				horizDir = new Vec3(look.x, 0.0, look.z);
			}
			horizDir = horizDir.lengthSqr() > 1.0e-4 ? horizDir.normalize() : new Vec3(0.0, 0.0, 1.0);

			double falloff = Math.max(0.55, 1.0 - (dist / (CRIMSON_BURST_RADIUS + 2.0)));
			double horizPower = CRIMSON_BURST_HORIZ * falloff;
			double liftPower = CRIMSON_BURST_LIFT * falloff;
			Vec3 vel = target.getDeltaMovement();
			target.setDeltaMovement(
				vel.x * 0.25 + horizDir.x * horizPower,
				Math.max(vel.y * 0.2 + liftPower, liftPower),
				vel.z * 0.25 + horizDir.z * horizPower
			);
			if (target instanceof ServerPlayer serverPlayer) {
				serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
			}
			target.resetFallDistance();
		}

		// Effets visuels et sonores d'onde de choc rouge frontale
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0e-4) {
			right = new Vec3(1.0, 0.0, 0.0);
		} else {
			right = right.normalize();
		}
		Vec3 up = right.cross(look).normalize();

		level.sendParticles(CRIMSON_BLAST_DUST, handPos.x, handPos.y, handPos.z, 18, 0.45, 0.35, 0.45, 0.16);
		for (int i = 0; i < 24; i++) {
			double angle = (Math.PI * 2.0 * i) / 24.0;
			double rx = Math.cos(angle) * 0.45;
			double ry = Math.sin(angle) * 0.45;
			Vec3 dir = look.add(right.scale(rx)).add(up.scale(ry)).normalize();
			Vec3 pPos = handPos.add(dir.scale(1.6));
			level.sendParticles(CRIMSON_BLAST_DUST, pPos.x, pPos.y, pPos.z, 1, dir.x * 0.3, dir.y * 0.3, dir.z * 0.3, 0.28);
		}
		level.sendParticles(ParticleTypes.EXPLOSION, handPos.x + look.x * 1.6, handPos.y + look.y * 1.6, handPos.z + look.z * 1.6, 1, 0.0, 0.0, 0.0, 0.0);
		level.playSound(null, handPos.x, handPos.y, handPos.z, ModSounds.RED_LAUNCH, SoundSource.PLAYERS, 1.15f, 1.15f);
	}

	public static void handleChannelPacket(
		ServerPlayer player,
		int slotIndex,
		boolean active,
		boolean leftClick,
		Map<UUID, long[]> cooldownMap
	) {
		CombatSpell spell = CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, slotIndex);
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
				cooldowns[slotIndex] = nowTick + spell.cooldownTicks(!removed.redMode);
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
			ChannelSession created = new ChannelSession(slotIndex, leftClick);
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

	public static void tick(MinecraftServer server, Map<UUID, long[]> cooldownMap) {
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
			if (ChannelWatchdog.isSilent(player)) {
				broadcastState(player, false, false);
				it.remove();
				continue;
			}

			ChannelSession session = entry.getValue();
			session.ticksActive++;
			if (session.ticksActive > MAX_HOLD_TICKS) {
				CombatSpell spell = CombatSpell.byCharacterAndSlot(JjkCharacter.GOJO, session.slotIndex);
				if (spell != null) {
					long nowTick = player.level().getGameTime();
					long[] cooldowns = cooldownMap.computeIfAbsent(player.getUUID(), ignored -> new long[9]);
					cooldowns[session.slotIndex] = nowTick + spell.cooldownTicks(!session.redMode);
				}
				Vec3 handPos = computeHandOrbPos(player);
				player.level().playSound(
					null,
					handPos.x,
					handPos.y,
					handPos.z,
					session.redMode ? ModSounds.RED_HOLD_CLOSE : ModSounds.BLUE_CLOSE,
					SoundSource.PLAYERS,
					0.75f,
					1.25f
				);
				broadcastState(player, false, false);
				it.remove();
				continue;
			}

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

		if (session.ticksActive % 5 == 0) {
			igniteFlamethrowerSurface(caster, level, eyePos, look, soulFlame);
		}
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
				double strength = BLUE_PULL_STRENGTH * Math.min(1.85, 0.85 + dist * 0.11);
				double pullY = pullDir.y * strength;
				if (pullY > 0.0) {
					pullY *= 1.0 - BLUE_FALL_RESIST * fall;
				}
				target.setDeltaMovement(
					vel.x * 0.72 + pullDir.x * strength,
					vel.y * dampY(vel.y, 0.72, fall) + pullY + 0.02 * (1.0 - fall),
					vel.z * 0.72 + pullDir.z * strength
				);
			} else {
				target.setDeltaMovement(
					vel.x * 0.55,
					vel.y * dampY(vel.y, 0.55, fall),
					vel.z * 0.55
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
		for (UUID playerId : java.util.List.copyOf(ACTIVE_SESSIONS.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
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
