package com.jjkcraft.skilltree;

import com.jjkcraft.JjkcraftMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Implémentation serveur des 9 upgrades d'Énergie Occulte :
 * - Éveil Occulte (100 CE de base + vision des Fléaux)
 * - Réserve (200), Réserve+ (300), Réserve++ (500)
 * - Contrôle (+30% dégâts/défense/vitesse, -2 CE/s) & Contrôle+ (+60%, -4 CE/s)
 * - Projection (+2 blocs de portée en mêlée)
 * - Black Flash (10% de chance -> x3 dégâts + effets spéciaux)
 * - Territoire simple (zone 3x3x3 bloquant les territoires adverses +50% capacités)
 */
public final class OccultEnergyMechanics {
	private static final String CAT = "occult_energy";

	public static final String ID_AWAKENING = "oe_awakening";
	public static final String ID_CONTROL_1 = "nouveau_sort";
	public static final String ID_CONTROL_2 = "nouveau_sort_2";
	public static final String ID_RESERVE_1 = "nouveau_sort_3";
	public static final String ID_RESERVE_2 = "nouveau_sort_4";
	public static final String ID_BLACK_FLASH = "nouveau_sort_5";
	public static final String ID_SIMPLE_DOMAIN = "nouveau_sort_6";
	public static final String ID_RESERVE_3 = "nouveau_sort_7";
	public static final String ID_PROJECTION = "nouveau_sort_8";

	private static final Identifier MOD_CE_DMG = JjkcraftMod.id("ce_control_dmg");
	private static final Identifier MOD_CE_SPD = JjkcraftMod.id("ce_control_spd");
	private static final Identifier MOD_CE_REACH = JjkcraftMod.id("ce_projection_reach");
	private static final Identifier MOD_SD_DMG = JjkcraftMod.id("ce_simple_domain_dmg");

	private static final Map<UUID, Double> CURRENT_CE = new ConcurrentHashMap<>();
	private static final Set<UUID> CONTROL_ACTIVE = ConcurrentHashMap.newKeySet();
	private static final Map<UUID, Vec3> SIMPLE_DOMAIN_ANCHOR = new ConcurrentHashMap<>();

	private OccultEnergyMechanics() {}

	public static double getMaxCe(UUID playerId) {
		if (!PlayerSkillTreeManager.hasSkill(playerId, CAT, ID_AWAKENING)) return 0.0;
		if (PlayerSkillTreeManager.hasSkill(playerId, CAT, ID_RESERVE_3)) return 500.0;
		if (PlayerSkillTreeManager.hasSkill(playerId, CAT, ID_RESERVE_2)) return 300.0;
		if (PlayerSkillTreeManager.hasSkill(playerId, CAT, ID_RESERVE_1)) return 200.0;
		return 100.0;
	}

	public static double getCurrentCe(UUID playerId) {
		return CURRENT_CE.getOrDefault(playerId, getMaxCe(playerId));
	}

	public static boolean isControlActive(UUID playerId) {
		return CONTROL_ACTIVE.contains(playerId);
	}

	public static boolean isSimpleDomainActive(UUID playerId) {
		return SIMPLE_DOMAIN_ANCHOR.containsKey(playerId);
	}

	/**
	 * À appeler dans DomainExpansionManager / MalevolentShrineManager :
	 * protège le joueur s'il est dans son Territoire simple (zone 3x3x3).
	 */
	public static boolean isProtectedBySimpleDomain(ServerPlayer player) {
		Vec3 anchor = SIMPLE_DOMAIN_ANCHOR.get(player.getUUID());
		if (anchor == null) return false;
		return Math.abs(player.getX() - anchor.x) <= 1.5
			&& Math.abs(player.getY() - anchor.y) <= 1.5
			&& Math.abs(player.getZ() - anchor.z) <= 1.5;
	}

	public static float getControlDefenseReduction(UUID playerId) {
		if (!CONTROL_ACTIVE.contains(playerId)) return 0.0f;
		return PlayerSkillTreeManager.hasSkill(playerId, CAT, ID_CONTROL_2) ? 0.60f : 0.30f;
	}

	public static float getInnatePowerMultiplier(ServerPlayer player) {
		return isProtectedBySimpleDomain(player) ? 1.50f : 1.0f;
	}

	public static void toggleControl(ServerPlayer player) {
		UUID id = player.getUUID();
		if (!PlayerSkillTreeManager.hasSkill(player, CAT, ID_CONTROL_1)) return;
		if (CONTROL_ACTIVE.remove(id)) {
			player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§7Maîtrise du Flux désactivée")));
		} else if (getCurrentCe(id) > 1.0) {
			CONTROL_ACTIVE.add(id);
			player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§bMaîtrise du Flux activée")));
		}
		refreshAttributes(player);
		PlayerSkillTreeManager.syncToPlayer(player);
	}

	public static void toggleSimpleDomain(ServerPlayer player) {
		UUID id = player.getUUID();
		if (!PlayerSkillTreeManager.hasSkill(player, CAT, ID_SIMPLE_DOMAIN)) return;
		if (SIMPLE_DOMAIN_ANCHOR.remove(id) != null) {
			player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§7Territoire Simple dissipé")));
		} else if (getCurrentCe(id) >= 5.0) {
			SIMPLE_DOMAIN_ANCHOR.put(id, player.position());
			player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§bTerritoire Simple déployé (3×3×3)")));
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.4f);
		}
		refreshAttributes(player);
		PlayerSkillTreeManager.syncToPlayer(player);
	}

	/**
	 * Rayon Noir / Black Flash (10% chance -> x3 dégâts + effets spéciaux) sur attaque mêlée.
	 */
	public static float onMeleeAttackDamage(ServerPlayer attacker, LivingEntity target, float baseDamage) {
		UUID id = attacker.getUUID();
		if (PlayerSkillTreeManager.hasSkill(attacker, CAT, ID_PROJECTION) && CONTROL_ACTIVE.contains(id)) {
			attacker.level().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
				target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
				6, 0.25, 0.25, 0.25, 0.04);
		}
		if (PlayerSkillTreeManager.hasSkill(attacker, CAT, ID_BLACK_FLASH)
				&& attacker.level().getRandom().nextFloat() < 0.10f) {
			ServerLevel level = attacker.level();
			level.sendParticles(ParticleTypes.CRIMSON_SPORE, target.getX(), target.getY() + 1.0, target.getZ(), 24, 0.4, 0.5, 0.4, 0.15);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.45, 0.45, 0.45, 0.25);
			level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2f, 0.7f);
			attacker.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("§4§lRAYON NOIR ! (×3)")));
			CURRENT_CE.put(id, Math.min(getMaxCe(id), getCurrentCe(id) + 15.0));
			return baseDamage * 3.0f;
		}
		return baseDamage;
	}

	public static void onSkillUnlocked(ServerPlayer player, String categoryId, String nodeId) {
		if (CAT.equals(categoryId) && ID_AWAKENING.equals(nodeId)) {
			CURRENT_CE.put(player.getUUID(), 100.0);
		} else if (CAT.equals(categoryId)) {
			CURRENT_CE.put(player.getUUID(), getMaxCe(player.getUUID()));
		}
		refreshAttributes(player);
	}

	public static void tickServer(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			double max = getMaxCe(id);
			if (max <= 0.0) continue;

			double ce = CURRENT_CE.getOrDefault(id, max);
			if (CONTROL_ACTIVE.contains(id)) {
				double drainPerTick = PlayerSkillTreeManager.hasSkill(player, CAT, ID_CONTROL_2) ? 0.20 : 0.10; // 4/s ou 2/s
				ce -= drainPerTick;
				if (ce <= 0.0) {
					ce = 0.0;
					CONTROL_ACTIVE.remove(id);
					refreshAttributes(player);
				}
			} else {
				ce = Math.min(max, ce + 0.075); // +1.5 CE/s passif
			}

			Vec3 sdAnchor = SIMPLE_DOMAIN_ANCHOR.get(id);
			if (sdAnchor != null) {
				ce -= 0.15;
				if (ce <= 0.0 || !isProtectedBySimpleDomain(player)) {
					SIMPLE_DOMAIN_ANCHOR.remove(id);
					refreshAttributes(player);
				} else if (player.level().getGameTime() % 4 == 0) {
					ServerLevel level = player.level();
					for (int i = 0; i < 12; i++) {
						double a = (Math.PI * 2.0 * i) / 12.0;
						level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
							sdAnchor.x + Math.cos(a) * 1.5, sdAnchor.y + 0.1, sdAnchor.z + Math.sin(a) * 1.5,
							1, 0, 0, 0, 0);
					}
				}
			}

			CURRENT_CE.put(id, Math.max(0.0, ce));
			if (player.level().getGameTime() % 10 == 0) {
				PlayerSkillTreeManager.syncToPlayer(player);
			}
		}
	}

	public static void refreshAttributes(ServerPlayer player) {
		UUID id = player.getUUID();
		boolean ctrl = CONTROL_ACTIVE.contains(id);
		boolean ctrl2 = ctrl && PlayerSkillTreeManager.hasSkill(player, CAT, ID_CONTROL_2);
		double bonus = ctrl2 ? 0.60 : (ctrl ? 0.30 : 0.0);

		applyModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), MOD_CE_DMG, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		applyModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOD_CE_SPD, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

		double proj = (ctrl && PlayerSkillTreeManager.hasSkill(player, CAT, ID_PROJECTION)) ? 2.0 : 0.0;
		applyModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), MOD_CE_REACH, proj, AttributeModifier.Operation.ADD_VALUE);

		double sdBoost = isProtectedBySimpleDomain(player) ? 0.50 : 0.0;
		applyModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), MOD_SD_DMG, sdBoost, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void applyModifier(AttributeInstance inst, Identifier id, double value, AttributeModifier.Operation op) {
		if (inst == null) return;
		inst.removeModifier(id);
		if (Math.abs(value) > 1.0e-5) {
			inst.addTransientModifier(new AttributeModifier(id, value, op));
		}
	}

	public static void resetPlayer(ServerPlayer player) {
		UUID id = player.getUUID();
		CURRENT_CE.remove(id);
		CONTROL_ACTIVE.remove(id);
		SIMPLE_DOMAIN_ANCHOR.remove(id);
		refreshAttributes(player);
	}
}
