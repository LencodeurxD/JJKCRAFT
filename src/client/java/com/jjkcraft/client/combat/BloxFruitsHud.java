package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.JjkcraftClient;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.spell.CombatSpell;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

/**
 * HUD style Blox Fruits agrandi (+30%) et lisible :
 * - Légèrement décollé du coin bas-droit (marge nette de 6 px)
 * - En-tête sombre uniforme sans diagonale (INFINITY / SLASH)
 * - Titres centrés optiquement avec contour noir net (Infinity / Mastery 600)
 * - Jauge "Infinity" cosmique bleu -> mauve façon nébuleuse spatiale scintillante
 * - Texte de maîtrise "600 / 600 (MAX)" net et bien lisible dans la barre verte élargie
 */
public final class BloxFruitsHud {
	private static final int MIN_PANEL_WIDTH = 152;
	private static final int HEADER_HEIGHT = 26;
	private static final int ROW_HEIGHT = 31;
	private static final int BAR_HEIGHT = 11;
	private static final int SEGMENTS = 10;
	private static final int EDGE_MARGIN = 6;
	private static final float FONT_CAP_HEIGHT = 7.0f;

	// Étoiles déterministes (x fraction, y fraction 0..1, phase, couleur de base)
	private static final float[] STAR_X = {0.07f, 0.16f, 0.25f, 0.34f, 0.43f, 0.52f, 0.61f, 0.70f, 0.79f, 0.87f, 0.94f};
	private static final float[] STAR_Y = {0.20f, 0.76f, 0.32f, 0.68f, 0.22f, 0.74f, 0.34f, 0.64f, 0.22f, 0.72f, 0.48f};
	private static final float[] STAR_PHASE = {0.0f, 1.3f, 2.7f, 0.8f, 3.5f, 1.9f, 4.2f, 0.4f, 2.3f, 3.8f, 1.1f};
	private static final int[] STAR_TINT = {
		0xFFFFFF, 0xBAE6FD, 0xE9D5FF, 0xFFFFFF, 0x7DD3FC, 0xF5D0FE,
		0xFFFFFF, 0xC4B5FD, 0xBAE6FD, 0xFFFFFF, 0xE9D5FF
	};

	private BloxFruitsHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isSpectator()) {
			return;
		}
		JjkCharacter character = ClientCharacterState.get();
		if (!character.hasCombatPowers() || DomainClientState.isLocalParalyzed()) {
			return;
		}

		List<CombatSpell> spells = CombatSpell.forCharacter(character);
		if (spells.isEmpty()) {
			return;
		}

		int maxNameWidth = 0;
		for (CombatSpell spell : spells) {
			int w = mc.font.width(Component.translatable(spell.translationKey()));
			if (w > maxNameWidth) {
				maxNameWidth = w;
			}
		}
		int panelWidth = Math.max(MIN_PANEL_WIDTH, maxNameWidth + 68);
		int panelHeight = HEADER_HEIGHT + spells.size() * ROW_HEIGHT;

		boolean showInfinityBar = character == JjkCharacter.GOJO;
		boolean showFeatherBar = character == JjkCharacter.EAGLE;
		int barsBlockHeight = (BAR_HEIGHT + 16) * ((showInfinityBar || showFeatherBar) ? 2 : 1) + 6;
		int totalVirtualHeight = panelHeight + barsBlockHeight + EDGE_MARGIN * 2;

		int screenW = graphics.guiWidth();
		int screenH = graphics.guiHeight();

		// +30% par rapport à 12.8% (~16.8% de largeur d'écran) avec marge en hauteur suffisante
		float targetWidth = screenW * 0.168f;
		float scale = targetWidth / panelWidth;
		scale = Math.min(scale, (screenH * 0.62f) / totalVirtualHeight);
		scale = Mth.clamp(scale, 0.44f, 1.45f);

		float virtualScreenW = screenW / scale;
		float virtualScreenH = screenH / scale;
		int panelX = Math.round(virtualScreenW - panelWidth - EDGE_MARGIN);
		int panelY = Math.round(virtualScreenH - panelHeight - EDGE_MARGIN);

		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);

		// 1. Barre Mastery 600 juste au-dessus du panneau
		float titleScale = 1.12f;
		int titleVisualH = Math.round(FONT_CAP_HEIGHT * titleScale);
		int masteryBarY = panelY - BAR_HEIGHT - 4;
		int masteryTitleY = masteryBarY - titleVisualH - 4;

		String masteryTitle = "Mastery " + AbilityState.DEFAULT_MASTERY;
		int titleW = Math.round(mc.font.width(masteryTitle) * titleScale);
		drawScaledOutlinedText(
			graphics,
			mc.font,
			masteryTitle,
			panelX + (panelWidth - titleW) / 2,
			masteryTitleY,
			titleScale,
			0xFFFFFFFF
		);

		// Fond et bordure 1px de la barre verte segmentée
		graphics.fill(panelX - 1, masteryBarY - 1, panelX + panelWidth + 1, masteryBarY + BAR_HEIGHT + 1, 0xFF09090B);
		graphics.fill(panelX, masteryBarY, panelX + panelWidth, masteryBarY + BAR_HEIGHT, 0xFF1F2126);
		graphics.fill(panelX, masteryBarY, panelX + panelWidth, masteryBarY + BAR_HEIGHT / 2, 0xFF52E078);
		graphics.fill(panelX, masteryBarY + BAR_HEIGHT / 2, panelX + panelWidth, masteryBarY + BAR_HEIGHT, 0xFF28B14E);
		drawSegments(graphics, panelX, masteryBarY, panelWidth);

		// Texte "600 / 600 (MAX)" net, lisible et centré optiquement dans la barre élargie
		String barLabel = "600 / 600 (MAX)";
		float subBarScale = 0.78f;
		int barLabelW = Math.round(mc.font.width(barLabel) * subBarScale);
		int barLabelH = Math.round(FONT_CAP_HEIGHT * subBarScale);
		drawScaledText(
			graphics,
			mc.font,
			barLabel,
			panelX + (panelWidth - barLabelW) / 2,
			masteryBarY + Math.round((BAR_HEIGHT - barLabelH) * 0.5f),
			subBarScale,
			0xFFFFFFFF,
			true
		);

		// 1b. Barre "Infinity" (dégradé spatial cosmique bleu -> mauve + étoiles scintillantes)
		if (showInfinityBar) {
			int infinityBarY = masteryTitleY - BAR_HEIGHT - 6;
			int infinityTitleY = infinityBarY - titleVisualH - 4;
			String infTitle;
			int infTitleColor;
			if (MugenClientState.isBroken()) {
				int secs = Math.max(1, (MugenClientState.getBrokenTicks() + 19) / 20);
				infTitle = String.format(Locale.ROOT, "Infinity · %d:%02d", secs / 60, secs % 60);
				infTitleColor = 0xFFFCA5A5;
			} else {
				int pctInt = Math.round(MugenClientState.getGauge());
				infTitle = pctInt >= 100 ? "Infinity" : "Infinity · " + pctInt + "%";
				infTitleColor = 0xFFFFFFFF;
			}
			int infTitleW = Math.round(mc.font.width(infTitle) * titleScale);
			drawScaledOutlinedText(
				graphics,
				mc.font,
				infTitle,
				panelX + (panelWidth - infTitleW) / 2,
				infinityTitleY,
				titleScale,
				infTitleColor
			);

			graphics.fill(panelX - 1, infinityBarY - 1, panelX + panelWidth + 1, infinityBarY + BAR_HEIGHT + 1, 0xFF09090B);
			graphics.fill(
				panelX,
				infinityBarY,
				panelX + panelWidth,
				infinityBarY + BAR_HEIGHT,
				MugenClientState.isBroken() ? 0xFF3B1518 : 0xFF0D0B26
			);

			float pct = Mth.clamp(MugenClientState.getGauge() / 100.0f, 0.0f, 1.0f);
			int fillW = Math.round(panelWidth * pct);
			if (fillW > 0 && !MugenClientState.isBroken()) {
				drawCosmicSpaceBar(graphics, panelX, infinityBarY, fillW, panelWidth, BAR_HEIGHT);
			}
			drawSegments(graphics, panelX, infinityBarY, panelWidth);
		}

		// 1c. Barre "Feather" (rouge uni sans dégradé pour le pouvoir Eagle)
		if (showFeatherBar) {
			int featherBarY = masteryTitleY - BAR_HEIGHT - 6;
			int featherTitleY = featherBarY - titleVisualH - 4;
			String featherTitle = "Feather";
			int featherTitleW = Math.round(mc.font.width(featherTitle) * titleScale);
			drawScaledOutlinedText(
				graphics,
				mc.font,
				featherTitle,
				panelX + (panelWidth - featherTitleW) / 2,
				featherTitleY,
				titleScale,
				0xFFFFFFFF
			);

			graphics.fill(panelX - 1, featherBarY - 1, panelX + panelWidth + 1, featherBarY + BAR_HEIGHT + 1, 0xFF09090B);
			graphics.fill(panelX, featherBarY, panelX + panelWidth, featherBarY + BAR_HEIGHT, 0xFF280B0B);

			float featherPct = Mth.clamp(EagleClientState.getFeather() / 100.0f, 0.0f, 1.0f);
			int fillW = Math.round(panelWidth * featherPct);
			if (fillW > 0) {
				graphics.fill(panelX, featherBarY, panelX + fillW, featherBarY + BAR_HEIGHT, 0xFFDC2626);
			}
			drawSegments(graphics, panelX, featherBarY, panelWidth);
		}

		// 2. En-tête du pouvoir (INFINITY / SLASH) uniforme sans diagonale, centré optiquement
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + HEADER_HEIGHT, 0xCC26262C);

		String header = character.hudTitle();
		float headerScale = 1.28f;
		int headerW = Math.round(mc.font.width(header) * headerScale);
		int headerVisualH = Math.round(FONT_CAP_HEIGHT * headerScale);
		drawScaledText(
			graphics,
			mc.font,
			header,
			panelX + (panelWidth - headerW) / 2,
			panelY + Math.round((HEADER_HEIGHT - headerVisualH) * 0.5f),
			headerScale,
			0xFFFFFFFF,
			true
		);

		// 3. Lignes des sorts (Z, X, C, V, F) avec contraste élevé et centrage optique
		for (int idx = 0; idx < spells.size(); idx++) {
			CombatSpell spell = spells.get(idx);
			int slot = spell.slotIndex();
			int rowY = panelY + HEADER_HEIGHT + idx * ROW_HEIGHT;

			graphics.fill(panelX, rowY, panelX + panelWidth, rowY + ROW_HEIGHT, 0xB8101015);
			graphics.fill(panelX, rowY, panelX + panelWidth, rowY + 1, 0x99FFFFFF);

			boolean activeHighlight = ((spell == CombatSpell.DOMAIN_EXPANSION || spell == CombatSpell.SUKUNA_DOMAIN)
				&& DomainClientState.isLocalDomainActive())
				|| (spell == CombatSpell.EAGLE_FLIGHT && EagleClientState.isFlying())
				|| (spell == CombatSpell.EAGLE_X && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_VORTEX_X)
				|| (spell == CombatSpell.EAGLE_C && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_CLAW_C)
				|| (spell == CombatSpell.EAGLE_V && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_PIERCE_V);
			if (activeHighlight) {
				int rgb = spell.accentArgb() & 0x00FFFFFF;
				graphics.fill(panelX, rowY + 1, panelX + panelWidth, rowY + ROW_HEIGHT, 0x38000000 | rgb);
				graphics.fill(panelX, rowY + 1, panelX + 2, rowY + ROW_HEIGHT, 0xFF000000 | rgb);
			}

			float cdProgress = AbilityState.getSlotCooldownProgress(slot);
			if (cdProgress > 0.0f) {
				int wipeW = Math.max(1, Math.round(panelWidth * cdProgress));
				graphics.fill(panelX, rowY + 1, panelX + wipeW, rowY + ROW_HEIGHT, 0x7CE4E4E7);
			}

			float flash = AbilityState.getSlotFlashProgress(slot);
			if (flash > 0.0f) {
				int alpha = Math.round(flash * 110.0f);
				int rgb = spell.accentArgb() & 0x00FFFFFF;
				graphics.fill(panelX, rowY + 1, panelX + panelWidth, rowY + ROW_HEIGHT, (alpha << 24) | rgb);
			}

			Component moveName = Component.translatable(spell.translationKey());
			float nameScale = 1.0f;
			int nameVisualH = Math.round(FONT_CAP_HEIGHT * nameScale);
			drawScaledText(
				graphics,
				mc.font,
				moveName,
				panelX + 7,
				rowY + 1 + Math.round(((ROW_HEIGHT - 1) - nameVisualH) * 0.5f),
				nameScale,
				0xFFFFFFFF,
				true
			);

			float rightScale = 0.88f;
			String masText = "Mas. " + spell.masteryRequirement();
			int masW = Math.round(mc.font.width(masText) * rightScale);
			drawScaledText(
				graphics,
				mc.font,
				masText,
				panelX + panelWidth - 6 - masW,
				rowY + 5,
				rightScale,
				0xFFF4F4F5,
				true
			);

			float keyScale = 0.98f;
			String keyText = "[" + JjkcraftClient.getMoveKeyLabel(slot, spell.defaultKeyLabel()) + "]";
			int keyW = Math.round(mc.font.width(keyText) * keyScale);
			int keyVisualH = Math.round(FONT_CAP_HEIGHT * keyScale);
			drawScaledText(
				graphics,
				mc.font,
				keyText,
				panelX + panelWidth - 6 - keyW,
				rowY + ROW_HEIGHT - keyVisualH - 5,
				keyScale,
				0xFFFFFFFF,
				true
			);
		}

		graphics.pose().popMatrix();
	}

	private static void drawCosmicSpaceBar(
		GuiGraphicsExtractor graphics,
		int x,
		int y,
		int fillW,
		int fullWidth,
		int height
	) {
		float time = (System.currentTimeMillis() % 60000L) / 1000.0f;
		int stepX = 2;

		for (int py = 0; py < height; py++) {
			float v = (float) py / Math.max(1, height - 1);
			for (int px = 0; px < fillW; px += stepX) {
				int sliceW = Math.min(stepX, fillW - px);
				float u = (float) px / Math.max(1, fullWidth);

				double swirl = Math.sin(u * 5.6 - v * 2.3 + time * 1.15) * 0.26
					+ Math.cos(u * 9.4 + v * 3.1 - time * 0.85) * 0.16;
				float mix = Mth.clamp(u * 0.66f + (1.0f - v) * 0.34f + (float) swirl, 0.0f, 1.0f);

				int r;
				int g;
				int b;
				if (mix < 0.35f) {
					float k = mix / 0.35f;
					r = Math.round(14 + (37 - 14) * k);
					g = Math.round(24 + (99 - 24) * k);
					b = Math.round(92 + (235 - 92) * k);
				} else if (mix < 0.70f) {
					float k = (mix - 0.35f) / 0.35f;
					r = Math.round(37 + (124 - 37) * k);
					g = Math.round(99 + (58 - 99) * k);
					b = Math.round(235 + (237 - 235) * k);
				} else {
					float k = (mix - 0.70f) / 0.30f;
					r = Math.round(124 + (192 - 124) * k);
					g = Math.round(58 + (68 - 58) * k);
					b = Math.round(237 + (242 - 237) * k);
				}

				double ribbonCenter = 0.5 + 0.34 * Math.sin(u * 6.4 + time * 0.95);
				double dist = (v - ribbonCenter) * 2.7;
				double ribbonGlow = Math.exp(-(dist * dist));
				r = Mth.clamp(r + (int) Math.round(ribbonGlow * 48.0), 0, 255);
				g = Mth.clamp(g + (int) Math.round(ribbonGlow * 86.0), 0, 255);
				b = Mth.clamp(b + (int) Math.round(ribbonGlow * 62.0), 0, 255);

				if (py == 0) {
					r = Math.min(255, r + 22);
					g = Math.min(255, g + 24);
					b = Math.min(255, b + 28);
				} else if (py == height - 1) {
					r = Math.max(0, r - 18);
					g = Math.max(0, g - 16);
					b = Math.max(0, b - 14);
				}

				int argb = 0xFF000000 | (r << 16) | (g << 8) | b;
				graphics.fill(x + px, y + py, x + px + sliceW, y + py + 1, argb);
			}
		}

		for (int i = 0; i < STAR_X.length; i++) {
			int sx = Math.round(STAR_X[i] * fullWidth);
			int sy = Mth.clamp(Math.round(STAR_Y[i] * (height - 1)), 0, height - 1);
			if (sx >= 0 && sx < fillW) {
				float twinkle = 0.45f + 0.55f * (float) Math.sin(time * 2.5 + STAR_PHASE[i]);
				if (twinkle > 0.35f) {
					int alpha = Mth.clamp(Math.round(twinkle * 245.0f), 90, 250);
					int starArgb = (alpha << 24) | STAR_TINT[i];
					graphics.fill(x + sx, y + sy, x + sx + 1, y + sy + 1, starArgb);
				}
			}
		}
	}

	private static void drawSegments(GuiGraphicsExtractor graphics, int x, int y, int width) {
		for (int seg = 1; seg < SEGMENTS; seg++) {
			int segX = x + Math.round((width * seg) / (float) SEGMENTS);
			graphics.fill(segX, y + 3, segX + 1, y + BAR_HEIGHT, 0xCC09090B);
		}
	}

	private static void drawScaledOutlinedText(
		GuiGraphicsExtractor graphics,
		Font font,
		String text,
		int x,
		int y,
		float scale,
		int color
	) {
		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		int sx = Math.round(x / scale);
		int sy = Math.round(y / scale);
		int outline = 0xFF060608;
		graphics.text(font, text, sx - 1, sy, outline, false);
		graphics.text(font, text, sx + 1, sy, outline, false);
		graphics.text(font, text, sx, sy - 1, outline, false);
		graphics.text(font, text, sx, sy + 1, outline, false);
		graphics.text(font, text, sx, sy, color, false);
		graphics.pose().popMatrix();
	}

	private static void drawScaledText(
		GuiGraphicsExtractor graphics,
		Font font,
		String text,
		int x,
		int y,
		float scale,
		int color,
		boolean shadow
	) {
		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		graphics.text(font, text, Math.round(x / scale), Math.round(y / scale), color, shadow);
		graphics.pose().popMatrix();
	}

	private static void drawScaledText(
		GuiGraphicsExtractor graphics,
		Font font,
		Component text,
		int x,
		int y,
		float scale,
		int color,
		boolean shadow
	) {
		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);
		graphics.text(font, text, Math.round(x / scale), Math.round(y / scale), color, shadow);
		graphics.pose().popMatrix();
	}
}
