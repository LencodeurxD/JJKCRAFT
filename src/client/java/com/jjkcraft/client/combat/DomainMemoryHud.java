package com.jjkcraft.client.combat;

import com.jjkcraft.client.audio.DomainMemorySound;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Effet subi par les ENNEMIS pris dans le Vide Illimite de Gojo : "connaissance infinie".
 *
 * Pendant la transition (qui reste visible), le VRAI monde d'ailleurs apparait EN SURIMPRESSION (double
 * exposition) : la camera locale est posee ailleurs (voir DomainWorldTour, rien n'est teleporte cote joueur,
 * aucune capture d'ecran) et la transition est dessinee par-dessus avec une opacite qui baisse. Chaque
 * "souvenir" est un cut vers un autre endroit, avec un son aleatoire du jeu. Le monde d'ailleurs est a peine
 * visible au debut, de plus en plus net, puis de plus en plus blanc jusqu'a l'ecran tout blanc, derriere
 * lequel la camera revient sur le joueur. Ensuite le blanc se retire sur le domaine paisible.
 */
public final class DomainMemoryHud {
	/** Duree de la transition cote serveur (WARP_TRANSITION_END - HAND_SIGN_END = 20 ticks). */
	public static final int MEMORY_TICKS = 20;
	private static final int HOLD_TICKS = 2;
	private static final int FADE_TICKS = 10;
	private static final float START_RATE = 4.0f;
	private static final float END_RATE = 18.0f;
	/** Cuts de camera par seconde (plus lents que les sons : chaque cut recalcule le terrain visible). */
	private static final float HOP_START_RATE = 3.0f;
	private static final float HOP_END_RATE = 8.0f;
	/** Le monde d'ailleurs ne cache jamais completement la transition avant la stabilisation. */
	private static final float GHOST_MAX = 0.85f;

	private static final RandomSource RNG = RandomSource.create();
	private static final List<DomainMemorySound> ACTIVE_SOUNDS = new ArrayList<>();
	private static List<SoundEvent> soundPool = null;

	private static int ticks = -1;
	private static float accumulator = 0.0f;
	private static float hopAccumulator = 0.0f;
	private static int grainSeed = 0;

	private DomainMemoryHud() {}

	public static boolean isActive() {
		return ticks >= 0;
	}

	public static void start() {
		ticks = 0;
		accumulator = 0.0f;
		hopAccumulator = 0.0f;
		newImage(0.0f);
		DomainWorldTour.begin();
	}

	public static void stop() {
		ticks = -1;
		accumulator = 0.0f;
		hopAccumulator = 0.0f;
		DomainWorldTour.end();
		Minecraft mc = Minecraft.getInstance();
		for (DomainMemorySound sound : ACTIVE_SOUNDS) {
			sound.requestStop();
			if (mc != null && mc.getSoundManager() != null) {
				mc.getSoundManager().stop(sound);
			}
		}
		ACTIVE_SOUNDS.clear();
	}

	public static void reset() {
		stop();
	}

	public static void tick() {
		DomainWorldTour.tick();
		if (ticks < 0) {
			return;
		}
		ticks++;
		if (ticks <= MEMORY_TICKS) {
			float p = ticks / (float) MEMORY_TICKS;
			float rate = START_RATE + (END_RATE - START_RATE) * p;
			accumulator += rate / 20.0f;
			while (accumulator >= 1.0f) {
				accumulator -= 1.0f;
				newImage(p);
			}
			float hopRate = HOP_START_RATE + (HOP_END_RATE - HOP_START_RATE) * p;
			hopAccumulator += hopRate / 20.0f;
			if (hopAccumulator >= 1.0f) {
				hopAccumulator -= 1.0f;
				DomainWorldTour.nextView();
			}
		} else {
			// l'ecran est tout blanc : la camera revient sur le joueur sans que ca se voie
			DomainWorldTour.end();
		}
		if (ticks > MEMORY_TICKS + HOLD_TICKS + FADE_TICKS) {
			ticks = -1;
		}
	}

	private static void newImage(float p) {
		grainSeed = RNG.nextInt();
		playRandomSound(p);
	}

	private static void playRandomSound(float p) {
		if (!DomainClientState.isPlayerInsideVoidDomain()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getSoundManager() == null) {
			return;
		}
		ACTIVE_SOUNDS.removeIf(s -> s.isStopped() || !mc.getSoundManager().isActive(s));
		List<SoundEvent> pool = soundPool();
		if (pool.isEmpty()) {
			return;
		}
		SoundEvent event = pool.get(RNG.nextInt(pool.size()));
		float volume = 0.45f + 0.35f * p;
		float pitch = 0.6f + RNG.nextFloat() * 1.0f;
		DomainMemorySound sound = new DomainMemorySound(event, volume, pitch);
		ACTIVE_SOUNDS.add(sound);
		mc.getSoundManager().play(sound);
	}

	private static List<SoundEvent> soundPool() {
		if (soundPool != null) {
			return soundPool;
		}
		List<SoundEvent> list = new ArrayList<>();
		for (SoundEvent event : BuiltInRegistries.SOUND_EVENT) {
			Identifier id = BuiltInRegistries.SOUND_EVENT.getKey(event);
			if (id == null || !"minecraft".equals(id.getNamespace())) {
				continue;
			}
			String path = id.getPath();
			boolean wanted = path.startsWith("block.") || path.startsWith("entity.") || path.startsWith("item.")
				|| path.startsWith("ambient.") || path.startsWith("weather.") || path.startsWith("event.")
				|| path.startsWith("particle.");
			if (!wanted) {
				continue;
			}
			if (path.contains("music") || path.contains("disc") || path.contains("loop")
					|| path.contains("jukebox") || path.contains("underwater")) {
				continue;
			}
			list.add(event);
		}
		soundPool = list;
		return soundPool;
	}

	/** Visibilite des images : a peine visibles au debut, de plus en plus nettes ensuite. */
	private static float visibility(float p) {
		return Math.min(1.0f, 0.05f + 0.95f * (float) Math.pow(p, 1.15));
	}

	/**
	 * Opacite du monde d'ailleurs pendant la transition (0 hors effet). Lue a chaque image par le renderer du
	 * domaine, qui baisse d'autant l'opacite de la transition dessinee par-dessus.
	 */
	public static float ghostOpacity(float partialTick) {
		if (ticks < 0 || ticks > MEMORY_TICKS) {
			return 0.0f;
		}
		float p = Math.min(1.0f, (ticks + partialTick) / MEMORY_TICKS);
		return Math.min(GHOST_MAX, visibility(p));
	}

	/** 0 = images normales, 0.58 = flash lumineux maîtrisé (évite l'aveuglement blanc complet). */
	private static float whiteness(float p) {
		return Math.min(0.58f, (float) Math.pow(p, 1.4) * 0.64f);
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (ticks < 0) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		float partial = deltaTracker.getGameTimeDeltaPartialTick(false);

		if (ticks <= MEMORY_TICKS) {
			float p = Math.min(1.0f, (ticks + partial) / MEMORY_TICKS);
			float wh = whiteness(p);
			float vis = visibility(p);
			// le monde d'ailleurs est rendu en direct par le jeu (voir DomainWorldTour) : ici seulement le look "souvenir"
			souvenirLook(graphics, w, h, vis);
			int alpha = Math.round(255.0f * wh);
			if (alpha > 0) {
				graphics.fill(0, 0, w, h, (alpha << 24) | 0xFFFFFF);
			}
		} else if (ticks <= MEMORY_TICKS + HOLD_TICKS) {
			int alpha = Math.round(255.0f * 0.58f);
			graphics.fill(0, 0, w, h, (alpha << 24) | 0xFFFFFF);
		} else {
			float t = Math.min(1.0f, (ticks - MEMORY_TICKS - HOLD_TICKS + partial) / FADE_TICKS);
			float eased = t * t * (3.0f - 2.0f * t);
			int alpha = Math.round(255.0f * 0.58f * (1.0f - eased));
			if (alpha > 0) {
				graphics.fill(0, 0, w, h, (alpha << 24) | 0xFFFFFF);
			}
		}
	}

	private static int withAlpha(int rgb, float alpha) {
		return (Math.max(0, Math.min(255, Math.round(alpha))) << 24) | (rgb & 0xFFFFFF);
	}

	private static int hash(int a, int b) {
		int h = a * 0x27D4EB2D ^ b * 0x165667B1;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		h *= 0x297A2D39;
		h ^= h >>> 15;
		return h;
	}

	/** Look "vieux souvenir" : teinte sepia, bords sombres et grain (tout suit la visibilite). */
	private static void souvenirLook(GuiGraphicsExtractor graphics, int w, int h, float vis) {
		graphics.fill(0, 0, w, h, withAlpha(0x6A4A28, 72.0f * vis));

		int layers = 12;
		int thick = Math.max(2, Math.round(h / 50.0f));
		for (int i = 0; i < layers; i++) {
			float k = 1.0f - i / (float) layers;
			int color = withAlpha(0x120A04, 150.0f * k * k * vis);
			int off = i * thick;
			graphics.fill(0, off, w, off + thick, color);
			graphics.fill(0, h - off - thick, w, h - off, color);
			graphics.fill(off, off + thick, off + thick, h - off - thick, color);
			graphics.fill(w - off - thick, off + thick, w - off, h - off - thick, color);
		}

		for (int i = 0; i < 36; i++) {
			int hash = hash(grainSeed + ticks * 7919, i);
			int x = Math.floorMod(hash, Math.max(1, w));
			int y = Math.floorMod(hash / 7, Math.max(1, h));
			int s = 1 + Math.floorMod(hash / 13, 2);
			int color = (hash & 0x100) == 0 ? withAlpha(0xFFFFFF, 56.0f * vis) : withAlpha(0x000000, 64.0f * vis);
			graphics.fill(x, y, Math.min(w, x + s), Math.min(h, y + s), color);
		}
	}
}
