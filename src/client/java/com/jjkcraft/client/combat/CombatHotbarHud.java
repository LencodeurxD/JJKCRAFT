package com.jjkcraft.client.combat;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.spell.CombatSpell;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public final class CombatHotbarHud {
	private static final Identifier COMBAT_HOTBAR_TEXTURE =
		JjkcraftMod.id("textures/gui/combat_hotbar.png");
	private static final Identifier COMBAT_SELECTION_TEXTURE =
		JjkcraftMod.id("textures/gui/combat_hotbar_selection.png");
	private static final Identifier COMBAT_BADGE_TEXTURE =
		JjkcraftMod.id("textures/gui/combat_mode_badge.png");

	private static final int HOTBAR_WIDTH = 182;
	private static final int HOTBAR_HEIGHT = 22;
	private static final int SELECTION_SIZE = 24;

	private CombatHotbarHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !CombatModeState.isCombatModeActive()) {
			return;
		}

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		int x = screenWidth / 2 - HOTBAR_WIDTH / 2;
		int y = screenHeight - HOTBAR_HEIGHT;

		// 1. Fond custom de la hotbar de combat (182x22)
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			COMBAT_HOTBAR_TEXTURE,
			x, y,
			0.0f, 0.0f,
			HOTBAR_WIDTH, HOTBAR_HEIGHT,
			HOTBAR_WIDTH, HOTBAR_HEIGHT
		);

		// 2. Badge Mode Combat à gauche de la hotbar (16x16)
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			COMBAT_BADGE_TEXTURE,
			x - 22, y + 3,
			0.0f, 0.0f,
			16, 16,
			16, 16
		);

		// 3. Cadre de sélection du slot actif (24x24)
		int selected = CombatModeState.getSelectedSpellSlot();
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			COMBAT_SELECTION_TEXTURE,
			x - 1 + selected * 20, y - 1,
			0.0f, 0.0f,
			SELECTION_SIZE, SELECTION_SIZE,
			SELECTION_SIZE, SELECTION_SIZE
		);

		// 4. Icônes de sorts, cooldowns, flash d'activation et numéros 1..9
		for (int i = 0; i < CombatModeState.SLOT_COUNT; i++) {
			int slotX = x + 3 + i * 20;
			int slotY = y + 3;
			CombatSpell spell = CombatSpell.bySlot(i);

			if (spell != null) {
				graphics.blit(
					RenderPipelines.GUI_TEXTURED,
					spell.iconTexture(),
					slotX, slotY,
					0.0f, 0.0f,
					16, 16,
					16, 16
				);
			}

			// Mugen actif : liseré discret sur son propre emplacement (visible par le joueur seulement)
			if (spell == CombatSpell.MUGEN && MugenClientState.isActive()) {
				int rgb = spell.accentArgb() & 0x00FFFFFF;
				int border = 0xFF000000 | rgb;
				graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0x44000000 | rgb);
				graphics.fill(slotX - 1, slotY - 1, slotX + 17, slotY, border);
				graphics.fill(slotX - 1, slotY + 16, slotX + 17, slotY + 17, border);
				graphics.fill(slotX - 1, slotY, slotX, slotY + 16, border);
				graphics.fill(slotX + 16, slotY, slotX + 17, slotY + 16, border);
			}

			float flash = CombatModeState.getSlotFlashProgress(i);
			if (flash > 0.0f) {
				int alpha = (int) (flash * 145.0f);
				int rgb = (spell != null ? spell.accentArgb() : 0xFF38BDF8) & 0x00FFFFFF;
				graphics.fill(slotX, slotY, slotX + 16, slotY + 16, (alpha << 24) | rgb);
			}

			float cdProgress = CombatModeState.getSlotCooldownProgress(i);
			if (cdProgress > 0.0f) {
				int overlayHeight = Math.max(1, Math.round(16.0f * cdProgress));
				graphics.fill(slotX, slotY + (16 - overlayHeight), slotX + 16, slotY + 16, 0xAA05070C);
				float seconds = CombatModeState.getSlotCooldownTicks(i) / 20.0f;
				String cdLabel = String.format(Locale.ROOT, "%.1f", seconds);
				graphics.text(mc.font, cdLabel, slotX + 1, slotY + 8, 0xFFF8FAFC, true);
			}

			String keyLabel = String.valueOf(i + 1);
			int textColor = (i == selected) ? 0xFFE0F7FF : 0xFF94A3B8;
			graphics.text(mc.font, keyLabel, slotX + 1, slotY + 1, textColor, true);
		}

		// 5. Libellé du sort sélectionné ou "MODE COMBAT" au-dessus de la barre d'XP
		CombatSpell activeSpell = CombatSpell.bySlot(selected);
		Component label = activeSpell != null
			? Component.translatable(activeSpell.translationKey())
			: Component.translatable("hud.jjkcraft.combat_mode");
		int labelColor = activeSpell != null ? activeSpell.accentArgb() : 0xFF38BDF8;
		int textWidth = mc.font.width(label);
		graphics.text(
			mc.font,
			label,
			screenWidth / 2 - textWidth / 2,
			y - 32,
			labelColor,
			true
		);
	}
}
