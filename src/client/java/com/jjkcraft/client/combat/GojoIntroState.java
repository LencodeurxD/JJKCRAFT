package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.character.ClientCharacterState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Entree de Gojo (« Nah, I'd win. »), entierement cote client : rien n'est teleporte.
 * En multijoueur, le serveur annonce a tous les joueurs qu'un joueur vient de passer a Gojo : chaque client dessine
 * alors la meme entree (descente, pose, bulle) sur son avatar. Seuls les bandes noires, le verrouillage des touches
 * et la camera restent reserves au joueur concerne.
 *
 * Le vrai joueur reste a sa position finale et la camera reste totalement immobile en 3eme personne (position de combat
 * deja en place). Seul son AVATAR est dessine plus haut (voir PlayerRendererMixin) et descend du ciel dans le champ
 * de vision de la camera ; la bulle « Nah, I'd win. » flotte en 3D au-dessus de lui (voir GojoIntroBubbleRenderer).
 *
 * Chronologie (en ticks, 20 = 1 s) :
 *   0 -  3  l'avatar flotte tres haut, hors/haut du cadre (temps de respiration)
 *   3 - 30  descente rapide (-50 %) dans le champ de vision de la camera fixe
 *  32 - 52  prise de pose finale (salut decontracte)
 *  34 - 54  bandes noires : haut gauche->droite, bas droite->gauche
 *  58 -124  bulle de dialogue 3D au-dessus de Gojo (voir GojoIntroBubbleRenderer)
 * 120 -136  bandes noires repartent dans le meme sens ; le controle revient au joueur a 120
 */
public final class GojoIntroState {
	public static final int TOTAL_TICKS = 136;

	// --- descente
	public static final float HOVER_TICKS = 3.0f;
	public static final float DESCENT_END = 30.0f;
	/** Hauteur de depart de l'avatar au-dessus de sa position finale, en blocs. */
	public static final float START_HEIGHT = 24.0f;

	// --- camera (conserves pour compatibilite)
	public static final float ORBIT_START = 56.0f;
	public static final float ORBIT_END = 104.0f;
	public static final float CAM_BLEND_START = 84.0f;
	public static final float CAM_BLEND_END = 110.0f;

	// --- pose
	public static final float SALUTE_START = 32.0f;
	public static final float SALUTE_END = 52.0f;
	public static final float POSE_OUT_START = 120.0f;

	// --- bulle 3D dans le monde
	public static final float BUBBLE_START = 58.0f;
	public static final float BUBBLE_END = 124.0f;

	// --- bandes noires
	public static final float BARS_IN_START = 34.0f;
	public static final float BARS_IN_END = 54.0f;
	public static final float BARS_OUT_START = 120.0f;
	public static final float BARS_OUT_END = 136.0f;

	/** Le joueur ne peut ni bouger ni tourner la camera avant ce tick. */
	public static final float LOCK_END = 120.0f;

	private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(0x7DD3FC, 1.2f);
	private static final DustParticleOptions WHITE_DUST = new DustParticleOptions(0xFFFFFF, 1.0f);
	private static final Random RNG = new Random();

	/** Vrai des qu'un premier message de pouvoir a ete recu apres la connexion (celui-la est ignore). */
	private static boolean sawFirstMessage = false;
	private static LocalPlayer introPlayer = null;
	private static int startTick = 0;
	private static float lockYaw = 0.0f;
	private static float lockPitch = 0.0f;
	private static int lastParticleTick = -1;

	/** Entree d'un AUTRE joueur, vue en multijoueur. */
	private static final class RemoteIntro {
		/** Age de l'entite (en ticks) au premier affichage de l'entree. */
		float startAge = -1.0f;
		/** Temps du monde a l'annonce du serveur : une entree deja terminee n'est pas rejouee. */
		long createdGameTime = 0L;
		int lastParticleTick = -1;
	}

	/** Un autre joueur n'est plus montre en pleine descente si on le voit plus de 2 s apres l'annonce. */
	private static final long REMOTE_MAX_DELAY_TICKS = 40L;
	private static final Map<Integer, RemoteIntro> REMOTE = new ConcurrentHashMap<>();

	private GojoIntroState() {}

	/** Appele par ClientCharacterState.setCharacter a chaque message de pouvoir recu du serveur. */
	public static void onCharacterSet(JjkCharacter previous, JjkCharacter next) {
		if (!sawFirstMessage) {
			sawFirstMessage = true;
			introPlayer = null;
			return;
		}
		if (next != JjkCharacter.GOJO) {
			introPlayer = null;
			return;
		}
		if (previous == JjkCharacter.GOJO) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		introPlayer = mc.player;
		startTick = mc.player.tickCount;
		lockYaw = mc.player.getYRot();
		// pitch fige : la camera 3eme personne est deja en place des la premiere frame
		lockPitch = Mth.clamp(mc.player.getXRot(), 0.0f, 15.0f);
		mc.player.setYRot(lockYaw);
		mc.player.setXRot(lockPitch);
		mc.player.yRotO = lockYaw;
		mc.player.xRotO = lockPitch;
		mc.player.setYBodyRot(lockYaw);
		mc.player.yBodyRotO = lockYaw;
		BattleCameraController.tick(mc);
		lastParticleTick = -1;
	}

	/**
	 * Annonce du serveur pour un AUTRE joueur. {@code intro} est vrai seulement quand il vient de passer a Gojo :
	 * tous les joueurs voient alors son entree. Une simple synchronisation (connexion, respawn) ne rejoue rien.
	 */
	public static void onEntityCharacterSet(int entityId, JjkCharacter previous, JjkCharacter next, boolean intro) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return;
		}
		if (next != JjkCharacter.GOJO || !intro || previous == JjkCharacter.GOJO) {
			if (next != JjkCharacter.GOJO) {
				REMOTE.remove(entityId);
			}
			return;
		}
		RemoteIntro remote = new RemoteIntro();
		remote.createdGameTime = mc.level != null ? mc.level.getGameTime() : 0L;
		REMOTE.put(entityId, remote);
	}

	public static void forgetRemote(int entityId) {
		REMOTE.remove(entityId);
	}

	/** Vrai si l'avatar de cette entite joue l'entree de Gojo (le joueur local ou un autre joueur). */
	public static boolean isEntityIntroPlaying(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return isPlaying();
		}
		return REMOTE.containsKey(entityId);
	}

	// ------------------------------------------------------------------
	// Temps
	// ------------------------------------------------------------------

	/** Temps ecoule depuis le debut de l'animation, en ticks (avec decimales), ou -1 si elle ne joue pas. */
	public static float getElapsed(float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		if (introPlayer == null || mc.player != introPlayer || ClientCharacterState.get() != JjkCharacter.GOJO) {
			return -1.0f;
		}
		float elapsed = (mc.player.tickCount - startTick) + partialTick;
		if (elapsed >= TOTAL_TICKS) {
			introPlayer = null;
			return -1.0f;
		}
		return Math.max(0.0f, elapsed);
	}

	public static boolean isPlaying() {
		return getElapsed(0.0f) >= 0.0f;
	}

	/** Vrai tant que le joueur ne doit ni bouger ni regarder autour de lui. */
	public static boolean isInputLocked() {
		float t = getElapsed(0.0f);
		return t >= 0.0f && t < LOCK_END;
	}

	public static float getLockYaw() {
		return lockYaw;
	}

	public static float getLockPitch() {
		return lockPitch;
	}

	/**
	 * Appele chaque tick (debut de tick client) : relache toutes les touches et fige la vue.
	 * Renvoie vrai si le joueur est verrouille (l'appelant doit alors ignorer les entrees de combat).
	 */
	public static boolean applyLock(Minecraft mc) {
		if (!isInputLocked() || mc.player == null) {
			return false;
		}
		Options o = mc.options;
		o.keyUp.setDown(false);
		o.keyDown.setDown(false);
		o.keyLeft.setDown(false);
		o.keyRight.setDown(false);
		o.keyJump.setDown(false);
		o.keySprint.setDown(false);
		o.keyShift.setDown(false);
		o.keyAttack.setDown(false);
		o.keyUse.setDown(false);
		while (o.keyAttack.consumeClick()) { }
		while (o.keyUse.consumeClick()) { }
		for (int i = 0; i < o.keyHotbarSlots.length; i++) {
			while (o.keyHotbarSlots[i].consumeClick()) { }
		}
		if (o.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			o.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
		LocalPlayer p = mc.player;
		p.setYRot(lockYaw);
		p.setXRot(lockPitch);
		p.yRotO = lockYaw;
		p.xRotO = lockPitch;
		return true;
	}

	// ------------------------------------------------------------------
	// Descente
	// ------------------------------------------------------------------

	/** Hauteur de l'avatar au-dessus de sa position finale au temps t (en blocs). 0 apres l'atterrissage. */
	public static float liftAt(float t) {
		if (t >= DESCENT_END) {
			return 0.0f;
		}
		float u = Mth.clamp((t - HOVER_TICKS) / (DESCENT_END - HOVER_TICKS), 0.0f, 1.0f);
		// ease in-out sinusoidal : depart doux, glisse reguliere, arret tout en douceur
		float e = 0.5f - 0.5f * Mth.cos((float) Math.PI * u);
		float lift = START_HEIGHT * (1.0f - e);
		// leger flottement qui s'eteint a l'approche du sol
		float bobFade = Mth.clamp((DESCENT_END - t) / 12.0f, 0.0f, 1.0f);
		lift += 0.14f * Mth.sin(t * 0.30f) * (1.0f - e) * bobFade;
		return Math.max(0.0f, lift);
	}

	/** Decalage vertical a appliquer au rendu de l'avatar de cette entite (0 pour tout autre joueur que le local). */
	public static float getLift(int entityId, float entityAgeTicks) {
		float elapsed = entityElapsed(entityId, entityAgeTicks);
		return elapsed < 0.0f ? 0.0f : liftAt(elapsed);
	}

	// ------------------------------------------------------------------
	// Pose
	// ------------------------------------------------------------------

	/** Enveloppe de la pose (0 = animation normale, 1 = pose d'intro complete). */
	public static float getPoseBlend(int entityId, float entityAgeTicks) {
		float elapsed = entityElapsed(entityId, entityAgeTicks);
		if (elapsed < 0.0f) {
			return 0.0f;
		}
		float in = smooth(elapsed / 4.0f);
		float out = 1.0f - smooth((elapsed - POSE_OUT_START) / (TOTAL_TICKS - POSE_OUT_START));
		return in * out;
	}

	/** 0 = pose flottante (mains dans les poches), 1 = pose finale (salut decontracte). */
	public static float getSaluteBlend(int entityId, float entityAgeTicks) {
		float elapsed = entityElapsed(entityId, entityAgeTicks);
		if (elapsed < 0.0f) {
			return 0.0f;
		}
		return smooth((elapsed - SALUTE_START) / (SALUTE_END - SALUTE_START));
	}

	public static float getPoseAge(int entityId, float entityAgeTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return Math.max(0.0f, entityAgeTicks - startTick);
		}
		RemoteIntro remote = REMOTE.get(entityId);
		return remote != null && remote.startAge >= 0.0f ? Math.max(0.0f, entityAgeTicks - remote.startAge) : 0.0f;
	}

	public static float getEntityElapsed(int entityId, float entityAgeTicks) {
		return entityElapsed(entityId, entityAgeTicks);
	}

	private static float entityElapsed(int entityId, float entityAgeTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			if (introPlayer == null || mc.player != introPlayer || ClientCharacterState.get() != JjkCharacter.GOJO) {
				return -1.0f;
			}
			float elapsed = entityAgeTicks - startTick;
			if (elapsed < 0.0f || elapsed >= TOTAL_TICKS) {
				return -1.0f;
			}
			return elapsed;
		}
		return remoteElapsed(mc, entityId, entityAgeTicks);
	}

	/** Temps ecoule de l'entree d'un autre joueur, ou -1 si elle ne joue pas (ou plus). */
	private static float remoteElapsed(Minecraft mc, int entityId, float entityAgeTicks) {
		RemoteIntro remote = REMOTE.get(entityId);
		if (remote == null) {
			return -1.0f;
		}
		if (remote.startAge < 0.0f) {
			if (mc.level != null && mc.level.getGameTime() - remote.createdGameTime > REMOTE_MAX_DELAY_TICKS) {
				REMOTE.remove(entityId);
				return -1.0f;
			}
			remote.startAge = entityAgeTicks;
		}
		float elapsed = entityAgeTicks - remote.startAge;
		if (elapsed < -1.0f) {
			// entite recreee (sortie puis revenue dans la distance de rendu) : on ne rejoue pas l'entree
			REMOTE.remove(entityId);
			return -1.0f;
		}
		if (elapsed >= TOTAL_TICKS) {
			REMOTE.remove(entityId);
			return -1.0f;
		}
		return Math.max(0.0f, elapsed);
	}

	// ------------------------------------------------------------------
	// Particules (fin de tick client)
	// ------------------------------------------------------------------

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		// Joueur local
		if (isPlaying()) {
			int t = mc.player.tickCount - startTick;
			if (t != lastParticleTick) {
				lastParticleTick = t;
				emitParticles(mc, mc.player.getX(), mc.player.getY(), mc.player.getZ(), t);
			}
		}
		// Autres joueurs
		for (Map.Entry<Integer, RemoteIntro> entry : REMOTE.entrySet()) {
			RemoteIntro remote = entry.getValue();
			Entity entity = mc.level.getEntity(entry.getKey());
			if (entity == null || remote.startAge < 0.0f) {
				continue;
			}
			int t = (int) (entity.tickCount - remote.startAge);
			if (t < 0 || t >= TOTAL_TICKS || t == remote.lastParticleTick) {
				continue;
			}
			remote.lastParticleTick = t;
			emitParticles(mc, entity.getX(), entity.getY(), entity.getZ(), t);
		}
	}

	/** Particules de l'entree au tick t, autour de la position finale (fx, fy, fz) de l'avatar. */
	private static void emitParticles(Minecraft mc, double fx, double fy, double fz, int t) {
		// Scintillements de l'Infini autour de l'avatar pendant la descente
		if (t >= HOVER_TICKS - 2 && t < DESCENT_END) {
			float lift = liftAt(t);
			for (int i = 0; i < 2; i++) {
				double a = RNG.nextDouble() * Math.PI * 2.0;
				double r = 0.35 + RNG.nextDouble() * 0.55;
				double y = fy + lift + 0.2 + RNG.nextDouble() * 1.7;
				mc.level.addParticle(
					RNG.nextBoolean() ? BLUE_DUST : WHITE_DUST,
					fx + Math.cos(a) * r, y, fz + Math.sin(a) * r,
					0.0, -0.01 - RNG.nextDouble() * 0.02, 0.0
				);
			}
		}

		// Toucher du sol : anneau de poussiere doux (pas d'impact violent : il n'a aucun effort a faire)
		if (t == (int) DESCENT_END) {
			for (int i = 0; i < 28; i++) {
				double a = (i / 28.0) * Math.PI * 2.0;
				double sp = 0.10 + RNG.nextDouble() * 0.08;
				mc.level.addParticle(ParticleTypes.CLOUD, fx + Math.cos(a) * 0.4, fy + 0.08, fz + Math.sin(a) * 0.4,
					Math.cos(a) * sp, 0.01, Math.sin(a) * sp);
			}
			for (int i = 0; i < 10; i++) {
				double a = RNG.nextDouble() * Math.PI * 2.0;
				mc.level.addParticle(BLUE_DUST, fx + Math.cos(a) * 0.5, fy + 0.1, fz + Math.sin(a) * 0.5,
					0.0, 0.03 + RNG.nextDouble() * 0.04, 0.0);
			}
		}
	}

	public static void reset() {
		sawFirstMessage = false;
		introPlayer = null;
		REMOTE.clear();
	}

	private static float smooth(float x) {
		float c = Mth.clamp(x, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}
}
