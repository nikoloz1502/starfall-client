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

/** Slide and merge equal ores on a 4×4 grid: cobblestone → coal → … → nether star → beacon. */
public class MergeGame extends GameScreen {
	private static final ItemStack[] TIERS = {
		new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COAL), new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.IRON_INGOT),
		new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.REDSTONE), new ItemStack(Items.LAPIS_LAZULI), new ItemStack(Items.EMERALD),
		new ItemStack(Items.DIAMOND), new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.BEACON),
		new ItemStack(Items.DRAGON_EGG)
	};
	private static final int N = 4;

	private int[][] grid = new int[N][N]; // 0 empty, otherwise tier+1
	private float[][] pop = new float[N][N];
	private int score;
	private boolean over;
	private final Random random = new Random();
	private long last = System.nanoTime();

	public MergeGame(Screen parent) {
		super(parent, "merge", "Слияние руд");
		reset();
	}

	private void reset() {
		grid = new int[N][N];
		pop = new float[N][N];
		score = 0;
		over = false;
		spawn();
		spawn();
	}

	private void spawn() {
		int free = 0;
		for (int[] r : grid) for (int v : r) if (v == 0) free++;
		if (free == 0) return;
		int k = random.nextInt(free);
		for (int x = 0; x < N; x++)
			for (int y = 0; y < N; y++)
				if (grid[x][y] == 0 && k-- == 0) {
					grid[x][y] = random.nextInt(10) == 0 ? 2 : 1;
					pop[x][y] = 0.4f;
				}
	}

	/** Slides toward (dx, dy); returns true if anything moved. */
	private boolean move(int dx, int dy) {
		boolean moved = false;
		boolean[][] merged = new boolean[N][N];
		int start = dx > 0 || dy > 0 ? N - 1 : 0, step = dx > 0 || dy > 0 ? -1 : 1;
		for (int i = 0; i < N; i++) {
			for (int j = start; j >= 0 && j < N; j += step) {
				int x = dx != 0 ? j : i, y = dy != 0 ? j : i;
				if (grid[x][y] == 0) continue;
				int cx = x, cy = y;
				while (true) {
					int nx = cx + dx, ny = cy + dy;
					if (nx < 0 || ny < 0 || nx >= N || ny >= N) break;
					if (grid[nx][ny] == 0) {
						grid[nx][ny] = grid[cx][cy];
						grid[cx][cy] = 0;
						cx = nx;
						cy = ny;
						moved = true;
					} else if (grid[nx][ny] == grid[cx][cy] && !merged[nx][ny] && grid[cx][cy] < TIERS.length) {
						grid[nx][ny]++;
						grid[cx][cy] = 0;
						merged[nx][ny] = true;
						pop[nx][ny] = 1f;
						score += 1 << grid[nx][ny];
						moved = true;
						break;
					} else break;
				}
			}
		}
		return moved;
	}

	private boolean canMove() {
		for (int x = 0; x < N; x++)
			for (int y = 0; y < N; y++) {
				if (grid[x][y] == 0) return true;
				if (x + 1 < N && grid[x + 1][y] == grid[x][y]) return true;
				if (y + 1 < N && grid[x][y + 1] == grid[x][y]) return true;
			}
		return false;
	}

	private void play(int dx, int dy) {
		if (over) return;
		if (move(dx, dy)) {
			spawn();
			if (!canMove()) {
				over = true;
				submit(score, false);
			}
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		int size = Math.min(contentH() - 6, 200), cell = (size - 10) / N;
		int bx = contentX() + 6, by = contentY() + 2;
		Render.round(ctx, bx - 4, by - 4, cell * N + 10, cell * N + 10, Render.mulAlpha(0x50000000, a), 4);
		for (int x = 0; x < N; x++)
			for (int y = 0; y < N; y++) {
				int px = bx + x * cell + 1, py = by + y * cell + 1;
				Render.round(ctx, px, py, cell - 2, cell - 2, Render.mulAlpha(Theme.CARD, a), 3);
				int v = grid[x][y];
				if (v == 0) continue;
				pop[x][y] = Math.max(0, pop[x][y] - dt * 4);
				float s = 2f + pop[x][y] * 0.5f;
				int tint = Render.hsv((v * 0.083f) % 1f, 0.45f, 0.5f);
				Render.round(ctx, px, py, cell - 2, cell - 2, Render.mulAlpha(Render.withAlpha(tint, 150), a), 3);
				var m = ctx.getMatrices();
				m.pushMatrix();
				m.translate(px + (cell - 2) / 2f - 8 * s, py + (cell - 2) / 2f - 8 * s - 3);
				m.scale(s, s);
				if (a > 0.5f) ctx.drawItem(TIERS[v - 1], 0, 0);
				m.popMatrix();
				ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(1 << v), px + (cell - 2) / 2, py + cell - 13, Render.mulAlpha(0xFFFFFFFF, a));
			}
		int sx = bx + cell * N + 20;
		stat(ctx, L.t("Очки"), String.valueOf(score), sx, by + 4, a);
		stat(ctx, L.t("Рекорд"), String.valueOf(Math.max(best(), score)), sx, by + 30, a);
		ctx.drawText(textRenderer, L.t("Стрелки / WASD — сдвиг"), sx, by + 60, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Две одинаковые руды"), sx, by + 76, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("сливаются в следующую."), sx, by + 86, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Цель — звезда Незера!"), sx, by + 96, Render.mulAlpha(Theme.accent, a), false);
		for (int i = 0; i < 11; i++) icon(ctx, TIERS[i], sx + i * 14, by + 112, 12);
		button(ctx, L.t("Заново"), sx, by + 134, 80, mx, my, a);
		if (over) overlay(ctx, bx, by + cell * N / 2 - 20, cell * N, 40, L.t("Ходов нет"), L.t("Очки: ") + score, a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int size = Math.min(contentH() - 6, 200), cell = (size - 10) / N;
		int sx = contentX() + 6 + cell * N + 20, by = contentY() + 2;
		if (Render.inside(click.x(), click.y(), sx, by + 134, 80, 16)) {
			click();
			reset();
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		switch (input.key()) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> play(-1, 0);
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> play(1, 0);
			case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> play(0, -1);
			case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> play(0, 1);
			default -> {
				return super.keyPressed(input);
			}
		}
		return true;
	}
}
