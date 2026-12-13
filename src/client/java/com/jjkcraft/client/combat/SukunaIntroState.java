package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Suit la transformation organique continue de Ryomen Sukuna (forme Heian, 130 ticks = 6,5 s) :
 * - Flux continu sans coupures artificielles : onde de choc -> lutte et torsion -> affaissement ->
 *   jaillissement simultane des marques et des deux bras inferieurs -> redressement souverain et sourire.
 */
public final class SukunaIntroState {
	public static final float TOTAL_TICKS = 130.0f;

	private static final DustParticleOptions CURSED_DARK = new DustParticleOptions(0x2B0912, 1.15f);
	private static final DustParticleOptions CURSED_CRIMSON = new DustParticleOptions(0xB91C1C, 0.95f);
	private static final Random RNG = new Random();

	private static final class IntroTracker {
		boolean active = false;
		boolean transformed = false;
		float startAgeTicks = -1.0f;
		float lastElapsed = 0.0f;
		/** Vrai pour un autre joueur (vu en multijoueur), faux pour le joueur local. */
		boolean remote = false;
		/** Temps du monde (en ticks) a l'annonce du serveur : sert a ignorer une entree deja terminee. */
		long createdGameTime = 0L;
		int lastParticleTick = -1;
	}

	/** Un autre joueur n'est plus montre en pleine transformation si on le voit plus de 2 s apres l'annonce. */
	private static final long REMOTE_MAX_DELAY_TICKS = 40L;

	private static final Map<Integer, IntroTracker> TRACKERS = new ConcurrentHashMap<>();
	private static boolean sawFirstLocalMessage = false;

	private SukunaIntroState() {}

	public static void onCharacterSet(JjkCharacter previous, JjkCharacter next) {
		Minecraft mc = Minecraft.getInstance();
		int localId = mc.player != null ? mc.player.getId() : -1;
		if (!sawFirstLocalMessage) {
			sawFirstLocalMessage = true;
			if (localId >= 0 && next == JjkCharacter.SUKUNA) {
				IntroTracker tr = TRACKERS.computeIfAbsent(localId, ignored -> new IntroTracker());
				tr.active = false;
				tr.transformed = true;
				tr.startAgeTicks = -1.0f;
				BattleCameraController.tick(mc);
			}
			return;
		}
		if (next != JjkCharacter.SUKUNA) {
			if (localId >= 0) {
				TRACKERS.remove(localId);
			}
			return;
		}
		if (previous == JjkCharacter.SUKUNA) {
			return;
		}
		if (localId >= 0) {
			IntroTracker tr = TRACKERS.computeIfAbsent(localId, ignored -> new IntroTracker());
			tr.active = true;
			tr.transformed = false;
			tr.startAgeTicks = -1.0f;
			tr.lastElapsed = 0.0f;
			tr.lastParticleTick = -1;
			BattleCameraController.tick(mc);
		}
	}

	/**
	 * Annonce du serveur pour un AUTRE joueur. {@code intro} est vrai seulement quand il vient de passer a Sukuna :
	 * tous les joueurs voient alors sa transformation. Une simple synchronisation (connexion, respawn) ne rejoue rien.
	 */
	public static void onEntityCharacterSet(int entityId, JjkCharacter previous, JjkCharacter next, boolean intro) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return;
		}
		if (next != JjkCharacter.SUKUNA) {
			TRACKERS.remove(entityId);
			return;
		}
		if (previous == JjkCharacter.SUKUNA && TRACKERS.containsKey(entityId)) {
			return; // deja Sukuna : on ne coupe pas une entree en cours
		}
		IntroTracker tr = TRACKERS.computeIfAbsent(entityId, ignored -> new IntroTracker());
		tr.remote = true;
		tr.startAgeTicks = -1.0f;
		tr.lastElapsed = 0.0f;
		tr.lastParticleTick = -1;
		tr.createdGameTime = mc.level != null ? mc.level.getGameTime() : 0L;
		if (intro) {
			tr.active = true;
			tr.transformed = false;
		} else {
			tr.active = false;
			tr.transformed = true;
		}
	}

	public static float sampleElapsed(int entityId, float entityAgeTicks) {
		IntroTracker tr = TRACKERS.get(entityId);
		if (tr == null || !tr.active) {
			return -1.0f;
		}
		if (tr.remote) {
			Minecraft mc = Minecraft.getInstance();
			boolean tooLate = tr.startAgeTicks < 0.0f
				&& mc.level != null && mc.level.getGameTime() - tr.createdGameTime > REMOTE_MAX_DELAY_TICKS;
			// Entite recreee (le joueur est sorti puis revenu dans la distance de rendu) : on ne rejoue pas l'entree.
			boolean recreated = tr.startAgeTicks >= 0.0f && entityAgeTicks < tr.startAgeTicks - 1.0f;
			if (tooLate || recreated) {
				tr.active = false;
				tr.transformed = true;
				return -1.0f;
			}
			if (tr.startAgeTicks < 0.0f) {
				tr.startAgeTicks = entityAgeTicks;
			}
		} else if (tr.startAgeTicks < 0.0f || entityAgeTicks < tr.startAgeTicks - 1.0f) {
			tr.startAgeTicks = entityAgeTicks;
		}
		float elapsed = Math.max(0.0f, entityAgeTicks - tr.startAgeTicks);
		tr.lastElapsed = elapsed;
		if (elapsed >= TOTAL_TICKS) {
			tr.active = false;
			tr.transformed = true;
			return -1.0f;
		}
		return elapsed;
	}

	public static boolean isIntroPlaying(int entityId) {
		IntroTracker tr = TRACKERS.get(entityId);
		return tr != null && tr.active;
	}

	/** 0..1 : les marques suintent d'abord subtilement pendant la lutte puis s'imposent au jaillissement. */
	public static float getMarkingAlpha(int entityId, float elapsed) {
		if (elapsed < 0.0f) {
			IntroTracker tr = TRACKERS.get(entityId);
			return (tr != null && tr.active && !tr.transformed) ? 0.0f : 1.0f;
		}
		float creep = 0.28f * smooth((elapsed - 14.0f) / 34.0f);
		float surge = 0.72f * smooth((elapsed - 48.0f) / 28.0f);
		return Mth.clamp(creep + surge, 0.0f, 1.0f);
	}

	/** 0..1 : regard menacant et sourire arrogant lors du redressement final. */
	public static float getSmirkAlpha(int entityId, float elapsed) {
		if (elapsed < 0.0f) {
			IntroTracker tr = TRACKERS.get(entityId);
			return (tr != null && tr.active && !tr.transformed) ? 0.0f : 1.0f;
		}
		return smooth((elapsed - 82.0f) / 26.0f);
	}

	/** 0..1 : pousse fluide des bras inferieurs en chevauchement avec l'ouverture du torse. */
	public static float getArmEmergence(int entityId, float elapsed, boolean rightSide) {
		if (elapsed < 0.0f) {
			IntroTracker tr = TRACKERS.get(entityId);
			return (tr != null && tr.active && !tr.transformed) ? 0.0f : 1.0f;
		}
		float start = rightSide ? 52.0f : 55.0f;
		float dur = 28.0f;
		if (elapsed <= start) {
			return 0.0f;
		}
		return smooth((elapsed - start) / dur);
	}

	/** Particules d'energie maudite autour des flancs pendant l'eclosion (joueur local et autres joueurs). */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		for (Map.Entry<Integer, IntroTracker> entry : TRACKERS.entrySet()) {
			IntroTracker tr = entry.getValue();
			if (!tr.active) {
				continue;
			}
			boolean isLocal = entry.getKey() == mc.player.getId();
			if (isLocal && ClientCharacterState.get() != JjkCharacter.SUKUNA) {
				continue;
			}
			Entity entity = mc.level.getEntity(entry.getKey());
			if (entity == null) {
				continue;
			}
			emitParticles(mc, entity, tr);
		}
	}

	private static void emitParticles(Minecraft mc, Entity entity, IntroTracker tr) {
		float e = tr.lastElapsed;
		if (e < 46.0f || e > 94.0f) {
			return;
		}
		int t = entity.tickCount;
		if (t == tr.lastParticleTick) {
			return;
		}
		tr.lastParticleTick = t;

		double px = entity.getX();
		double py = entity.getY();
		double pz = entity.getZ();
		float bodyYaw = entity instanceof LivingEntity living ? living.yBodyRot : entity.getYRot();
		float yawRad = bodyYaw * Mth.DEG_TO_RAD;
		double rightX = Math.cos(yawRad);
		double rightZ = Math.sin(yawRad);

		int count = (e >= 52.0f && e <= 84.0f) ? 3 : 1;
		for (int i = 0; i < count; i++) {
			double side = RNG.nextBoolean() ? 1.0 : -1.0;
			double lat = side * (0.34 + RNG.nextDouble() * 0.28);
			double yOff = 0.85 + RNG.nextDouble() * 0.55;
			double depth = (RNG.nextDouble() - 0.5) * 0.25;
			mc.level.addParticle(
				RNG.nextInt(3) == 0 ? CURSED_CRIMSON : CURSED_DARK,
				px + rightX * lat - rightZ * depth,
				py + yOff,
				pz + rightZ * lat + rightX * depth,
				side * 0.015, 0.02 + RNG.nextDouble() * 0.02, 0.0
			);
		}
	}

	public static void forget(int entityId) {
		TRACKERS.remove(entityId);
	}

	public static void reset() {
		sawFirstLocalMessage = false;
		TRACKERS.clear();
	}

	private static float smooth(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}
}
