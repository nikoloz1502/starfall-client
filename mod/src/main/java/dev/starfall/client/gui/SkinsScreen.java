package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.SkinsModule;
import dev.starfall.client.skins.WeaponSkins;
import dev.starfall.client.skins.WeaponSkins.Kind;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Pick an item type on the left, a material on top (or "all"), then a skin. The choice works at once and is saved.
 */
public class SkinsScreen extends StarfallWindow {
	private static final int SIDE = 112, ROW = 19, CARD_W = 84, CARD_H = 72, GAP = 6, MAT = 22;
	private static final Map<String, String> MATERIAL_NAMES = Map.ofEntries(
		Map.entry("*", "Все"), Map.entry("wooden", "Дерево"), Map.entry("stone", "Камень"), Map.entry("copper", "Медь"),
		Map.entry("iron", "Железо"), Map.entry("golden", "Золото"), Map.entry("diamond", "Алмаз"), Map.entry("netherite", "Незерит"),
		Map.entry("leather", "Кожа"), Map.entry("chainmail", "Кольчуга"), Map.entry("turtle", "Черепаха"));
	private static Kind kind = Kind.SWORD;
	private static String material = "*";
	private int scroll;

	public SkinsScreen(@Nullable Screen parent) {
		super(parent, "Скины оружия и брони");
	}

	@Override
	protected int prefWidth() {
		return 640;
	}

	@Override
	protected int prefHeight() {
		return 400;
	}

	private SkinsModule mod() {
		return ModuleManager.SKINS;
	}

	private int kindY(int i) {
		return contentY() + 14 + i * ROW;
	}

	private int gridX() {
		return contentX() + SIDE + 10;
	}

	private int gridW() {
		return contentW() - SIDE - 10;
	}

	private boolean hasMaterials() {
		return kind.materials.length > 0;
	}

	private int matY() {
		return contentY() + 14;
	}

	private int matX(int i) {
		return gridX() + i * (MAT + 4);
	}

	private int gridTop() {
		return contentY() + (hasMaterials() ? 14 + MAT + 18 : 14);
	}

	private int cols() {
		return Math.max(1, (gridW() + GAP) / (CARD_W + GAP));
	}

	private int cardX(int i) {
		return gridX() + (i % cols()) * (CARD_W + GAP);
	}

	private int cardY(int i) {
		return gridTop() + (i / cols()) * (CARD_H + GAP) - scroll;
	}

	private int gridBottom() {
		return contentY() + contentH() - 12;
	}

	/** Materials shown on top: "*" (all) and then each material. */
	private String[] materialTabs() {
		String[] m = new String[kind.materials.length + 1];
		m[0] = "*";
		System.arraycopy(kind.materials, 0, m, 1, kind.materials.length);
		return m;
	}

	private String current() {
		String key = hasMaterials() ? material : "*";
		return key.equals("*") ? mod().exact(kind, "*") : mod().choice(kind, key);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		WeaponSkins.preview = true;
		try {
			draw(ctx, mx, my, a);
		} finally {
			WeaponSkins.preview = false;
		}
	}

	private void draw(DrawContext ctx, int mx, int my, float a) {
		int sx = contentX();
		ctx.drawText(textRenderer, L.t("Предмет"), sx + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
		Kind[] kinds = Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			Kind k = kinds[i];
			int y = kindY(i);
			boolean on = k == kind, hover = Render.inside(mx, my, sx, y, SIDE, ROW - 2);
			Panels.button(ctx, sx, y, SIDE, ROW - 2, hover || on, true, a);
			ctx.getMatrices().pushMatrix();
			ctx.getMatrices().translate(sx + 2, y);
			ctx.getMatrices().scale(0.95f, 0.95f);
			ctx.drawItem(new ItemStack(k.item("")), 0, 0);
			ctx.getMatrices().popMatrix();
			ctx.drawText(textRenderer, L.t(k.title), sx + 21, y + 5, Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a), false);
		}
		ctx.fill(sx + SIDE + 4, contentY(), sx + SIDE + 5, contentY() + contentH(), Render.mulAlpha(Theme.LINE, a));

		if (hasMaterials()) {
			String[] tabs = materialTabs();
			for (int i = 0; i < tabs.length; i++) {
				String m = tabs[i];
				int x = matX(i), y = matY();
				boolean on = m.equals(material), hover = Render.inside(mx, my, x, y, MAT, MAT);
				Panels.button(ctx, x, y, MAT, MAT, hover || on, true, a);
				if (m.equals("*")) ctx.drawCenteredTextWithShadow(textRenderer, L.t("Все"), x + MAT / 2, y + 7, Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a));
				else ctx.drawItem(new ItemStack(kind.item(m)), x + 3, y + 3);
				if (!m.equals("*") && mod().exact(kind, m) != null) ctx.fill(x + MAT - 5, y + 2, x + MAT - 2, y + 5, Render.mulAlpha(Theme.accent, a));
				if (on) Render.round(ctx, x + 2, y + MAT - 3, MAT - 4, 2, Render.mulAlpha(Theme.accent, a), 1);
			}
			String label = L.t("Материал") + ": " + L.t(MATERIAL_NAMES.getOrDefault(material, material));
			if (!material.equals("*") && mod().exact(kind, material) == null) label += "  ·  " + L.t("как у «Все»");
			ctx.drawText(textRenderer, label, gridX() + 2, matY() + MAT + 5, Render.mulAlpha(Theme.SUBTEXT, a), false);
		} else {
			ctx.drawText(textRenderer, L.t(kind.title) + "  ·  " + L.t("видишь ты и друзья"), gridX() + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
			if (kind == Kind.SHIELD) {
				int bw = 148, bh = 16, bx = gridX() + gridW() - bw, by = contentY() - 2;
				boolean bHov = Render.inside(mx, my, bx, by, bw, bh);
				Render.round(ctx, bx, by, bw, bh, Render.mulAlpha(bHov ? Theme.accent : Render.withAlpha(Theme.accent, 185), a), 4);
				ctx.drawCenteredTextWithShadow(textRenderer, "✎ " + L.t("Нарисовать свой щит"), bx + bw / 2, by + 4, Render.mulAlpha(0xFFFFFFFF, a));
			}
		}

		String cur = current();
		int count = kind.skins.length + 1;
		ctx.enableScissor(gridX(), gridTop() - 2, gridX() + gridW(), gridBottom());
		for (int i = 0; i < count; i++) {
			int x = cardX(i), y = cardY(i);
			if (y + CARD_H < gridTop() - 2 || y > gridBottom()) continue;
			String skin = i == 0 ? "" : kind.skins[i - 1];
			boolean on = i == 0 ? (cur == null || cur.isEmpty()) : skin.equals(cur);
			boolean hover = Render.inside(mx, my, x, y, CARD_W, CARD_H) && my >= gridTop() - 2 && my < gridBottom();
			Panels.button(ctx, x, y, CARD_W, CARD_H, hover || on, true, a);
			if (on) Render.round(ctx, x + 1, y + 1, CARD_W - 2, 2, Render.mulAlpha(Theme.accent, a), 1);
			preview(ctx, skin, x + CARD_W / 2, y + 30);
			String name = i == 0 ? L.t("Без скина") : L.t(kind.skinName(skin));
			ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(name, CARD_W - 6), x + CARD_W / 2, y + CARD_H - 13,
				Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a));
		}
		ctx.disableScissor();
		String foot = mod().isEnabled() ? L.t("Видишь только ты. Эффекты и ауру можно выключить в настройках модуля") : L.t("Модуль выключен, скины не видны");
		ctx.drawText(textRenderer, textRenderer.trimToWidth(foot, gridW()), gridX() + 2, contentY() + contentH() - 9,
			Render.mulAlpha(mod().isEnabled() ? Theme.SUBTEXT : 0xFFFF5B6E, a), false);
	}

	/** Skin preview centred at (cx, cy). */
	private void preview(DrawContext ctx, String skin, int cx, int cy) {
		var mat = ctx.getMatrices();
		String m = hasMaterials() && !material.equals("*") ? material : "";
		if (kind == Kind.ARMOR && !skin.isEmpty()) {
			Identifier body = WeaponSkins.armorTexture(skin, false), legs = WeaponSkins.armorTexture(skin, true);
			mat.pushMatrix();
			mat.translate(cx - 11, cy - 24);
			mat.scale(0.7f, 0.7f);
			int c = 0xFFFFFFFF;
			ctx.fill(8, 2, 24, 16, 0x40FFFFFF);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, legs, 8, 16, 40, 40, 16, 24, 128, 64, c);   // leggings waist
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, legs, 8, 40, 8, 40, 8, 24, 128, 64, c);     // leggings legs
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, legs, 16, 40, 8, 40, 8, 24, 128, 64, c);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 8, 40, 8, 40, 8, 24, 128, 64, c);     // boots
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 16, 40, 8, 40, 8, 24, 128, 64, c);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 8, 16, 40, 40, 16, 24, 128, 64, c);   // chestplate
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 0, 16, 88, 40, 8, 24, 128, 64, c);    // arms
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 24, 16, 88, 40, 8, 24, 128, 64, c);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 8, 0, 16, 16, 16, 16, 128, 64, c);    // helmet
			mat.popMatrix();
			return;
		}
		ItemStack stack = new ItemStack(kind.item(m));
		if (!skin.isEmpty()) stack.set(DataComponentTypes.ITEM_MODEL, kind.model(skin));
		mat.pushMatrix();
		mat.translate(cx - 20, cy - 20);
		mat.scale(2.5f, 2.5f);
		ctx.drawItem(stack, 0, 0);
		mat.popMatrix();
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		Kind[] kinds = Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			if (Render.inside(mx, my, contentX(), kindY(i), SIDE, ROW - 2)) {
				click();
				if (kind != kinds[i]) material = "*";
				kind = kinds[i];
				scroll = 0;
				return true;
			}
		}
		if (hasMaterials()) {
			String[] tabs = materialTabs();
			for (int i = 0; i < tabs.length; i++) {
				if (Render.inside(mx, my, matX(i), matY(), MAT, MAT)) {
					click();
					material = tabs[i];
					return true;
				}
			}
		}
		if (kind == Kind.SHIELD) {
			int bw = 148, bh = 16, bx = gridX() + gridW() - bw, by = contentY() - 2;
			if (Render.inside(mx, my, bx, by, bw, bh)) {
				click();
				if (client != null) client.setScreen(new ShieldPainterScreen(this));
				return true;
			}
		}
		if (my < gridTop() - 2 || my >= gridBottom()) return false;
		for (int i = 0; i < kind.skins.length + 1; i++) {
			if (Render.inside(mx, my, cardX(i), cardY(i), CARD_W, CARD_H)) {
				click();
				String skin = i == 0 ? "" : kind.skins[i - 1];
				mod().choose(kind, hasMaterials() ? material : "*", skin);
				if (!skin.isEmpty() && !mod().isEnabled()) mod().toggle();
				Config.save();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		int rows = (kind.skins.length + 1 + cols() - 1) / cols();
		int max = Math.max(0, rows * (CARD_H + GAP) - (gridBottom() - gridTop()));
		scroll = Math.max(0, Math.min(max, scroll - (int) (v * 24)));
		return true;
	}
}
