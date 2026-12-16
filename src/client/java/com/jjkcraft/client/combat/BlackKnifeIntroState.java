package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.audio.BlackKnifeIntroSound;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.parameter.BlackKnifeParameters;
import com.jjkcraft.sound.ModSounds;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mise en scene d'entree de Black Knife, reproduction de la video "The Roaring Knight's Roar"
 * (Deltarune) : 280 ticks = 14 s, avec le meme son que la video (lance au tick 0).
 *
 * Chronologie MESUREE sur la video (image par image, 20 i/s) :
 * - 0,0 - 1,7 s (0 - 34)   : silence, le Knight glitche et laisse des traînees
 * - 1,7 - 2,2 s (34 - 44)  : voile violet puis bleu, le son demarre a plein volume
 * - 1,9 - 3,4 s (38 - 68)  : grosse sphere 3D bleu nuit qui se contracte (bleu -> lavande -> creme)
 * - 3,5 - 4,5 s (70 - 90)  : le Knight devient une silhouette blanche pleine (le son retombe a 4,0 s)
 * - 4,5 s (90)             : gros coup du rugissement, l'epee apparait, flash rose-blanc, puis monde rouge
 * - 4,7 - 9,4 s (94 - 188) : le monde est rouge, le Knight rugit
 * - 9,4 - 9,8 s (188-196)  : le rouge s'eteint d'un coup (la video passe de 80 a 12 de luminosite en ~8 ticks)
 * - 9,7 - 13,4 s (194-268) : un fil blanc vertical pend du ciel jusqu'a la main du Knight
 * - 10,6 s (212)           : le joueur reprend la main
 *
 * Tous les effets sont de vrais objets 3D dans le monde (BlackKnifeIntroFx) : aucun effet d'ecran, aucune bande.
 * Ici : horloge, camera cinematique (recul, travelling avant, coup de camera, tremblement continu) et son.
 * Aucune particule vanilla : elles apparaissaient par paquets a chaque tick et donnaient l'impression de saccades.
 */
public final class BlackKnifeIntroState {
	public static final float TOTAL_TICKS = BlackKnifeParameters.INTRO_TOTAL_TICKS;
	/** Hauteur dont on etend la boite de visibilite du joueur (le trait de l'epee monte tres haut). */
	public static final float FX_CULL_EXPAND_BLOCKS = BlackKnifeParameters.INTRO_BLADE_HEIGHT_BLOCKS + 14.0f;
	/** Tick du gros coup du rugissement (4,5 s dans la video). */
	public static final float HIT_TICK = BlackKnifeParameters.INTRO_HIT_TICK;
	public static final float RED_START = BlackKnifeParameters.INTRO_RED_START_TICK;
	public static final float RED_FADE_START = BlackKnifeParameters.INTRO_RED_FADE_START_TICK;
	public static final float RED_FADE_END = BlackKnifeParameters.INTRO_RED_FADE_END_TICK;

	public static final float LOCK_END = BlackKnifeParameters.INTRO_LOCK_END_TICKS;

	// ---------------------------------------------------------------- camera cinematique
	// Distance supplementaire de la camera derriere le joueur (en blocs, negatif = plus pres).
	// 0 -> 28 : normale | 28 -> 44 : recul (la camera sort de la sphere avant qu'elle n'apparaisse) |
	// 44 -> 88 : travelling avant lent (tension) | 90 -> 96 : coup de camera en arriere (le rugissement) |
	// 96 -> 150 : le monde rouge "pese" | 182 -> 206 : retour doux a la camera normale (rendue au joueur a 212).
	private static final float[] CAM_T = { 0.0f, 28.0f, 44.0f, 56.0f, 88.0f, 91.0f, 96.0f, 112.0f, 150.0f, 182.0f, 206.0f, 212.0f };
	private static final float[] CAM_PULL = { 0.0f, 0.0f, 2.4f, 2.1f, -0.9f, -0.9f, 0.9f, 1.5f, 1.9f, 1.6f, 0.0f, 0.0f };

	private static boolean sawFirstMessage = false;
	private static LocalPlayer introPlayer = null;
	private static int startTick = 0;
	private static float lockYaw = 0.0f;
	private static float lockPitch = 0.0f;
	private static boolean soundStarted = false;

	private static final class RemoteIntro {
		float startAge = -1.0f;
		long createdGameTime = 0L;
		boolean soundStarted = false;
	}

	private static final long REMOTE_MAX_DELAY_TICKS = 40L;
	private static final Map<Integer, RemoteIntro> REMOTE = new ConcurrentHashMap<>();

	private BlackKnifeIntroState() {}

	public static void onCharacterSet(JjkCharacter previous, JjkCharacter next) {
		if (!sawFirstMessage) {
			sawFirstMessage = true;
			introPlayer = null;
			return;
		}
		if (next != JjkCharacter.BLACK_KNIFE) {
			introPlayer = null;
			return;
		}
		if (previous == JjkCharacter.BLACK_KNIFE) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		introPlayer = mc.player;
		startTick = mc.player.tickCount;
		lockYaw = mc.player.getYRot();
		lockPitch = Mth.clamp(mc.player.getXRot(), -6.0f, 12.0f);
		holdRotation(mc.player);
		BattleCameraController.tick(mc);
		soundStarted = false;
	}

	public static void onEntityCharacterSet(int entityId, JjkCharacter previous, JjkCharacter next, boolean intro) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return;
		}
		if (next != JjkCharacter.BLACK_KNIFE || !intro || previous == JjkCharacter.BLACK_KNIFE) {
			if (next != JjkCharacter.BLACK_KNIFE) {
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

	public static boolean isPlaying() {
		Minecraft mc = Minecraft.getInstance();
		if (introPlayer == null || mc.player != introPlayer || ClientCharacterState.get() != JjkCharacter.BLACK_KNIFE) {
			return false;
		}
		int elapsed = mc.player.tickCount - startTick;
		if (elapsed >= TOTAL_TICKS) {
			introPlayer = null;
			return false;
		}
		return elapsed >= 0;
	}

	public static boolean isEntityIntroPlaying(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			return isPlaying();
		}
		return REMOTE.containsKey(entityId);
	}

	/** La musique theme de Black Knife demarre uniquement a la fin de l'intro. */
	public static boolean isThemeReady(int entityId) {
		return !isEntityIntroPlaying(entityId);
	}

	public static boolean isInputLocked() {
		Minecraft mc = Minecraft.getInstance();
		if (!isPlaying() || mc.player == null) {
			return false;
		}
		return (mc.player.tickCount - startTick) < LOCK_END;
	}

	public static float getElapsed(float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		if (!isPlaying() || mc.player == null) {
			return -1.0f;
		}
		return Math.max(0.0f, (mc.player.tickCount - startTick) + partialTick);
	}

	public static float getEntityElapsed(int entityId, float entityAgeTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getId() == entityId) {
			if (!isPlaying()) {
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

	/** Le Knight ne descend plus du ciel : il reste a sa place pendant toute l'intro. */
	public static float getLift(int entityId, float entityAgeTicks) {
		return 0.0f;
	}

	/** Orientation verrouillee de l'intro (la camera ne bouge plus avec la souris pendant le verrou). */
	public static float getLockYaw() {
		return lockYaw;
	}

	public static float getLockPitch() {
		return lockPitch;
	}

	/**
	 * Remet le joueur dans l'orientation verrouillee. Appele a chaque tick ET a chaque image juste avant le calcul
	 * de la camera (CameraShoulderMixin) : sans ca, un mouvement de souris tournait la camera entre deux ticks
	 * puis la ramenait d'un coup au tick suivant, ce qui donnait des a-coups pendant toute l'intro.
	 */
	public static void holdRotation(LocalPlayer p) {
		p.setYRot(lockYaw);
		p.setXRot(lockPitch);
		p.yRotO = lockYaw;
		p.xRotO = lockPitch;
		p.setYBodyRot(lockYaw);
		p.yBodyRotO = lockYaw;
	}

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

	// ---------------------------------------------------------------- camera : valeurs lues a chaque IMAGE (partialTick)

	/** Distance supplementaire de la camera derriere le joueur (blocs). 0 hors intro. */
	public static float getCameraPullback(float partialTick) {
		float t = getElapsed(partialTick);
		if (t < 0.0f) {
			return 0.0f;
		}
		return spline(t, CAM_T, CAM_PULL);
	}

	/** Tremblement + leger flottement de camera en degres (continu, aucune marche d'escalier d'un tick a l'autre). */
	public static float getCameraYawOffset(float partialTick) {
		float t = getElapsed(partialTick);
		if (t < 0.0f) {
			return 0.0f;
		}
		return shakeAmplitude(t) * 2.4f * noise(t * 0.90f, 7) + drift(t) * noise(t * 0.025f, 3) * 1.1f;
	}

	public static float getCameraPitchOffset(float partialTick) {
		float t = getElapsed(partialTick);
		if (t < 0.0f) {
			return 0.0f;
		}
		return shakeAmplitude(t) * 1.9f * noise(t * 1.10f, 19) + drift(t) * noise(t * 0.021f, 41) * 0.7f;
	}

	/** Intensite du tremblement : gros coup a 4,5 s (decroissance exponentielle continue) + grondement du monde rouge. */
	private static float shakeAmplitude(float t) {
		float hit = ramp(t, HIT_TICK - 0.5f, HIT_TICK + 0.5f) * (float) Math.exp(-(t - HIT_TICK) / 7.0f);
		float tension = 0.05f * ramp(t, 56.0f, 88.0f) * (1.0f - ramp(t, 88.0f, 90.0f));
		float rumble = 0.11f * ramp(t, 98.0f, 112.0f) * (1.0f - ramp(t, 182.0f, RED_FADE_END));
		return (t >= HIT_TICK ? hit : 0.0f) + tension + rumble;
	}

	private static float drift(float t) {
		return ramp(t, 40.0f, 70.0f) * (1.0f - ramp(t, 190.0f, LOCK_END));
	}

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
		if (elapsed < -1.0f || elapsed >= TOTAL_TICKS) {
			REMOTE.remove(entityId);
			return -1.0f;
		}
		return Math.max(0.0f, elapsed);
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (isPlaying() && !soundStarted) {
			soundStarted = true;
			startSound(mc, mc.player.getX(), mc.player.getY(), mc.player.getZ(), true);
		}

		Iterator<Map.Entry<Integer, RemoteIntro>> it = REMOTE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, RemoteIntro> entry = it.next();
			RemoteIntro remote = entry.getValue();
			Entity entity = mc.level.getEntity(entry.getKey());
			if (entity == null) {
				if (mc.level.getGameTime() - remote.createdGameTime > REMOTE_MAX_DELAY_TICKS) {
					it.remove();
				}
				continue;
			}
			if (remote.startAge < 0.0f) {
				remote.startAge = entity.tickCount;
			}
			int t = (int) (entity.tickCount - remote.startAge);
			if (t >= TOTAL_TICKS || t < -1) {
				it.remove();
				continue;
			}
			if (t >= 0 && !remote.soundStarted) {
				remote.soundStarted = true;
				startSound(mc, entity.getX(), entity.getY(), entity.getZ(), false);
			}
		}
	}

	/** Le son de la video (14 s) est lance une seule fois, des le debut : son silence initial (1,7 s) fait partie de la synchro. */
	private static void startSound(Minecraft mc, double fx, double fy, double fz, boolean isLocal) {
		mc.getSoundManager().play(new BlackKnifeIntroSound(
			isLocal ? ModSounds.ROARING_KNIGHT_INTRO : ModSounds.ROARING_KNIGHT_INTRO_3D,
			SoundSource.PLAYERS, 1.0f, 1.0f, fx, fy + 1.0, fz, isLocal
		));
	}

	public static void reset() {
		sawFirstMessage = false;
		introPlayer = null;
		soundStarted = false;
		REMOTE.clear();
	}

	// ---------------------------------------------------------------- outils d'animation partages (Fx, RenderLayer)

	/**
	 * Interpolation C1 monotone (Fritsch-Carlson) a travers des points : contrairement a un smoothstep entre chaque
	 * paire de points, la vitesse ne retombe pas a zero a chaque image cle, donc le mouvement ne "freine" plus.
	 * Les valeurs aux extremites sont tenues.
	 */
	public static float spline(float x, float[] xs, float[] ys) {
		int n = xs.length;
		if (x <= xs[0]) {
			return ys[0];
		}
		if (x >= xs[n - 1]) {
			return ys[n - 1];
		}
		int i = 1;
		while (i < n - 1 && x > xs[i]) {
			i++;
		}
		float x0 = xs[i - 1];
		float h = xs[i] - x0;
		float s = (x - x0) / h;
		float d0 = tangent(xs, ys, i - 1, n);
		float d1 = tangent(xs, ys, i, n);
		float s2 = s * s;
		float s3 = s2 * s;
		return (2.0f * s3 - 3.0f * s2 + 1.0f) * ys[i - 1]
			+ (s3 - 2.0f * s2 + s) * h * d0
			+ (-2.0f * s3 + 3.0f * s2) * ys[i]
			+ (s3 - s2) * h * d1;
	}

	private static float tangent(float[] xs, float[] ys, int i, int n) {
		if (i <= 0 || i >= n - 1) {
			return 0.0f;
		}
		float dp = (ys[i] - ys[i - 1]) / (xs[i] - xs[i - 1]);
		float dn = (ys[i + 1] - ys[i]) / (xs[i + 1] - xs[i]);
		if (dp * dn <= 0.0f) {
			return 0.0f;
		}
		return 2.0f * dp * dn / (dp + dn);
	}

	/** Bruit de valeur lisse en 1D dans [-1, 1] : continu en x, deterministe pour un (x, seed) donne. */
	public static float noise(float x, int seed) {
		int i = (int) Math.floor(x);
		float f = x - i;
		float u = f * f * f * (f * (f * 6.0f - 15.0f) + 10.0f);
		return Mth.lerp(u, hash(i, seed), hash(i + 1, seed));
	}

	private static float hash(int i, int seed) {
		int h = i * 374761393 + seed * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h & 0xFFFF) / 32767.5f - 1.0f;
	}

	private static float ramp(float t, float from, float to) {
		return Mth.clamp((t - from) / Math.max(1.0e-4f, to - from), 0.0f, 1.0f);
	}
}
