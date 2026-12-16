package dev.starfall.client.gui;

import dev.starfall.client.mixin.HandledScreenAccessor;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.AbstractFurnaceScreen;
import net.minecraft.client.gui.screen.ingame.CraftingScreen;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.screen.slot.Slot;

/** Draws inventory-type screens as Starfall panels with themed slots. Screens with special widgets stay vanilla. */
public final class InventoryTheme {
	private InventoryTheme() {
	}

	public static boolean isThemed(HandledScreen<?> screen) {
		if (!ModuleManager.INTERFACE.themeInventory.on()) return false;
		return screen instanceof InventoryScreen || screen instanceof GenericContainerScreen || screen instanceof ShulkerBoxScreen
			|| screen instanceof HopperScreen || screen instanceof Generic3x3ContainerScreen || screen instanceof CraftingScreen
			|| screen instanceof AbstractFurnaceScreen<?>;
	}

	public static int titleColor() {
		return Theme.TEXT;
	}

	/** @return true if the background was drawn here (vanilla texture skipped). */
	public static boolean draw(HandledScreen<?> screen, DrawContext ctx, int mouseX, int mouseY) {
		if (!isThemed(screen)) return false;
		Theme.update();
		HandledScreenAccessor a = (HandledScreenAccessor) screen;
		int x = a.starfall$x(), y = a.starfall$y(), w = a.starfall$width(), h = a.starfall$height();
		Panels.window(ctx, x, y, w, h, 1f);
		Render.round(ctx, x, y, w, 2, Theme.accent, 0);

		for (Slot slot : screen.getScreenHandler().slots) {
			if (!slot.isEnabled()) continue;
			Panels.slot(ctx, x + slot.x - 1, y + slot.y - 1, 18);
		}

		if (screen instanceof InventoryScreen && ModuleManager.INTERFACE.inventoryLogo.on()) logo(ctx, x + w / 2, y - 6);
		if (screen instanceof InventoryScreen) {
			Render.round(ctx, x + 26, y + 8, 49, 70, Theme.glass ? 0x30000000 : Render.lerpColor(Theme.CARD, 0xFF000000, 0.4f), 3);
			Render.roundOutline(ctx, x + 26, y + 8, 49, 70, Theme.LINE, 3);
			var player = MinecraftClient.getInstance().player;
			if (player != null) InventoryScreen.drawEntity(ctx, x + 26, y + 8, x + 75, y + 78, 30, 0.0625f, mouseX, mouseY, player);
			arrow(ctx, x + 135, y + 29, 1f);
		} else if (screen instanceof CraftingScreen) {
			arrow(ctx, x + 89, y + 35, 1f);
		} else if (screen instanceof AbstractFurnaceScreen<?> furnace && furnace.getScreenHandler() instanceof AbstractFurnaceScreenHandler handler) {
			// fuel flame as a vertical bar, cooking progress as an arrow-shaped bar
			int fx = x + 57, fy = y + 37;
			Render.round(ctx, fx, fy, 12, 13, Render.lerpColor(Theme.CARD, 0xFF000000, 0.3f), 2);
			if (handler.isBurning()) {
				int fh = Math.max(1, Math.round(handler.getFuelProgress() * 13));
				Render.round(ctx, fx, fy + 13 - fh, 12, fh, 0xFFFF9A3C, 2);
			}
			arrow(ctx, x + 79, y + 35, handler.getCookProgress());
		}
		return true;
	}

	/** "✦ STARFALL" badge centred above the panel; cy is the badge's vertical centre. */
	private static void logo(DrawContext ctx, int cx, int cy) {
		var tr = MinecraftClient.getInstance().textRenderer;
		String word = "STARFALL";
		float scale = 1.25f;
		int tw = Math.round((tr.getWidth("✦ ") + tr.getWidth(word)) * scale);
		int bw = tw + 16, bh = 17;
		int bx = cx - bw / 2, by = cy - bh;
		Render.shadow(ctx, bx, by, bw, bh, 5, 0.85f);
		if (Theme.glow) Render.glow(ctx, bx, by, bw, bh, Theme.accent, 0.75f);
		if (Theme.liquidGlass) {
			if (!Theme.glass) dev.starfall.client.util.Smooth.rect(ctx, bx, by, bw, bh, Render.withAlpha(Theme.BACKDROP, 0x78), bh / 2f);
			dev.starfall.client.util.Smooth.liquidGlass(ctx, bx, by, bw, bh, bh / 2f, 1f, Theme.accent);
		} else {
			Render.round(ctx, bx, by, bw, bh, Render.withAlpha(Theme.BACKDROP, 0xEC), 5);
			Render.roundOutline(ctx, bx, by, bw, bh, Render.withAlpha(Theme.accent, 0xA8), 5);
		}
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(bx + 8, by + (bh - 8 * scale) / 2f + 0.5f);
		m.scale(scale, scale);
		ctx.drawText(tr, "✦ ", 0, 0, Theme.accent, true);
		ctx.drawText(tr, word, tr.getWidth("✦ "), 0, Theme.TEXT, true);
		m.popMatrix();
	}

	private static void arrow(DrawContext ctx, int x, int y, float progress) {
		Render.round(ctx, x, y + 5, 22, 6, Render.lerpColor(Theme.CARD, 0xFF000000, 0.3f), 2);
		int pw = Math.round(22 * Math.max(0f, Math.min(1f, progress)));
		if (pw > 0) Render.round(ctx, x, y + 5, pw, 6, Theme.accent, 2);
		ctx.drawText(MinecraftClient.getInstance().textRenderer, "›", x + 21, y + 4, progress >= 1f ? Theme.accent : Theme.MUTED, false);
	}
}
