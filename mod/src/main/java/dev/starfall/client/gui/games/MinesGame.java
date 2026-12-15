package dev.starfall.client.gui.games;

import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.Random;

/** Mine-sweeping on grass blocks with TNT underneath. */
public class MinesGame extends GameScreen {
	private static final int[][] LEVELS = {{9, 9, 10}, {14, 10, 22}, {18, 11, 38}};
	private static final String[] LEVEL_NAMES = {"Лёгкий", "Средний", "Сложный"};
	private static final int[] NUMBER_COLORS = {0, 0xFF5B8CFF, 0xFF5BE37D, 0xFFFF5B6E, 0xFF9B7BFF, 0xFFFF9A4D, 0xFF4FD1C5, 0xFFFFFFFF, 0xFFB0B6C3};
	private static final ItemStack GRASS = new ItemStack(Items.GRASS_BLOCK);
	private static final ItemStack TNT = new ItemStack(Items.TNT);
	private static final ItemStack FLAG = new ItemStack(Items.REDSTONE_TORCH);
	private static final ItemStack WRONG = new ItemStack(Items.BARRIER);

	private int level = 1, cols, rows, mines;
	private boolean[][] mine, open, flag;
	private boolean started, lost, won;
	private long startTime, endTime;
	private final Random random = new Random();

	public MinesGame(Screen parent) {
		super(parent, "mines", "Сапёр");
		reset();
	}

	private void reset() {
		cols = LEVELS[level][0];
		rows = LEVELS[level][1];
		mines = LEVELS[level][2];
		mine = new boolean[cols][rows];
		open = new boolean[cols][rows];
		flag = new boolean[cols][rows];
		started = lost = won = false;
	}

	private int cell() {
		return Math.min(18, Math.min((contentW() - 10) / cols, (contentH() - 30) / rows));
	}

	private int boardX() {
		return contentX() + (contentW() - cols * cell()) / 2;
	}

	private int boardY() {
		return contentY() + 24;
	}

	private void place(int sx, int sy) {
		int placed = 0;
		while (placed < mines) {
			int x = random.nextInt(cols), y = random.nextInt(rows);
			if (mine[x][y] || (Math.abs(x - sx) <= 1 && Math.abs(y - sy) <= 1)) continue;
			mine[x][y] = true;
			placed++;
		}
		started = true;
		startTime = System.currentTimeMillis();
	}

	private int around(int x, int y) {
		int n = 0;
		for (int dx = -1; dx <= 1; dx++)
			for (int dy = -1; dy <= 1; dy++) {
				int nx = x + dx, ny = y + dy;
				if (nx >= 0 && ny >= 0 && nx < cols && ny < rows && mine[nx][ny]) n++;
			}
		return n;
	}

	private void reveal(int x, int y) {
		if (x < 0 || y < 0 || x >= cols || y >= rows || open[x][y] || flag[x][y]) return;
		open[x][y] = true;
		if (mine[x][y]) {
			lost = true;
			endTime = System.currentTimeMillis();
			return;
		}
		if (around(x, y) == 0) {
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) reveal(x + dx, y + dy);
		}
	}

	private void checkWin() {
		for (int x = 0; x < cols; x++) for (int y = 0; y < rows; y++) if (!mine[x][y] && !open[x][y]) return;
		won = true;
		endTime = System.currentTimeMillis();
		if (level == 1) submit((int) ((endTime - startTime) / 1000), true);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int flags = 0;
		for (int x = 0; x < cols; x++) for (int y = 0; y < rows; y++) if (flag[x][y]) flags++;
		long secs = !started ? 0 : ((lost || won) ? endTime : System.currentTimeMillis()) - startTime;
		ctx.drawText(textRenderer, "TNT: " + (mines - flags) + L.t("   Время: ") + secs / 1000 + L.t(" с"), contentX(), contentY() + 4, Render.mulAlpha(Theme.TEXT, a), false);
		button(ctx, L.t(LEVEL_NAMES[level]), contentX() + contentW() - 160, contentY(), 76, mx, my, a);
		button(ctx, L.t("Заново"), contentX() + contentW() - 78, contentY(), 78, mx, my, a);

		int c = cell(), bx = boardX(), by = boardY();
		Render.round(ctx, bx - 3, by - 3, cols * c + 6, rows * c + 6, Render.mulAlpha(0x50000000, a), 3);
		for (int x = 0; x < cols; x++) {
			for (int y = 0; y < rows; y++) {
				int px = bx + x * c, py = by + y * c;
				boolean over = !lost && !won && Render.inside(mx, my, px, py, c, c);
				if (open[x][y]) {
					ctx.fill(px, py, px + c, py + c, Render.mulAlpha(((x + y) & 1) == 0 ? 0xFF6B5A44 : 0xFF625240, a));
					if (mine[x][y]) icon(ctx, TNT, px + 1, py + 1, c - 2);
					else {
						int n = around(x, y);
						if (n > 0) ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(n), px + c / 2, py + (c - 8) / 2, Render.mulAlpha(NUMBER_COLORS[n], a));
					}
				} else {
					if (a > 0.5f) icon(ctx, GRASS, px + 1, py + 1, c - 2);
					if (over) ctx.fill(px, py, px + c, py + c, 0x40FFFFFF);
					if (flag[x][y]) icon(ctx, lost && !mine[x][y] ? WRONG : FLAG, px + 1, py + 1, c - 2);
					else if (lost && mine[x][y]) icon(ctx, TNT, px + 1, py + 1, c - 2);
				}
			}
		}
		if (lost) overlay(ctx, bx, by + rows * c / 2 - 20, cols * c, 40, L.t("БАБАХ! Вы нашли TNT"), L.t("Нажмите «Заново»"), a);
		if (won) overlay(ctx, bx, by + rows * c / 2 - 20, cols * c, 40, L.t("Поле очищено!"), L.t("Время: ") + secs / 1000 + L.t(" с") + (level == 1 ? L.t("  ·  рекорд (средний): ") + best() + L.t(" с") : ""), a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		if (Render.inside(mx, my, contentX() + contentW() - 160, contentY(), 76, 16)) {
			click();
			level = (level + 1) % LEVELS.length;
			reset();
			return true;
		}
		if (Render.inside(mx, my, contentX() + contentW() - 78, contentY(), 78, 16)) {
			click();
			reset();
			return true;
		}
		if (lost || won) return false;
		int c = cell();
		int x = (int) Math.floor((mx - boardX()) / c), y = (int) Math.floor((my - boardY()) / c);
		if (x < 0 || y < 0 || x >= cols || y >= rows) return false;
		if (click.button() == 1) {
			if (!open[x][y]) flag[x][y] = !flag[x][y];
			return true;
		}
		if (!started) place(x, y);
		reveal(x, y);
		if (!lost) checkWin();
		return true;
	}
}
