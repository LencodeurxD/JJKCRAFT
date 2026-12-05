package com.jjkcraft.client.skilltree;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.IntSupplier;

/**
 * Onglet rectangulaire style Inventaire Créatif placé en haut à gauche
 * pour basculer entre l'inventaire Survie (coffre) et le menu JJKCRAFT (énergie occulte).
 */
public final class InventoryTopTabWidget extends AbstractWidget {
	public enum Theme {
		VANILLA_INVENTORY,
		CONCEPT_THREE
	}

	public static final int TAB_WIDTH = 26;
	public static final int TAB_HEIGHT_INACTIVE = 28;
	public static final int TAB_HEIGHT_ACTIVE = 31;

	private final Identifier iconTexture;
	private final boolean selected;
	private final Theme theme;
	private final IntSupplier xSupplier;
	private final IntSupplier ySupplier;
	private final Runnable onActivate;

	public InventoryTopTabWidget(
		Component label,
		Identifier iconTexture,
		boolean selected,
		Theme theme,
		IntSupplier xSupplier,
		IntSupplier ySupplier,
		Runnable onActivate
	) {
		super(
			xSupplier.getAsInt(),
			ySupplier.getAsInt(),
			TAB_WIDTH,
			selected ? TAB_HEIGHT_ACTIVE : TAB_HEIGHT_INACTIVE,
			label
		);
		this.iconTexture = iconTexture;
		this.selected = selected;
		this.theme = theme;
		this.xSupplier = xSupplier;
		this.ySupplier = ySupplier;
		this.onActivate = onActivate;
		this.setTooltip(Tooltip.create(label));
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		// Suit dynamiquement leftPos/topPos (ex. ouverture du Livre de recettes)
		this.setX(this.xSupplier.getAsInt());
		this.setY(this.ySupplier.getAsInt());

		int x = this.getX();
		int y = this.getY();
		int w = this.width;
		int h = this.height;
		boolean hovered = this.isHovered();

		int borderOuter;
		int highlight;
		int shadow;
		int body;

		if (this.theme == Theme.VANILLA_INVENTORY) {
			borderOuter = 0xFF000000;
			highlight = this.selected ? 0xFFFFFFFF : 0xFFB8B8B8;
			shadow = 0xFF555555;
			body = this.selected ? 0xFFC6C6C6 : (hovered ? 0xFFA3A3A3 : 0xFF8B8B8B);
		} else {
			borderOuter = 0xFF090B10;
			highlight = this.selected ? 0xFF6B7388 : 0xFF3E4454;
			shadow = 0xFF151821;
			body = this.selected ? 0xFF333846 : (hovered ? 0xFF282C38 : 0xFF20232D);
		}

		// Creative-style rectangular tab with 1px beveled top corners
		graphics.fill(x + 1, y, x + w - 1, y + 1, borderOuter);
		graphics.fill(x, y + 1, x + 1, y + h, borderOuter);
		graphics.fill(x + w - 1, y + 1, x + w, y + h, borderOuter);

		graphics.fill(x + 1, y + 1, x + w - 1, y + h, body);
		graphics.fill(x + 1, y + 1, x + w - 1, y + 2, highlight);
		graphics.fill(x + 1, y + 2, x + 2, y + h, highlight);
		graphics.fill(x + w - 2, y + 2, x + w - 1, y + h, shadow);

		if (!this.selected) {
			graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, borderOuter);
		}

		int iconX = x + (w - 16) / 2;
		int iconY = y + (this.selected ? 6 : 5);
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			this.iconTexture,
			iconX, iconY,
			0.0f, 0.0f,
			16, 16,
			16, 16
		);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		super.onClick(event, doubleClick);
		if (!this.selected) {
			this.onActivate.run();
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		this.defaultButtonNarrationText(narrationElementOutput);
	}
}
