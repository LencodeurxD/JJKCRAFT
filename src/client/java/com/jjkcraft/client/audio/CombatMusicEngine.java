package com.jjkcraft.client.audio;

import com.jjkcraft.client.combat.ClientSpellChannelState;
import com.jjkcraft.client.combat.DomainClientState;
import com.jjkcraft.client.combat.ImpactFrameState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Moteur de musique dynamique à 2 parties pour JJKCRAFT (Fabric 26.3).
 *
 * Règles strictes :
 * - Survie uniquement (!player.isCreative() && !player.isSpectator()) : jamais en Créatif.
 * - Déclenché uniquement quand le joueur attaque / inflige des dégâts ou se fait attaquer (Mode Combat ON ou OFF).
 * - L'intensité est pilotée par les dégâts infligés et subis (le nombre de mobs n'a qu'un impact mineur).
 * - Hystérésis + durée minimale pour des transitions propres sans bascules chaotiques.
 * - Territoire : coupe totalement la musique de combat (0 %).
 */
public final class CombatMusicEngine {
	public enum Phase {
		CALM,
		COMBAT_NORMAL,
		COMBAT_EPIC,
		DOMAIN_OVERRIDE
	}

	// Paramètres générés depuis JJKCRAFT Audio Studio
	public static final float STANDBY_FLOOR = 0.240f;
	public static final float NORMAL_THRESHOLD = 0.160f;
	public static final float EPIC_THRESHOLD = 0.560f;
	public static final float EPIC_HYSTERESIS = 0.16f;
	public static final long MIN_EPIC_DWELL_MS = 4500L;
	public static final long COMBAT_IDLE_TIMEOUT_MS = 10000L;
	public static final float TENSION_DECAY_PER_SEC = 0.055f;
	public static final float FADE_SPEED_UP = 1.150f;
	public static final float FADE_SPEED_DOWN = 0.720f;
	public static final float DOMAIN_DUCK_LEVEL = 0.000f;
	public static final float IMPACT_DUCK_STRENGTH = 0.650f;
	public static final float LOW_HP_BOOST = 0.240f;
	public static final float MASTER_VOLUME = 0.850f;

	private static final double ENTITY_SCAN_RADIUS = 30.0;
	private static final Map<CombatMusicLayer, CombatMusicLayerSound> ACTIVE_LAYERS = new EnumMap<>(CombatMusicLayer.class);
	private static final Map<Integer, Float> TRACKED_ENTITY_HEALTH = new HashMap<>();
	private static final Map<Integer, Integer> TRACKED_ENTITY_HURT = new HashMap<>();
	private static final Map<Integer, Long> RECENT_ATTACKED_TARGETS = new HashMap<>();

	private static Phase currentPhase = Phase.CALM;
	private static long phaseEnteredMs = 0L;
	private static float smoothedIntensity = 0.0f;
	private static float duckGain = 1.0f;

	private static float damageDealtPool = 0.0f;
	private static float damageTakenPool = 0.0f;
	private static long lastDamageDealtMs = 0L;
	private static long lastDamageTakenMs = 0L;
	private static long lastCombatInteractionMs = 0L;
	private static long lastOffensiveActionMs = 0L;

	private static LocalPlayer lastTrackedPlayer = null;
	private static float lastKnownHealth = -1.0f;
	private static int lastPlayerHurtTime = 0;
	private static int scanCooldownTicks = 0;
	private static int cachedHostiles = 0;
	private static boolean cachedBossEngaged = false;

	private CombatMusicEngine() {}

	/** Appelé sur AttackEntityCallback quand le joueur (Survie) frappe une entité (Mode Combat ON ou OFF). */
	public static void notifyPlayerAttack(LivingEntity target) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isCreative() || client.player.isSpectator() || target == null) {
			return;
		}
		long now = System.currentTimeMillis();
		RECENT_ATTACKED_TARGETS.put(target.getId(), now);
		lastOffensiveActionMs = now;
		lastCombatInteractionMs = now;
		if (target.hurtTime <= 2) {
			damageDealtPool = Mth.clamp(Math.max(damageDealtPool, 3.0f), 0.0f, 45.0f);
			lastDamageDealtMs = now;
		}
		if (target.getMaxHealth() >= 100.0f) {
			cachedBossEngaged = true;
		}
	}

	/** Ouvre une fenêtre d'attribution pour les sorts offensifs (ne démarre pas la musique sans coup/dégât). */
	public static void notifyOffensiveSpell(boolean heavySpell) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isCreative() || client.player.isSpectator()) {
			return;
		}
		lastOffensiveActionMs = System.currentTimeMillis();
		if (heavySpell && isInActiveCombat(lastOffensiveActionMs)) {
			damageDealtPool = Mth.clamp(damageDealtPool + 8.0f, 0.0f, 45.0f);
			lastDamageDealtMs = lastOffensiveActionMs;
			lastCombatInteractionMs = lastOffensiveActionMs;
		}
	}

	public static Phase getCurrentPhase() {
		return currentPhase;
	}

	public static float getSmoothedIntensity() {
		return smoothedIntensity;
	}

	private static boolean isInActiveCombat(long now) {
		return (lastCombatInteractionMs > 0L && (now - lastCombatInteractionMs) < COMBAT_IDLE_TIMEOUT_MS)
			|| damageDealtPool > 0.5f
			|| damageTakenPool > 0.5f;
	}

	private static void onPlayerDamaged(float amount, long now) {
		float clamped = Mth.clamp(amount, 1.5f, 30.0f);
		damageTakenPool = Mth.clamp(damageTakenPool + clamped, 0.0f, 30.0f);
		lastDamageTakenMs = now;
		lastCombatInteractionMs = now;
	}

	private static void onPlayerDealtDamage(float amount, LivingEntity target, long now) {
		float clamped = Mth.clamp(amount, 1.0f, 40.0f);
		damageDealtPool = Mth.clamp(damageDealtPool + clamped, 0.0f, 45.0f);
		lastDamageDealtMs = now;
		lastCombatInteractionMs = now;
		if (target != null && target.getMaxHealth() >= 100.0f) {
			cachedBossEngaged = true;
		}
	}

	private static void clearCombatState() {
		damageDealtPool = 0.0f;
		damageTakenPool = 0.0f;
		lastDamageDealtMs = 0L;
		lastDamageTakenMs = 0L;
		lastCombatInteractionMs = 0L;
		lastOffensiveActionMs = 0L;
		cachedBossEngaged = false;
		cachedHostiles = 0;
		RECENT_ATTACKED_TARGETS.clear();
		TRACKED_ENTITY_HEALTH.clear();
		TRACKED_ENTITY_HURT.clear();
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null) {
			reset(client);
			return;
		}
		if (client.isPaused()) {
			return;
		}

		LocalPlayer player = client.player;
		long now = System.currentTimeMillis();
		float dt = 0.05f;

		if (player != lastTrackedPlayer) {
			lastTrackedPlayer = player;
			lastKnownHealth = player.getHealth();
			lastPlayerHurtTime = player.hurtTime;
			clearCombatState();
		}

		boolean inDomain = (DomainClientState.isLocalSukunaDomain() && DomainClientState.isLocalDomainActive())
			|| DomainClientState.isAnySukunaDomainActive()
			|| DomainClientState.isPlayerInsideVoidDomain();

		boolean inSurvival = !player.isCreative() && !player.isSpectator();

		if (!inSurvival) {
			// Jamais de musique de combat en Créatif ou Spectateur
			clearCombatState();
			lastKnownHealth = player.getHealth();
			lastPlayerHurtTime = player.hurtTime;
		} else {
			// 1) Dégâts subis par le joueur
			float hp = player.getHealth();
			if (lastKnownHealth >= 0.0f && hp < lastKnownHealth - 0.15f) {
				onPlayerDamaged(lastKnownHealth - hp, now);
			} else if (player.hurtTime > lastPlayerHurtTime && player.hurtTime > 0) {
				onPlayerDamaged(2.0f, now);
			}
			lastKnownHealth = hp;
			lastPlayerHurtTime = player.hurtTime;

			// Canalisation ou arc tendu -> fenêtre d'attribution offensive
			if (ClientSpellChannelState.isLocalChanneling() || player.isUsingItem()) {
				lastOffensiveActionMs = now;
			}

			// 2) Suivi des dégâts infligés aux entités proches (toutes les 2 ticks = 0.1s)
			if (scanCooldownTicks-- <= 0) {
				scanCooldownTicks = 2;
				scanCombatEntities(client, player, now);
			}

			// Décroissance douce des jauges de dégâts
			if (now - lastDamageDealtMs > 2500L && damageDealtPool > 0.0f) {
				damageDealtPool = Math.max(0.0f, damageDealtPool - 2.2f * dt);
			}
			if (now - lastDamageTakenMs > 3000L && damageTakenPool > 0.0f) {
				damageTakenPool = Math.max(0.0f, damageTakenPool - 1.9f * dt);
			}
		}

		boolean inActiveCombat = inSurvival && isInActiveCombat(now);
		float targetIntensity = computeTargetIntensity(player, inSurvival, inActiveCombat, inDomain);

		if (!inSurvival && !inDomain) {
			smoothedIntensity = Math.max(0.0f, smoothedIntensity - Math.max(0.45f, TENSION_DECAY_PER_SEC * 8.0f) * dt);
		} else if (targetIntensity >= smoothedIntensity) {
			smoothedIntensity = Mth.clamp(smoothedIntensity + Math.min(targetIntensity - smoothedIntensity, 0.95f * dt), 0.0f, 1.0f);
		} else {
			smoothedIntensity = Math.max(targetIntensity, smoothedIntensity - TENSION_DECAY_PER_SEC * dt);
		}

		Phase nextPhase = resolvePhase(smoothedIntensity, inSurvival, inActiveCombat, inDomain, now);
		if (nextPhase != currentPhase) {
			currentPhase = nextPhase;
			phaseEnteredMs = now;
		}

		// Ducking sidechain sur Impact Frame / Hollow Purple
		boolean impactActive = ImpactFrameState.isActive() || ImpactFrameState.isPurpleFreezeActive();
		float targetDuck = impactActive ? (1.0f - IMPACT_DUCK_STRENGTH) : 1.0f;
		duckGain += (targetDuck - duckGain) * (impactActive ? 0.5f : 0.22f);

		SoundManager soundManager = client.getSoundManager();
		cleanupFinishedLayers(soundManager);

		if ((currentPhase == Phase.CALM || inDomain) && ACTIVE_LAYERS.isEmpty()) {
			return;
		}

		if (currentPhase == Phase.COMBAT_NORMAL || currentPhase == Phase.COMBAT_EPIC) {
			client.getMusicManager().stopPlaying();
		}

		applyLayerVolumes(soundManager, currentPhase, smoothedIntensity, duckGain, inDomain);
	}

	private static void scanCombatEntities(Minecraft client, LocalPlayer player, long now) {
		RECENT_ATTACKED_TARGETS.entrySet().removeIf(entry -> (now - entry.getValue()) > 8000L);

		AABB box = player.getBoundingBox().inflate(ENTITY_SCAN_RADIUS);
		List<LivingEntity> livingEntities = client.level.getEntitiesOfClass(
			LivingEntity.class,
			box,
			entity -> entity != player && entity.isAlive()
		);

		Set<Integer> seenIds = new HashSet<>(livingEntities.size());
		int hostiles = 0;
		LivingEntity lastHurtMob = player.getLastHurtMob();
		boolean recentOffense = (now - lastOffensiveActionMs) < 5500L;

		for (LivingEntity e : livingEntities) {
			int id = e.getId();
			seenIds.add(id);
			float curHp = e.getHealth();
			int curHurt = e.hurtTime;

			if (e instanceof Enemy) {
				hostiles++;
			}

			Float prevHp = TRACKED_ENTITY_HEALTH.put(id, curHp);
			Integer prevHurt = TRACKED_ENTITY_HURT.put(id, curHurt);

			boolean directlyAttributed = (e == lastHurtMob) || RECENT_ATTACKED_TARGETS.containsKey(id);
			boolean spellAttributed = recentOffense && (!e.isOnFire() || (now - lastOffensiveActionMs) < 2500L);

			if (prevHp != null && curHp < prevHp - 0.15f && (directlyAttributed || spellAttributed)) {
				onPlayerDealtDamage(prevHp - curHp, e, now);
			} else if (prevHurt != null && curHurt > prevHurt && curHurt > 0 && directlyAttributed) {
				onPlayerDealtDamage(4.0f, e, now);
			}
		}

		TRACKED_ENTITY_HEALTH.keySet().retainAll(seenIds);
		TRACKED_ENTITY_HURT.keySet().retainAll(seenIds);
		cachedHostiles = hostiles;
		if (!isInActiveCombat(now)) {
			cachedBossEngaged = false;
		}
	}

	private static float computeTargetIntensity(
		LocalPlayer player,
		boolean inSurvival,
		boolean inActiveCombat,
		boolean inDomain
	) {
		if (inDomain) {
			return 1.0f;
		}
		if (!inSurvival || !inActiveCombat) {
			return 0.0f;
		}

		float score = STANDBY_FLOOR;
		if (damageDealtPool > 0.5f) {
			score += Math.min(0.46f, damageDealtPool / 36.0f);
		}
		if (damageTakenPool > 0.5f) {
			score += Math.min(0.48f, damageTakenPool / 24.0f);
		}

		float hpRatio = player.getHealth() / Math.max(1.0f, player.getMaxHealth());
		if (hpRatio < 0.35f) {
			score += LOW_HP_BOOST * ((0.35f - Math.max(0.0f, hpRatio)) / 0.35f);
		}
		if (cachedBossEngaged) {
			score += 0.18f;
		}
		// Le nombre de mobs a un poids très faible et uniquement pendant un combat réel
		if (cachedHostiles > 1) {
			score += Math.min(0.08f, (cachedHostiles - 1) * 0.025f);
		}
		return Mth.clamp(score, 0.0f, 1.0f);
	}

	private static Phase resolvePhase(
		float intensity,
		boolean inSurvival,
		boolean inActiveCombat,
		boolean inDomain,
		long now
	) {
		if (inDomain) return Phase.DOMAIN_OVERRIDE;
		if (!inSurvival) return Phase.CALM;
		if (!inActiveCombat && intensity < 0.08f) return Phase.CALM;

		if (currentPhase == Phase.COMBAT_EPIC) {
			if (!inActiveCombat) {
				return intensity < 0.08f ? Phase.CALM : Phase.COMBAT_EPIC;
			}
			float exitEpic = Math.max(NORMAL_THRESHOLD + 0.05f, EPIC_THRESHOLD - EPIC_HYSTERESIS);
			if (intensity >= exitEpic || (now - phaseEnteredMs) < MIN_EPIC_DWELL_MS) {
				return Phase.COMBAT_EPIC;
			}
			return Phase.COMBAT_NORMAL;
		}

		if (inActiveCombat && intensity >= EPIC_THRESHOLD) return Phase.COMBAT_EPIC;
		if (inActiveCombat || intensity >= NORMAL_THRESHOLD) return Phase.COMBAT_NORMAL;
		return Phase.CALM;
	}

	private static void applyLayerVolumes(
		SoundManager soundManager,
		Phase phase,
		float intensity,
		float duck,
		boolean inDomain
	) {
		float normalTarget = 0.0f;
		float epicTarget = 0.0f;

		if (inDomain || phase == Phase.DOMAIN_OVERRIDE) {
			// Musique de combat totalement silencieuse : seule la musique du Territoire joue
			normalTarget = 0.0f;
			epicTarget = 0.0f;
		} else if (phase == Phase.COMBAT_EPIC) {
			epicTarget = Mth.clamp(0.88f + intensity * 0.12f, 0.85f, 1.0f);
		} else if (phase == Phase.COMBAT_NORMAL) {
			normalTarget = Mth.clamp(0.80f + intensity * 0.15f, 0.78f, 0.95f);
		}

		updateLayer(soundManager, CombatMusicLayer.COMBAT_NORMAL, normalTarget * duck * MASTER_VOLUME);
		updateLayer(soundManager, CombatMusicLayer.COMBAT_EPIC, epicTarget * duck * MASTER_VOLUME);
	}

	private static void updateLayer(SoundManager soundManager, CombatMusicLayer layer, float targetVolume) {
		CombatMusicLayerSound sound = ACTIVE_LAYERS.get(layer);
		if (targetVolume > 0.005f) {
			if (sound == null) {
				float startVol = Math.min(targetVolume, 0.08f);
				CombatMusicLayerSound instance = new CombatMusicLayerSound(
					layer.soundEvent(),
					startVol,
					FADE_SPEED_UP,
					FADE_SPEED_DOWN
				);
				instance.setTargetVolume(targetVolume);
				ACTIVE_LAYERS.put(layer, instance);
				soundManager.play(instance);
			} else {
				sound.setTargetVolume(targetVolume);
			}
		} else if (sound != null) {
			sound.setTargetVolume(0.0f);
			if (sound.getCurrentVolume() <= 0.005f) {
				sound.requestStop();
				soundManager.stop(sound);
				ACTIVE_LAYERS.remove(layer);
			}
		}
	}

	private static void cleanupFinishedLayers(SoundManager soundManager) {
		Iterator<Map.Entry<CombatMusicLayer, CombatMusicLayerSound>> it = ACTIVE_LAYERS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<CombatMusicLayer, CombatMusicLayerSound> entry = it.next();
			CombatMusicLayerSound sound = entry.getValue();
			if (sound.isStopped() || (sound.getAgeMs() > 500L && !soundManager.isActive(sound))) {
				it.remove();
			}
		}
	}

	private static void stopAllLayers(SoundManager soundManager) {
		for (CombatMusicLayerSound sound : ACTIVE_LAYERS.values()) {
			sound.requestStop();
			soundManager.stop(sound);
		}
		ACTIVE_LAYERS.clear();
	}

	public static void reset(Minecraft client) {
		if (client != null) {
			stopAllLayers(client.getSoundManager());
		}
		currentPhase = Phase.CALM;
		phaseEnteredMs = 0L;
		smoothedIntensity = 0.0f;
		duckGain = 1.0f;
		lastTrackedPlayer = null;
		lastKnownHealth = -1.0f;
		lastPlayerHurtTime = 0;
		clearCombatState();
	}
}
