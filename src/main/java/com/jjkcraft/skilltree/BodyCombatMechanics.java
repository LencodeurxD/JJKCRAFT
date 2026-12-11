package com.jjkcraft.skilltree;

import com.jjkcraft.JjkcraftMod;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Implémentation serveur des 21 upgrades de l'arbre Body :
 * - Sorcerer Combat (portée/balayage de poing + parade clic droit)
 * - Force / Force+ / Force++ (+2 -> 3 dmg, 5 dmg, 10 dmg)
 * - Résistance / Résistance+ / Résistance++ (10%, 30%, 50%)
 * - Vitalité / + / ++ / +++ (+10 HP, 40 HP, 50 HP, 60 HP totaux)
 * - Agilité (+10% vitesse), Saut+ (+50%), Saut++ (5 blocs)
 * - Dash (3 blocs, 2s CD), Dash+ (5 blocs), Saut Latéral (rebond mural enchaînable)
 * - Adrénaline (bonus progressif force/résistance après 2 min de combat)
 * - Onde de Choc (10 dmg sur 10 blocs) & Onde Massique (piqué au sol sans dégât de chute)
 * - Dernier espoir (survie 30s invincible, +50% dégâts & +50% vitesse avant mort certaine)
 */
public final class BodyCombatMechanics {
	private static final String CAT = "body";

	// Identifiants exacts issus de l'arbre Body
	public static final String ID_SORCERER_COMBAT = "body_core";
	public static final String ID_FORCE_1 = "nouveau_sort";
	public static final String ID_RESISTANCE_1 = "nouveau_sort_2";
	public static final String ID_FORCE_2 = "nouveau_sort_3";
	public static final String ID_AGILITY = "nouveau_sort_4";
	public static final String ID_ADRENALINE = "nouveau_sort_5";
	public static final String ID_JUMP_1 = "nouveau_sort_6";
	public static final String ID_FORCE_3 = "nouveau_sort_7";
	public static final String ID_DASH_1 = "nouveau_sort_8";
	public static final String ID_SHOCKWAVE = "nouveau_sort_9";
	public static final String ID_VITALITY_1 = "nouveau_sort_10";
	public static final String ID_JUMP_2 = "nouveau_sort_11";
	public static final String ID_MASS_WAVE = "nouveau_sort_12";
	public static final String ID_DASH_2 = "nouveau_sort_13";
	public static final String ID_RESISTANCE_2 = "nouveau_sort_14";
	public static final String ID_VITALITY_2 = "nouveau_sort_15";
	public static final String ID_WALL_LEAP = "nouveau_sort_16";
	public static final String ID_VITALITY_3 = "vitalite_copie";
	public static final String ID_VITALITY_4 = "vitalite_copie_2";
	public static final String ID_RESISTANCE_3 = "resistance_copie";
	public static final String ID_LAST_HOPE = "nouveau_sort_17";

	private static final Identifier MOD_FORCE = JjkcraftMod.id("body_force");
	private static final Identifier MOD_VITALITY = JjkcraftMod.id("body_vitality");
	private static final Identifier MOD_SPEED = JjkcraftMod.id("body_speed");
	private static final Identifier MOD_JUMP = JjkcraftMod.id("body_jump");
	private static final Identifier MOD_SAFE_FALL = JjkcraftMod.id("body_safe_fall");
	private static final Identifier MOD_REACH = JjkcraftMod.id("body_reach");
	private static final Identifier MOD_ADRENALINE_DMG = JjkcraftMod.id("body_adrenaline_dmg");
	private static final Identifier MOD_LAST_HOPE_DMG = JjkcraftMod.id("body_last_hope_dmg");
	private static final Identifier MOD_LAST_HOPE_SPD = JjkcraftMod.id("body_last_hope_spd");

	private static final Set<UUID> BLOCKING_PLAYERS = ConcurrentHashMap.newKeySet();
	private static final Map<UUID, Long> DASH_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> FALL_IMMUNE_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> SHOCKWAVE_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
	private static final Map<UUID, Double> PENDING_SLAM_HEIGHT = new ConcurrentHashMap<>();

	// Adrénaline : suivi de durée de combat (2 min = 2400 ticks)
	private static final Map<UUID, Long> COMBAT_START_TICK = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_COMBAT_TICK = new ConcurrentHashMap<>();

	// Dernier espoir : 30s = 600 ticks, cooldown 5 min = 6000 ticks
	private static final Map<UUID, Integer> LAST_HOPE_TICKS = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_HOPE_COOLDOWN_UNTIL = new ConcurrentHashMap<>();

	private BodyCombatMechanics() {}

	public static void registerEvents() {
		// 1. Réduction de dégâts (Parade, Résistance/+/++, Adrénaline, Contrôle CE, Invincibilité Dernier espoir)
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player)) {
				return true;
			}
			UUID id = player.getUUID();
			if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				return true;
			}

			// Immunité chute (Dash / Onde Massique)
			long tick = player.level().getGameTime();
			if (source.is(DamageTypeTags.IS_FALL) && tick <= FALL_IMMUNE_UNTIL.getOrDefault(id, -1L)) {
				return false;
			}

			// Dernier espoir actif -> invincible pendant 30s
			if (isLastHopeActive(id)) {
				return false;
			}

			markCombatActivity(player);
			return true;
		});

		// 2. Dernier espoir (annule le coup mortel et déclenche les 30s avant la mort certaine)
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damageAmount) -> {
			if (!(entity instanceof ServerPlayer player)) {
				return true;
			}
			UUID id = player.getUUID();
			if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				return true;
			}
			if (isLastHopeActive(id)) {
				return false;
			}
			long tick = player.level().getGameTime();
			if (has(player, ID_LAST_HOPE) && tick >= LAST_HOPE_COOLDOWN_UNTIL.getOrDefault(id, 0L)) {
				LAST_HOPE_TICKS.put(id, 600);
				LAST_HOPE_COOLDOWN_UNTIL.put(id, tick + 6000L);
				player.setHealth(1.0f);
				refreshAttributes(player);
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 0.85f);
				player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§c§lLAST BREATH — 30s until certain death!")));
				PlayerSkillTreeManager.syncToPlayer(player);
				return false;
			}
			return true;
		});
	}

	/**
	 * Calcule le multiplicateur final des dégâts reçus après Résistance, Parade, Adrénaline et Contrôle CE.
	 * À appeler depuis un Mixin LivingEntity#actuallyHurt ou via modification des dégâts.
	 */
	public static float computeIncomingDamageMultiplier(ServerPlayer player, DamageSource source) {
		float reduction = 0.0f;

		// Résistance : 10% -> 30% -> 50%
		if (has(player, ID_RESISTANCE_3)) {
			reduction = 0.50f;
		} else if (has(player, ID_RESISTANCE_2)) {
			reduction = 0.30f;
		} else if (has(player, ID_RESISTANCE_1)) {
			reduction = 0.10f;
		}

		// Parade frontale (Sorcerer Combat — clic droit maintenu)
		if (BLOCKING_PLAYERS.contains(player.getUUID()) && has(player, ID_SORCERER_COMBAT)) {
			Vec3 srcPos = source.getSourcePosition();
			boolean frontal = true;
			if (srcPos != null) {
				Vec3 toSource = srcPos.subtract(player.position()).normalize();
				frontal = player.getLookAngle().dot(toSource) > 0.15;
			}
			if (frontal) {
				reduction = Math.min(0.85f, reduction + 0.55f);
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 1.15f);
			}
		}

		// Adrénaline : jusqu'à +25% résistance après 2 minutes de combat
		reduction = Math.min(0.85f, reduction + getAdrenalineFactor(player) * 0.25f);

		// Bonus Contrôle / Contrôle+ de l'arbre Occult Energy (+30% ou +60% défense)
		float ceDef = OccultEnergyMechanics.getControlDefenseReduction(player.getUUID());
		float mult = Math.max(0.10f, (1.0f - reduction) * (1.0f - ceDef));
		return mult;
	}

	/**
	 * Art Martial Occulte (Clic gauche) : traînée de vent légère sur toute la portée + dégâts de zone.
	 */
	public static void handlePunchSweep(ServerPlayer player) {
		if (!has(player, ID_SORCERER_COMBAT)) {
			return;
		}
		markCombatActivity(player);
		ServerLevel level = player.level();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 origin = player.getEyePosition();
		// Wide horizontal crescent right in front of the player (short forward reach, wide arc)
		double forwardBase = 2.05;
		double halfArcWidth = 2.45;
		Vec3 rawRight = look.cross(new Vec3(0.0, 1.0, 0.0));
		Vec3 right = rawRight.lengthSqr() > 1.0e-4 ? rawRight.normalize() : new Vec3(1.0, 0.0, 0.0);

		Set<LivingEntity> hitTargets = new LinkedHashSet<>();
		int steps = 7;
		for (int i = 0; i < steps; i++) {
			double u = (i / (double) (steps - 1)) * 2.0 - 1.0; // -1.0 (left) -> +1.0 (right)
			double dist = forwardBase - 0.55 * (u * u);
			double lateral = u * halfArcWidth;
			Vec3 stepPos = origin.add(look.scale(dist)).add(right.scale(lateral)).add(0.0, -0.22, 0.0);

			level.sendParticles(ParticleTypes.CLOUD, stepPos.x, stepPos.y, stepPos.z, 1, 0.04, 0.04, 0.04, 0.012);
			if (i == 3) {
				level.sendParticles(ParticleTypes.SWEEP_ATTACK, stepPos.x, stepPos.y, stepPos.z, 1, 0.05, 0.05, 0.05, 0.0);
			}

			AABB segBox = new AABB(stepPos, stepPos).inflate(0.85, 1.0, 0.85);
			hitTargets.addAll(level.getEntitiesOfClass(LivingEntity.class, segBox,
				e -> e != player && e.isAlive() && !e.isAlliedTo(player)));
		}

		Vec3 soundPos = origin.add(look.scale(1.6));
		level.playSound(null, soundPos.x, soundPos.y, soundPos.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.2f);

		float punchDmg = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		for (LivingEntity target : hitTargets) {
			target.hurtServer(level, player.damageSources().playerAttack(player), punchDmg * 0.75f);
			target.push(look.x * 0.55, 0.18, look.z * 0.55);
		}
	}

	public static void setBlocking(ServerPlayer player, boolean blocking) {
		if (blocking && has(player, ID_SORCERER_COMBAT)) {
			BLOCKING_PLAYERS.add(player.getUUID());
		} else {
			BLOCKING_PLAYERS.remove(player.getUUID());
		}
		refreshAttributes(player);
	}

	/**
	 * Dash (3 blocs), Dash+ (5 blocs) et Saut Latéral (rebond mural enchaînable).
	 */
	public static void handleDash(ServerPlayer player, boolean nearWall) {
		if (!has(player, ID_DASH_1)) {
			return;
		}
		UUID id = player.getUUID();
		long now = player.level().getGameTime();
		boolean wallLeap = nearWall && has(player, ID_WALL_LEAP);

		// Saut Latéral permet d'enchaîner près des blocs sans attendre le cooldown de 2s
		if (!wallLeap && now < DASH_COOLDOWN_UNTIL.getOrDefault(id, 0L)) {
			return;
		}
		if (!wallLeap) {
			DASH_COOLDOWN_UNTIL.put(id, now + 40L); // 2 secondes
		}

		double speed = has(player, ID_DASH_2) ? 1.65 : 1.15; // 5 blocs vs 3 blocs
		if (wallLeap) {
			speed *= 1.45;
		}
		Vec3 dir = player.getLookAngle().normalize();
		player.setDeltaMovement(dir.x * speed, Math.max(0.28, dir.y * speed + 0.18), dir.z * speed);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
		player.resetFallDistance();
		FALL_IMMUNE_UNTIL.put(id, now + 45L);

		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5, player.getZ(),
			wallLeap ? 14 : 8, 0.3, 0.2, 0.3, 0.08);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
			SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.9f, wallLeap ? 1.35f : 1.1f);
	}

	/**
	 * Onde de Choc (10 dmg sur 10 blocs) & Onde Massique (piqué aérien sans dégât de chute).
	 */
	public static void handleShockwaveInput(ServerPlayer player, boolean slamDown) {
		if (!has(player, ID_SHOCKWAVE)) {
			return;
		}
		UUID id = player.getUUID();
		long now = player.level().getGameTime();
		if (slamDown && has(player, ID_MASS_WAVE) && !player.onGround()) {
			double estHeight = Math.max(2.0, player.fallDistance + 4.0);
			PENDING_SLAM_HEIGHT.put(id, estHeight);
			FALL_IMMUNE_UNTIL.put(id, now + 60L);
			player.setDeltaMovement(player.getDeltaMovement().x * 0.4, -2.5, player.getDeltaMovement().z * 0.4);
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
			return;
		}
		if (now < SHOCKWAVE_COOLDOWN_UNTIL.getOrDefault(id, 0L)) {
			return;
		}
		SHOCKWAVE_COOLDOWN_UNTIL.put(id, now + 60L);
		emitShockwave(player, 10.0, 10.0f);
	}

	private static void emitShockwave(ServerPlayer player, double radius, float damage) {
		markCombatActivity(player);
		ServerLevel level = player.level();
		Vec3 center = player.position();

		for (int i = 0; i < 18; i++) {
			double angle = (Math.PI * 2.0 * i) / 18.0;
			double px = center.x + Math.cos(angle) * (radius * 0.65);
			double pz = center.z + Math.sin(angle) * (radius * 0.65);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
				px, center.y + 0.15, pz, 1, 0.12, 0.08, 0.12, 0.08);
		}
		level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0f, 0.9f);

		AABB area = new AABB(center, center).inflate(radius, 3.5, radius);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive())) {
			double dist = target.position().distanceTo(center);
			if (dist <= radius) {
				target.hurtServer(level, player.damageSources().playerAttack(player), damage);
				Vec3 push = target.position().subtract(center).normalize();
				target.push(push.x * 1.1, 0.45, push.z * 1.1);
			}
		}
	}

	public static void tickServer(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();

			// Onde Massique : déclenche à l'atterrissage
			Double slamHeight = PENDING_SLAM_HEIGHT.get(id);
			if (slamHeight != null && player.onGround()) {
				PENDING_SLAM_HEIGHT.remove(id);
				player.resetFallDistance();
				float scaledDmg = (float) Math.min(30.0, 10.0 + slamHeight * 1.25);
				double scaledRadius = Math.min(16.0, 10.0 + slamHeight * 0.35);
				emitShockwave(player, scaledRadius, scaledDmg);
			}

			// Dernier espoir : décompte 30s puis mort certaine
			Integer lh = LAST_HOPE_TICKS.get(id);
			if (lh != null) {
				if (lh <= 1) {
					LAST_HOPE_TICKS.remove(id);
					refreshAttributes(player);
					player.kill(player.level());
				} else {
					LAST_HOPE_TICKS.put(id, lh - 1);
					if (lh % 20 == 0) {
						player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§cLast Breath: " + (lh / 20) + "s")));
					}
				}
			}

			// Rafraîchit Adrénaline toutes les secondes
			if (player.level().getGameTime() % 20 == 0 && has(player, ID_ADRENALINE)) {
				refreshAttributes(player);
			}
		}
	}

	public static void markCombatActivity(ServerPlayer player) {
		UUID id = player.getUUID();
		long now = player.level().getGameTime();
		long last = LAST_COMBAT_TICK.getOrDefault(id, -9999L);
		if (now - last > 240L) { // Plus de 12s hors combat => redémarre le compteur
			COMBAT_START_TICK.put(id, now);
		}
		LAST_COMBAT_TICK.put(id, now);
	}

	public static float getAdrenalineFactor(ServerPlayer player) {
		if (!has(player, ID_ADRENALINE)) return 0.0f;
		UUID id = player.getUUID();
		long now = player.level().getGameTime();
		long last = LAST_COMBAT_TICK.getOrDefault(id, -9999L);
		if (now - last > 240L) return 0.0f;
		long duration = now - COMBAT_START_TICK.getOrDefault(id, now);
		if (duration < 2400L) return 0.0f; // Commence après 2 minutes (2400 ticks)
		return Math.min(1.0f, (duration - 2400L) / 1200.0f);
	}

	public static void refreshAttributes(ServerPlayer player) {
		UUID id = player.getUUID();

		// Force : +2 (3 dmg) / +4 (5 dmg) / +9 (10 dmg)
		double forceBonus = has(player, ID_FORCE_3) ? 9.0 : (has(player, ID_FORCE_2) ? 4.0 : (has(player, ID_FORCE_1) ? 2.0 : 0.0));
		applyModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), MOD_FORCE, forceBonus, AttributeModifier.Operation.ADD_VALUE);

		// Vitalité : +10 (30 HP) / +20 (40 HP) / +30 (50 HP) / +40 (60 HP)
		double hpBonus = has(player, ID_VITALITY_4) ? 40.0 : (has(player, ID_VITALITY_3) ? 30.0 : (has(player, ID_VITALITY_2) ? 20.0 : (has(player, ID_VITALITY_1) ? 10.0 : 0.0)));
		applyModifier(player.getAttribute(Attributes.MAX_HEALTH), MOD_VITALITY, hpBonus, AttributeModifier.Operation.ADD_VALUE);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}

		// Agilité (+10% vitesse) & ralentissement léger pendant la parade
		double speedMult = has(player, ID_AGILITY) ? 0.10 : 0.0;
		if (BLOCKING_PLAYERS.contains(id)) speedMult -= 0.25;
		applyModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOD_SPEED, speedMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

		// Saut+ (+50%) & Saut++ (5 blocs)
		double jumpMult = has(player, ID_JUMP_2) ? 1.28 : (has(player, ID_JUMP_1) ? 0.50 : 0.0);
		double safeFall = has(player, ID_JUMP_2) ? 6.0 : (has(player, ID_JUMP_1) ? 2.5 : 0.0);
		applyModifier(player.getAttribute(Attributes.JUMP_STRENGTH), MOD_JUMP, jumpMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		applyModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), MOD_SAFE_FALL, safeFall, AttributeModifier.Operation.ADD_VALUE);

		// Sorcerer Combat : +1.5 portée de poing
		double reach = 0.0;
		applyModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), MOD_REACH, reach, AttributeModifier.Operation.ADD_VALUE);

		// Adrénaline (+35% dégâts max après 2 min)
		applyModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), MOD_ADRENALINE_DMG, getAdrenalineFactor(player) * 0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

		// Dernier espoir (+50% dégâts & +50% vitesse)
		boolean lh = isLastHopeActive(id);
		applyModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), MOD_LAST_HOPE_DMG, lh ? 0.50 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		applyModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOD_LAST_HOPE_SPD, lh ? 0.50 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void applyModifier(AttributeInstance instance, Identifier id, double value, AttributeModifier.Operation op) {
		if (instance == null) return;
		instance.removeModifier(id);
		if (Math.abs(value) > 1.0e-5) {
			instance.addTransientModifier(new AttributeModifier(id, value, op));
		}
	}

	public static boolean isLastHopeActive(UUID playerId) {
		return LAST_HOPE_TICKS.getOrDefault(playerId, 0) > 0;
	}

	public static int getLastHopeTicksLeft(UUID playerId) {
		return LAST_HOPE_TICKS.getOrDefault(playerId, 0);
	}

	private static boolean has(ServerPlayer player, String nodeId) {
		return PlayerSkillTreeManager.hasSkill(player, CAT, nodeId);
	}

	public static void forget(UUID playerId) {
		BLOCKING_PLAYERS.remove(playerId);
		DASH_COOLDOWN_UNTIL.remove(playerId);
		FALL_IMMUNE_UNTIL.remove(playerId);
		SHOCKWAVE_COOLDOWN_UNTIL.remove(playerId);
		PENDING_SLAM_HEIGHT.remove(playerId);
		COMBAT_START_TICK.remove(playerId);
		LAST_COMBAT_TICK.remove(playerId);
		LAST_HOPE_TICKS.remove(playerId);
		LAST_HOPE_COOLDOWN_UNTIL.remove(playerId);
	}
}
