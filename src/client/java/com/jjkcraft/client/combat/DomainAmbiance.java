package com.jjkcraft.client.combat;

import com.jjkcraft.entity.MalevolentShrineEntity;
import com.jjkcraft.spell.DomainCues;
import com.jjkcraft.spell.MalevolentShrineManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * Ambiance du Sanctuaire des Malveillances côté joueur :
 * - vignette sombre et teinte rouge qui montent à l'impact et retombent pendant l'outro,
 * - respiration de l'ambiance sur la phrase musicale (~4,13 s),
 * - flash bref sur chaque repère de la musique (voir DomainCues),
 * - cendres et braises qui montent, onde de choc de poussière à l'impact.
 *
 * Tout est dessiné à plat à l'écran et via le moteur de particules : aucun coût de géométrie.
 */
public final class DomainAmbiance {
	private static final double PHRASE_SECONDS = 4.13;

	private static double lastSec = -1.0;
	private static float flash = 0.0f;
	private static int shockTicks = -1;
	private static double shockX;
	private static double shockY;
	private static double shockZ;

	private DomainAmbiance() {}

	public static void reset() {
		lastSec = -1.0;
		flash = 0.0f;
		shockTicks = -1;
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			reset();
			return;
		}
		flash *= 0.84f;
		double sec = DomainClientState.getSukunaElapsedSec();
		if (sec < 0.0) {
			lastSec = -1.0;
			return;
		}

		if (lastSec < 0.0) {
			// Impact du Sanctuaire
			flash = Math.max(flash, 0.8f);
			startShock(mc);
		} else {
			for (float[] cue : DomainCues.CUES) {
				if (lastSec < cue[0] && sec >= cue[0]) {
					flash = Math.max(flash, 0.55f * cue[1]);
				}
			}
		}
		lastSec = sec;

		RandomSource rng = mc.level.getRandom();
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();

		// Cendres et braises qui montent autour du joueur
		if (sec >= MalevolentShrineManager.CAST_DURATION_SEC && sec < 36.0) {
			for (int i = 0; i < 5; i++) {
				double x = px + (rng.nextDouble() - 0.5) * 36.0;
				double z = pz + (rng.nextDouble() - 0.5) * 36.0;
				double y = py - 2.0 + rng.nextDouble() * 16.0;
				mc.level.addParticle(
					ParticleTypes.ASH,
					x, y, z,
					(rng.nextDouble() - 0.5) * 0.04,
					0.03 + rng.nextDouble() * 0.05,
					(rng.nextDouble() - 0.5) * 0.04
				);
			}
			if ((mc.level.getGameTime() & 1L) == 0L) {
				double x = px + (rng.nextDouble() - 0.5) * 28.0;
				double z = pz + (rng.nextDouble() - 0.5) * 28.0;
				double y = py + rng.nextDouble() * 10.0;
				mc.level.addParticle(
					ParticleTypes.SMALL_FLAME,
					x, y, z,
					(rng.nextDouble() - 0.5) * 0.03,
					0.04 + rng.nextDouble() * 0.05,
					(rng.nextDouble() - 0.5) * 0.03
				);
			}
		}

		// Onde de choc de poussière qui s'étend depuis le Sanctuaire
		if (shockTicks >= 0) {
			double radius = 3.0 + shockTicks * 3.2;
			for (int i = 0; i < 28; i++) {
				double ang = (i / 28.0) * (Math.PI * 2.0) + rng.nextDouble() * 0.1;
				double cos = Math.cos(ang);
				double sin = Math.sin(ang);
				mc.level.addParticle(
					ParticleTypes.POOF,
					shockX + cos * radius, shockY + 0.3, shockZ + sin * radius,
					cos * 0.18, 0.04, sin * 0.18
				);
			}
			shockTicks++;
			if (shockTicks > 15) {
				shockTicks = -1;
			}
		}
	}

	private static void startShock(Minecraft mc) {
		shockX = mc.player.getX();
		shockY = mc.player.getY();
		shockZ = mc.player.getZ();
		List<MalevolentShrineEntity> shrines = mc.level.getEntitiesOfClass(
			MalevolentShrineEntity.class,
			mc.player.getBoundingBox().inflate(220.0)
		);
		if (!shrines.isEmpty()) {
			MalevolentShrineEntity shrine = shrines.get(0);
			shockX = shrine.getX();
			shockY = shrine.getY();
			shockZ = shrine.getZ();
		}
		shockTicks = 0;
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		double sec = DomainClientState.getSukunaElapsedSec();
		if (sec < 0.0 && flash < 0.02f) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();

		float amb = 0.0f;
		if (sec >= 0.0) {
			amb = Mth.clamp((float) ((sec - MalevolentShrineManager.CAST_DURATION_SEC) / 1.2), 0.0f, 1.0f)
				* (1.0f - Mth.clamp((float) ((sec - 36.5) / 2.5), 0.0f, 1.0f));
		}

		if (amb > 0.01f) {
			float pulse = 0.5f + 0.5f * Mth.sin((float) (sec * (Math.PI * 2.0) / PHRASE_SECONDS));

			// Vignette : bandes concentriques de plus en plus transparentes vers le centre
			int bands = 10;
			int bw = Math.max(2, Math.round(Math.min(w, h) * 0.035f));
			for (int i = 0; i < bands; i++) {
				float k = 1.0f - i / (float) bands;
				int a = Math.round(150.0f * amb * k * k * (0.8f + 0.2f * pulse));
				if (a <= 0) {
					continue;
				}
				int col = (a << 24) | 0x1A0004;
				int o = i * bw;
				graphics.fill(o, o, w - o, o + bw, col);
				graphics.fill(o, h - o - bw, w - o, h - o, col);
				graphics.fill(o, o + bw, o + bw, h - o - bw, col);
				graphics.fill(w - o - bw, o + bw, w - o, h - o - bw, col);
			}

			// Légère dominante rouge sombre, qui respire avec la musique
			int ta = Math.round(amb * (20.0f + 10.0f * pulse));
			if (ta > 0) {
				graphics.fill(0, 0, w, h, (ta << 24) | 0x6E0A14);
			}
		}

		if (flash > 0.02f) {
			int fa = Math.round(Math.min(1.0f, flash) * 115.0f);
			graphics.fill(0, 0, w, h, (fa << 24) | 0xFFE9E4);
		}
	}
}
