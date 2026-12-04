package com.jjkcraft.client.combat;

import com.jjkcraft.entity.DomainExpansionEntity;
import com.jjkcraft.entity.ModEntityTypes;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Banque de "photos du monde" pour les faux souvenirs du Vide Illimite.
 *
 * Une seule fois par monde (quelques secondes apres l'arrivee du joueur), une "seance photo" a lieu :
 * la camera visite brievement une quinzaine d'endroits du monde deja charge et prend de VRAIES captures
 * d'ecran du rendu du jeu (terrain, ciel, ombres, shaders). Pendant la seance l'ecran est cache par un
 * voile noir avec une barre de progression ; le voile n'apparait jamais sur les captures.
 *
 * Ensuite, pendant un domaine, ces photos sont seulement affichees en surimpression par-dessus la scene
 * de transition (voir DomainMemoryHud) : personne n'est teleporte, ni le joueur ni la camera.
 */
public final class DomainWorldPhotos {
	private static final Logger LOGGER = LoggerFactory.getLogger("jjkcraft/world-photos");
	private static final RandomSource RNG = RandomSource.create();

	private static final int SLOTS = 24;
	private static final int TARGET_PHOTOS = 14;
	private static final int START_DELAY_TICKS = 100;
	private static final int HOLD_TICKS = 6;
	private static final int MAX_SESSION_TICKS = 600;
	private static final int TARGET_WIDTH = 480;
	private static final int MAX_BLACK_FRAMES = 6;

	private static final double MIN_DIST = 14.0;
	private static final double MAX_DIST_CAP = 64.0;

	private static final Identifier[] IDS = new Identifier[SLOTS];
	private static final boolean[] USED = new boolean[SLOTS];
	private static final int[] TEX_W = new int[SLOTS];
	private static final int[] TEX_H = new int[SLOTS];
	private static final ConcurrentLinkedQueue<NativeImage> INCOMING = new ConcurrentLinkedQueue<>();

	static {
		for (int i = 0; i < SLOTS; i++) {
			IDS[i] = Identifier.fromNamespaceAndPath("jjkcraft", "memory/photo_" + i);
		}
	}

	// ---- seance photo ----
	private static boolean running = false;
	private static boolean armed = false;
	private static boolean coverOnCaptureFrame = true;
	private static boolean coverModeChecked = false;
	private static int holdTicks = 0;
	private static int sessionTicks = 0;
	private static int accepted = 0;
	private static int blackFrames = 0;
	private static int nextSlot = 0;
	private static ClientLevel lastLevel = null;
	private static Entity camera = null;
	private static boolean disabled = false;

	private static Method setOldPosAndRotMethod = null;
	private static boolean setOldLookupDone = false;

	private DomainWorldPhotos() {}

	// ---------- API pour le HUD ----------

	public static int count() {
		int n = 0;
		for (boolean used : USED) {
			if (used) {
				n++;
			}
		}
		return n;
	}

	/** Photo au hasard (differente de 'avoid' si possible), ou -1 s'il n'y en a aucune. */
	public static int pick(int avoid) {
		List<Integer> usable = new ArrayList<>();
		for (int i = 0; i < SLOTS; i++) {
			if (USED[i]) {
				usable.add(i);
			}
		}
		if (usable.isEmpty()) {
			return -1;
		}
		int chosen = usable.get(RNG.nextInt(usable.size()));
		if (chosen == avoid && usable.size() > 1) {
			chosen = usable.get((usable.indexOf(chosen) + 1 + RNG.nextInt(usable.size() - 1)) % usable.size());
		}
		return chosen;
	}

	public static Identifier id(int slot) { return IDS[slot]; }
	public static int texWidth(int slot) { return TEX_W[slot]; }
	public static int texHeight(int slot) { return TEX_H[slot]; }

	public static boolean isSessionRunning() {
		return running;
	}

	public static void reset() {
		abortSession(false);
		NativeImage image;
		while ((image = INCOMING.poll()) != null) {
			image.close();
		}
		for (int i = 0; i < SLOTS; i++) {
			USED[i] = false;
		}
		lastLevel = null;
		accepted = 0;
		blackFrames = 0;
	}

	// ---------- tick client ----------

	public static void tick(Minecraft mc) {
		integrateIncoming(mc);

		LocalPlayer player = mc.player;
		if (running) {
			sessionTicks++;
			holdTicks++;
			boolean unsafe = player == null || mc.level == null || mc.level != lastLevel || !player.isAlive()
				|| DomainMemoryHud.isActive() || DomainClientState.isLocalGojoVictim()
				|| DomainClientState.isViewerInsideVoidDomain();
			if (unsafe || sessionTicks > MAX_SESSION_TICKS || accepted >= TARGET_PHOTOS) {
				boolean ok = !unsafe && accepted > 0;
				LOGGER.info("Seance photo terminee : {} photo(s) ({})", count(), ok ? "ok" : "interrompue ou incomplete");
				abortSession(true);
			}
			return;
		}

		if (disabled || player == null || mc.level == null || mc.level == lastLevel) {
			return;
		}
		if (player.tickCount < START_DELAY_TICKS || !player.isAlive() || DomainMemoryHud.isActive()
				|| DomainClientState.isLocalGojoVictim() || DomainClientState.isViewerInsideVoidDomain()) {
			return;
		}
		startSession(mc);
	}

	private static void startSession(Minecraft mc) {
		lastLevel = mc.level;
		try {
			// entite locale jamais ajoutee au monde : sert uniquement de camera
			camera = new DomainExpansionEntity(ModEntityTypes.DOMAIN_EXPANSION, mc.level);
			running = true;
			armed = false;
			holdTicks = 0;
			sessionTicks = 0;
			accepted = 0;
			blackFrames = 0;
			placeAtNewView(mc);
			mc.setCameraEntity(camera);
			LOGGER.info("Seance photo des souvenirs : demarrage");
		} catch (Throwable t) {
			disabled = true;
			LOGGER.warn("Seance photo impossible : les faux souvenirs n'auront pas d'images", t);
			abortSession(true);
		}
	}

	/** Rend la camera au joueur. Sans danger a appeler plusieurs fois. */
	private static void abortSession(boolean restoreCamera) {
		boolean wasRunning = running;
		running = false;
		armed = false;
		camera = null;
		Minecraft mc = Minecraft.getInstance();
		if (wasRunning && restoreCamera && mc != null && mc.player != null) {
			try {
				mc.setCameraEntity(mc.player);
			} catch (Throwable t) {
				LOGGER.warn("Impossible de rendre la camera au joueur", t);
			}
		}
	}

	// ---------- rendu (chaque image, depuis le HUD) ----------

	/**
	 * Gere la capture et dessine le voile. A l'etape d'extraction du HUD, la cible de rendu principale contient
	 * le rendu du monde mais pas encore l'interface : le voile n'est donc jamais dans la capture. Si le jeu
	 * s'avere dans l'autre ordre (capture noire detectee), on laisse une image sans voile avant chaque capture.
	 */
	public static void render(GuiGraphicsExtractor graphics) {
		if (!running) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean cover = true;
		try {
			if (holdTicks >= HOLD_TICKS) {
				if (!armed) {
					armed = true;
					cover = coverOnCaptureFrame;
				} else {
					requestCapture(mc);
					armed = false;
					holdTicks = 0;
					placeAtNewView(mc);
				}
			} else if (armed) {
				cover = coverOnCaptureFrame;
			}
		} catch (Throwable t) {
			disabled = true;
			LOGGER.warn("Seance photo interrompue", t);
			abortSession(true);
			return;
		}
		if (cover) {
			int w = graphics.guiWidth();
			int h = graphics.guiHeight();
			graphics.fill(0, 0, w, h, 0xFF000000);
			int barW = Math.max(40, w / 5);
			int x0 = (w - barW) / 2;
			int y0 = h / 2;
			graphics.fill(x0, y0, x0 + barW, y0 + 2, 0xFF303030);
			int filled = Math.round(barW * Math.min(1.0f, accepted / (float) TARGET_PHOTOS));
			graphics.fill(x0, y0, x0 + filled, y0 + 2, 0xFFD8D8D8);
		}
	}

	private static void requestCapture(Minecraft mc) {
		int factor = Math.max(1, mc.getWindow().getWidth() / TARGET_WIDTH);
		Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), factor, INCOMING::add);
	}

	// ---------- textures ----------

	private static void integrateIncoming(Minecraft mc) {
		NativeImage image;
		while ((image = INCOMING.poll()) != null) {
			try {
				if (isMostlyBlack(image)) {
					handleBlack(image);
					continue;
				}
				int slot = nextSlot;
				DynamicTexture texture = new DynamicTexture(() -> "jjkcraft_memory_photo", image);
				int width = image.getWidth();
				int height = image.getHeight();
				// register() ferme automatiquement la texture precedente de ce meme identifiant
				mc.getTextureManager().register(IDS[slot], texture);
				TEX_W[slot] = width;
				TEX_H[slot] = height;
				USED[slot] = true;
				nextSlot = (nextSlot + 1) % SLOTS;
				if (running) {
					accepted++;
				}
				coverModeChecked = true;
			} catch (Throwable t) {
				LOGGER.warn("Impossible de creer la texture d'une photo", t);
				try {
					image.close();
				} catch (Throwable ignored) {
					// deja ferme
				}
			}
		}
	}

	private static void handleBlack(NativeImage image) {
		image.close();
		blackFrames++;
		if (!coverModeChecked && coverOnCaptureFrame && blackFrames >= 2) {
			// le voile est dans la capture : on laisse une image sans voile avant chaque capture
			coverOnCaptureFrame = false;
			blackFrames = 0;
			LOGGER.info("Captures noires : passage en mode 'image sans voile avant capture'");
		} else if (blackFrames >= MAX_BLACK_FRAMES) {
			disabled = true;
			LOGGER.warn("Les captures restent noires : seance photo abandonnee");
			abortSession(true);
		}
	}

	/** Vrai si presque tous les pixels echantillonnes sont noirs (capture du voile, ou rendu vide). */
	private static boolean isMostlyBlack(NativeImage image) {
		int[] pixels = image.getPixelsABGR();
		if (pixels.length == 0) {
			return true;
		}
		int step = Math.max(1, pixels.length / 400);
		int black = 0;
		int total = 0;
		for (int i = 0; i < pixels.length; i += step) {
			int p = pixels[i];
			total++;
			if ((p & 0xFF) <= 3 && ((p >> 8) & 0xFF) <= 3 && ((p >> 16) & 0xFF) <= 3) {
				black++;
			}
		}
		return black >= total * 0.97;
	}

	// ---------- choix des endroits ----------

	private static void placeAtNewView(Minecraft mc) {
		ClientLevel level = mc.level;
		LocalPlayer player = mc.player;
		if (level == null || player == null || camera == null) {
			return;
		}
		Vec3 center = player.position();
		int renderDist = mc.options.getEffectiveRenderDistance();
		double maxDist = Mth.clamp(renderDist * 16.0 * 0.6, MIN_DIST + 10.0, MAX_DIST_CAP);
		boolean overworldLike = level.dimension() == Level.OVERWORLD;

		for (int attempt = 0; attempt < 14; attempt++) {
			double angle = RNG.nextDouble() * Math.PI * 2.0;
			double dist = MIN_DIST + RNG.nextDouble() * (maxDist - MIN_DIST);
			double x = center.x + Math.cos(angle) * dist;
			double z = center.z + Math.sin(angle) * dist;
			BlockPos column = BlockPos.containing(x, center.y, z);
			if (!level.hasChunkAt(column)) {
				continue;
			}
			double y;
			if (overworldLike) {
				int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
				double aerial = RNG.nextFloat() < 0.3f ? RNG.nextDouble() * 30.0 : 0.0;
				y = surface + 1.7 + aerial;
			} else {
				y = center.y + (RNG.nextDouble() - 0.5) * 10.0;
			}
			if (!level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
				continue;
			}
			moveCamera(x, y, z, RNG.nextFloat() * 360.0f, -10.0f + RNG.nextFloat() * 30.0f);
			return;
		}
		// aucun endroit valable : on reste sur place, juste une autre direction
		moveCamera(center.x, center.y + player.getEyeHeight(), center.z, RNG.nextFloat() * 360.0f, -5.0f);
	}

	private static void moveCamera(double x, double y, double z, float yaw, float pitch) {
		// la camera se place a la hauteur des yeux de l'entite : on compense pour qu'elle soit exactement en (x, y, z)
		double feetY = y - camera.getEyeHeight();
		camera.setPos(x, feetY, z);
		camera.setYRot(yaw);
		camera.setXRot(pitch);
		syncOldPosAndRot(camera, x, feetY, z, yaw, pitch);
	}

	/**
	 * La camera interpole entre "ancienne" et "nouvelle" position : on aligne l'ancienne sur la nouvelle.
	 * Appel par reflexion (jeu non obfusque), avec repli sur les champs xo/yo/zo/yRotO/xRotO.
	 */
	private static void syncOldPosAndRot(Entity e, double x, double y, double z, float yaw, float pitch) {
		if (!setOldLookupDone) {
			setOldLookupDone = true;
			try {
				Method m = Entity.class.getDeclaredMethod("setOldPosAndRot");
				m.setAccessible(true);
				setOldPosAndRotMethod = m;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		if (setOldPosAndRotMethod != null) {
			try {
				setOldPosAndRotMethod.invoke(e);
				return;
			} catch (Throwable ignored) {
				setOldPosAndRotMethod = null;
			}
		}
		setField(e, "xo", x);
		setField(e, "yo", y);
		setField(e, "zo", z);
		setField(e, "yRotO", yaw);
		setField(e, "xRotO", pitch);
	}

	private static void setField(Entity e, String name, Object value) {
		try {
			Field f = Entity.class.getDeclaredField(name);
			f.setAccessible(true);
			if (f.getType() == double.class) {
				f.setDouble(e, ((Number) value).doubleValue());
			} else if (f.getType() == float.class) {
				f.setFloat(e, ((Number) value).floatValue());
			}
		} catch (Throwable ignored) {
			// champ absent dans cette version : on ignore
		}
	}
}
