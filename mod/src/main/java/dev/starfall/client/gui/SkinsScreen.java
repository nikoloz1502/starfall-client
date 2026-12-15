package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.setting.ModeSetting;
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

/** Pick a weapon on the left, then its skin on the right. The choice works at once and is saved. */
public class SkinsScreen extends StarfallWindow {
	private static final int SIDE = 104, CARD_W = 92, CARD_H = 74, GAP = 6;
	private static Kind kind = Kind.SWORD;
	private int scroll;

	public SkinsScreen(@Nullable Screen parent) {
		super(parent, "Скины оружия и брони");
	}

	@Override
	protected int prefWidth() {
		return 540;
	}

	@Override
	protected int prefHeight() {
		return 330;
	}

	private int kindY(int i) {
		return contentY() + 14 + i * 24;
	}

	private int gridX() {
		return contentX() + SIDE + 10;
	}

	private int gridW() {
		return contentW() - SIDE - 10;
	}

	private int cols() {
		return Math.max(1, (gridW() + GAP) / (CARD_W + GAP));
	}

	private int cardX(int i) {
		return gridX() + (i % cols()) * (CARD_W + GAP);
	}

	private int cardY(int i) {
		return contentY() + 14 + (i / cols()) * (CARD_H + GAP) - scroll;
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
		ctx.drawText(textRenderer, L.t("Оружие"), sx + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
		Kind[] kinds = Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			Kind k = kinds[i];
			int y = kindY(i);
			boolean on = k == kind, hover = Render.inside(mx, my, sx, y, SIDE, 20);
			Panels.button(ctx, sx, y, SIDE, 20, hover || on, true, a);
			ctx.drawItem(new ItemStack(k.icon), sx + 3, y + 2);
			ctx.drawText(textRenderer, L.t(k.title), sx + 23, y + 6, Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a), false);
		}
		ctx.fill(sx + SIDE + 4, contentY(), sx + SIDE + 5, contentY() + contentH(), Render.mulAlpha(Theme.LINE, a));
		ctx.drawText(textRenderer, L.t("Скин") + ": " + L.t(kind.title) + "  ·  " + L.t("видишь только ты"), gridX() + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);

		ModeSetting m = ModuleManager.SKINS.setting(kind);
		int count = kind.ids.length + 1;
		ctx.enableScissor(gridX(), contentY() + 12, gridX() + gridW(), contentY() + contentH());
		for (int i = 0; i < count; i++) {
			int x = cardX(i), y = cardY(i);
			boolean on = m.get() == i, hover = Render.inside(mx, my, x, y, CARD_W, CARD_H);
			Panels.button(ctx, x, y, CARD_W, CARD_H, hover || on, true, a);
			if (on) Render.round(ctx, x + 1, y + 1, CARD_W - 2, 2, Render.mulAlpha(Theme.accent, a), 1);
			preview(ctx, i - 1, x + CARD_W / 2, y + 30);
			String name = i == 0 ? L.t("Без скина") : L.t(kind.names[i - 1]);
			ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(name, CARD_W - 6), x + CARD_W / 2, y + CARD_H - 13,
				Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a));
		}
		ctx.disableScissor();
		if (!ModuleManager.SKINS.isEnabled())
			ctx.drawText(textRenderer, L.t("Модуль выключен, скины не видны"), gridX() + 2, contentY() + contentH() - 10, Render.mulAlpha(0xFFFF5B6E, a), false);
	}

	/** Skin preview centred at (cx, cy): a big item, or a little armor figure. */
	private void preview(DrawContext ctx, int skin, int cx, int cy) {
		var mat = ctx.getMatrices();
		if (kind == Kind.ARMOR) {
			if (skin < 0) {
				mat.pushMatrix();
				mat.translate(cx - 16, cy - 16);
				mat.scale(2, 2);
				ctx.drawItem(new ItemStack(kind.icon), 0, 0);
				mat.popMatrix();
				return;
			}
			Identifier body = kind.armorTexture(skin), legs = kind.legsTexture(skin);
			mat.pushMatrix();
			mat.translate(cx - 4 * 2, cy - 26);
			mat.scale(2, 2);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 0, 0, 8, 8, 8, 8, 64, 32, 0xFFFFFFFF);     // helmet front
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, legs, 0, 8, 20, 20, 8, 12, 64, 32, 0xFFFFFFFF);  // leggings waist
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 0, 8, 20, 20, 8, 12, 64, 32, 0xFFFFFFFF);  // chestplate
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, -4, 8, 44, 20, 4, 12, 64, 32, 0xFFFFFFFF); // arms
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, body, 8, 8, 44, 20, 4, 12, 64, 32, 0xFFFFFFFF);
			mat.popMatrix();
			return;
		}
		ItemStack stack = new ItemStack(kind.icon);
		if (skin >= 0) stack.set(DataComponentTypes.ITEM_MODEL, kind.model(skin));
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
			if (Render.inside(mx, my, contentX(), kindY(i), SIDE, 20)) {
				click();
				kind = kinds[i];
				scroll = 0;
				return true;
			}
		}
		if (my < contentY() + 12) return false;
		ModeSetting m = ModuleManager.SKINS.setting(kind);
		for (int i = 0; i < kind.ids.length + 1; i++) {
			if (Render.inside(mx, my, cardX(i), cardY(i), CARD_W, CARD_H)) {
				click();
				m.set(i);
				if (i > 0 && !ModuleManager.SKINS.isEnabled()) ModuleManager.SKINS.toggle();
				Config.save();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		int rows = (kind.ids.length + 1 + cols() - 1) / cols();
		int max = Math.max(0, rows * (CARD_H + GAP) - (contentH() - 14));
		scroll = Math.max(0, Math.min(max, scroll - (int) (v * 20)));
		return true;
	}
}
