package com.animecraft.client.skilltree;

import com.animecraft.network.SkillTreePayloads;
import com.animecraft.skilltree.SkillTreeDefinition;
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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Écran Skill Tree AnimeCraft (Minecraft 26.3 / Fabric) :
 * - Arbre auto-ajusté dans le cadre compact sans besoin de glisser
 * - Fond en briques de pierre des abîmes Minecraft authentique
 * - Lignes orthogonales animées + contournement propre pour Onde Massique
 * - Infobulles Advancements violettes (#100010 / #5000FF) et coins dorés sur les ultimes
 * - Menu des pouvoirs désactivé sans suppression (ENABLE_INNATE_POWER_MENU = false)
 */
public final class AnimeSkillTreeScreen extends Screen {
	private static final String MOD_ID = "animecraft";

	private static Identifier modId(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static final Identifier CHEST_ICON = modId("textures/gui/tab_survival_chest.png");
	private static final Identifier CURSED_ENERGY_ICON = modId("textures/gui/tab_cursed_energy.png");
	private static final Identifier COOLDOWN_ICON = modId("textures/gui/icon_cooldown.png");
	private static final Identifier LOCK_SMALL_ICON = modId("textures/gui/skill_padlock_small.png");
	private static final Identifier LOCK_BTN_ICON = modId("textures/gui/skill_padlock_btn.png");
	private static final Identifier CHECK_BTN_ICON = modId("textures/gui/skill_check_btn.png");
	private static final Identifier PC_BADGE_ICON = modId("textures/gui/skill_pc_badge.png");
	private static final Identifier GOJO_DOMAIN_ICON = modId("textures/gui/spell_domain_expansion.png");

	private static final int PANEL_RIM = 8;
	private static final int POPUP_RIM = 6;
	private static final int POPUP_OVERLAP = 10;
	private static final int TOP_TAB_HEIGHT_INACTIVE = 28;
	private static final int TOP_TAB_HEIGHT_ACTIVE = 33;
	private static final int INVENTORY_TAB_WIDTH = 28;
	private static final int NODE_SIZE = 22;

	private static final double MIN_SCROLL_X = -320.0;
	private static final double MAX_SCROLL_X = 320.0;
	private static final double MIN_SCROLL_Y = -260.0;
	private static final double MAX_SCROLL_Y = 260.0;
	private static final double MIN_ZOOM = 0.75;
	private static final double MAX_ZOOM = 1.75;
	private static final double ZOOM_STEP = 0.15;

	private SkillTreeTab activeTab;
	private double scrollX = 0.0;
	private double scrollY = 0.0;
	private double zoom = 1.0;
	private boolean draggingGrid = false;
	private boolean dragMoved = false;
	private SkillTreeDefinition.SkillNodeDef pressedNode = null;
	private double dragDistance = 0.0;
	private SkillTreeDefinition.SkillNodeDef selectedNode = null;
	private String popupErrorMessage = null;

	public AnimeSkillTreeScreen() {
		this(SkillTreeTab.OCCULT_ENERGY);
	}

	public AnimeSkillTreeScreen(SkillTreeTab initialTab) {
		super(Component.translatableWithFallback("gui.animecraft.skill_tree.title", "Skill Tree"));
		this.activeTab = (initialTab != null && initialTab.isUnlocked())
			? initialTab
			: SkillTreeTab.OCCULT_ENERGY;
	}

	private String activeCategoryId() { return this.activeTab.name().toLowerCase(Locale.ROOT); }

	private int popupWidth() {
		return Math.min(168, Math.max(146, (int) Math.round(this.width * 0.315)));
	}

	private int panelWidth() {
		int maxWithPopup = this.width - 14 - (popupWidth() - POPUP_OVERLAP);
		return Math.min(348, Math.max(216, maxWithPopup));
	}

	private int panelHeight() {
		return Math.max(176, Math.min(224, this.height - 56));
	}

	private int panelX() {
		int pw = panelWidth();
		if (this.selectedNode != null) {
			int groupW = pw + popupWidth() - POPUP_OVERLAP;
			return Math.max(6, (this.width - groupW) / 2);
		}
		return Math.max(6, (this.width - pw) / 2);
	}

	private int panelY() {
		return Math.max(36, (this.height - panelHeight()) / 2 + 8);
	}

	private int gridX() { return panelX() + PANEL_RIM + 1; }
	private int gridY() { return panelY() + PANEL_RIM + 1; }
	private int gridWidth() { return panelWidth() - (PANEL_RIM + 1) * 2; }
	private int gridHeight() { return panelHeight() - (PANEL_RIM + 1) * 2; }
	private double gridCenterX() { return gridX() + gridWidth() / 2.0; }
	private double gridCenterY() { return gridY() + gridHeight() / 2.0; }

	private double worldScaleForActiveTab() {
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(activeCategoryId());
		if (nodes.isEmpty()) return 0.50;
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
		int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
		for (SkillTreeDefinition.SkillNodeDef n : nodes) {
			minX = Math.min(minX, n.gridX());
			maxX = Math.max(maxX, n.gridX());
			minY = Math.min(minY, n.gridY());
			maxY = Math.max(maxY, n.gridY());
		}
		double spanX = Math.max(12.0, (maxX - minX) * 16.0);
		double spanY = Math.max(12.0, (maxY - minY) * 16.0);
		double usableW = Math.max(120.0, gridWidth() - NODE_SIZE * 2.2);
		double usableH = Math.max(100.0, gridHeight() - NODE_SIZE * 2.4 - 16.0);
		return Math.min(0.85, Math.min(usableW / spanX, usableH / spanY));
	}

	private int nodeScreenX(SkillTreeDefinition.SkillNodeDef node) {
		return (int) Math.round(gridCenterX() + (node.gridX() * 16.0 * worldScaleForActiveTab()) + this.scrollX - NODE_SIZE / 2.0);
	}

	private int nodeScreenY(SkillTreeDefinition.SkillNodeDef node) {
		return (int) Math.round(gridCenterY() + (node.gridY() * 16.0 * worldScaleForActiveTab()) + this.scrollY - NODE_SIZE / 2.0);
	}

	private int popupX() {
		return Math.min(panelX() + panelWidth() - POPUP_OVERLAP, this.width - popupWidth() - 6);
	}

	private int computePopupHeight(Font font, SkillTreeDefinition.SkillNodeDef node, String catId) {
		int pw = popupWidth();
		Component titleComp = Component.translatableWithFallback(node.titleKey(), node.defaultTitle());
		List<FormattedCharSequence> titleLines = font.split(titleComp, pw - 52);
		int headerH = Math.max(28, titleLines.size() * 10 + 12);
		Component descComp = Component.translatableWithFallback(node.descriptionKey(), node.defaultDescription());
		List<FormattedCharSequence> descLines = font.split(descComp, pw - 22);
		boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
		String hint = this.popupErrorMessage != null ? this.popupErrorMessage : (unlocked ? "" : missingRequirementHint(catId, node));
		int hintH = hint.isEmpty() ? 0 : 12;
		int needed = 12 + headerH + 6 + 44 + 6 + descLines.size() * 10 + hintH + 30;
		return Math.max(166, Math.min(this.height - 16, needed));
	}

	private int popupY(int popupH) {
		int ideal = panelY() + (panelHeight() - popupH) / 2;
		return Math.max(8, Math.min(this.height - popupH - 8, ideal));
	}

	private void resetCameraForActiveTab() {
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(activeCategoryId());
		if (nodes.isEmpty()) {
			this.scrollX = 0.0;
			this.scrollY = 0.0;
			this.zoom = 1.0;
			return;
		}
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
		int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
		double ws = worldScaleForActiveTab();
		for (SkillTreeDefinition.SkillNodeDef n : nodes) {
			int wx = (int) Math.round(n.gridX() * 16.0 * ws);
			int wy = (int) Math.round(n.gridY() * 16.0 * ws);
			minX = Math.min(minX, wx); maxX = Math.max(maxX, wx);
			minY = Math.min(minY, wy); maxY = Math.max(maxY, wy);
		}
		this.scrollX = -((minX + maxX) / 2.0);
		this.scrollY = -((minY + maxY) / 2.0) + 6.0;
		this.zoom = 1.0;
	}

	@Override
	protected void init() {
		super.init();
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			this.onClose();
			return;
		}
		if (!this.activeTab.isUnlocked()) {
			this.activeTab = SkillTreeTab.OCCULT_ENERGY;
		}
		resetCameraForActiveTab();
		List<SkillTreeDefinition.SkillNodeDef> initialNodes = SkillTreeDefinition.nodesFor(activeCategoryId());
		if (this.selectedNode == null && !initialNodes.isEmpty()) {
			this.selectedNode = pickDefaultSelectedNode(activeCategoryId(), initialNodes);
		}
		Minecraft mc = Minecraft.getInstance();
		this.addRenderableWidget(new TopChestTabWidget(
			Component.translatableWithFallback("gui.animecraft.tab.survival_inventory", "Inventory"),
			() -> { if (mc.player != null) mc.gui.setScreen(new InventoryScreen(mc.player)); }
		));
		List<SkillTreeTab> tabs = SkillTreeTab.visibleTabs();
		int xCursor = INVENTORY_TAB_WIDTH + 3;
		for (SkillTreeTab tab : tabs) {
			this.addRenderableWidget(new TopCategoryTabWidget(tab, xCursor, INVENTORY_TAB_WIDTH));
			xCursor += INVENTORY_TAB_WIDTH + 3;
		}
	}

	private SkillTreeDefinition.SkillNodeDef pickDefaultSelectedNode(String catId, List<SkillTreeDefinition.SkillNodeDef> nodes) {
		for (SkillTreeDefinition.SkillNodeDef n : nodes) {
			if (canUnlock(catId, n)) return n;
		}
		return nodes.size() > 1 ? nodes.get(1) : nodes.get(0);
	}

	@Override
	public void tick() {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			this.onClose();
			return;
		}
		super.tick();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return;
		}
		super.extractBackground(graphics, mouseX, mouseY, delta);
		Minecraft mc = Minecraft.getInstance();
		int px = panelX();
		int py = panelY();
		int pw = panelWidth();
		int ph = panelHeight();
		drawStoneMasonryPanel(graphics, px, py, pw, ph, PANEL_RIM);

		int gx = gridX(), gy = gridY(), gw = gridWidth(), gh = gridHeight();
		graphics.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, 0xFF0A0C12);
		graphics.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF3E4658);
		graphics.fill(gx, gy, gx + gw, gy + gh, 0xFF0D1017);

		graphics.enableScissor(gx, gy, gx + gw, gy + gh);
		float cx = (float) gridCenterX();
		float cy = (float) gridCenterY();
		float z = (float) this.zoom;
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(z, z);
		graphics.pose().translate(-cx, -cy);

		int worldLeft = (int) Math.floor(cx + (gx - cx) / this.zoom) - 24;
		int worldRight = (int) Math.ceil(cx + (gx + gw - cx) / this.zoom) + 24;
		int worldTop = (int) Math.floor(cy + (gy - cy) / this.zoom) - 24;
		int worldBottom = (int) Math.ceil(cy + (gy + gh - cy) / this.zoom) + 24;
		int anchorX = (int) Math.round(cx + this.scrollX);
		int anchorY = (int) Math.round(cy + this.scrollY);
		drawDeepslateBricksBackground(graphics, worldLeft, worldTop, worldRight, worldBottom, anchorX, anchorY);

		String catId = activeCategoryId();
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(catId);
		Map<String, SkillTreeDefinition.SkillNodeDef> byId = new HashMap<>();
		for (SkillTreeDefinition.SkillNodeDef n : nodes) byId.put(n.id(), n);

		boolean overPopup = this.selectedNode != null && isInsidePopup(mouseX, mouseY);
		SkillTreeDefinition.SkillNodeDef hovered = overPopup ? null : findHoveredNode(mouseX, mouseY);
		SkillTreeDefinition.SkillNodeDef pathTarget = (hovered != null && !ClientSkillTreeState.hasSkill(catId, hovered.id()))
			? hovered
			: ((this.selectedNode != null && !ClientSkillTreeState.hasSkill(catId, this.selectedNode.id())) ? this.selectedNode : null);
		Set<String> ancestorPath = (pathTarget != null) ? collectAncestors(catId, pathTarget.id()) : Set.of();

		long animTick = System.currentTimeMillis() / 90L;

		for (SkillTreeDefinition.SkillNodeDef child : nodes) {
			int x2 = nodeScreenX(child) + NODE_SIZE / 2;
			int y2 = nodeScreenY(child) + NODE_SIZE / 2;
			for (String parentId : child.parentIds()) {
				SkillTreeDefinition.SkillNodeDef parent = byId.get(parentId);
				if (parent == null) continue;
				int x1 = nodeScreenX(parent) + NODE_SIZE / 2;
				int y1 = nodeScreenY(parent) + NODE_SIZE / 2;
				boolean bothUnlocked = ClientSkillTreeState.hasSkill(catId, parentId)
					&& ClientSkillTreeState.hasSkill(catId, child.id());
				boolean readyEdge = ClientSkillTreeState.hasSkill(catId, parentId) && !bothUnlocked;
				boolean isPathEdge = pathTarget != null
					&& (child.id().equals(pathTarget.id()) || ancestorPath.contains(child.id()))
					&& (ancestorPath.contains(parentId) || ClientSkillTreeState.hasSkill(catId, parentId));
				SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, child.branchId());
				int branchColor = br != null ? br.accentArgb() : 0xFFEAB326;
				int lineColor = bothUnlocked
					? branchColor
					: (isPathEdge ? 0xFF38BDF8 : (readyEdge ? 0xFFE2E8F0 : 0xFF3B4354));
				boolean underRoute = "body".equals(catId) && "nouveau_sort_12".equals(child.id()) && "nouveau_sort_11".equals(parentId);
				drawOutlinedSteppedLine(graphics, x1, y1, x2, y2, lineColor, underRoute, bothUnlocked || isPathEdge, animTick);
			}
		}

		int unlockedCount = 0;
		for (SkillTreeDefinition.SkillNodeDef node : nodes) {
			int nx = nodeScreenX(node);
			int ny = nodeScreenY(node);
			boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
			if (unlocked) unlockedCount++;
			boolean unlockable = canUnlock(catId, node);
			boolean selected = this.selectedNode == node || hovered == node;
			boolean onPath = ancestorPath.contains(node.id()) && !unlocked;
			boolean signature = isSignatureNode(node);
			SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
			int branchAccent = br != null ? br.accentArgb() : this.activeTab.accentArgb();
			drawStyledNode(graphics, nx, ny, NODE_SIZE, selected, unlocked, unlockable, onPath, signature, branchAccent, iconTextureFor(node));
		}

		graphics.pose().popMatrix();
		graphics.disableScissor();

		String prog = unlockedCount + "/" + nodes.size();
		int progW = mc.font.width(prog) + 10;
		graphics.fill(gx + 4, gy + 3, gx + 4 + progW, gy + 15, 0xCC090B10);
		graphics.text(mc.font, prog, gx + 9, gy + 5, 0xFFFDE047, true);
		drawGridTopButtons(graphics, mouseX, mouseY);
		drawFooterStatusBadge(graphics, mc.font, px, py + ph + 3);
	}

	private void drawDeepslateBricksBackground(GuiGraphicsExtractor g, int left, int top, int right, int bottom, int anchorX, int anchorY) {
		int tile = 16;
		int startX = left + Math.floorMod(anchorX - left, tile) - tile;
		int startY = top + Math.floorMod(anchorY - top, tile) - tile;
		for (int y = startY; y < bottom; y += tile) {
			int row = Math.floorDiv(y - anchorY, tile);
			int offset = (row & 1) == 0 ? 0 : (tile / 2);
			for (int x = startX - offset; x < right; x += tile) {
				g.fill(x, y, x + tile - 1, y + tile - 1, 0xFF131823);
				g.fill(x, y, x + tile - 1, y + 1, 0xFF1A2130);
				g.fill(x + tile - 1, y, x + tile, y + tile, 0xFF0A0D13);
				g.fill(x, y + tile - 1, x + tile, y + tile, 0xFF0A0D13);
			}
		}
	}

	private void drawFooterStatusBadge(GuiGraphicsExtractor g, Font font, int x, int y) {
		boolean showCe = ClientSkillTreeState.getMaxCe() > 0;
		String pcStr = ClientSkillTreeState.getSkillPoints() + " PC";
		String ceStr = showCe ? ((int) ClientSkillTreeState.getCurrentCe() + "/" + (int) ClientSkillTreeState.getMaxCe() + " CE") : "";
		int w = 6 + 14 + 4 + font.width(pcStr) + (showCe ? (10 + 16 + 4 + font.width(ceStr)) : 0) + 6;
		int h = 18;
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF07090E);
		g.fill(x, y, x + w, y + h, 0xFF1F2430);
		g.fill(x, y, x + w, y + 1, 0xFF475064);
		g.fill(x, y, x + 1, y + h, 0xFF475064);
		g.blit(RenderPipelines.GUI_TEXTURED, PC_BADGE_ICON, x + 5, y + 2, 0f, 0f, 14, 14, 14, 14);
		g.text(font, pcStr, x + 23, y + 5, 0xFFFDE047, true);
		if (showCe) {
			int ceX = x + 23 + font.width(pcStr) + 8;
			g.fill(ceX - 4, y + 3, ceX - 3, y + h - 3, 0xFF3E4658);
			g.blit(RenderPipelines.GUI_TEXTURED, CURSED_ENERGY_ICON, ceX, y + 1, 0f, 0f, 16, 16, 16, 16);
			g.text(font, ceStr, ceX + 19, y + 5, 0xFF7DD3FC, true);
		}
	}

	private int nextBtnWidth(Font font) {
		return Math.max(54, font.width("Next") + 16);
	}

	private void drawGridTopButtons(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		Minecraft mc = Minecraft.getInstance();
		int gx = gridX(), gy = gridY(), gw = gridWidth();
		int right = gx + gw - 4;
		int by = gy + 3;
		int plusW = 12, pctW = 28, minusW = 12, nextW = nextBtnWidth(mc.font);
		int plusX = right - plusW;
		int pctX = plusX - 2 - pctW;
		int minusX = pctX - 2 - minusW;
		int nextX = minusX - 4 - nextW;

		boolean hovNext = mouseX >= nextX && mouseX < nextX + nextW && mouseY >= by && mouseY < by + 12;
		g.fill(nextX, by, nextX + nextW, by + 12, 0xFF090B10);
		g.fill(nextX + 1, by + 1, nextX + nextW - 1, by + 11, hovNext ? 0xFF2B3346 : 0xFF1A1F2B);
		g.fill(nextX + 1, by + 1, nextX + nextW - 1, by + 2, 0xFF475064);
		int tw = mc.font.width("Next");
		int tx = nextX + (nextW - tw - 7) / 2;
		g.text(mc.font, "Next", tx, by + 2, 0xFFFACC15, true);
		int ax = tx + tw + 3;
		int ay = by + 3;
		g.fill(ax, ay, ax + 1, ay + 5, 0xFFFACC15);
		g.fill(ax + 1, ay + 1, ax + 2, ay + 4, 0xFFFACC15);
		g.fill(ax + 2, ay + 2, ax + 3, ay + 3, 0xFFFACC15);

		drawMiniBtn(g, mc.font, minusX, by, minusW, 12, "-", 0xFFE2E8F0, mouseX, mouseY);
		drawMiniBtn(g, mc.font, pctX, by, pctW, 12, Math.round(this.zoom * 100) + "%", 0xFFCBD5E1, mouseX, mouseY);
		drawMiniBtn(g, mc.font, plusX, by, plusW, 12, "+", 0xFFE2E8F0, mouseX, mouseY);
	}

	private void drawMiniBtn(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label, int textColor, int mx, int my) {
		boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
		g.fill(x, y, x + w, y + h, 0xFF090B10);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hov ? 0xFF2B3346 : 0xFF1A1F2B);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF475064);
		int tw = font.width(label);
		g.text(font, label, x + (w - tw) / 2, y + 2, textColor, true);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return;
		}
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

	private Identifier iconTextureFor(SkillTreeDefinition.SkillNodeDef node) {
		if ("innate_technique".equals(node.categoryId()) && "it_domain".equals(node.id())) {
			return GOJO_DOMAIN_ICON;
		}
		String iconId = (node.iconId() == null || node.iconId().isEmpty()) ? "star" : node.iconId();
		return modId("textures/gui/skill_" + iconId + ".png");
	}

	private boolean isSignatureNode(SkillTreeDefinition.SkillNodeDef node) {
		String cat = node.categoryId();
		String id = node.id();
		return switch (cat) {
			case "occult_energy" -> id.equals("nouveau_sort_5") || id.equals("nouveau_sort_6");
			case "body" -> id.equals("nouveau_sort_12") || id.equals("nouveau_sort_17");
			case "innate_technique" -> id.equals("it_domain");
			default -> false;
		};
	}

	private Set<String> collectAncestors(String catId, String targetId) {
		Set<String> out = new HashSet<>();
		ArrayDeque<String> stack = new ArrayDeque<>();
		stack.push(targetId);
		while (!stack.isEmpty()) {
			String cur = stack.pop();
			SkillTreeDefinition.SkillNodeDef node = SkillTreeDefinition.getNode(catId, cur);
			if (node == null) continue;
			for (String pid : node.parentIds()) {
				if (out.add(pid)) stack.push(pid);
			}
		}
		return out;
	}

	private List<SkillTreeDefinition.SkillNodeDef> computeChainPlan(String catId, SkillTreeDefinition.SkillNodeDef target) {
		List<SkillTreeDefinition.SkillNodeDef> ordered = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		collectChainOrder(catId, target, seen, ordered);
		return ordered;
	}

	private void collectChainOrder(String catId, SkillTreeDefinition.SkillNodeDef node, Set<String> seen, List<SkillTreeDefinition.SkillNodeDef> out) {
		if (node == null || !seen.add(node.id()) || ClientSkillTreeState.hasSkill(catId, node.id())) return;
		for (String pid : node.parentIds()) {
			collectChainOrder(catId, SkillTreeDefinition.getNode(catId, pid), seen, out);
		}
		out.add(node);
	}

	private void drawOutlinedSteppedLine(
		GuiGraphicsExtractor g,
		int x1, int y1,
		int x2, int y2,
		int color,
		boolean underRoute,
		boolean pulse,
		long animTick
	) {
		if (underRoute) {
			int dropY = y1 + 14;
			int channelX = x1 - 16;
			int underY = Math.max(y1, y2) + 16;
			drawSegment(g, x1, y1, x1, dropY, 1, 0xFF07090E);
			drawSegment(g, x1, dropY, channelX, dropY, 1, 0xFF07090E);
			drawSegment(g, channelX, dropY, channelX, underY, 1, 0xFF07090E);
			drawSegment(g, channelX, underY, x2, underY, 1, 0xFF07090E);
			drawSegment(g, x2, underY, x2, y2, 1, 0xFF07090E);
			drawSegment(g, x1, y1, x1, dropY, 0, color);
			drawSegment(g, x1, dropY, channelX, dropY, 0, color);
			drawSegment(g, channelX, dropY, channelX, underY, 0, color);
			drawSegment(g, channelX, underY, x2, underY, 0, color);
			drawSegment(g, x2, underY, x2, y2, 0, color);
			return;
		}
		int midY = (y1 + y2) / 2;
		drawSegment(g, x1, y1, x1, midY, 1, 0xFF07090E);
		drawSegment(g, x1, midY, x2, midY, 1, 0xFF07090E);
		drawSegment(g, x2, midY, x2, y2, 1, 0xFF07090E);
		drawSegment(g, x1, y1, x1, midY, 0, color);
		drawSegment(g, x1, midY, x2, midY, 0, color);
		drawSegment(g, x2, midY, x2, y2, 0, color);
		if (pulse) {
			int t = (int) (animTick % 16L);
			int py = y1 + ((y2 - y1) * t) / 16;
			int px = py < midY ? x1 : x2;
			g.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFFFF);
		}
	}

	private void drawSegment(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int pad, int color) {
		int minX = Math.min(x1, x2) - pad;
		int maxX = Math.max(x1, x2) + 1 + pad;
		int minY = Math.min(y1, y2) - pad;
		int maxY = Math.max(y1, y2) + 1 + pad;
		g.fill(minX, minY, maxX, maxY, color);
	}

	private void drawStyledNode(
		GuiGraphicsExtractor g,
		int x, int y, int size,
		boolean selected, boolean unlocked, boolean unlockable, boolean onPath, boolean signature,
		int branchAccent, Identifier iconTex
	) {
		if (selected) {
			g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFFFACC15);
		}
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF080A0F);

		int border = selected ? 0xFFFACC15 : (unlocked ? (signature ? 0xFFF59E0B : branchAccent) : (unlockable ? 0xFFE2E8F0 : (onPath ? 0xFF38BDF8 : 0xFF374151)));
		int bg = unlocked ? (signature ? 0xFF2B1F0F : 0xFF132820) : (unlockable ? 0xFF2B3242 : 0xFF141822);
		g.fill(x, y, x + size, y + size, border);
		g.fill(x + 2, y + 2, x + size - 2, y + size - 2, bg);

		if (signature) {
			g.fill(x - 2, y - 2, x + 2, y + 2, 0xFFFACC15);
			g.fill(x + size - 2, y - 2, x + size + 2, y + 2, 0xFFFACC15);
			g.fill(x - 2, y + size - 2, x + 2, y + size + 2, 0xFFFACC15);
			g.fill(x + size - 2, y + size - 2, x + size + 2, y + size + 2, 0xFFFACC15);
		}

		int ix = x + (size - 16) / 2;
		int iy = y + (size - 16) / 2;
		g.blit(RenderPipelines.GUI_TEXTURED, iconTex, ix, iy, 0f, 0f, 16, 16, 16, 16);

		if (!unlocked && !unlockable) {
			g.fill(x + 2, y + 2, x + size - 2, y + size - 2, 0x7A0E1118);
			g.blit(RenderPipelines.GUI_TEXTURED, LOCK_SMALL_ICON, x - 1, y - 1, 0f, 0f, 9, 9, 9, 9);
		}
	}

	private void drawDetailPopup(GuiGraphicsExtractor g, int mouseX, int mouseY, SkillTreeDefinition.SkillNodeDef node) {
		Minecraft mc = Minecraft.getInstance();
		String catId = activeCategoryId();
		int pw = popupWidth();
		int ph = computePopupHeight(mc.font, node, catId);
		int px = popupX();
		int py = popupY(ph);
		boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
		boolean unlockable = canUnlock(catId, node);
		List<SkillTreeDefinition.SkillNodeDef> chain = (!unlocked && !unlockable) ? computeChainPlan(catId, node) : List.of();
		boolean showChain = chain.size() > 1;
		int chainCost = 0;
		for (SkillTreeDefinition.SkillNodeDef step : chain) chainCost += step.cost();
		boolean chainAffordable = showChain && ClientSkillTreeState.getSkillPoints() >= chainCost;

		SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
		int branchAccent = br != null ? br.accentArgb() : this.activeTab.accentArgb();

		g.fill(px + 3, py + 3, px + pw + 4, py + ph + 4, 0x99000000);
		drawStoneMasonryPanel(g, px, py, pw, ph, POPUP_RIM);
		g.fill(px + POPUP_RIM, py + POPUP_RIM, px + pw - POPUP_RIM, py + ph - POPUP_RIM, 0xFF232834);

		drawStyledNode(g, px + 10, py + 10, 22, false, true, true, false, isSignatureNode(node), branchAccent, iconTextureFor(node));
		Component titleComp = Component.translatableWithFallback(node.titleKey(), node.defaultTitle());
		List<FormattedCharSequence> titleLines = mc.font.split(titleComp, pw - 52);
		int ty = py + 10;
		for (int i = 0; i < titleLines.size(); i++) {
			g.text(mc.font, titleLines.get(i), px + 39, ty + i * 10, 0xFFFFFFFF, true);
		}
		int branchY = ty + titleLines.size() * 10 + 1;
		String branchName = br != null ? Component.translatableWithFallback(br.titleKey(), br.defaultTitle()).getString() : node.branchId();
		g.text(mc.font, fitTextToWidth(mc.font, branchName, pw - 50), px + 39, branchY, branchAccent, false);

		int closeX = px + pw - 18, closeY = py + 9;
		boolean hoverClose = mouseX >= closeX && mouseX < closeX + 10 && mouseY >= closeY && mouseY < closeY + 10;
		g.fill(closeX, closeY, closeX + 10, closeY + 10, hoverClose ? 0xFF3E4658 : 0xFF171B24);
		g.text(mc.font, Component.literal("x"), closeX + 3, closeY + 1, 0xFFE2E8F0, false);

		int statsY = Math.max(py + 40, branchY + 12);
		g.blit(RenderPipelines.GUI_TEXTURED, PC_BADGE_ICON, px + 11, statsY + 2, 0f, 0f, 14, 14, 14, 14);
		String costLabel = node.cost() == 0 ? "Unlock Cost" : "Skill Points Cost";
		String costVal = node.cost() == 0 ? "Free (Starter)" : (node.cost() + " SP");
		g.text(mc.font, costLabel, px + 30, statsY, 0xFFCBD5E1, true);
		g.text(mc.font, costVal, px + 30, statsY + 10, node.cost() == 0 ? 0xFF6EE7B7 : 0xFFFDE047, true);

		int cdY = statsY + 23;
		g.blit(RenderPipelines.GUI_TEXTURED, COOLDOWN_ICON, px + 10, cdY + 1, 0f, 0f, 16, 16, 16, 16);
		g.text(mc.font, "Cooldown", px + 30, cdY, 0xFFCBD5E1, true);
		g.text(mc.font, node.cooldownSeconds() + "s", px + 30, cdY + 10, 0xFFF1F5F9, true);

		int descY = cdY + 24;
		g.fill(px + 10, descY - 4, px + pw - 10, descY - 3, 0xFF343B4B);
		Component descComp = Component.translatableWithFallback(node.descriptionKey(), node.defaultDescription());
		List<FormattedCharSequence> lines = mc.font.split(descComp, pw - 22);
		for (int i = 0; i < lines.size(); i++) {
			int ly = descY + i * 10;
			if (ly + 9 > py + ph - 32) break;
			g.text(mc.font, lines.get(i), px + 11, ly, 0xFFE2E8F0, true);
		}

		String hint = this.popupErrorMessage != null ? this.popupErrorMessage : (unlocked ? "" : missingRequirementHint(catId, node));
		if (!hint.isEmpty()) {
			g.text(mc.font, fitTextToWidth(mc.font, hint, pw - 22), px + 11, py + ph - 40, 0xFFFCD34D, false);
		}

		int btnX = px + 10, btnY = py + ph - 28, btnW = pw - 20, btnH = 20;
		boolean hoverBtn = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
		if (showChain) {
			int border = chainAffordable ? (hoverBtn ? 0xFF7DD3FC : 0xFF38BDF8) : 0xFF475569;
			int fill = chainAffordable ? (hoverBtn ? 0xFF1E3148 : 0xFF152232) : 0xFF191C24;
			g.fill(btnX, btnY, btnX + btnW, btnY + btnH, border);
			g.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, fill);
			String text = chainAffordable ? ("Unlock Path (" + chainCost + " SP)") : ("Full Path: " + chainCost + " SP");
			int tw = mc.font.width(text);
			g.text(mc.font, text, btnX + (btnW - tw) / 2, btnY + 6, chainAffordable ? 0xFFBAE6FD : 0xFF94A3B8, true);
		} else {
			int border = unlocked ? 0xFF34D399 : (unlockable ? (hoverBtn ? 0xFFFACC15 : 0xFFD4A124) : 0xFF475569);
			int fill = unlocked ? 0xFF192822 : (hoverBtn && unlockable ? 0xFF292F3B : 0xFF1A1E27);
			g.fill(btnX, btnY, btnX + btnW, btnY + btnH, border);
			g.fill(btnX + 1, btnY + 1, btnX + btnW - 1, btnY + btnH - 1, fill);
			Component label = Component.literal(unlocked ? "Unlocked" : (unlockable ? "Unlock" : "Locked"));
			int labelColor = unlocked ? 0xFF6EE7B7 : (unlockable ? 0xFFFACC15 : 0xFF94A3B8);
			int textW = mc.font.width(label);
			Identifier btnIcon = unlocked ? CHECK_BTN_ICON : LOCK_BTN_ICON;
			int totalW = 12 + 4 + textW;
			int startX = btnX + (btnW - totalW) / 2;
			g.blit(RenderPipelines.GUI_TEXTURED, btnIcon, startX, btnY + 4, 0f, 0f, 12, 12, 12, 12);
			g.text(mc.font, label, startX + 16, btnY + 6, labelColor, true);
		}
	}

	private void drawHoverTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, SkillTreeDefinition.SkillNodeDef node) {
		Minecraft mc = Minecraft.getInstance();
		String catId = activeCategoryId();
		boolean unlocked = ClientSkillTreeState.hasSkill(catId, node.id());
		boolean unlockable = canUnlock(catId, node);
		SkillTreeDefinition.BranchDef br = SkillTreeDefinition.getBranch(catId, node.branchId());
		String branchTitle = br != null ? Component.translatableWithFallback(br.titleKey(), br.defaultTitle()).getString() : node.branchId();
		String title = Component.translatableWithFallback(node.titleKey(), node.defaultTitle()).getString();
		String costPart = node.cost() == 0 ? "Free" : (node.cost() + " SP");
		String meta = branchTitle + " · " + costPart
			+ (unlocked ? " · Unlocked" : (unlockable ? " · Double-click to unlock" : " · Locked"));
		int w = Math.max(mc.font.width(title), mc.font.width(meta)) + 14;
		int h = 28;
		int tx = Math.max(6, Math.min(mouseX + 10, this.width - w - 6));
		int ty = Math.max(6, mouseY - h - 6);
		g.fill(tx - 2, ty - 2, tx + w + 2, ty + h + 2, 0xF0100010);
		g.fill(tx - 1, ty - 1, tx + w + 1, ty + h + 1, 0xFF5000FF);
		g.fill(tx, ty, tx + w, ty + h, 0xF0100010);
		g.text(mc.font, title, tx + 6, ty + 4, 0xFFFDE047, true);
		g.text(mc.font, meta, tx + 6, ty + 15, unlocked ? 0xFF6EE7B7 : (unlockable ? 0xFF7DD3FC : 0xFFCBD5E1), false);
	}

	private String fitTextToWidth(Font font, String text, int maxWidth) {
		if (font.width(text) <= maxWidth) return text;
		String ellipsis = "...";
		int limit = maxWidth - font.width(ellipsis);
		int end = text.length();
		while (end > 1 && font.width(text.substring(0, end)) > limit) end--;
		return text.substring(0, Math.max(1, end)) + ellipsis;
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
				missing.add(p != null ? Component.translatableWithFallback(p.titleKey(), p.defaultTitle()).getString() : pid);
			}
		}
		if (!missing.isEmpty()) return "Requires: " + String.join(", ", missing);
		if (ClientSkillTreeState.getSkillPoints() < node.cost()) return "Need " + node.cost() + " SP";
		return "";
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

	private void drawStoneMasonryPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int rim) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF07090E);
		g.fill(x, y, x + w, y + h, 0xFF1F242E);
		int[] widths = {24, 18, 26, 20};
		int cx = x;
		int idx = 0;
		while (cx < x + w) {
			int bw = Math.min(widths[idx % widths.length], x + w - cx);
			drawStoneBlock(g, cx, y, bw, rim);
			cx += bw;
			idx++;
		}
		cx = x;
		idx = 2;
		while (cx < x + w) {
			int bw = Math.min(widths[idx % widths.length], x + w - cx);
			drawStoneBlock(g, cx, y + h - rim, bw, rim);
			cx += bw;
			idx++;
		}
		int[] heights = {22, 18, 24};
		int cy = y + rim;
		int vBottom = y + h - rim;
		idx = 0;
		while (cy < vBottom) {
			int bh = Math.min(heights[idx % heights.length], vBottom - cy);
			drawStoneBlock(g, x, cy, rim, bh);
			cy += bh;
			idx++;
		}
		cy = y + rim;
		idx = 1;
		while (cy < vBottom) {
			int bh = Math.min(heights[idx % heights.length], vBottom - cy);
			drawStoneBlock(g, x + w - rim, cy, rim, bh);
			cy += bh;
			idx++;
		}
	}

	private void drawStoneBlock(GuiGraphicsExtractor g, int bx, int by, int bw, int bh) {
		if (bw <= 2 || bh <= 2) {
			g.fill(bx, by, bx + bw, by + bh, 0xFF323846);
			return;
		}
		g.fill(bx, by, bx + bw, by + bh, 0xFF333948);
		g.fill(bx, by, bx + bw - 1, by + 1, 0xFF566076);
		g.fill(bx, by, bx + 1, by + bh - 1, 0xFF566076);
		g.fill(bx, by + bh - 1, bx + bw, by + bh, 0xFF151922);
		g.fill(bx + bw - 1, by, bx + bw, by + bh, 0xFF151922);
		g.fill(bx + 1, by + bh - 2, bx + bw - 1, by + bh - 1, 0xFF232834);
		g.fill(bx + bw - 2, by + 1, bx + bw - 1, by + bh - 1, 0xFF232834);
	}

	private void drawStoneTabChrome(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected, boolean hovered, int accentArgb) {
		int body = selected ? 0xFF333948 : (hovered ? 0xFF2F3544 : 0xFF252A36);
		int hi = selected ? 0xFF5C667D : 0xFF475064;
		int sh = 0xFF181C25;
		g.fill(x + 1, y, x + w - 1, y + 1, 0xFF07090E);
		g.fill(x, y + 1, x + 1, y + h, 0xFF07090E);
		g.fill(x + w - 1, y + 1, x + w, y + h, 0xFF07090E);
		int bridgeBottom = y + h + (selected ? 4 : 0);
		g.fill(x + 1, y + 1, x + w - 1, bridgeBottom, body);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, hi);
		g.fill(x + 1, y + 2, x + 2, bridgeBottom, hi);
		g.fill(x + w - 2, y + 2, x + w - 1, bridgeBottom, sh);
		if (selected) {
			g.fill(x + 2, y + 1, x + w - 2, y + 2, accentArgb);
		} else {
			g.fill(x + 1, y + h - 1, x + w - 1, y + h, 0xFF07090E);
		}
	}

	private boolean isInsideGrid(double mx, double my) {
		return mx >= gridX() && mx < gridX() + gridWidth() && my >= gridY() && my < gridY() + gridHeight();
	}

	private boolean isInsidePopup(double mx, double my) {
		if (this.selectedNode == null) return false;
		Minecraft mc = Minecraft.getInstance();
		int pw = popupWidth();
		int ph = computePopupHeight(mc.font, this.selectedNode, activeCategoryId());
		int px = popupX(), py = popupY(ph);
		return mx >= px && mx < px + pw && my >= py && my < py + ph;
	}

	private void sendUnlockNode(String catId, String nodeId) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return;
		}
		SkillTreeDefinition.SkillNodeDef node = SkillTreeDefinition.getNode(catId, nodeId);
		int cost = node != null ? node.cost() : 0;
		try {
			if (ClientPlayNetworking.canSend(SkillTreePayloads.UnlockSkillNodePayload.TYPE)) {
				ClientPlayNetworking.send(new SkillTreePayloads.UnlockSkillNodePayload(catId, nodeId));
				this.popupErrorMessage = null;
				return;
			}
		} catch (Throwable ignored) {
		}
		if (ClientSkillTreeState.unlockLocal(catId, nodeId, cost)) {
			this.popupErrorMessage = null;
		} else {
			this.popupErrorMessage = "SkillTree server inactive";
		}
	}

	private void focusNextAvailableNode() {
		String catId = activeCategoryId();
		List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(catId);
		List<SkillTreeDefinition.SkillNodeDef> available = new ArrayList<>();
		for (SkillTreeDefinition.SkillNodeDef n : nodes) {
			if (canUnlock(catId, n)) available.add(n);
		}
		SkillTreeDefinition.SkillNodeDef target = null;
		if (!available.isEmpty()) {
			int idx = available.indexOf(this.selectedNode);
			target = available.get((idx + 1) % available.size());
		} else {
			for (SkillTreeDefinition.SkillNodeDef n : nodes) {
				if (!ClientSkillTreeState.hasSkill(catId, n.id())) { target = n; break; }
			}
		}
		if (target != null) {
			this.selectedNode = target;
			this.popupErrorMessage = null;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.selectedNode != null && isInsidePopup(event.x(), event.y())) {
			Minecraft mc = Minecraft.getInstance();
			String catId = activeCategoryId();
			int pw = popupWidth();
			int ph = computePopupHeight(mc.font, this.selectedNode, catId);
			int px = popupX(), py = popupY(ph);
			int closeX = px + pw - 18, closeY = py + 9;
			if (event.x() >= closeX && event.x() < closeX + 10 && event.y() >= closeY && event.y() < closeY + 10) {
				this.selectedNode = null;
				this.popupErrorMessage = null;
				return true;
			}
			int btnX = px + 10, btnY = py + ph - 28, btnW = pw - 20, btnH = 20;
			if (event.x() >= btnX && event.x() < btnX + btnW && event.y() >= btnY && event.y() < btnY + btnH) {
				if (canUnlock(catId, this.selectedNode)) {
					sendUnlockNode(catId, this.selectedNode.id());
				} else if (!ClientSkillTreeState.hasSkill(catId, this.selectedNode.id())) {
					List<SkillTreeDefinition.SkillNodeDef> chain = computeChainPlan(catId, this.selectedNode);
					int cost = 0;
					for (SkillTreeDefinition.SkillNodeDef s : chain) cost += s.cost();
					if (chain.size() > 1 && ClientSkillTreeState.getSkillPoints() >= cost) {
						for (SkillTreeDefinition.SkillNodeDef s : chain) {
							sendUnlockNode(catId, s.id());
						}
					}
				}
				return true;
			}
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isInsideGrid(event.x(), event.y())) {
			int right = gridX() + gridWidth() - 4;
			int by = gridY() + 3;
			if (event.y() >= by && event.y() < by + 12) {
				int nextW = nextBtnWidth(Minecraft.getInstance().font);
				int plusX = right - 12;
				int pctX = plusX - 2 - 28;
				int minusX = pctX - 2 - 12;
				int nextX = minusX - 4 - nextW;
				if (event.x() >= plusX && event.x() < plusX + 12) {
					this.zoom = Math.min(MAX_ZOOM, this.zoom + ZOOM_STEP);
					return true;
				}
				if (event.x() >= pctX && event.x() < pctX + 28) {
					resetCameraForActiveTab();
					return true;
				}
				if (event.x() >= minusX && event.x() < minusX + 12) {
					this.zoom = Math.max(MIN_ZOOM, this.zoom - ZOOM_STEP);
					return true;
				}
				if (event.x() >= nextX && event.x() < nextX + nextW) {
					focusNextAvailableNode();
					return true;
				}
			}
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
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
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
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
		if (this.draggingGrid && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			SkillTreeDefinition.SkillNodeDef clicked = !this.dragMoved ? this.pressedNode : null;
			this.draggingGrid = false;
			this.dragMoved = false;
			this.pressedNode = null;
			this.setDragging(false);
			if (clicked != null) {
				String catId = activeCategoryId();
				if (this.selectedNode == clicked && canUnlock(catId, clicked)) {
					sendUnlockNode(catId, clicked.id());
				} else {
					this.selectedNode = clicked;
					this.popupErrorMessage = null;
				}
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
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
		if (!SkillTreeDefinition.ENABLE_SKILL_TREE_MENU) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() { return false; }

	private final class TopChestTabWidget extends AbstractWidget {
		private final Runnable onActivate;
		TopChestTabWidget(Component title, Runnable onActivate) {
			super(panelX() + 6, panelY() - TOP_TAB_HEIGHT_INACTIVE + 2, INVENTORY_TAB_WIDTH, TOP_TAB_HEIGHT_INACTIVE, title);
			this.onActivate = onActivate;
			this.setTooltip(Tooltip.create(title));
		}
		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			this.setX(panelX() + 6);
			this.setY(panelY() - TOP_TAB_HEIGHT_INACTIVE + 2);
			drawStoneTabChrome(g, this.getX(), this.getY(), this.width, this.height, false, this.isHovered(), 0xFFD4A124);
			g.blit(RenderPipelines.GUI_TEXTURED, CHEST_ICON, this.getX() + 6, this.getY() + 6, 0f, 0f, 16, 16, 16, 16);
		}
		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			super.onClick(event, doubleClick);
			this.onActivate.run();
		}
		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) { this.defaultButtonNarrationText(output); }
	}

	private final class TopCategoryTabWidget extends AbstractWidget {
		private final SkillTreeTab tab;
		private final int relativeOffsetX;
		TopCategoryTabWidget(SkillTreeTab tab, int relativeOffsetX, int width) {
			super(panelX() + 6 + relativeOffsetX, panelY() - TOP_TAB_HEIGHT_INACTIVE + 2, width, TOP_TAB_HEIGHT_INACTIVE, tab.title());
			this.tab = tab;
			this.relativeOffsetX = relativeOffsetX;
			this.setTooltip(Tooltip.create(tab.title()));
		}
		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			boolean selected = AnimeSkillTreeScreen.this.activeTab == this.tab;
			int h = selected ? TOP_TAB_HEIGHT_ACTIVE : TOP_TAB_HEIGHT_INACTIVE;
			int y = selected ? (panelY() - TOP_TAB_HEIGHT_ACTIVE + 3) : (panelY() - TOP_TAB_HEIGHT_INACTIVE + 2);
			this.setX(panelX() + 6 + this.relativeOffsetX);
			this.setY(y);
			this.setHeight(h);
			int x = this.getX(), w = this.width;
			drawStoneTabChrome(g, x, y, w, h, selected, this.isHovered(), this.tab.accentArgb());
			int iconX = x + (w - 16) / 2;
			int iconY = y + (selected ? 7 : 6);
			g.blit(RenderPipelines.GUI_TEXTURED, this.tab.iconTexture(), iconX, iconY, 0f, 0f, 16, 16, 16, 16);
		}
		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			super.onClick(event, doubleClick);
			AnimeSkillTreeScreen.this.activeTab = this.tab;
			AnimeSkillTreeScreen.this.selectedNode = null;
			AnimeSkillTreeScreen.this.popupErrorMessage = null;
			AnimeSkillTreeScreen.this.resetCameraForActiveTab();
			List<SkillTreeDefinition.SkillNodeDef> nodes = SkillTreeDefinition.nodesFor(AnimeSkillTreeScreen.this.activeCategoryId());
			if (!nodes.isEmpty()) {
				AnimeSkillTreeScreen.this.selectedNode = AnimeSkillTreeScreen.this.pickDefaultSelectedNode(AnimeSkillTreeScreen.this.activeCategoryId(), nodes);
			}
		}
		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) { this.defaultButtonNarrationText(output); }
	}
}
