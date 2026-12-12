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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * Améliorations :
 * - Enveloppe globale à courbe perceptive (fade-in ~2.0 s, fade-out ~3.5 s jusqu'à 0 réel).
 * - Les 2 pistes (Normal & Épique) restent synchronisées pendant tout le combat
 *   avec crossfade à puissance constante (equal-power) sans coupure de rythme.
 * - Seuil Épique exigeant + temps de maintien + plafond AoE par tick :
 *   les combats normaux restent en Normal, l'Épique est réservé aux boss, situations critiques ou gros climax.
 */
public final class CombatMusicEngine {
	public enum Phase {
		CALM,
		COMBAT_NORMAL,
		COMBAT_EPIC,
		DOMAIN_OVERRIDE
	}

	public static final float FADE_IN_SPEED = 0.50f;
	public static final float FADE_OUT_SPEED = 0.28f;
	public static final float DOMAIN_FADE_OUT_SPEED = 1.60f;
	public static final float CREATIVE_FADE_OUT_SPEED = 1.10f;
	public static final float CROSSFADE_SPEED = 0.38f;
	public static final float LAYER_TRACK_SPEED = 3.00f;

	public static final float STANDBY_FLOOR = 0.120f;
	public static final float NORMAL_THRESHOLD = 0.100f;
	public static final float EPIC_THRESHOLD = 0.740f;
	public static final float EPIC_HYSTERESIS = 0.160f;
	public static final long MIN_EPIC_DWELL_MS = 6000L;
	public static final long EPIC_HOLD_REQUIRED_MS = 1200L;
	public static final long COMBAT_IDLE_TIMEOUT_MS = 8500L;
	public static final float INTENSITY_RISE_PER_SEC = 0.38f;
	public static final float TENSION_DECAY_PER_SEC = 0.075f;
	public static final float IMPACT_DUCK_STRENGTH = 0.650f;
	public static final float LOW_HP_BOOST = 0.280f;
	public static final float MASTER_VOLUME = 0.850f;

	private static final float DAMAGE_DEALT_CAP = 75.0f;
	private static final float DAMAGE_TAKEN_CAP = 32.0f;
	private static final float MAX_DEALT_PER_SCAN = 10.0f;
	private static final double ENTITY_SCAN_RADIUS = 30.0;

	private static final Map<CombatMusicLayer, CombatMusicLayerSound> ACTIVE_LAYERS = new EnumMap<>(CombatMusicLayer.class);
	private static final Map<Integer, Float> TRACKED_ENTITY_HEALTH = new HashMap<>();
	private static final Map<Integer, Integer> TRACKED_ENTITY_HURT = new HashMap<>();
	private static final Map<Integer, Long> RECENT_ATTACKED_TARGETS = new HashMap<>();
	private static final Map<Integer, Long> ENGAGED_BOSS_TARGETS = new HashMap<>();
	private static final Set<Integer> SCAN_SEEN_IDS = new HashSet<>();

	private static Phase currentPhase = Phase.CALM;
	private static long phaseEnteredMs = 0L;
	private static long epicAboveThresholdSinceMs = 0L;

	private static float smoothedIntensity = 0.0f;
	private static float musicEnvelope = 0.0f;
	private static float epicBlend = 0.0f;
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
	private static float activeBossMaxHealth = 0.0f;

	private CombatMusicEngine() {}

	/** Appelé sur AttackEntityCallback quand le joueur (Survie) frappe une entité. */
	public static void notifyPlayerAttack(LivingEntity target) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isCreative() || client.player.isSpectator() || target == null) {
			return;
		}
		long now = System.currentTimeMillis();
		RECENT_ATTACKED_TARGETS.put(target.getId(), now);
		lastOffensiveActionMs = now;
		lastCombatInteractionMs = now;
		if (target.hurtTime <= 2 && damageDealtPool < 1.0f) {
			damageDealtPool = 1.0f;
			lastDamageDealtMs = now;
		}
		if (target.getMaxHealth() >= 100.0f) {
			ENGAGED_BOSS_TARGETS.put(target.getId(), now);
			activeBossMaxHealth = Math.max(activeBossMaxHealth, target.getMaxHealth());
		}
	}

	/** Ouvre une fenêtre d'attribution pour les sorts offensifs (ne démarre pas la musique sans coup/dégât). */
	public static void notifyOffensiveSpell(boolean heavySpell) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isCreative() || client.player.isSpectator()) {
			return;
		}
		long now = System.currentTimeMillis();
		lastOffensiveActionMs = now;
		if (heavySpell && isInActiveCombat(now)) {
			damageDealtPool = Mth.clamp(damageDealtPool + 4.0f, 0.0f, DAMAGE_DEALT_CAP);
			lastDamageDealtMs = now;
			lastCombatInteractionMs = now;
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
		float clamped = Mth.clamp(amount, 1.0f, 24.0f);
		damageTakenPool = Mth.clamp(damageTakenPool + clamped, 0.0f, DAMAGE_TAKEN_CAP);
		lastDamageTakenMs = now;
		lastCombatInteractionMs = now;
	}

	private static void clearCombatState() {
		damageDealtPool = 0.0f;
		damageTakenPool = 0.0f;
		lastDamageDealtMs = 0L;
		lastDamageTakenMs = 0L;
		lastCombatInteractionMs = 0L;
		lastOffensiveActionMs = 0L;
		epicAboveThresholdSinceMs = 0L;
		activeBossMaxHealth = 0.0f;
		cachedHostiles = 0;
		RECENT_ATTACKED_TARGETS.clear();
		ENGAGED_BOSS_TARGETS.clear();
		TRACKED_ENTITY_HEALTH.clear();
		TRACKED_ENTITY_HURT.clear();
	}

	private static boolean isUsingRangedWeapon(LocalPlayer player) {
		if (!player.isUsingItem()) {
			return false;
		}
		ItemStack stack = player.getUseItem();
		return stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.TRIDENT);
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
			clearCombatState();
			lastKnownHealth = player.getHealth();
			lastPlayerHurtTime = player.hurtTime;
		} else {
			float hp = player.getHealth();
			if (lastKnownHealth >= 0.0f && hp < lastKnownHealth - 0.15f) {
				onPlayerDamaged(lastKnownHealth - hp, now);
			} else if (player.hurtTime > lastPlayerHurtTime && player.hurtTime > 0 && lastPlayerHurtTime == 0) {
				onPlayerDamaged(1.5f, now);
			}
			lastKnownHealth = hp;
			lastPlayerHurtTime = player.hurtTime;

			if (ClientSpellChannelState.isLocalChanneling() || isUsingRangedWeapon(player)) {
				lastOffensiveActionMs = now;
			}

			if (scanCooldownTicks-- <= 0) {
				scanCooldownTicks = 2;
				scanCombatEntities(client, player, now);
			}

			if (now - lastDamageDealtMs > 1800L && damageDealtPool > 0.0f) {
				damageDealtPool = Math.max(0.0f, damageDealtPool - 5.5f * dt);
			}
			if (now - lastDamageTakenMs > 2000L && damageTakenPool > 0.0f) {
				damageTakenPool = Math.max(0.0f, damageTakenPool - 4.2f * dt);
			}
		}

		boolean inActiveCombat = inSurvival && isInActiveCombat(now);
		float targetIntensity = computeTargetIntensity(player, inSurvival, inActiveCombat, inDomain);

		if (!inSurvival || inDomain) {
			smoothedIntensity = Math.max(0.0f, smoothedIntensity - 0.65f * dt);
		} else if (targetIntensity >= smoothedIntensity) {
			smoothedIntensity = Mth.clamp(
				smoothedIntensity + Math.min(targetIntensity - smoothedIntensity, INTENSITY_RISE_PER_SEC * dt),
				0.0f,
				1.0f
			);
		} else {
			smoothedIntensity = Math.max(targetIntensity, smoothedIntensity - TENSION_DECAY_PER_SEC * dt);
		}

		Phase nextPhase = resolvePhase(smoothedIntensity, inSurvival, inActiveCombat, inDomain, now);
		if (nextPhase != currentPhase) {
			currentPhase = nextPhase;
			phaseEnteredMs = now;
		}

		float targetEnvelope = 0.0f;
		if (!inDomain && inSurvival && (currentPhase == Phase.COMBAT_NORMAL || currentPhase == Phase.COMBAT_EPIC)) {
			long idleMs = lastCombatInteractionMs > 0L ? (now - lastCombatInteractionMs) : 0L;
			if (idleMs > 5500L && damageDealtPool < 1.0f && damageTakenPool < 1.0f) {
				float windDown = Mth.clamp((idleMs - 5500L) / (float) (COMBAT_IDLE_TIMEOUT_MS - 5500L), 0.0f, 1.0f);
				targetEnvelope = 1.0f - 0.22f * windDown;
			} else {
				targetEnvelope = 1.0f;
			}
		}

		float envSpeed;
		if (targetEnvelope >= musicEnvelope) {
			envSpeed = FADE_IN_SPEED;
		} else if (inDomain) {
			envSpeed = DOMAIN_FADE_OUT_SPEED;
		} else if (!inSurvival) {
			envSpeed = CREATIVE_FADE_OUT_SPEED;
		} else {
			envSpeed = FADE_OUT_SPEED;
		}
		musicEnvelope = moveToward(musicEnvelope, targetEnvelope, envSpeed * dt);

		if (currentPhase == Phase.COMBAT_EPIC) {
			epicBlend = moveToward(epicBlend, 1.0f, CROSSFADE_SPEED * dt);
		} else if (currentPhase == Phase.COMBAT_NORMAL) {
			epicBlend = moveToward(epicBlend, 0.0f, CROSSFADE_SPEED * dt);
		}

		boolean impactActive = ImpactFrameState.isActive() || ImpactFrameState.isPurpleFreezeActive();
		float targetDuck = impactActive ? (1.0f - IMPACT_DUCK_STRENGTH) : 1.0f;
		duckGain += (targetDuck - duckGain) * (impactActive ? 0.5f : 0.22f);

		SoundManager soundManager = client.getSoundManager();
		cleanupFinishedLayers(soundManager);

		if (musicEnvelope > 0.05f && !inDomain) {
			client.getMusicManager().stopPlaying();
		}

		if (musicEnvelope <= 0.0003f && (currentPhase == Phase.CALM || inDomain)) {
			stopAllLayersGracefully(soundManager);
			if (currentPhase == Phase.CALM) {
				epicBlend = 0.0f;
			}
			return;
		}

		applyLayerVolumes(soundManager, smoothedIntensity, duckGain);
	}

	private static float moveToward(float current, float target, float maxDelta) {
		if (Math.abs(target - current) <= maxDelta) {
			return target;
		}
		return current + Math.signum(target - current) * maxDelta;
	}

	private static void scanCombatEntities(Minecraft client, LocalPlayer player, long now) {
		RECENT_ATTACKED_TARGETS.entrySet().removeIf(entry -> (now - entry.getValue()) > 8000L);
		ENGAGED_BOSS_TARGETS.entrySet().removeIf(entry -> (now - entry.getValue()) > 12000L);

		AABB box = player.getBoundingBox().inflate(ENTITY_SCAN_RADIUS);
		List<LivingEntity> livingEntities = client.level.getEntitiesOfClass(
			LivingEntity.class,
			box,
			entity -> entity != player && entity.isAlive()
		);

		SCAN_SEEN_IDS.clear();
		int hostiles = 0;
		float bestBossHp = 0.0f;
		float tickDealtGain = 0.0f;
		LivingEntity lastHurtMob = player.getLastHurtMob();
		boolean recentOffense = (now - lastOffensiveActionMs) < 4500L;

		for (LivingEntity e : livingEntities) {
			int id = e.getId();
			SCAN_SEEN_IDS.add(id);
			float curHp = e.getHealth();
			int curHurt = e.hurtTime;

			if (e instanceof Enemy) {
				hostiles++;
			}

			Float prevHp = TRACKED_ENTITY_HEALTH.put(id, curHp);
			Integer prevHurt = TRACKED_ENTITY_HURT.put(id, curHurt);

			boolean directlyAttributed = (e == lastHurtMob) || RECENT_ATTACKED_TARGETS.containsKey(id);
			boolean spellAttributed = recentOffense && (!e.isOnFire() || (now - lastOffensiveActionMs) < 2000L);

			float hitDamage = 0.0f;
			if (prevHp != null && curHp < prevHp - 0.15f && (directlyAttributed || spellAttributed)) {
				hitDamage = prevHp - curHp;
			} else if (prevHurt != null && curHurt > prevHurt && prevHurt == 0 && directlyAttributed) {
				hitDamage = 2.0f;
			}

			if (hitDamage > 0.0f) {
				if (e.getMaxHealth() >= 100.0f) {
					ENGAGED_BOSS_TARGETS.put(id, now);
				}
				float remainingBudget = Math.max(0.0f, MAX_DEALT_PER_SCAN - tickDealtGain);
				float added = Math.min(remainingBudget, Mth.clamp(hitDamage, 0.5f, 10.0f));
				if (added > 0.0f) {
					tickDealtGain += added;
					damageDealtPool = Mth.clamp(damageDealtPool + added, 0.0f, DAMAGE_DEALT_CAP);
				}
				lastDamageDealtMs = now;
				lastCombatInteractionMs = now;
			}

			if (e.getMaxHealth() >= 100.0f && ENGAGED_BOSS_TARGETS.containsKey(id)) {
				bestBossHp = Math.max(bestBossHp, e.getMaxHealth());
			}
		}

		TRACKED_ENTITY_HEALTH.keySet().retainAll(SCAN_SEEN_IDS);
		TRACKED_ENTITY_HURT.keySet().retainAll(SCAN_SEEN_IDS);
		cachedHostiles = hostiles;
		activeBossMaxHealth = bestBossHp;
	}

	private static float computeTargetIntensity(
		LocalPlayer player,
		boolean inSurvival,
		boolean inActiveCombat,
		boolean inDomain
	) {
		if (inDomain || !inSurvival || !inActiveCombat) {
			return 0.0f;
		}

		float score = STANDBY_FLOOR;
		if (damageDealtPool > 0.5f) {
			score += Math.min(0.26f, (damageDealtPool / DAMAGE_DEALT_CAP) * 0.26f);
		}
		if (damageTakenPool > 0.5f) {
			score += Math.min(0.32f, (damageTakenPool / DAMAGE_TAKEN_CAP) * 0.32f);
		}

		float hpRatio = player.getHealth() / Math.max(1.0f, player.getMaxHealth());
		if (hpRatio < 0.35f) {
			score += LOW_HP_BOOST * ((0.35f - Math.max(0.0f, hpRatio)) / 0.35f);
		}

		if (activeBossMaxHealth >= 200.0f) {
			score += 0.34f;
		} else if (activeBossMaxHealth >= 100.0f) {
			score += 0.16f;
		}

		if (cachedHostiles >= 3) {
			score += Math.min(0.16f, (cachedHostiles - 2) * 0.04f);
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
		if (inDomain) {
			epicAboveThresholdSinceMs = 0L;
			return Phase.DOMAIN_OVERRIDE;
		}
		if (!inSurvival || !inActiveCombat) {
			epicAboveThresholdSinceMs = 0L;
			return Phase.CALM;
		}

		if (currentPhase == Phase.COMBAT_EPIC) {
			float exitEpic = Math.max(NORMAL_THRESHOLD + 0.08f, EPIC_THRESHOLD - EPIC_HYSTERESIS);
			if (intensity >= exitEpic || (now - phaseEnteredMs) < MIN_EPIC_DWELL_MS) {
				return Phase.COMBAT_EPIC;
			}
			epicAboveThresholdSinceMs = 0L;
			return Phase.COMBAT_NORMAL;
		}

		if (intensity >= EPIC_THRESHOLD) {
			if (epicAboveThresholdSinceMs == 0L) {
				epicAboveThresholdSinceMs = now;
			}
			if ((now - epicAboveThresholdSinceMs) >= EPIC_HOLD_REQUIRED_MS) {
				return Phase.COMBAT_EPIC;
			}
		} else {
			epicAboveThresholdSinceMs = 0L;
		}

		if (inActiveCombat || intensity >= NORMAL_THRESHOLD) {
			return Phase.COMBAT_NORMAL;
		}
		return Phase.CALM;
	}

	private static void applyLayerVolumes(SoundManager soundManager, float intensity, float duck) {
		float shapedEnvelope = (float) Math.pow(Mth.clamp(musicEnvelope, 0.0f, 1.0f), 1.75);

		double angle = Mth.clamp(epicBlend, 0.0f, 1.0f) * (Math.PI * 0.5);
		float normalMix = (float) Math.cos(angle);
		float epicMix = (float) Math.sin(angle);

		float intensityGain = 0.82f + intensity * 0.18f;
		float commonGain = shapedEnvelope * intensityGain * duck * MASTER_VOLUME;

		float normalTarget = normalMix * commonGain;
		float epicTarget = epicMix * commonGain;

		ensureBothLayersStarted(soundManager, normalTarget, epicTarget);
		updateRunningLayer(CombatMusicLayer.COMBAT_NORMAL, normalTarget);
		updateRunningLayer(CombatMusicLayer.COMBAT_EPIC, epicTarget);
	}

	private static void ensureBothLayersStarted(SoundManager soundManager, float normalTarget, float epicTarget) {
		if (ACTIVE_LAYERS.size() == 2) {
			return;
		}
		for (CombatMusicLayer layer : CombatMusicLayer.values()) {
			if (!ACTIVE_LAYERS.containsKey(layer)) {
				float target = layer == CombatMusicLayer.COMBAT_NORMAL ? normalTarget : epicTarget;
				CombatMusicLayerSound instance = new CombatMusicLayerSound(
					layer.soundEvent(),
					0.0001f,
					LAYER_TRACK_SPEED,
					LAYER_TRACK_SPEED
				);
				instance.setTargetVolume(target);
				ACTIVE_LAYERS.put(layer, instance);
				soundManager.play(instance);
			}
		}
	}

	private static void updateRunningLayer(CombatMusicLayer layer, float targetVolume) {
		CombatMusicLayerSound sound = ACTIVE_LAYERS.get(layer);
		if (sound != null) {
			sound.setTargetVolume(targetVolume);
		}
	}

	private static void cleanupFinishedLayers(SoundManager soundManager) {
		Iterator<Map.Entry<CombatMusicLayer, CombatMusicLayerSound>> it = ACTIVE_LAYERS.entrySet().iterator();
		while (it.hasNext()) {
			CombatMusicLayerSound sound = it.next().getValue();
			if (sound.isStopped() || (sound.getAgeMs() > 500L && !soundManager.isActive(sound))) {
				it.remove();
			}
		}
	}

	private static void stopAllLayersGracefully(SoundManager soundManager) {
		Iterator<Map.Entry<CombatMusicLayer, CombatMusicLayerSound>> it = ACTIVE_LAYERS.entrySet().iterator();
		while (it.hasNext()) {
			CombatMusicLayerSound sound = it.next().getValue();
			sound.requestStop();
			if (sound.getCurrentVolume() <= 0.0003f) {
				soundManager.stop(sound);
				it.remove();
			}
		}
	}

	private static void stopAllLayersImmediate(SoundManager soundManager) {
		for (CombatMusicLayerSound sound : ACTIVE_LAYERS.values()) {
			sound.requestStop();
			soundManager.stop(sound);
		}
		ACTIVE_LAYERS.clear();
	}

	public static void reset(Minecraft client) {
		if (client != null) {
			stopAllLayersImmediate(client.getSoundManager());
		}
		currentPhase = Phase.CALM;
		phaseEnteredMs = 0L;
		smoothedIntensity = 0.0f;
		musicEnvelope = 0.0f;
		epicBlend = 0.0f;
		duckGain = 1.0f;
		lastTrackedPlayer = null;
		lastKnownHealth = -1.0f;
		lastPlayerHurtTime = 0;
		clearCombatState();
	}
}
