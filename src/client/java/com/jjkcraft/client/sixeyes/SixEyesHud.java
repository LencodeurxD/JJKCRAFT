package com.jjkcraft.client.sixeyes;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * Affichage des Six Yeux (voir {@link SixEyesState}).
 *
 * La vie de la créature regardée s'affiche AU-DESSUS DE SA TÊTE : à chaque image, on calcule où se trouve sa tête
 * sur l'écran (avec les positions lissées entre deux ticks, donc sans saccade). En vue à la 3e personne, ce calcul
 * n'est pas fiable : on garde alors l'affichage sous le viseur.
 * Les repères de menace restent à position FIXE autour du viseur.
 */
public final class SixEyesHud {
	/** Les vraies images de la barre de vie du jeu (contour, puis coeur rouge par-dessus) : suit aussi les packs de textures. */
	private static final Identifier HEART_CONTAINER =
		Identifier.fromNamespaceAndPath("minecraft", "textures/gui/sprites/hud/heart/container.png");
	private static final Identifier HEART_FULL =
		Identifier.fromNamespaceAndPath("minecraft", "textures/gui/sprites/hud/heart/full.png");
	private static final int HEART_SIZE = 9;
	/** Affichage de secours (3e personne) : distance entre le centre de l'écran et le coeur, sous le viseur. */
	private static final int HEART_OFFSET_Y = 16;
	/** Hauteur (en blocs) entre le haut de la créature et l'endroit où s'accroche l'affichage de vie. */
	private static final double HEAD_MARGIN = 0.35;
	/** Marge minimale (en pixels) entre l'affichage de vie et le bord de l'écran. */
	private static final int SCREEN_MARGIN = 4;

	/** Résultat de {@link #projectToScreen} (écran en pixels du jeu). */
	private static double projectedX;
	private static double projectedY;

	private static final int RED = 0xF43F5E;
	/** Rayon (en pixels) du cercle d'indicateurs de menace autour du viseur. */
	private static final int INDICATOR_RADIUS = 44;
	private static final int MAX_INDICATORS = 8;

	private SixEyesHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		Player me = mc.player;
		if (!SixEyesState.isEnabled() || me == null || mc.level == null || me.isSpectator()) {
			return;
		}
		int cx = graphics.guiWidth() / 2;
		int cy = graphics.guiHeight() / 2;
		float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);

		renderFocusHealth(graphics, mc, me, cx, cy, partialTick);
		renderThreatIndicators(graphics, me, cx, cy);
	}

	/** Coeur + nombre, au-dessus de la tête de la créature regardée (ou sous le viseur en secours). */
	private static void renderFocusHealth(
		GuiGraphicsExtractor graphics, Minecraft mc, Player me, int cx, int cy, float partialTick
	) {
		LivingEntity focus = SixEyesState.focus();
		if (focus == null) {
			return;
		}
		// Espace réservé : l'énergie occulte pourra venir s'afficher ici plus tard.
		String label = formatHealth(focus.getHealth());
		int textWidth = mc.font.width(label);
		int total = HEART_SIZE + 3 + textWidth;

		// Position de secours : sous le viseur
		int x = cx - total / 2;
		int y = cy + HEART_OFFSET_Y;

		if (mc.options.getCameraType().isFirstPerson()) {
			Vec3 head = focus.getPosition(partialTick).add(0.0, focus.getBbHeight() + HEAD_MARGIN, 0.0);
			int width = graphics.guiWidth();
			int height = graphics.guiHeight();
			if (projectToScreen(mc, me, head, partialTick, width, height)) {
				// Centré sur la tête, posé juste au-dessus ; on le garde toujours entièrement visible à l'écran
				x = Mth.clamp((int) Math.round(projectedX) - total / 2, SCREEN_MARGIN, width - total - SCREEN_MARGIN);
				y = Mth.clamp((int) Math.round(projectedY) - HEART_SIZE, SCREEN_MARGIN, height - HEART_SIZE - SCREEN_MARGIN);
			}
		}

		// Comme la barre de vie du jeu : le contour d'abord, puis le coeur rouge par-dessus
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			HEART_CONTAINER,
			x, y,
			0.0f, 0.0f,
			HEART_SIZE, HEART_SIZE,
			HEART_SIZE, HEART_SIZE
		);
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			HEART_FULL,
			x, y,
			0.0f, 0.0f,
			HEART_SIZE, HEART_SIZE,
			HEART_SIZE, HEART_SIZE
		);
		graphics.text(mc.font, label, x + HEART_SIZE + 3, y + 1, 0xFFFFFFFF, true);
	}

	/**
	 * Où un point du monde apparaît sur l'écran, en vue à la 1re personne.
	 * Caméra = les yeux du joueur (position et regard lissés entre deux ticks), champ de vision = réglage du jeu.
	 * Renvoie false si le point est derrière la caméra ; sinon le résultat est dans projectedX / projectedY.
	 */
	private static boolean projectToScreen(
		Minecraft mc, Player me, Vec3 point, float partialTick, int width, int height
	) {
		Vec3 camPos = me.getEyePosition(partialTick);
		Vec3 forward = me.getViewVector(partialTick).normalize();

		// Droite = devant x haut(0,1,0) ; haut de la caméra = droite x devant
		double horizontal = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
		if (horizontal < 1.0e-4) {
			return false; // regard pile vers le haut ou vers le bas : pas de "droite" définie
		}
		double rx = -forward.z / horizontal;
		double rz = forward.x / horizontal;
		double ux = -rz * forward.y;
		double uy = rz * forward.x - rx * forward.z;
		double uz = rx * forward.y;

		double dx = point.x - camPos.x;
		double dy = point.y - camPos.y;
		double dz = point.z - camPos.z;
		double depth = dx * forward.x + dy * forward.y + dz * forward.z;
		if (depth < 0.1) {
			return false; // derrière ou collé à la caméra
		}
		double right = dx * rx + dz * rz;
		double up = dx * ux + dy * uy + dz * uz;

		// Le réglage "champ de vision" du jeu est le champ VERTICAL
		double tanHalfFov = Math.tan(Math.toRadians(mc.options.fov().get()) * 0.5);
		double aspect = (double) width / (double) height;
		projectedX = width * 0.5 + (right / depth) / (tanHalfFov * aspect) * (width * 0.5);
		projectedY = height * 0.5 - (up / depth) / tanHalfFov * (height * 0.5);
		return true;
	}

	/** Petits repères rouges autour du viseur, dans la direction d'où vient la menace. */
	private static void renderThreatIndicators(GuiGraphicsExtractor graphics, Player me, int cx, int cy) {
		List<SixEyesState.Threat> threats = SixEyesState.threats();
		if (threats.isEmpty()) {
			return;
		}
		float pulse = 0.7f + 0.3f * (float) Math.sin(System.currentTimeMillis() * 0.012);
		double viewYaw = me.getYRot();
		Vec3 pos = me.position();

		int drawn = 0;
		for (SixEyesState.Threat threat : threats) {
			if (drawn >= MAX_INDICATORS) {
				break;
			}
			double dx = threat.origin().x - pos.x;
			double dz = threat.origin().z - pos.z;
			if (dx * dx + dz * dz < 1.0e-6) {
				continue;
			}
			// Convention Minecraft : yaw 0 = vers +Z, et le yaw augmente quand on tourne vers la droite
			double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
			double rel = Math.toRadians(Mth.wrapDegrees(targetYaw - viewYaw));
			double sin = Math.sin(rel);
			double cos = Math.cos(rel);

			int alpha = Math.round((0x60 + 0x9F * threat.urgency()) * pulse);
			int color = (Mth.clamp(alpha, 0, 255) << 24) | RED;
			// Petit trait radial de trois points, orienté vers la menace (devant = en haut de l'écran)
			for (int k = 0; k < 3; k++) {
				double r = INDICATOR_RADIUS + k * 4.0;
				int px = (int) Math.round(cx + sin * r);
				int py = (int) Math.round(cy - cos * r);
				graphics.fill(px - 1, py - 1, px + 1, py + 1, color);
			}
			drawn++;
		}
	}

	/** 20 -> "20", 13.5 -> "13.5" (au moins 1 si la créature est vivante). */
	private static String formatHealth(float health) {
		float rounded = Math.round(health * 10.0f) / 10.0f;
		if (rounded <= 0.0f && health > 0.0f) {
			rounded = 0.1f;
		}
		if (rounded == Math.floor(rounded)) {
			return String.format(Locale.ROOT, "%d", (int) rounded);
		}
		return String.format(Locale.ROOT, "%.1f", rounded);
	}
}
