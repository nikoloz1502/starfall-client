package dev.starfall.client.gui.games;

import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

/** Falling-block puzzle built from coloured concrete: complete rows to clear them. */
public class BlockfallGame extends GameScreen {
	private static final int COLS = 10, ROWS = 20;
	private static final ItemStack[] BLOCKS = {
		new ItemStack(Items.CYAN_CONCRETE), new ItemStack(Items.BLUE_CONCRETE), new ItemStack(Items.ORANGE_CONCRETE),
		new ItemStack(Items.YELLOW_CONCRETE), new ItemStack(Items.LIME_CONCRETE), new ItemStack(Items.PURPLE_CONCRETE), new ItemStack(Items.RED_CONCRETE)
	};
	// each shape: 4 cells (x, y) in a 4x4 box
	private static final int[][][] SHAPES = {
		{{0, 1}, {1, 1}, {2, 1}, {3, 1}},
		{{0, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{2, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{1, 0}, {2, 0}, {1, 1}, {2, 1}},
		{{1, 0}, {2, 0}, {0, 1}, {1, 1}},
		{{1, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{0, 0}, {1, 0}, {1, 1}, {2, 1}}
	};

	private int[][] board = new int[COLS][ROWS]; // 0 empty, else type+1
	private int[][] piece;
	private int type, next, px, py, score, lines, level = 1;
	private boolean over, paused;
	private float fall;
	private long last = System.nanoTime();
	private final Random random = new Random();

	public BlockfallGame(Screen parent) {
		super(parent, "blockfall", "Блокопад");
		next = random.nextInt(7);
		reset();
	}

	private void reset() {
		board = new int[COLS][ROWS];
		score = lines = 0;
		level = 1;
		over = false;
		spawn();
	}

	private void spawn() {
		type = next;
		next = random.nextInt(7);
		piece = new int[4][2];
		for (int i = 0; i < 4; i++) piece[i] = SHAPES[type][i].clone();
		px = 3;
		py = 0;
		if (!fits(piece, px, py)) {
			over = true;
			submit(score, false);
		}
	}

	private boolean fits(int[][] p, int ox, int oy) {
		for (int[] c : p) {
			int x = c[0] + ox, y = c[1] + oy;
			if (x < 0 || x >= COLS || y >= ROWS) return false;
			if (y >= 0 && board[x][y] != 0) return false;
		}
		return true;
	}

	private void rotate() {
		if (type == 3) return; // square
		int[][] r = new int[4][2];
		for (int i = 0; i < 4; i++) {
			r[i][0] = 2 - piece[i][1];
			r[i][1] = piece[i][0];
		}
		for (int kick : new int[]{0, -1, 1, -2, 2}) {
			if (fits(r, px + kick, py)) {
				piece = r;
				px += kick;
				return;
			}
		}
	}

	private void lock() {
		for (int[] c : piece) if (c[1] + py >= 0) board[c[0] + px][c[1] + py] = type + 1;
		int cleared = 0;
		for (int y = ROWS - 1; y >= 0; y--) {
			boolean full = true;
			for (int x = 0; x < COLS; x++) if (board[x][y] == 0) full = false;
			if (full) {
				cleared++;
				for (int yy = y; yy > 0; yy--) for (int x = 0; x < COLS; x++) board[x][yy] = board[x][yy - 1];
				for (int x = 0; x < COLS; x++) board[x][0] = 0;
				y++;
			}
		}
		lines += cleared;
		score += new int[]{0, 100, 300, 500, 800}[cleared] * level;
		level = 1 + lines / 10;
		spawn();
	}

	private void drop() {
		if (fits(piece, px, py + 1)) py++;
		else lock();
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		if (!over && !paused) {
			fall += dt;
			float interval = Math.max(0.08f, 0.7f - (level - 1) * 0.06f);
			while (fall >= interval) {
				fall -= interval;
				drop();
				if (over) break;
			}
		}
		int cell = Math.max(6, Math.min(12, (contentH() - 4) / ROWS));
		int bx = contentX() + contentW() / 2 - COLS * cell / 2 - 50, by = contentY() + 2;
		Render.round(ctx, bx - 3, by - 3, COLS * cell + 6, ROWS * cell + 6, Render.mulAlpha(0x70000000, a), 3);
		for (int x = 0; x < COLS; x++)
			for (int y = 0; y < ROWS; y++) {
				if (board[x][y] != 0 && a > 0.5f) icon(ctx, BLOCKS[board[x][y] - 1], bx + x * cell, by + y * cell, cell);
				else ctx.fill(bx + x * cell, by + y * cell, bx + x * cell + 1, by + y * cell + 1, Render.mulAlpha(0x30FFFFFF, a));
			}
		if (!over && a > 0.5f) {
			int gy = py;
			while (fits(piece, px, gy + 1)) gy++;
			for (int[] c : piece) {
				int x = bx + (c[0] + px) * cell, y = by + (c[1] + gy) * cell;
				if (c[1] + gy >= 0) Render.outline(ctx, x, y, cell, cell, 0x60FFFFFF);
			}
			for (int[] c : piece) if (c[1] + py >= 0) icon(ctx, BLOCKS[type], bx + (c[0] + px) * cell, by + (c[1] + py) * cell, cell);
		}
		int sx = bx + COLS * cell + 16;
		ctx.drawText(textRenderer, L.t("Следующий"), sx, by, Render.mulAlpha(Theme.MUTED, a), false);
		Render.round(ctx, sx, by + 11, 52, 30, Render.mulAlpha(Theme.CARD, a), 3);
		if (a > 0.5f) for (int[] c : SHAPES[next]) icon(ctx, BLOCKS[next], sx + 4 + c[0] * 11, by + 15 + c[1] * 11, 11);
		stat(ctx, L.t("Очки"), String.valueOf(score), sx, by + 50, a);
		stat(ctx, L.t("Ряды"), String.valueOf(lines), sx, by + 74, a);
		stat(ctx, L.t("Уровень"), String.valueOf(level), sx, by + 98, a);
		stat(ctx, L.t("Рекорд"), String.valueOf(Math.max(best(), score)), sx, by + 122, a);
		ctx.drawText(textRenderer, L.t("← → двигать, ↑ поворот"), sx, by + 152, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("↓ быстрее, пробел — вниз"), sx, by + 162, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("P — пауза"), sx, by + 172, Render.mulAlpha(Theme.SUBTEXT, a), false);
		button(ctx, L.t("Заново"), sx, by + 186, 80, mx, my, a);
		if (over) overlay(ctx, bx, by + ROWS * cell / 2 - 20, COLS * cell, 40, L.t("Игра окончена"), L.t("Очки: ") + score, a);
		else if (paused) overlay(ctx, bx, by + ROWS * cell / 2 - 20, COLS * cell, 40, L.t("Пауза"), L.t("P — продолжить"), a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int cell = Math.max(6, Math.min(12, (contentH() - 4) / ROWS));
		int bx = contentX() + contentW() / 2 - COLS * cell / 2 - 50, by = contentY() + 2;
		if (Render.inside(click.x(), click.y(), bx + COLS * cell + 16, by + 186, 80, 16)) {
			click();
			reset();
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (k == GLFW.GLFW_KEY_P) {
			paused = !paused;
			return true;
		}
		if (over || paused) return super.keyPressed(input);
		switch (k) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> {
				if (fits(piece, px - 1, py)) px--;
			}
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> {
				if (fits(piece, px + 1, py)) px++;
			}
			case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> rotate();
			case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> {
				drop();
				score += 1;
			}
			case GLFW.GLFW_KEY_SPACE -> {
				while (fits(piece, px, py + 1)) {
					py++;
					score += 2;
				}
				lock();
			}
			default -> {
				return super.keyPressed(input);
			}
		}
		return true;
	}
}
