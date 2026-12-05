package com.jjkcraft.client.skilltree;

import com.jjkcraft.JjkcraftMod;
import com.jjkcraft.network.SkillTreePayloads;
import com.jjkcraft.skilltree.SkillTreeDefinition;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Écran Skill Tree multi-nœuds JJKCRAFT (Minecraft 26.3 / Concept 3).
 * Affiche toutes les branches colorées, icônes dédiées, titres lisibles sans chevauchement,
 * infobulles au survol et déblocages réseau sécurisés.
 */
public final class JjkSkillTreeScreen extends Screen {
	private static final Identifier CHEST_ICON = JjkcraftMod.id("textures/gui/tab_survival_chest.png");
	private static final Identifier CURSED_ENERGY_ICON = JjkcraftMod.id("textures/gui/tab_cursed_energy.png");
	private static final Identifier COOLDOWN_ICON = JjkcraftMod.id("textures/gui/icon_cooldown.png");

	private static final int PANEL_WIDTH = 304;
	private static final int PANEL_HEIGHT = 198;
	private static final int LEFT_TAB_WIDTH = 28;
	private static final int LEFT_TAB_HEIGHT = 28;
	private static final int NODE_SIZE = 22;
	private static final int POPUP_WIDTH = 166;
	private static final int POPUP_HEIGHT = 176;
	private static final double WORLD_SCALE = 0.44;
	private static final double MIN_SCROLL_X = -520.0;
	private static final double MAX_SCROLL_X = 520.0;
	private static final double MIN_SCROLL_Y = -420.0;
	private static final double MAX_SCROLL_Y = 420.0;
	private static final double MIN_ZOOM = 0.40;
	private static final double MAX_ZOOM = 2.0;
	private static final double ZOOM_STEP = 0.12;

	private SkillTreeTab activeTab;
	private double scrollX = 0.0;
	private double scrollY = 58.0;
	private double zoom = 0.85;
	private boolean draggingGrid = false;
	private boolean dragMoved = false;
	private SkillTreeDefinition.SkillNodeDef pressedNode = null;
	private double dragDistance = 0.0;
	private SkillTreeDefinition.SkillNodeDef selectedNode = null;
	private String popupErrorMessage = null;

	public JjkSkillTreeScreen() {
		this(SkillTreeTab.BODY);
	}

	public JjkSkillTreeScreen(SkillTreeTab initialTab) {
		super(Component.translatableWithFallback("gui.jjkcraft.skill_tree.title", "Skill Tree"));
		this.activeTab = (initialTab != null && initialTab.isUnlocked())
			? initialTab
			: SkillTreeTab.OCCULT_ENERGY;
	}

	private String activeCategoryId() {
		return this.activeTab.name().toLowerCase(Locale.ROOT);
	}

	private int panelX() { return (this.width - PANEL_WIDTH) / 2; }
	private int panelY() { return (this.height - PANEL_HEIGHT) / 2 + 8; }
	private int gridX() { return panelX() + 10; }
	private int gridY() { return panelY() + 19; }
	private int gridWidth() { return PANEL_WIDTH - 20; }
	private int gridHeight() { return PANEL_HEIGHT - 29; }
	private double gridCenterX() { return gridX() + gridWidth() / 2.0; }
	private double gridCenterY() { return gridY() + gridHeight() / 2.0; }

	private int nodeScreenX(SkillTreeDefinition.SkillNodeDef node) {
		return (int) Math.round(gridCenterX() + (node.gridX() * 16.0 * WORLD_SCALE) + this.scrollX - NODE_SIZE / 2.0);
	}

	private int nodeScreenY(SkillTreeDefinition.SkillNodeDef node) {
		return (int) Math.round(gridCenterY() + (node.gridY() * 16.0 * WORLD_SCALE) + this.scrollY - NODE_SIZE / 2.0);
	}

	private int popupX() {
		return Math.min(panelX() + PANEL_WIDTH - 14, this.width - POPUP_WIDTH - 6);
	}

	private int popupY() {
		return Math.max(6, panelY() + 12);
	}

	private void resetCameraForActiveTab() {
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(activeCategoryId());
		if (nodes.isEmpty()) {
			this.scrollX = 0.0;
			this.scrollY = 0.0;
			this.zoom = 0.90;
			return;
		}
		SkillTreeDefinition.SkillNodeDef focus = nodes.get(0);
		for (SkillTreeDefinition.SkillNodeDef n : nodes) {
			if (n.isRoot()) { focus = n; break; }
		}
		this.scrollX = -(focus.gridX() * 16.0 * WORLD_SCALE);
		this.scrollY = -(focus.gridY() * 16.0 * WORLD_SCALE) - 36.0;
		this.zoom = nodes.size() > 12 ? 0.78 : 0.95;
	}

	@Override
	protected void init() {
		super.init();
		if (!this.activeTab.isUnlocked()) {
			this.activeTab = SkillTreeTab.OCCULT_ENERGY;
		}
		resetCameraForActiveTab();
		Minecraft mc = Minecraft.getInstance();

		this.addRenderableWidget(new InventoryTopTabWidget(
			Component.translatableWithFallback("gui.jjkcraft.tab.survival_inventory", "Inventaire"),
			CHEST_ICON, false, InventoryTopTabWidget.Theme.CONCEPT_THREE,
			() -> panelX() + 4,
			() -> panelY() - InventoryTopTabWidget.TAB_HEIGHT_INACTIVE + 2,
			() -> { if (mc.player != null) mc.gui.setScreen(new InventoryScreen(mc.player)); }
		));

		this.addRenderableWidget(new InventoryTopTabWidget(
			Component.translatableWithFallback("gui.jjkcraft.tab.skill_tree", "Skill Tree"),
			CURSED_ENERGY_ICON, true, InventoryTopTabWidget.Theme.CONCEPT_THREE,
			() -> panelX() + 4 + InventoryTopTabWidget.TAB_WIDTH + 2,
			() -> panelY() - InventoryTopTabWidget.TAB_HEIGHT_ACTIVE + 3,
			() -> {}
		));

		List<SkillTreeTab> tabs = SkillTreeTab.visibleTabs();
		for (int i = 0; i < tabs.size(); i++) {
			this.addRenderableWidget(new LeftCategoryTabWidget(
				tabs.get(i),
				panelX() - LEFT_TAB_WIDTH + 2,
				panelY() + 24 + i * (LEFT_TAB_HEIGHT + 4)
			));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractBackground(graphics, mouseX, mouseY, delta);
		Minecraft mc = Minecraft.getInstance();
		int px = panelX();
		int py = panelY();
		drawChiseledStoneFrame(graphics, px, py, PANEL_WIDTH, PANEL_HEIGHT);

		graphics.text(mc.font, this.activeTab.title(), px + 11, py + 6, 0xFFF8FAFC, true);
		String statusText = "PC: " + ClientSkillTreeState.getSkillPoints()
			+ (ClientSkillTreeState.getMaxCe() > 0 ? "  |  CE: " + (int) ClientSkillTreeState.getCurrentCe() + "/" + (int) ClientSkillTreeState.getMaxCe() : "");
		int statusW = mc.font.width(statusText);
		graphics.text(mc.font, statusText, px + PANEL_WIDTH - statusW - 11, py + 6, this.activeTab.accentArgb(), true);

		int gx = gridX(), gy = gridY(), gw = gridWidth(), gh = gridHeight();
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
		for (int x = worldLeft + Math.floorMod(anchorX - worldLeft, 16); x <= worldRight; x += 16) {
			graphics.fill(x, worldTop, x + 1, worldBottom, 0xFF181C26);
		}
		for (int y = worldTop + Math.floorMod(anchorY - worldTop, 16); y <= worldBottom; y += 16) {
			graphics.fill(worldLeft, y, worldRight, y + 1, 0xFF181C26);
		}

		String catId = activeCategoryId();
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(catId);
		Map<String, SkillTreeDefinition.SkillNodeDef> byId = new HashMap<>();
		for (SkillTreeDefinition.SkillNodeDef n : nodes) byId.put(n.id(), n);

		// Lignes parent -> enfant
		for (SkillTreeDefinition.SkillNodeDef child : nodes) {
			int x2 = nodeScreenX(child) + NODE_SIZE / 2;
			int y2 = nodeScreenY(child) + NODE_SIZE / 2;
			SkillTreeDefinition.BranchDef childBranch = SkillTreeDefinition.getBranch(catId, child.branchId());
			int branchAccent = childBranch != null ? childBranch.accentArgb() : this.activeTab.accentArgb();
			for (String parentId : child.parentIds()) {
				SkillTreeDefinition.SkillNodeDef parent = byId.get(parentId);
				if (parent == null) continue;
				int x1 = nodeScreenX(parent) + NODE_SIZE / 2;
				int y1 = nodeScreenY(parent) + NODE_SIZE / 2;
				boolean activeEdge = ClientSkillTreeState.hasSkill(catId, parentId)
					&& ClientSkillTreeState.hasSkill(catId, child.id());
				boolean readyEdge = ClientSkillTreeState.hasSkill(catId, parentId) && !activeEdge;
				int lineColor = activeEdge ? branchAccent : (readyEdge ? 0xFF64748B : 0xFF2B3242);
				drawSteppedLine(graphics, x1, y1, x2, y2, lineColor);
			}
		}

		// Nœuds
		boolean overPopup = this.selectedNode != null && isInsidePopup(mouseX, mouseY);
		SkillTreeDefinition.SkillNodeDef hovered = overPopup ? null : findHoveredNode(mouseX, mouseY);
		for (SkillTreeDefinition.SkillNodeDef node : nodes) {
			int nx = nodeScreenX(node);
			int ny = nodeScreenY(node);
			boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
			boolean unlockable = canUnlock(catId, node);
			boolean selected = this.selectedNode == node || hovered == node;
			SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
			int branchAccent = br != null ? br.accentArgb() : this.activeTab.accentArgb();
			int frameColor = unlocked ? 0xFF10B981 : (unlockable ? 0xFFFACC15 : 0xFF475569);
			drawSkillSquare(graphics, nx, ny, NODE_SIZE, selected, frameColor, branchAccent, node.iconId(), unlocked || unlockable);

			// Étiquette compacte tronquée pour ne jamais se chevaucher
			if (this.zoom >= 0.62 || selected) {
				String rawTitle = Component.translatableWithFallback(node.titleKey(), node.defaultTitle()).getString();
				String shortTitle = fitTextToWidth(mc.font, rawTitle, 56);
				int lw = mc.font.width(shortTitle);
				int lx = nx + (NODE_SIZE - lw) / 2;
				int ly = ny + NODE_SIZE + 3;
				graphics.fill(lx - 2, ly - 1, lx + lw + 2, ly + 9, 0xCC0D1119);
				int textColor = unlocked ? 0xFF6EE7B7 : (unlockable ? 0xFFFEF08A : 0xFFE2E8F0);
				graphics.text(mc.font, shortTitle, lx, ly, textColor, true);
			}
		}

		graphics.pose().popMatrix();
		graphics.disableScissor();

		// Boutons zoom discrets en bas à droite de la grille
		String zoomHint = (int) Math.round(this.zoom * 100) + "%  (Molette / Glisser)";
		int zhW = mc.font.width(zoomHint);
		graphics.text(mc.font, zoomHint, gx + gw - zhW - 4, gy + gh - 11, 0xFF64748B, false);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);
		if (this.selectedNode != null) {
			drawDetailPopup(graphics, mouseX, mouseY, this.selectedNode);
		}
		boolean overPopup = this.selectedNode != null && isInsidePopup(mouseX, mouseY);
		if (!overPopup) {
			SkillTreeDefinition.SkillNodeDef hovered = findHoveredNode(mouseX, mouseY);
			if (hovered != null && hovered != this.selectedNode) {
				drawHoverTooltip(graphics, mouseX, mouseY, hovered);
			}
		}
	}

	private void drawHoverTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, SkillTreeDefinition.SkillNodeDef node) {
		Minecraft mc = Minecraft.getInstance();
		String catId = activeCategoryId();
		boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
		boolean unlockable = canUnlock(catId, node);
		SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
		String branchTitle = br != null
			? Component.translatableWithFallback(br.titleKey(), br.defaultTitle()).getString()
			: node.branchId();
		String title = Component.translatableWithFallback(node.titleKey(), node.defaultTitle()).getString();
		String meta = branchTitle + " • " + node.cost() + " " + node.costUnit()
			+ (unlocked ? " (Débloqué)" : (unlockable ? " (Disponible)" : " (Verrouillé)"));

		int w = Math.max(mc.font.width(title), mc.font.width(meta)) + 12;
		int h = 28;
		int tx = Math.min(mouseX + 10, this.width - w - 6);
		int ty = Math.max(6, mouseY - h - 6);
		int border = unlocked ? 0xFF10B981 : (unlockable ? 0xFFFACC15 : (br != null ? br.accentArgb() : 0xFF64748B));

		g.fill(tx - 1, ty - 1, tx + w + 1, ty + h + 1, border);
		g.fill(tx, ty, tx + w, ty + h, 0xEE0D1119);
		g.text(mc.font, title, tx + 6, ty + 4, 0xFFF8FAFC, true);
		g.text(mc.font, meta, tx + 6, ty + 15, unlocked ? 0xFF6EE7B7 : (unlockable ? 0xFFFDE047 : 0xFF94A3B8), false);
	}

	private String fitTextToWidth(Font font, String text, int maxWidth) {
		if (font.width(text) <= maxWidth) return text;
		String ellipsis = "..";
		int limit = maxWidth - font.width(ellipsis);
		int end = text.length();
		while (end > 1 && font.width(text.substring(0, end)) > limit) {
			end--;
		}
		return text.substring(0, Math.max(1, end)) + ellipsis;
	}

	private void drawSteppedLine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
		int midY = (y1 + y2) / 2;
		fillLine(g, x1, y1, x1, midY, color);
		fillLine(g, x1, midY, x2, midY, color);
		fillLine(g, x2, midY, x2, y2, color);
	}

	private void fillLine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
		int minX = Math.min(x1, x2);
		int maxX = Math.max(x1, x2) + 1;
		int minY = Math.min(y1, y2);
		int maxY = Math.max(y1, y2) + 1;
		g.fill(minX, minY, maxX, maxY, color);
	}

	private boolean canUnlock(String catId, SkillTreeDefinition.SkillNodeDef node) {
		if (ClientSkillTreeState.hasSkill(catId, node.id())) return false;
		for (String pid : node.parentIds()) {
			if (!ClientSkillTreeState.hasSkill(catId, pid)) return false;
		}
		return ClientSkillTreeState.getSkillPoints() >= node.cost();
	}

	private String missingRequirementHint(String catId, SkillTreeDefinition.SkillNodeDef node) {
		List<String> missing = new ArrayList<>();
		for (String pid : node.parentIds()) {
			if (!ClientSkillTreeState.hasSkill(catId, pid)) {
				SkillTreeDefinition.SkillNodeDef p = SkillTreeDefinition.getNode(catId, pid);
				missing.add(p != null
					? Component.translatableWithFallback(p.titleKey(), p.defaultTitle()).getString()
					: pid);
			}
		}
		if (!missing.isEmpty()) {
			return "Requis : " + String.join(", ", missing);
		}
		if (ClientSkillTreeState.getSkillPoints() < node.cost()) {
			return "Besoin de " + node.cost() + " " + node.costUnit();
		}
		return "";
	}

	private void drawSkillSquare(
		GuiGraphicsExtractor g,
		int x,
		int y,
		int size,
		boolean active,
		int borderColor,
		int branchAccent,
		String iconId,
		boolean lit
	) {
		if (active) g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFFE2E8F0);
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF090B10);
		g.fill(x, y, x + size, y + size, borderColor);
		g.fill(x + 2, y + 2, x + size - 2, y + size - 2, lit ? 0xFF181E2D : 0xFF10131C);
		// Bandeau fin de couleur de branche en haut de l'icône
		g.fill(x + 2, y + 2, x + size - 2, y + 4, branchAccent);
		drawVectorIcon(g, iconId, x + (size - 12) / 2, y + (size - 12) / 2 + 1, lit ? branchAccent : 0xFF64748B);
	}

	private void drawVectorIcon(GuiGraphicsExtractor g, String iconId, int x, int y, int tint) {
		int hi = 0xFFF8FAFC;
		int dark = 0xFF0F172A;
		switch (iconId == null ? "fist" : iconId) {
			case "swords" -> { // Art Martial Occulte : lames croisées
				for (int i = 0; i < 8; i++) {
					g.fill(x + 2 + i, y + 2 + i, x + 4 + i, y + 4 + i, i < 5 ? hi : tint);
					g.fill(x + 8 - i, y + 2 + i, x + 10 - i, y + 4 + i, i < 5 ? hi : tint);
				}
				g.fill(x + 1, y + 9, x + 4, y + 11, tint);
				g.fill(x + 8, y + 9, x + 11, y + 11, tint);
			}
			case "fist" -> { // Poing Renforcé
				g.fill(x + 2, y + 2, x + 10, y + 7, tint);
				g.fill(x + 3, y + 3, x + 5, y + 5, hi);
				g.fill(x + 6, y + 3, x + 9, y + 5, hi);
				g.fill(x + 4, y + 7, x + 8, y + 11, tint);
			}
			case "gauntlet" -> { // Frappe Brutale : gantelet blindé
				g.fill(x + 2, y + 1, x + 10, y + 4, hi);
				g.fill(x + 1, y + 4, x + 11, y + 8, tint);
				g.fill(x + 3, y + 5, x + 9, y + 6, hi);
				g.fill(x + 3, y + 8, x + 9, y + 11, dark);
				g.fill(x + 4, y + 8, x + 8, y + 11, tint);
			}
			case "hammer" -> { // Puissance Écrasante : marteau lourd
				g.fill(x + 1, y + 2, x + 11, y + 6, tint);
				g.fill(x + 2, y + 2, x + 10, y + 4, hi);
				g.fill(x + 5, y + 6, x + 7, y + 11, 0xFFB45309);
			}
			case "shockwave" -> { // Onde Sismique : cercles concentriques
				g.fill(x + 1, y + 3, x + 11, y + 9, tint);
				g.fill(x + 2, y + 4, x + 10, y + 8, dark);
				g.fill(x + 3, y + 4, x + 9, y + 8, tint);
				g.fill(x + 5, y + 5, x + 7, y + 7, hi);
			}
			case "meteor" -> { // Impact Météore : flèche plongeante + cratère
				g.fill(x + 7, y + 1, x + 10, y + 3, 0xFFFB923C);
				g.fill(x + 5, y + 3, x + 8, y + 5, hi);
				g.fill(x + 3, y + 5, x + 7, y + 8, tint);
				g.fill(x + 1, y + 9, x + 11, y + 11, 0xFFF59E0B);
			}
			case "adrenaline" -> { // Adrénaline : pulsation cardiaque
				g.fill(x + 1, y + 6, x + 4, y + 7, tint);
				g.fill(x + 4, y + 2, x + 6, y + 9, hi);
				g.fill(x + 6, y + 4, x + 8, y + 10, 0xFFFB7185);
				g.fill(x + 8, y + 6, x + 11, y + 7, tint);
			}
			case "shield" -> { // Carapace I
				g.fill(x + 2, y + 1, x + 10, y + 7, tint);
				g.fill(x + 3, y + 7, x + 9, y + 9, tint);
				g.fill(x + 5, y + 9, x + 7, y + 11, tint);
				g.fill(x + 3, y + 2, x + 6, y + 6, hi);
			}
			case "armor" -> { // Carapace II : bouclier renforcé avec croix
				g.fill(x + 2, y + 1, x + 10, y + 8, tint);
				g.fill(x + 4, y + 8, x + 8, y + 11, tint);
				g.fill(x + 5, y + 2, x + 7, y + 9, hi);
				g.fill(x + 3, y + 4, x + 9, y + 6, hi);
			}
			case "bastion" -> { // Carapace III : forteresse créneau
				g.fill(x + 1, y + 1, x + 3, y + 4, hi);
				g.fill(x + 5, y + 1, x + 7, y + 4, hi);
				g.fill(x + 9, y + 1, x + 11, y + 4, hi);
				g.fill(x + 2, y + 4, x + 10, y + 11, tint);
				g.fill(x + 5, y + 6, x + 7, y + 11, dark);
			}
			case "heart" -> { // Vigueur I
				g.fill(x + 2, y + 2, x + 5, y + 5, tint);
				g.fill(x + 7, y + 2, x + 10, y + 5, tint);
				g.fill(x + 1, y + 3, x + 11, y + 7, tint);
				g.fill(x + 3, y + 7, x + 9, y + 9, tint);
				g.fill(x + 5, y + 9, x + 7, y + 11, tint);
				g.fill(x + 3, y + 3, x + 5, y + 5, hi);
			}
			case "heart_plus" -> { // Vigueur II : cœur avec croix blanche
				g.fill(x + 2, y + 2, x + 5, y + 5, 0xFFEF4444);
				g.fill(x + 7, y + 2, x + 10, y + 5, 0xFFEF4444);
				g.fill(x + 1, y + 3, x + 11, y + 7, 0xFFEF4444);
				g.fill(x + 3, y + 7, x + 9, y + 10, 0xFFEF4444);
				g.fill(x + 5, y + 4, x + 7, y + 8, hi);
				g.fill(x + 4, y + 5, x + 8, y + 7, hi);
			}
			case "vital_orb" -> { // Vigueur III : cristal vital
				g.fill(x + 5, y + 1, x + 7, y + 11, 0xFFF43F5E);
				g.fill(x + 3, y + 3, x + 9, y + 9, 0xFFF43F5E);
				g.fill(x + 2, y + 5, x + 10, y + 7, hi);
				g.fill(x + 4, y + 4, x + 8, y + 8, tint);
			}
			case "immortal" -> { // Vigueur IV : cœur couronné d'or
				g.fill(x + 3, y + 1, x + 5, y + 3, 0xFFFACC15);
				g.fill(x + 7, y + 1, x + 9, y + 3, 0xFFFACC15);
				g.fill(x + 4, y + 2, x + 8, y + 3, 0xFFFACC15);
				g.fill(x + 2, y + 4, x + 10, y + 8, 0xFF10B981);
				g.fill(x + 4, y + 8, x + 8, y + 11, 0xFF10B981);
				g.fill(x + 5, y + 5, x + 7, y + 7, hi);
			}
			case "phoenix" -> { // Dernier Souffle : ailes ardentes
				g.fill(x + 1, y + 2, x + 4, y + 6, 0xFFF97316);
				g.fill(x + 8, y + 2, x + 11, y + 6, 0xFFF97316);
				g.fill(x + 4, y + 3, x + 8, y + 9, 0xFFEF4444);
				g.fill(x + 5, y + 1, x + 7, y + 11, hi);
			}
			case "feather" -> { // Pas Vif : plume ailée
				g.fill(x + 7, y + 1, x + 11, y + 5, hi);
				g.fill(x + 4, y + 4, x + 9, y + 8, tint);
				g.fill(x + 2, y + 7, x + 6, y + 10, tint);
				g.fill(x + 1, y + 10, x + 3, y + 11, hi);
			}
			case "jump" -> { // Impulsion I : chevron ascendant
				g.fill(x + 5, y + 2, x + 7, y + 4, hi);
				g.fill(x + 3, y + 4, x + 5, y + 6, tint);
				g.fill(x + 7, y + 4, x + 9, y + 6, tint);
				g.fill(x + 2, y + 6, x + 4, y + 9, tint);
				g.fill(x + 8, y + 6, x + 10, y + 9, tint);
			}
			case "sky_leap" -> { // Impulsion II : double chevron céleste
				g.fill(x + 5, y + 1, x + 7, y + 3, hi);
				g.fill(x + 3, y + 3, x + 9, y + 5, tint);
				g.fill(x + 5, y + 6, x + 7, y + 8, hi);
				g.fill(x + 2, y + 8, x + 10, y + 10, tint);
			}
			case "dash" -> { // Ruée Éclair : flèche de vitesse
				g.fill(x + 1, y + 5, x + 8, y + 7, tint);
				g.fill(x + 6, y + 2, x + 9, y + 10, hi);
				g.fill(x + 8, y + 4, x + 11, y + 8, tint);
			}
			case "sonic_dash" -> { // Ruée Fulgurante : double trait supersonique
				g.fill(x + 1, y + 3, x + 7, y + 5, tint);
				g.fill(x + 1, y + 7, x + 7, y + 9, tint);
				g.fill(x + 7, y + 2, x + 10, y + 10, hi);
				g.fill(x + 9, y + 4, x + 11, y + 8, 0xFF38BDF8);
			}
			case "wall_kick" -> { // Rebond Mural : paroi + ricochet
				g.fill(x + 1, y + 1, x + 3, y + 11, hi);
				g.fill(x + 3, y + 6, x + 6, y + 9, tint);
				g.fill(x + 6, y + 4, x + 9, y + 7, tint);
				g.fill(x + 8, y + 2, x + 11, y + 5, 0xFF38BDF8);
			}
			case "eye" -> { // Éveil Occulte : Six Yeux
				g.fill(x + 1, y + 4, x + 11, y + 8, tint);
				g.fill(x + 3, y + 3, x + 9, y + 9, hi);
				g.fill(x + 5, y + 5, x + 7, y + 7, 0xFF0284C7);
			}
			case "aura" -> { // Maîtrise du Flux : orbe tourbillonnant
				g.fill(x + 3, y + 2, x + 9, y + 10, tint);
				g.fill(x + 2, y + 4, x + 10, y + 8, tint);
				g.fill(x + 4, y + 4, x + 8, y + 8, hi);
				g.fill(x + 5, y + 5, x + 7, y + 7, dark);
			}
			case "overdrive" -> { // Flux Surcadencé : éclair cerclé
				g.fill(x + 2, y + 2, x + 10, y + 10, tint);
				g.fill(x + 3, y + 3, x + 9, y + 9, dark);
				g.fill(x + 6, y + 2, x + 8, y + 6, hi);
				g.fill(x + 4, y + 6, x + 7, y + 10, hi);
			}
			case "vessel_1" -> { // Réservoir I (1/3)
				g.fill(x + 3, y + 1, x + 9, y + 2, hi);
				g.fill(x + 2, y + 2, x + 10, y + 11, dark);
				g.fill(x + 3, y + 8, x + 9, y + 10, tint);
			}
			case "vessel_2" -> { // Réservoir II (2/3)
				g.fill(x + 3, y + 1, x + 9, y + 2, hi);
				g.fill(x + 2, y + 2, x + 10, y + 11, dark);
				g.fill(x + 3, y + 5, x + 9, y + 10, tint);
			}
			case "vessel_3" -> { // Réservoir III (3/3 plein)
				g.fill(x + 3, y + 1, x + 9, y + 2, hi);
				g.fill(x + 2, y + 2, x + 10, y + 11, tint);
				g.fill(x + 4, y + 4, x + 8, y + 9, hi);
			}
			case "projection" -> { // Allonge Occulte : lance projetée
				g.fill(x + 2, y + 8, x + 5, y + 10, tint);
				g.fill(x + 4, y + 6, x + 7, y + 8, tint);
				g.fill(x + 6, y + 3, x + 10, y + 6, hi);
				g.fill(x + 8, y + 1, x + 11, y + 4, hi);
			}
			case "black_flash" -> { // Rayon Noir : étincelle noire & pourpre
				g.fill(x + 5, y + 1, x + 7, y + 11, 0xFFDC2626);
				g.fill(x + 1, y + 5, x + 11, y + 7, 0xFFDC2626);
				g.fill(x + 3, y + 3, x + 9, y + 9, dark);
				g.fill(x + 5, y + 5, x + 7, y + 7, hi);
			}
			case "domain" -> { // Territoire Simple : dôme protecteur
				g.fill(x + 3, y + 2, x + 9, y + 4, hi);
				g.fill(x + 1, y + 4, x + 3, y + 10, tint);
				g.fill(x + 9, y + 4, x + 11, y + 10, tint);
				g.fill(x + 1, y + 9, x + 11, y + 11, hi);
				g.fill(x + 5, y + 6, x + 7, y + 8, 0xFF38BDF8);
			}
			case "bolt" -> {
				g.fill(x + 6, y + 1, x + 9, y + 4, tint);
				g.fill(x + 4, y + 4, x + 9, y + 6, hi);
				g.fill(x + 3, y + 6, x + 8, y + 8, tint);
				g.fill(x + 3, y + 8, x + 6, y + 11, hi);
			}
			case "flame" -> {
				g.fill(x + 5, y + 1, x + 7, y + 4, tint);
				g.fill(x + 3, y + 4, x + 9, y + 10, tint);
				g.fill(x + 4, y + 6, x + 8, y + 11, 0xFFFB923C);
				g.fill(x + 5, y + 7, x + 7, y + 10, hi);
			}
			case "wind" -> {
				g.fill(x + 1, y + 3, x + 9, y + 5, hi);
				g.fill(x + 2, y + 6, x + 11, y + 8, tint);
				g.fill(x + 1, y + 9, x + 7, y + 11, tint);
			}
			case "crown" -> {
				g.fill(x + 1, y + 3, x + 3, y + 9, tint);
				g.fill(x + 5, y + 2, x + 7, y + 9, hi);
				g.fill(x + 9, y + 3, x + 11, y + 9, tint);
				g.fill(x + 1, y + 8, x + 11, y + 11, tint);
			}
			case "target", "star" -> {
				g.fill(x + 5, y + 1, x + 7, y + 11, tint);
				g.fill(x + 1, y + 5, x + 11, y + 7, tint);
				g.fill(x + 4, y + 4, x + 8, y + 8, hi);
			}
			case "skull" -> {
				g.fill(x + 2, y + 2, x + 10, y + 8, hi);
				g.fill(x + 3, y + 8, x + 9, y + 11, tint);
				g.fill(x + 3, y + 4, x + 5, y + 6, dark);
				g.fill(x + 7, y + 4, x + 9, y + 6, dark);
			}
			default -> {
				g.fill(x + 2, y + 2, x + 10, y + 7, tint);
				g.fill(x + 3, y + 3, x + 9, y + 5, hi);
				g.fill(x + 4, y + 7, x + 8, y + 11, tint);
			}
		}
	}

	private void drawDetailPopup(GuiGraphicsExtractor g, int mouseX, int mouseY, SkillTreeDefinition.SkillNodeDef node) {
		Minecraft mc = Minecraft.getInstance();
		int px = popupX(), py = popupY();
		String catId = activeCategoryId();
		boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
		boolean unlockable = canUnlock(catId, node);
		SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
		int branchAccent = br != null ? br.accentArgb() : this.activeTab.accentArgb();

		g.fill(px + 2, py + 2, px + POPUP_WIDTH + 3, py + POPUP_HEIGHT + 3, 0x88000000);
		drawChiseledStoneFrame(g, px, py, POPUP_WIDTH, POPUP_HEIGHT);
		g.fill(px + 5, py + 5, px + POPUP_WIDTH - 5, py + POPUP_HEIGHT - 5, 0xFF151821);

		drawSkillSquare(g, px + 9, py + 9, 18, false, unlocked ? 0xFF10B981 : branchAccent, branchAccent, node.iconId(), true);
		String titleStr = fitTextToWidth(
			mc.font,
			Component.translatableWithFallback(node.titleKey(), node.defaultTitle()).getString(),
			POPUP_WIDTH - 52
		);
		g.text(mc.font, titleStr, px + 31, py + 10, 0xFFF8FAFC, true);
		String branchName = br != null
			? Component.translatableWithFallback(br.titleKey(), br.defaultTitle()).getString()
			: node.branchId();
		g.text(mc.font, fitTextToWidth(mc.font, branchName, POPUP_WIDTH - 52), px + 31, py + 20, branchAccent, false);

		int closeX = px + POPUP_WIDTH - 17, closeY = py + 8;
		boolean hoverClose = mouseX >= closeX && mouseX < closeX + 10 && mouseY >= closeY && mouseY < closeY + 10;
		g.fill(closeX, closeY, closeX + 10, closeY + 10, hoverClose ? 0xFF3E4454 : 0xFF232732);
		g.text(mc.font, Component.literal("x"), closeX + 3, closeY + 1, 0xFFE2E8F0, false);

		g.blit(RenderPipelines.GUI_TEXTURED, CURSED_ENERGY_ICON, px + 9, py + 33, 0f, 0f, 12, 12, 16, 16);
		g.text(mc.font, node.cost() + " " + node.costUnit(), px + 24, py + 35, 0xFFFACC15, true);
		g.blit(RenderPipelines.GUI_TEXTURED, COOLDOWN_ICON, px + 88, py + 33, 0f, 0f, 12, 12, 16, 16);
		g.text(mc.font, node.cooldownSeconds() + "s", px + 103, py + 35, 0xFFCBD5E1, true);
		g.fill(px + 9, py + 48, px + POPUP_WIDTH - 9, py + 49, 0xFF2B303E);

		Component descComp = Component.translatableWithFallback(node.descriptionKey(), node.defaultDescription());
		List<FormattedCharSequence> lines = mc.font.split(descComp, POPUP_WIDTH - 18);
		int maxDescLines = 7;
		for (int i = 0; i < Math.min(maxDescLines, lines.size()); i++) {
			g.text(mc.font, lines.get(i), px + 9, py + 54 + i * 11, 0xFFCBD5E1, false);
		}

		String hint = this.popupErrorMessage != null
			? this.popupErrorMessage
			: (unlocked ? "" : missingRequirementHint(catId, node));
		if (!hint.isEmpty()) {
			g.text(mc.font, fitTextToWidth(mc.font, hint, POPUP_WIDTH - 18), px + 9, py + POPUP_HEIGHT - 38, 0xFFF87171, false);
		}

		int btnX = px + 9, btnY = py + POPUP_HEIGHT - 25, btnW = POPUP_WIDTH - 18, btnH = 18;
		boolean hoverBtn = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
		int border = unlocked ? 0xFF34D399 : (unlockable ? (hoverBtn ? 0xFFFEF08A : 0xFFEAB308) : 0xFF475569);
		g.fill(btnX, btnY, btnX + btnW, btnY + btnH, border);
		g.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, hoverBtn && unlockable ? 0xFF282D3B : 0xFF1B1F29);
		Component label = Component.literal(unlocked ? "Débloqué" : (unlockable ? "Débloquer" : "Verrouillé"));
		int labelColor = unlocked ? 0xFF6EE7B7 : (unlockable ? 0xFFFACC15 : 0xFF94A3B8);
		g.text(mc.font, label, btnX + (btnW - mc.font.width(label)) / 2, btnY + 5, labelColor, true);
	}

	private SkillTreeDefinition.SkillNodeDef findHoveredNode(double mouseX, double mouseY) {
		if (!isInsideGrid(mouseX, mouseY)) return null;
		double cx = gridCenterX(), cy = gridCenterY();
		double wx = cx + (mouseX - cx) / this.zoom;
		double wy = cy + (mouseY - cy) / this.zoom;
		for (SkillTreeDefinition.SkillNodeDef node : SkillTreeDefinition.nodesFor(activeCategoryId())) {
			int nx = nodeScreenX(node), ny = nodeScreenY(node);
			if (wx >= nx && wx < nx + NODE_SIZE && wy >= ny && wy < ny + NODE_SIZE) return node;
		}
		return null;
	}

	private void drawChiseledStoneFrame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF090B10);
		g.fill(x, y, x + w, y + h, 0xFF2D313C);
		g.fill(x, y, x + w, y + 2, 0xFF565D70);
		g.fill(x, y, x + 2, y + h, 0xFF565D70);
		g.fill(x, y + h - 2, x + w, y + h, 0xFF14161E);
		g.fill(x + w - 2, y, x + w, y + h, 0xFF14161E);
	}

	private boolean isInsideGrid(double mx, double my) {
		return mx >= gridX() && mx < gridX() + gridWidth() && my >= gridY() && my < gridY() + gridHeight();
	}

	private boolean isInsidePopup(double mx, double my) {
		return mx >= popupX() && mx < popupX() + POPUP_WIDTH && my >= popupY() && my < popupY() + POPUP_HEIGHT;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.selectedNode != null && isInsidePopup(event.x(), event.y())) {
			int px = popupX(), py = popupY();
			int closeX = px + POPUP_WIDTH - 17, closeY = py + 8;
			if (event.x() >= closeX && event.x() < closeX + 10 && event.y() >= closeY && event.y() < closeY + 10) {
				this.selectedNode = null;
				this.popupErrorMessage = null;
				return true;
			}
			int btnX = px + 9, btnY = py + POPUP_HEIGHT - 25, btnW = POPUP_WIDTH - 18, btnH = 18;
			if (event.x() >= btnX && event.x() < btnX + btnW && event.y() >= btnY && event.y() < btnY + btnH) {
				if (canUnlock(activeCategoryId(), this.selectedNode)) {
					try {
						if (ClientPlayNetworking.canSend(SkillTreePayloads.UnlockSkillNodePayload.TYPE)) {
							ClientPlayNetworking.send(new SkillTreePayloads.UnlockSkillNodePayload(activeCategoryId(), this.selectedNode.id()));
							this.popupErrorMessage = null;
						} else {
							this.popupErrorMessage = "Serveur SkillTree inactif (fabric.mod.json)";
						}
					} catch (Throwable ex) {
						this.popupErrorMessage = "Erreur réseau : vérifiez fabric.mod.json";
					}
				}
				return true;
			}
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isInsideGrid(event.x(), event.y())) {
			this.setDragging(true);
			this.draggingGrid = true;
			this.dragMoved = false;
			this.dragDistance = 0.0;
			this.pressedNode = findHoveredNode(event.x(), event.y());
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.draggingGrid && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			this.dragDistance += Math.hypot(dragX, dragY);
			if (this.dragDistance > 4.0) this.dragMoved = true;
			this.scrollX = Math.max(MIN_SCROLL_X, Math.min(MAX_SCROLL_X, this.scrollX + dragX / this.zoom));
			this.scrollY = Math.max(MIN_SCROLL_Y, Math.min(MAX_SCROLL_Y, this.scrollY + dragY / this.zoom));
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.draggingGrid && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			SkillTreeDefinition.SkillNodeDef clicked = !this.dragMoved ? this.pressedNode : null;
			this.draggingGrid = false;
			this.dragMoved = false;
			this.pressedNode = null;
			this.setDragging(false);
			if (clicked != null) {
				this.selectedNode = (this.selectedNode == clicked) ? null : clicked;
				this.popupErrorMessage = null;
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (isInsideGrid(mouseX, mouseY) && !(this.selectedNode != null && isInsidePopup(mouseX, mouseY))) {
			if (verticalAmount != 0.0) {
				this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, this.zoom + Math.signum(verticalAmount) * ZOOM_STEP));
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
	public boolean isPauseScreen() { return false; }

	private final class LeftCategoryTabWidget extends AbstractWidget {
		private final SkillTreeTab tab;
		LeftCategoryTabWidget(SkillTreeTab tab, int x, int y) {
			super(x, y, LEFT_TAB_WIDTH, LEFT_TAB_HEIGHT, tab.title());
			this.tab = tab;
			this.setTooltip(Tooltip.create(tab.title()));
		}
		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			int x = this.getX(), y = this.getY(), w = this.width, h = this.height;
			boolean selected = JjkSkillTreeScreen.this.activeTab == this.tab;
			g.fill(x, y, x + w, y + h, selected ? 0xFF333846 : 0xFF1E212B);
			g.fill(x + 1, y + 1, x + 3, y + h - 1, selected ? this.tab.accentArgb() : 0xFF3E4454);
			g.blit(RenderPipelines.GUI_TEXTURED, this.tab.iconTexture(), x + 6, y + 6, 0f, 0f, 16, 16, 16, 16);
		}
		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			super.onClick(event, doubleClick);
			JjkSkillTreeScreen.this.activeTab = this.tab;
			JjkSkillTreeScreen.this.selectedNode = null;
			JjkSkillTreeScreen.this.popupErrorMessage = null;
			JjkSkillTreeScreen.this.resetCameraForActiveTab();
		}
		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) { this.defaultButtonNarrationText(output); }
	}
}
