package com.jjkcraft.client.skilltree;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.client.character.ClientCharacterState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * JJKCRAFT Skill Tree base screen (Concept 3 — Minecraft Advancements HD pixel-art style).
 * - Top-left Creative tabs: switch between Survival Inventory (Chest) and Skill Tree (Cursed Energy).
 * - Left-side stone tabs: Occult Energy, Body, and Innate Technique when a character is equipped.
 * - Draggable center grid with a single ornate golden "Empty" node that opens the Concept 3 detail popup.
 * - Zero spells are locked.
 */
public final class JjkSkillTreeScreen extends Screen {
	private static final Identifier CHEST_ICON =
		JjkcraftMod.id("textures/gui/tab_survival_chest.png");
	private static final Identifier CURSED_ENERGY_ICON =
		JjkcraftMod.id("textures/gui/tab_cursed_energy.png");
	private static final Identifier EMPTY_NODE_ICON =
		JjkcraftMod.id("textures/gui/skill_empty_node.png");
	private static final Identifier COOLDOWN_ICON =
		JjkcraftMod.id("textures/gui/icon_cooldown.png");
	private static final Identifier LOCK_ICON =
		JjkcraftMod.id("textures/gui/icon_lock.png");

	private static final int PANEL_WIDTH = 264;
	private static final int PANEL_HEIGHT = 172;
	private static final int LEFT_TAB_WIDTH = 28;
	private static final int LEFT_TAB_HEIGHT = 28;
	private static final int NODE_SIZE = 28;
	private static final int POPUP_WIDTH = 134;
	private static final int POPUP_HEIGHT = 136;

	private static final double MIN_SCROLL_X = -140.0;
	private static final double MAX_SCROLL_X = 140.0;
	private static final double MIN_SCROLL_Y = -90.0;
	private static final double MAX_SCROLL_Y = 90.0;
	private static final double MIN_ZOOM = 0.6;
	private static final double MAX_ZOOM = 2.0;
	private static final double ZOOM_STEP = 0.15;

	private SkillTreeTab activeTab;
	private double scrollX = 0.0;
	private double scrollY = 0.0;
	private double zoom = 1.0;
	private boolean draggingGrid = false;
	private boolean dragMoved = false;
	private boolean pressStartedOnNode = false;
	private double dragDistance = 0.0;
	private boolean popupOpen = false;
	private boolean previewUnlocked = false;

	public JjkSkillTreeScreen() {
		this(SkillTreeTab.OCCULT_ENERGY);
	}

	public JjkSkillTreeScreen(SkillTreeTab initialTab) {
		super(Component.translatable("gui.jjkcraft.skill_tree.title"));
		this.activeTab = (initialTab != null && initialTab.isUnlocked())
			? initialTab
			: SkillTreeTab.OCCULT_ENERGY;
	}

	private int panelX() {
		return (this.width - PANEL_WIDTH) / 2;
	}

	private int panelY() {
		return (this.height - PANEL_HEIGHT) / 2 + 8;
	}

	private int gridX() {
		return panelX() + 10;
	}

	private int gridY() {
		return panelY() + 19;
	}

	private int gridWidth() {
		return PANEL_WIDTH - 20;
	}

	private int gridHeight() {
		return PANEL_HEIGHT - 29;
	}

	private double gridCenterX() {
		return gridX() + gridWidth() / 2.0;
	}

	private double gridCenterY() {
		return gridY() + gridHeight() / 2.0;
	}

	private int emptyNodeX() {
		return gridX() + (gridWidth() - NODE_SIZE) / 2 + (int) Math.round(this.scrollX);
	}

	private int emptyNodeY() {
		return gridY() + (gridHeight() - NODE_SIZE) / 2 - 4 + (int) Math.round(this.scrollY);
	}

	private int popupX() {
		int preferred = panelX() + PANEL_WIDTH - 22;
		return Math.min(preferred, this.width - POPUP_WIDTH - 6);
	}

	private int popupY() {
		return panelY() + 18;
	}

	@Override
	protected void init() {
		super.init();
		if (!this.activeTab.isUnlocked()) {
			this.activeTab = SkillTreeTab.OCCULT_ENERGY;
		}

		Minecraft mc = Minecraft.getInstance();

		// Top tab #1: Return to Survival Inventory (Chest)
		this.addRenderableWidget(new InventoryTopTabWidget(
			Component.translatable("gui.jjkcraft.tab.survival_inventory"),
			CHEST_ICON,
			false,
			InventoryTopTabWidget.Theme.CONCEPT_THREE,
			() -> panelX() + 4,
			() -> panelY() - InventoryTopTabWidget.TAB_HEIGHT_INACTIVE + 2,
			() -> {
				if (mc.player != null) {
					mc.gui.setScreen(new InventoryScreen(mc.player));
				}
			}
		));

		// Top tab #2: JJKCRAFT Skill Tree (Active)
		this.addRenderableWidget(new InventoryTopTabWidget(
			Component.translatable("gui.jjkcraft.tab.skill_tree"),
			CURSED_ENERGY_ICON,
			true,
			InventoryTopTabWidget.Theme.CONCEPT_THREE,
			() -> panelX() + 4 + InventoryTopTabWidget.TAB_WIDTH + 2,
			() -> panelY() - InventoryTopTabWidget.TAB_HEIGHT_ACTIVE + 3,
			() -> {}
		));

		// Left-side category stone tabs
		List<SkillTreeTab> tabs = SkillTreeTab.visibleTabs();
		for (int i = 0; i < tabs.size(); i++) {
			SkillTreeTab tab = tabs.get(i);
			int index = i;
			this.addRenderableWidget(new LeftCategoryTabWidget(
				tab,
				panelX() - LEFT_TAB_WIDTH + 2,
				panelY() + 24 + index * (LEFT_TAB_HEIGHT + 4)
			));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractBackground(graphics, mouseX, mouseY, delta);
		Minecraft mc = Minecraft.getInstance();

		int px = panelX();
		int py = panelY();

		// Detailed Concept 3 chiseled dark slate stone window frame
		drawChiseledStoneFrame(graphics, px, py, PANEL_WIDTH, PANEL_HEIGHT);

		// Header title & equipped character label
		graphics.text(mc.font, this.activeTab.title(), px + 11, py + 6, 0xFFF8FAFC, true);
		Component charLabel = ClientCharacterState.get() != null
			? Component.translatable(ClientCharacterState.get().translationKey())
			: Component.literal("Empty");
		int charWidth = mc.font.width(charLabel);
		graphics.text(mc.font, charLabel, px + PANEL_WIDTH - charWidth - 11, py + 6, this.activeTab.accentArgb(), true);

		// Recessed inner grid filling the entire frame (no bottom bar)
		int gx = gridX();
		int gy = gridY();
		int gw = gridWidth();
		int gh = gridHeight();

		graphics.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, 0xFF0A0C10);
		graphics.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF1B1E28);
		graphics.fill(gx, gy, gx + gw, gy + gh, 0xFF101218);

		graphics.enableScissor(gx, gy, gx + gw, gy + gh);

		float cx = (float) gridCenterX();
		float cy = (float) gridCenterY();
		float z = (float) this.zoom;

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(z, z);
		graphics.pose().translate(-cx, -cy);

		int worldLeft = (int) Math.floor(cx + (gx - cx) / this.zoom) - 16;
		int worldRight = (int) Math.ceil(cx + (gx + gw - cx) / this.zoom) + 16;
		int worldTop = (int) Math.floor(cy + (gy - cy) / this.zoom) - 16;
		int worldBottom = (int) Math.ceil(cy + (gy + gh - cy) / this.zoom) + 16;

		int anchorX = (int) Math.round(cx + this.scrollX);
		int anchorY = (int) Math.round(cy + this.scrollY);
		int firstGridX = worldLeft + Math.floorMod(anchorX - worldLeft, 16);
		int firstGridY = worldTop + Math.floorMod(anchorY - worldTop, 16);

		for (int x = firstGridX; x <= worldRight; x += 16) {
			graphics.fill(x, worldTop, x + 1, worldBottom, 0xFF1A1E29);
		}
		for (int y = firstGridY; y <= worldBottom; y += 16) {
			graphics.fill(worldLeft, y, worldRight, y + 1, 0xFF1A1E29);
		}

		// Ornate Concept 3 golden square "Empty" node (pans with scrollX/scrollY, scales with zoom)
		int nx = emptyNodeX();
		int ny = emptyNodeY();
		boolean overPopup = this.popupOpen && isInsidePopup(mouseX, mouseY);
		boolean nodeHovered = isInsideGrid(mouseX, mouseY) && !overPopup && isHoveringEmptyNode(mouseX, mouseY);
		drawOrnateSkillSquare(graphics, nx, ny, NODE_SIZE, this.popupOpen || nodeHovered, EMPTY_NODE_ICON);

		Component emptyTitle = Component.translatable("gui.jjkcraft.skill_tree.node.empty");
		int labelW = mc.font.width(emptyTitle);
		graphics.text(
			mc.font,
			emptyTitle,
			nx + (NODE_SIZE - labelW) / 2,
			ny + NODE_SIZE + 4,
			0xFFF1F5F9,
			true
		);

		graphics.pose().popMatrix();

		// Subtle inner top/left shadow vignette inside grid
		graphics.fill(gx, gy, gx + gw, gy + 1, 0xFF0A0C11);
		graphics.fill(gx, gy, gx + 1, gy + gh, 0xFF0A0C11);

		graphics.disableScissor();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		if (this.popupOpen) {
			drawDetailPopup(graphics, mouseX, mouseY);
		}
	}

	private void drawChiseledStoneFrame(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		// Crisp outer dark border
		graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF090B10);
		// Base stone slate
		graphics.fill(x, y, x + w, y + h, 0xFF2D313C);

		// Top & left chiseled highlights
		graphics.fill(x, y, x + w, y + 2, 0xFF565D70);
		graphics.fill(x, y, x + 2, y + h, 0xFF565D70);
		graphics.fill(x + 2, y + 2, x + w - 2, y + 3, 0xFF3E4454);
		graphics.fill(x + 2, y + 2, x + 3, y + h - 2, 0xFF3E4454);

		// Bottom & right chiseled shadows
		graphics.fill(x, y + h - 2, x + w, y + h, 0xFF14161E);
		graphics.fill(x + w - 2, y, x + w, y + h, 0xFF14161E);
		graphics.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0xFF20242E);
		graphics.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, 0xFF20242E);

		// Pixel-art stone mortar joints & micro bevels along frame edges
		for (int sx = x + 24; sx < x + w - 16; sx += 32) {
			graphics.fill(sx, y + 2, sx + 1, y + 9, 0xFF1F232C);
			graphics.fill(sx + 1, y + 2, sx + 2, y + 8, 0xFF3B404E);
			graphics.fill(sx + 12, y + h - 9, sx + 13, y + h - 2, 0xFF1F232C);
			graphics.fill(sx + 13, y + h - 8, sx + 14, y + h - 2, 0xFF3B404E);
		}
		for (int sy = y + 28; sy < y + h - 20; sy += 30) {
			graphics.fill(x + 2, sy, x + 9, sy + 1, 0xFF1F232C);
			graphics.fill(x + w - 9, sy + 8, x + w - 2, sy + 9, 0xFF1F232C);
		}

		// Corner stone brackets
		graphics.fill(x + 3, y + 3, x + 7, y + 4, 0xFF6B7388);
		graphics.fill(x + 3, y + 3, x + 4, y + 7, 0xFF6B7388);
		graphics.fill(x + w - 7, y + 3, x + w - 3, y + 4, 0xFF474E61);
		graphics.fill(x + 3, y + h - 4, x + 7, y + h - 3, 0xFF20242E);
	}

	private void drawOrnateSkillSquare(
		GuiGraphicsExtractor graphics,
		int x,
		int y,
		int size,
		boolean active,
		Identifier icon
	) {
		// Outer selection/hover aura when clicked or hovered
		if (active) {
			graphics.fill(x - 3, y - 3, x + size + 3, y + size + 3, 0xFFE2E8F0);
		}
		graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF090B10);

		// Gold Advancement beveled border
		int goldLight = active ? 0xFFFEF08A : 0xFFFACC15;
		int goldMid = 0xFFD97706;
		int goldDark = 0xFF92400E;

		graphics.fill(x, y, x + size, y + size, goldMid);
		graphics.fill(x, y, x + size, y + 2, goldLight);
		graphics.fill(x, y, x + 2, y + size, goldLight);
		graphics.fill(x, y + size - 2, x + size, y + size, goldDark);
		graphics.fill(x + size - 2, y, x + size, y + size, goldDark);

		// Corner rivets
		graphics.fill(x + 1, y + 1, x + 3, y + 3, 0xFFFEF9C3);
		graphics.fill(x + size - 3, y + 1, x + size - 1, y + 3, 0xFFF59E0B);
		graphics.fill(x + 1, y + size - 3, x + 3, y + size - 1, 0xFFF59E0B);
		graphics.fill(x + size - 3, y + size - 3, x + size - 1, y + size - 1, 0xFF78350F);

		// Inner dark recessed obsidian socket
		graphics.fill(x + 3, y + 3, x + size - 3, y + size - 3, 0xFF0A0C12);
		graphics.fill(x + 4, y + 4, x + size - 4, y + size - 4, 0xFF141824);
		graphics.fill(x + 4, y + 4, x + size - 4, y + 5, 0xFF0D1018);

		int iconOffset = (size - 16) / 2;
		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			icon,
			x + iconOffset, y + iconOffset,
			0.0f, 0.0f,
			16, 16,
			16, 16
		);
	}

	private void drawDetailPopup(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Minecraft mc = Minecraft.getInstance();
		int px = popupX();
		int py = popupY();

		// Subtle drop shadow + chiseled stone popup frame
		graphics.fill(px + 2, py + 2, px + POPUP_WIDTH + 3, py + POPUP_HEIGHT + 3, 0x88000000);
		drawChiseledStoneFrame(graphics, px, py, POPUP_WIDTH, POPUP_HEIGHT);
		graphics.fill(px + 5, py + 5, px + POPUP_WIDTH - 5, py + POPUP_HEIGHT - 5, 0xFF151821);

		// Header: mini golden Empty icon + node title + [x] close button
		drawOrnateSkillSquare(graphics, px + 9, py + 9, 20, false, EMPTY_NODE_ICON);
		graphics.text(mc.font, Component.translatable("gui.jjkcraft.skill_tree.node.empty"), px + 34, py + 15, 0xFFF8FAFC, true);

		int closeX = px + POPUP_WIDTH - 17;
		int closeY = py + 8;
		boolean hoverClose = mouseX >= closeX && mouseX < closeX + 10 && mouseY >= closeY && mouseY < closeY + 10;
		graphics.fill(closeX, closeY, closeX + 10, closeY + 10, hoverClose ? 0xFF3E4454 : 0xFF232732);
		graphics.text(mc.font, Component.literal("x"), closeX + 3, closeY + 1, hoverClose ? 0xFFFFFFFF : 0xFF94A3B8, false);

		graphics.fill(px + 9, py + 33, px + POPUP_WIDTH - 9, py + 34, 0xFF2B303E);

		// Stat 1: Cursed Energy Cost
		graphics.blit(RenderPipelines.GUI_TEXTURED, CURSED_ENERGY_ICON, px + 9, py + 38, 0.0f, 0.0f, 16, 16, 16, 16);
		graphics.text(mc.font, Component.translatable("gui.jjkcraft.skill_tree.popup.ce_cost"), px + 29, py + 38, 0xFF94A3B8, false);
		graphics.text(mc.font, Component.translatable("gui.jjkcraft.skill_tree.popup.ce_value"), px + 29, py + 47, 0xFFF1F5F9, true);

		// Stat 2: Cooldown
		graphics.blit(RenderPipelines.GUI_TEXTURED, COOLDOWN_ICON, px + 9, py + 60, 0.0f, 0.0f, 16, 16, 16, 16);
		graphics.text(mc.font, Component.translatable("gui.jjkcraft.skill_tree.popup.cooldown"), px + 29, py + 60, 0xFF94A3B8, false);
		graphics.text(mc.font, Component.translatable("gui.jjkcraft.skill_tree.popup.cooldown_value"), px + 29, py + 69, 0xFFF1F5F9, true);

		// Description
		List<FormattedCharSequence> lines = mc.font.split(this.activeTab.emptyNodeDescription(), POPUP_WIDTH - 18);
		int lineY = py + 82;
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			graphics.text(mc.font, lines.get(i), px + 9, lineY + i * 10, 0xFFCBD5E1, false);
		}

		// Bottom gold-bordered Unlock button
		int btnX = px + 9;
		int btnY = py + POPUP_HEIGHT - 26;
		int btnW = POPUP_WIDTH - 18;
		int btnH = 18;
		boolean hoverBtn = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;

		int btnBorder = this.previewUnlocked ? 0xFF34D399 : (hoverBtn ? 0xFFFEF08A : 0xFFEAB308);
		int btnFill = hoverBtn ? 0xFF282D3B : 0xFF1B1F29;
		graphics.fill(btnX, btnY, btnX + btnW, btnY + btnH, btnBorder);
		graphics.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, btnFill);

		Component btnLabel = Component.translatable(
			this.previewUnlocked
				? "gui.jjkcraft.skill_tree.popup.unlocked"
				: "gui.jjkcraft.skill_tree.popup.unlock"
		);
		int labelW = mc.font.width(btnLabel);
		int totalW = 12 + 4 + labelW;
		int startX = btnX + (btnW - totalW) / 2;

		graphics.blit(RenderPipelines.GUI_TEXTURED, LOCK_ICON, startX, btnY + 3, 0.0f, 0.0f, 12, 12, 16, 16);
		graphics.text(
			mc.font,
			btnLabel,
			startX + 16,
			btnY + 5,
			this.previewUnlocked ? 0xFF6EE7B7 : 0xFFFACC15,
			true
		);
	}

	private boolean isInsideGrid(double mouseX, double mouseY) {
		int gx = gridX();
		int gy = gridY();
		return mouseX >= gx && mouseX < gx + gridWidth() && mouseY >= gy && mouseY < gy + gridHeight();
	}

	private boolean isHoveringEmptyNode(double mouseX, double mouseY) {
		double cx = gridCenterX();
		double cy = gridCenterY();
		double worldMouseX = cx + (mouseX - cx) / this.zoom;
		double worldMouseY = cy + (mouseY - cy) / this.zoom;
		int nx = emptyNodeX();
		int ny = emptyNodeY();
		return worldMouseX >= nx && worldMouseX < nx + NODE_SIZE && worldMouseY >= ny && worldMouseY < ny + NODE_SIZE;
	}

	private boolean isInsidePopup(double mouseX, double mouseY) {
		int px = popupX();
		int py = popupY();
		return mouseX >= px && mouseX < px + POPUP_WIDTH && mouseY >= py && mouseY < py + POPUP_HEIGHT;
	}

	private void clampScroll() {
		this.scrollX = Math.max(MIN_SCROLL_X, Math.min(MAX_SCROLL_X, this.scrollX));
		this.scrollY = Math.max(MIN_SCROLL_Y, Math.min(MAX_SCROLL_Y, this.scrollY));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		boolean isLeftClick = event.button() == InputConstants.MOUSE_BUTTON_LEFT;

		if (isLeftClick && this.popupOpen && isInsidePopup(event.x(), event.y())) {
			int px = popupX();
			int py = popupY();
			int closeX = px + POPUP_WIDTH - 17;
			int closeY = py + 8;
			if (event.x() >= closeX && event.x() < closeX + 10 && event.y() >= closeY && event.y() < closeY + 10) {
				this.popupOpen = false;
				return true;
			}

			int btnX = px + 9;
			int btnY = py + POPUP_HEIGHT - 26;
			int btnW = POPUP_WIDTH - 18;
			int btnH = 18;
			if (event.x() >= btnX && event.x() < btnX + btnW && event.y() >= btnY && event.y() < btnY + btnH) {
				this.previewUnlocked = !this.previewUnlocked;
				return true;
			}
			return true;
		}

		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (isLeftClick && isInsideGrid(event.x(), event.y())) {
			this.setFocused(null);
			this.setDragging(true);
			this.draggingGrid = true;
			this.dragMoved = false;
			this.dragDistance = 0.0;
			this.pressStartedOnNode = isHoveringEmptyNode(event.x(), event.y());
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.draggingGrid && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			this.dragDistance += Math.hypot(dragX, dragY);
			if (this.dragDistance > 4.0) {
				this.dragMoved = true;
			}
			this.scrollX += dragX / this.zoom;
			this.scrollY += dragY / this.zoom;
			clampScroll();
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.draggingGrid && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			boolean clickedNode = !this.dragMoved && this.pressStartedOnNode;
			this.draggingGrid = false;
			this.dragMoved = false;
			this.pressStartedOnNode = false;
			this.dragDistance = 0.0;
			this.setDragging(false);
			if (clickedNode) {
				this.popupOpen = !this.popupOpen;
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (isInsideGrid(mouseX, mouseY) && !(this.popupOpen && isInsidePopup(mouseX, mouseY))) {
			if (verticalAmount != 0.0) {
				double step = Math.signum(verticalAmount) * ZOOM_STEP;
				this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, this.zoom + step));
			}
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private final class LeftCategoryTabWidget extends AbstractWidget {
		private final SkillTreeTab tab;

		LeftCategoryTabWidget(SkillTreeTab tab, int x, int y) {
			super(x, y, LEFT_TAB_WIDTH, LEFT_TAB_HEIGHT, tab.title());
			this.tab = tab;
			this.setTooltip(Tooltip.create(tab.title()));
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
			int x = this.getX();
			int y = this.getY();
			int w = this.width;
			int h = this.height;
			boolean selected = JjkSkillTreeScreen.this.activeTab == this.tab;
			boolean hovered = this.isHovered();

			int stoneBody = selected ? 0xFF333846 : (hovered ? 0xFF282C38 : 0xFF1E212B);
			int stoneLight = selected ? 0xFF565D70 : 0xFF3E4454;
			int stoneDark = 0xFF14161E;
			int accent = selected ? this.tab.accentArgb() : stoneLight;

			graphics.fill(x, y + 1, x + 1, y + h - 1, 0xFF090B10);
			graphics.fill(x + 1, y, x + w, y + 1, 0xFF090B10);
			graphics.fill(x + 1, y + h - 1, x + w, y + h, 0xFF090B10);

			graphics.fill(x + 1, y + 1, x + w, y + h - 1, stoneBody);
			graphics.fill(x + 1, y + 1, x + 3, y + h - 1, accent);
			graphics.fill(x + 3, y + 1, x + w, y + 2, stoneLight);
			graphics.fill(x + 3, y + h - 2, x + w, y + h - 1, stoneDark);

			graphics.blit(
				RenderPipelines.GUI_TEXTURED,
				this.tab.iconTexture(),
				x + 6, y + 6,
				0.0f, 0.0f,
				16, 16,
				16, 16
			);
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			super.onClick(event, doubleClick);
			if (JjkSkillTreeScreen.this.activeTab != this.tab) {
				JjkSkillTreeScreen.this.activeTab = this.tab;
				JjkSkillTreeScreen.this.scrollX = 0.0;
				JjkSkillTreeScreen.this.scrollY = 0.0;
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
			this.defaultButtonNarrationText(narrationElementOutput);
		}
	}
}
