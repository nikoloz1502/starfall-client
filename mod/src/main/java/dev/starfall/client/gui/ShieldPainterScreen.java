package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.skins.CustomShieldSkin;
import dev.starfall.client.skins.WeaponSkins;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Interactive 12x22 pixel-art editor for creating a custom Minecraft Shield texture in-game.
 * Supports Pencil, Flood Fill, Eyedropper, Mirror-X symmetry, Undo (Ctrl+Z), RGB mixer,
 * 24-color palette, starter templates, live shield preview, and 1-click Save & Equip!
 */
public class ShieldPainterScreen extends StarfallWindow {
	private static final int CELL = 13;
	private static final int ERASE_COLOR = 0xFF6B4A2B;
	private static final int TOOL_PEN = 0, TOOL_FILL = 1, TOOL_PICK = 2;

	private static final int[] PALETTE = {
		0xFFFFFFFF, 0xFFD9E2EC, 0xFF8C9BB0, 0xFF475569, 0xFF1E293B, 0xFF0A0F1A,
		0xFFFF4D5A, 0xFFC81E38, 0xFFFF8A3D, 0xFFFFD84D, 0xFF4CD97B, 0xFF1E7E42,
		0xFF5CE1FF, 0xFF3B82F6, 0xFF1D4ED8, 0xFF8B5CF6, 0xFFEC4899, 0xFF9D174D,
		0xFFB47B48, 0xFF7B5230, 0xFF4A2E1B, 0xFFE8C496, 0xFF7CE8FF, 0xFFFDE047
	};

	private final int[] pixels;
	private final Deque<int[]> undoStack = new ArrayDeque<>();
	private int color = 0xFF5CE1FF;
	private int tool = TOOL_PEN;
	private boolean mirrorX = false;
	private boolean showGrid = true;
	private boolean painting = false;
	private int paintButton = -1;
	private int draggingSlider = -1; // 0=R, 1=G, 2=B

	public ShieldPainterScreen(@Nullable Screen parent) {
		super(parent, "Редактор текстуры щита (12×22)");
		this.pixels = CustomShieldSkin.copyPixels();
	}

	@Override
	protected int prefWidth() {
		return 568;
	}

	@Override
	protected int prefHeight() {
		return 378;
	}

	private int canvasX() {
		return contentX() + 14;
	}

	private int canvasY() {
		return contentY() + 20;
	}

	private int canvasW() {
		return CustomShieldSkin.W * CELL;
	}

	private int canvasH() {
		return CustomShieldSkin.H * CELL;
	}

	private int rightX() {
		return canvasX() + canvasW() + 18;
	}

	private int rightW() {
		return contentX() + contentW() - rightX() - 4;
	}

	private void pushUndo() {
		undoStack.push(Arrays.copyOf(pixels, pixels.length));
		while (undoStack.size() > 32) undoStack.removeLast();
	}

	private void undo() {
		if (!undoStack.isEmpty()) {
			int[] prev = undoStack.pop();
			System.arraycopy(prev, 0, pixels, 0, pixels.length);
			UiSounds.click(false);
		}
	}

	private void setPixel(int x, int y, int argb) {
		if (x < 0 || x >= CustomShieldSkin.W || y < 0 || y >= CustomShieldSkin.H) return;
		pixels[y * CustomShieldSkin.W + x] = (argb & 0x00FFFFFF) | 0xFF000000;
		if (mirrorX) {
			int mx = CustomShieldSkin.W - 1 - x;
			pixels[y * CustomShieldSkin.W + mx] = (argb & 0x00FFFFFF) | 0xFF000000;
		}
	}

	private void floodFill(int sx, int sy, int newColor) {
		if (sx < 0 || sx >= CustomShieldSkin.W || sy < 0 || sy >= CustomShieldSkin.H) return;
		int target = pixels[sy * CustomShieldSkin.W + sx];
		int rep = (newColor & 0x00FFFFFF) | 0xFF000000;
		if (target == rep) return;
		Deque<int[]> q = new ArrayDeque<>();
		q.add(new int[]{sx, sy});
		while (!q.isEmpty()) {
			int[] p = q.poll();
			int x = p[0], y = p[1];
			if (x < 0 || x >= CustomShieldSkin.W || y < 0 || y >= CustomShieldSkin.H) continue;
			if (pixels[y * CustomShieldSkin.W + x] != target) continue;
			pixels[y * CustomShieldSkin.W + x] = rep;
			q.add(new int[]{x + 1, y});
			q.add(new int[]{x - 1, y});
			q.add(new int[]{x, y + 1});
			q.add(new int[]{x, y - 1});
		}
	}

	private void applyAt(double mx, double my, int btn, boolean freshClick) {
		int cx = canvasX(), cy = canvasY();
		if (mx < cx || mx >= cx + canvasW() || my < cy || my >= cy + canvasH()) return;
		int px = (int) ((mx - cx) / CELL);
		int py = (int) ((my - cy) / CELL);
		if (btn == 2 || (btn == 0 && tool == TOOL_PICK)) {
			color = pixels[py * CustomShieldSkin.W + px];
			if (freshClick) {
				tool = TOOL_PEN;
				UiSounds.click(true);
			}
			return;
		}
		int paintCol = btn == 1 ? ERASE_COLOR : color;
		if (freshClick) pushUndo();
		if (btn == 0 && tool == TOOL_FILL) {
			floodFill(px, py, paintCol);
			if (mirrorX) floodFill(CustomShieldSkin.W - 1 - px, py, paintCol);
			UiSounds.click(true);
		} else {
			setPixel(px, py, paintCol);
		}
	}

	private void saveAndEquip() {
		CustomShieldSkin.savePixels(pixels);
		ModuleManager.SKINS.choose(WeaponSkins.Kind.SHIELD, "*", "custom");
		if (!ModuleManager.SKINS.isEnabled()) ModuleManager.SKINS.toggle();
		Config.save();
		UiSounds.notification();
		if (client != null) {
			SystemToast.show(
				client.getToastManager(),
				SystemToast.Type.PERIODIC_NOTIFICATION,
				Text.literal("Starfall · " + L.t("Щит сохранён")),
				Text.literal(L.t("Текстура щита сразу применена в игре!"))
			);
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int cx = canvasX(), cy = canvasY(), cw = canvasW(), ch = canvasH();
		int rx = rightX(), rw = rightW();

		// Canvas title + hint
		ctx.drawText(textRenderer, L.t("Холст 12×22 · ЛКМ рисовать · ПКМ стереть"), cx, contentY() + 4, Render.mulAlpha(Theme.SUBTEXT, a), false);

		// Outer canvas frame
		Render.round(ctx, cx - 4, cy - 4, cw + 8, ch + 8, Render.mulAlpha(Theme.CARD, a), 6);
		for (int y = 0; y < CustomShieldSkin.H; y++) {
			for (int x = 0; x < CustomShieldSkin.W; x++) {
				int px = cx + x * CELL;
				int py = cy + y * CELL;
				ctx.fill(px, py, px + CELL, py + CELL, Render.mulAlpha(pixels[y * CustomShieldSkin.W + x], a));
				if (showGrid) {
					ctx.fill(px, py, px + CELL, py + 1, Render.mulAlpha(0x28000000, a));
					ctx.fill(px, py, px + 1, py + CELL, Render.mulAlpha(0x28000000, a));
				}
			}
		}
		if (mirrorX) {
			int mid = cx + (CustomShieldSkin.W / 2) * CELL;
			ctx.fill(mid, cy, mid + 1, cy + ch, Render.mulAlpha(Theme.accent, 0.85f * a));
		}
		// Hovered pixel highlight
		if (Render.inside(mx, my, cx, cy, cw, ch)) {
			int hx = (mx - cx) / CELL;
			int hy = (my - cy) / CELL;
			int px = cx + hx * CELL, py = cy + hy * CELL;
			ctx.fill(px, py, px + CELL, py + 1, Render.mulAlpha(0xFFFFFFFF, a));
			ctx.fill(px, py + CELL - 1, px + CELL, py + CELL, Render.mulAlpha(0xFFFFFFFF, a));
			ctx.fill(px, py, px + 1, py + CELL, Render.mulAlpha(0xFFFFFFFF, a));
			ctx.fill(px + CELL - 1, py, px + CELL, py + CELL, Render.mulAlpha(0xFFFFFFFF, a));
		}

		// ====== RIGHT PANEL ======
		int y = contentY() + 4;

		// 1. Tools row
		ctx.drawText(textRenderer, L.t("Инструменты"), rx, y, Render.mulAlpha(Theme.SUBTEXT, a), false);
		y += 12;
		String[] tools = {"Кисть", "Заливка", "Пипетка", mirrorX ? "Зеркало: ВКЛ" : "Зеркало"};
		int tw = (rw - 12) / 4;
		for (int i = 0; i < tools.length; i++) {
			int bx = rx + i * (tw + 4);
			boolean active = (i < 3 && tool == i) || (i == 3 && mirrorX);
			boolean hov = Render.inside(mx, my, bx, y, tw, 18);
			Panels.button(ctx, bx, y, tw, 18, hov || active, true, a);
			if (active) Render.round(ctx, bx + 2, y + 15, tw - 4, 2, Render.mulAlpha(Theme.accent, a), 1);
			ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(L.t(tools[i]), tw - 4), bx + tw / 2, y + 5,
				Render.mulAlpha(active ? Theme.accent : Theme.TEXT, a));
		}
		y += 23;

		// Utility row: Undo, Grid, Clear
		String[] utils = {"↶ Отмена", showGrid ? "Сетка: ВКЛ" : "Сетка: ВЫКЛ", "Очистить"};
		int uw = (rw - 8) / 3;
		for (int i = 0; i < utils.length; i++) {
			int bx = rx + i * (uw + 4);
			boolean hov = Render.inside(mx, my, bx, y, uw, 17);
			Panels.button(ctx, bx, y, uw, 17, hov, true, a);
			ctx.drawCenteredTextWithShadow(textRenderer, L.t(utils[i]), bx + uw / 2, y + 5, Render.mulAlpha(Theme.TEXT, a));
		}
		y += 24;

		// 2. Palette (4 rows x 6 cols) + Live Shield Preview on the right!
		ctx.drawText(textRenderer, L.t("Палитра и цвет"), rx, y, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Превью"), rx + rw - 72, y, Render.mulAlpha(Theme.SUBTEXT, a), false);
		y += 12;

		int swSize = 20, swGap = 4;
		for (int i = 0; i < PALETTE.length; i++) {
			int sx = rx + (i % 6) * (swSize + swGap);
			int sy = y + (i / 6) * (swSize + swGap);
			boolean sel = (PALETTE[i] & 0xFFFFFF) == (color & 0xFFFFFF);
			if (sel) Render.round(ctx, sx - 2, sy - 2, swSize + 4, swSize + 4, Render.mulAlpha(Theme.accent, a), 4);
			Render.round(ctx, sx, sy, swSize, swSize, Render.mulAlpha(PALETTE[i], a), 3);
		}

		// Live mini shield preview (4x scale = 48x88)
		int prevX = rx + rw - 72;
		int prevY = y + 2;
		Render.round(ctx, prevX - 5, prevY - 5, 58, 98, Render.mulAlpha(Theme.CARD, a), 6);
		for (int py = 0; py < CustomShieldSkin.H; py++) {
			for (int px = 0; px < CustomShieldSkin.W; px++) {
				ctx.fill(prevX + px * 4, prevY + py * 4, prevX + px * 4 + 4, prevY + py * 4 + 4, Render.mulAlpha(pixels[py * CustomShieldSkin.W + px], a));
			}
		}
		y += 4 * (swSize + swGap) + 6;

		// 3. RGB custom color mixer sliders + current swatch
		int r = (color >> 16) & 255;
		int g = (color >> 8) & 255;
		int b = color & 255;
		Render.round(ctx, rx, y, 28, 44, Render.mulAlpha(color, a), 5);
		int slX = rx + 36;
		int slW = rw - 72;
		int[] vals = {r, g, b};
		int[] cols = {0xFFFF5252, 0xFF4CD97B, 0xFF529BFF};
		String[] lbls = {"R", "G", "B"};
		for (int i = 0; i < 3; i++) {
			int sy = y + i * 15;
			ctx.drawText(textRenderer, lbls[i], slX, sy + 2, Render.mulAlpha(cols[i], a), false);
			int tx = slX + 12;
			Render.round(ctx, tx, sy + 4, slW, 6, Render.mulAlpha(Theme.LINE, a), 3);
			int fillW = Math.round(slW * (vals[i] / 255f));
			if (fillW > 0) Render.round(ctx, tx, sy + 4, fillW, 6, Render.mulAlpha(cols[i], a), 3);
			Render.round(ctx, tx + fillW - 3, sy + 2, 6, 10, Render.mulAlpha(0xFFFFFFFF, a), 3);
			ctx.drawText(textRenderer, String.valueOf(vals[i]), tx + slW + 6, sy + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
		}
		y += 52;

		// 4. Starter Templates
		ctx.drawText(textRenderer, L.t("Шаблоны"), rx, y, Render.mulAlpha(Theme.SUBTEXT, a), false);
		y += 12;
		String[] presets = {"Звезда", "Рыцарь", "Ёлка ❄", "Крипер"};
		int pw = (rw - 12) / 4;
		for (int i = 0; i < presets.length; i++) {
			int bx = rx + i * (pw + 4);
			boolean hov = Render.inside(mx, my, bx, y, pw, 18);
			Panels.button(ctx, bx, y, pw, 18, hov, true, a);
			ctx.drawCenteredTextWithShadow(textRenderer, L.t(presets[i]), bx + pw / 2, y + 5, Render.mulAlpha(Theme.TEXT, a));
		}
		y += 26;

		// 5. Big Save & Equip button at bottom
		int saveH = 24;
		int saveY = contentY() + contentH() - saveH - 4;
		boolean saveHov = Render.inside(mx, my, rx, saveY, rw, saveH);
		Render.round(ctx, rx, saveY, rw, saveH, Render.mulAlpha(saveHov ? Theme.accent : Render.withAlpha(Theme.accent, 215), a), 6);
		ctx.drawCenteredTextWithShadow(textRenderer, "✦ " + L.t("Сохранить и надеть на щит"), rx + rw / 2, saveY + 8, Render.mulAlpha(0xFFFFFFFF, a));
	}

	private void updateRgbSlider(int idx, double mx) {
		int tx = rightX() + 36 + 12;
		int slW = rightW() - 72;
		int v = Math.max(0, Math.min(255, (int) Math.round(((mx - tx) / slW) * 255.0)));
		int r = (color >> 16) & 255;
		int g = (color >> 8) & 255;
		int b = color & 255;
		if (idx == 0) r = v;
		else if (idx == 1) g = v;
		else b = v;
		color = 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int btn = click.button();

		// Canvas click
		if (Render.inside(mx, my, canvasX(), canvasY(), canvasW(), canvasH())) {
			painting = true;
			paintButton = btn;
			applyAt(mx, my, btn, true);
			return true;
		}

		int rx = rightX(), rw = rightW();
		int y = contentY() + 16;

		// Tools row
		int tw = (rw - 12) / 4;
		for (int i = 0; i < 4; i++) {
			int bx = rx + i * (tw + 4);
			if (Render.inside(mx, my, bx, y, tw, 18)) {
				click();
				if (i < 3) tool = i;
				else mirrorX = !mirrorX;
				return true;
			}
		}
		y += 23;

		// Utility row
		int uw = (rw - 8) / 3;
		for (int i = 0; i < 3; i++) {
			int bx = rx + i * (uw + 4);
			if (Render.inside(mx, my, bx, y, uw, 17)) {
				if (i == 0) {
					undo();
				} else if (i == 1) {
					showGrid = !showGrid;
					click();
				} else {
					pushUndo();
					Arrays.fill(pixels, ERASE_COLOR);
					click();
				}
				return true;
			}
		}
		y += 36;

		// Palette swatches
		int swSize = 20, swGap = 4;
		for (int i = 0; i < PALETTE.length; i++) {
			int sx = rx + (i % 6) * (swSize + swGap);
			int sy = y + (i / 6) * (swSize + swGap);
			if (Render.inside(mx, my, sx, sy, swSize, swSize)) {
				color = PALETTE[i];
				if (tool == TOOL_PICK) tool = TOOL_PEN;
				click();
				return true;
			}
		}
		y += 4 * (swSize + swGap) + 6;

		// RGB sliders
		int tx = rx + 36 + 12;
		int slW = rw - 72;
		for (int i = 0; i < 3; i++) {
			int sy = y + i * 15;
			if (Render.inside(mx, my, tx - 4, sy, slW + 8, 13)) {
				draggingSlider = i;
				updateRgbSlider(i, mx);
				return true;
			}
		}
		y += 64;

		// Templates
		int pw = (rw - 12) / 4;
		for (int i = 0; i < 4; i++) {
			int bx = rx + i * (pw + 4);
			if (Render.inside(mx, my, bx, y, pw, 18)) {
				pushUndo();
				if (i == 0) CustomShieldSkin.applyStarfallPreset(pixels);
				else if (i == 1) CustomShieldSkin.applyKnightPreset(pixels);
				else if (i == 2) CustomShieldSkin.applyWinterTreePreset(pixels);
				else CustomShieldSkin.applyCreeperPreset(pixels);
				click();
				return true;
			}
		}

		// Save & Equip button
		int saveH = 24;
		int saveY = contentY() + contentH() - saveH - 4;
		if (Render.inside(mx, my, rx, saveY, rw, saveH)) {
			saveAndEquip();
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		if (draggingSlider >= 0) {
			updateRgbSlider(draggingSlider, click.x());
			return true;
		}
		if (painting && tool != TOOL_FILL) {
			applyAt(click.x(), click.y(), paintButton, false);
			return true;
		}
		return super.mouseDragged(click, dx, dy);
	}

	@Override
	public boolean mouseReleased(Click click) {
		painting = false;
		paintButton = -1;
		draggingSlider = -1;
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == 90 && (input.modifiers() & 2) != 0) { // Ctrl+Z
			undo();
			return true;
		}
		return super.keyPressed(input);
	}
}
