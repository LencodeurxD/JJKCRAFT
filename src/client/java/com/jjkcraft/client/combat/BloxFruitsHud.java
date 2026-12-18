package com.jjkcraft.client.combat;

import com.jjkcraft.character.JjkCharacter;
import com.jjkcraft.client.JjkcraftClient;
import com.jjkcraft.client.character.ClientCharacterState;
import com.jjkcraft.network.EagleActionPayload;
import com.jjkcraft.network.SukunaAnimPayload;
import com.jjkcraft.spell.CombatSpell;
import com.jjkcraft.spell.GojoSkillManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * HUD des techniques de combat (Gojo 1-8, Sukuna 1-7, Eagle Z-F).
 * Aucun système ni affichage de maîtrise.
 */
public final class BloxFruitsHud {
	private static final int MIN_PANEL_WIDTH = 160;
	private static final int HEADER_HEIGHT = 24;
	private static final int DEFAULT_ROW_HEIGHT = 31;
	private static final int COMPACT_ROW_HEIGHT = 24;
	private static final int BAR_HEIGHT = 11;
	private static final int SEGMENTS = 10;
	private static final int EDGE_MARGIN = 6;
	private static final float FONT_CAP_HEIGHT = 7.0f;

	private BloxFruitsHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.isSpectator() || GojoIntroState.isPlaying() || BlackKnifeIntroState.isPlaying()) {
			return;
		}
		JjkCharacter character = ClientCharacterState.get();
		if (!character.hasCombatPowers() || DomainClientState.isLocalParalyzed()) {
			return;
		}

		List<CombatSpell> spells = CombatSpell.forCharacter(character).stream()
			.filter(spell -> !spell.isLegacyDisabled())
			.sorted((first, second) -> Integer.compare(first.slotIndex(), second.slotIndex()))
			.toList();
		if (spells.isEmpty()) {
			return;
		}

		int rowHeight = spells.size() > 5 ? COMPACT_ROW_HEIGHT : DEFAULT_ROW_HEIGHT;
		int maxNameWidth = 0;
		for (CombatSpell spell : spells) {
			int w = mc.font.width(Component.translatable(spell.translationKey()));
			if (w > maxNameWidth) {
				maxNameWidth = w;
			}
		}
		int panelWidth = Math.max(MIN_PANEL_WIDTH, maxNameWidth + 48);
		int panelHeight = HEADER_HEIGHT + spells.size() * rowHeight;

		boolean showFeatherBar = character == JjkCharacter.EAGLE;
		int barsBlockHeight = showFeatherBar ? (BAR_HEIGHT + 22) : 0;
		int totalVirtualHeight = panelHeight + barsBlockHeight + EDGE_MARGIN * 2;

		int screenW = graphics.guiWidth();
		int screenH = graphics.guiHeight();

		float targetWidth = screenW * 0.168f;
		float scale = targetWidth / panelWidth;
		scale = Math.min(scale, (screenH * 0.72f) / totalVirtualHeight);
		scale = Mth.clamp(scale, 0.40f, 1.45f);

		float virtualScreenW = screenW / scale;
		float virtualScreenH = screenH / scale;
		int panelX = Math.round(virtualScreenW - panelWidth - EDGE_MARGIN);
		int panelY = Math.round(virtualScreenH - panelHeight - EDGE_MARGIN);

		graphics.pose().pushMatrix();
		graphics.pose().scale(scale, scale);

		// Barre "Feather" uniquement pour Eagle
		if (showFeatherBar) {
			float titleScale = 1.12f;
			int titleVisualH = Math.round(FONT_CAP_HEIGHT * titleScale);
			int featherBarY = panelY - BAR_HEIGHT - 4;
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

		// En-tête du pouvoir
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + HEADER_HEIGHT, 0xCC26262C);

		String header = character.hudTitle();
		float headerScale = 1.24f;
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

		int localId = mc.player.getId();
		// Lignes des techniques
		for (int idx = 0; idx < spells.size(); idx++) {
			CombatSpell spell = spells.get(idx);
			int slot = spell.slotIndex();
			int rowY = panelY + HEADER_HEIGHT + idx * rowHeight;

			graphics.fill(panelX, rowY, panelX + panelWidth, rowY + rowHeight, 0xB8101015);
			graphics.fill(panelX, rowY, panelX + panelWidth, rowY + 1, 0x99FFFFFF);

			boolean activeHighlight = ((spell == CombatSpell.DOMAIN_EXPANSION || spell == CombatSpell.SUKUNA_DOMAIN)
				&& DomainClientState.isLocalDomainActive())
				|| (character == JjkCharacter.GOJO && ClientGojoActionState.isSkillActive(localId, slot + 1))
				|| (spell == CombatSpell.SUKUNA_SLASH_PROJECTILE && ClientSukunaAnimState.isKickSequenceBusy())
				|| (spell == CombatSpell.SUKUNA_CUTTING_DASH && ClientSukunaAnimState.isDashBusy())
				|| (spell == CombatSpell.SUKUNA_SPIDER_CUT && ClientSukunaAnimState.isSpiderCutBusy())
				|| (spell == CombatSpell.SUKUNA_REALITY_SLASH
					&& (ClientSukunaAnimState.getLocalSlashMode() == SukunaAnimPayload.MODE_REALITY_CHARGE
						|| ClientSukunaAnimState.getLocalSlashMode() == SukunaAnimPayload.MODE_REALITY_RELEASE))
				|| (spell == CombatSpell.SUKUNA_FUGA
					&& (ClientSukunaAnimState.getLocalSlashMode() == SukunaAnimPayload.MODE_FUGA_CHARGE
						|| ClientSukunaAnimState.getLocalSlashMode() == SukunaAnimPayload.MODE_FUGA_RELEASE))
				|| (spell == CombatSpell.EAGLE_FLIGHT && EagleClientState.isFlying())
				|| (spell == CombatSpell.EAGLE_X && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_VORTEX_X)
				|| (spell == CombatSpell.EAGLE_C && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_CLAW_C)
				|| (spell == CombatSpell.EAGLE_V && EagleClientState.getLocalActionMode() == EagleActionPayload.ACTION_PIERCE_V)
				|| (spell == CombatSpell.BLACK_KNIFE_STAR && ClientBlackKnifeState.getLocalStarProgress(0.0f) >= 0.0f);

			// Also highlight Crimson Orbit if the Gojo player is in skill 6 active aura
			if (spell == CombatSpell.CRIMSON_ORBIT && ClientGojoActionState.isSkillActive(localId, GojoSkillManager.SKILL_CRIMSON_ORBIT)) {
				activeHighlight = true;
			}

			if (activeHighlight) {
				int rgb = spell.accentArgb() & 0x00FFFFFF;
				graphics.fill(panelX, rowY + 1, panelX + panelWidth, rowY + rowHeight, 0x38000000 | rgb);
				graphics.fill(panelX, rowY + 1, panelX + 2, rowY + rowHeight, 0xFF000000 | rgb);
			}

			float cdProgress = AbilityState.getSlotCooldownProgress(slot);
			if (cdProgress > 0.0f) {
				int wipeW = Math.max(1, Math.round(panelWidth * cdProgress));
				graphics.fill(panelX, rowY + 1, panelX + wipeW, rowY + rowHeight, 0x7CE4E4E7);
			}

			float flash = AbilityState.getSlotFlashProgress(slot);
			if (flash > 0.0f) {
				int alpha = Math.round(flash * 110.0f);
				int rgb = spell.accentArgb() & 0x00FFFFFF;
				graphics.fill(panelX, rowY + 1, panelX + panelWidth, rowY + rowHeight, (alpha << 24) | rgb);
			}

			Component moveName = Component.translatable(spell.translationKey());
			float nameScale = spells.size() > 5 ? 0.94f : 1.0f;
			int nameVisualH = Math.round(FONT_CAP_HEIGHT * nameScale);
			drawScaledText(
				graphics,
				mc.font,
				moveName,
				panelX + 7,
				rowY + 1 + Math.round(((rowHeight - 1) - nameVisualH) * 0.5f),
				nameScale,
				0xFFFFFFFF,
				true
			);

			float keyScale = spells.size() > 5 ? 0.92f : 0.98f;
			String keyLabel = (spell == CombatSpell.SUKUNA_SLASH_PROJECTILE || spell == CombatSpell.SUKUNA_CUTTING_DASH || spell == CombatSpell.SUKUNA_SPIDER_CUT || spell == CombatSpell.SUKUNA_REALITY_SLASH || spell == CombatSpell.SUKUNA_FUGA)
				? spell.defaultKeyLabel()
				: JjkcraftClient.getMoveKeyLabel(slot, spell.defaultKeyLabel());
			String keyText = "[" + keyLabel + "]";
			int keyW = Math.round(mc.font.width(keyText) * keyScale);
			int keyVisualH = Math.round(FONT_CAP_HEIGHT * keyScale);
			drawScaledText(
				graphics,
				mc.font,
				keyText,
				panelX + panelWidth - 6 - keyW,
				rowY + 1 + Math.round(((rowHeight - 1) - keyVisualH) * 0.5f),
				keyScale,
				0xFFE2E8F0,
				true
			);
		}

		graphics.pose().popMatrix();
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
