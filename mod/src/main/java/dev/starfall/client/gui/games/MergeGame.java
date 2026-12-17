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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Smooth 60-FPS Minecraft Ore 2048:
 * True sliding tile interpolation between cells, elastic merge pop, glowing high-tier ores,
 * sparkle bursts & floating score popups.
 */
public class MergeGame extends GameScreen {
	private static final ItemStack[] TIERS = {
		new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COAL), new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.IRON_INGOT),
		new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.REDSTONE), new ItemStack(Items.LAPIS_LAZULI), new ItemStack(Items.EMERALD),
		new ItemStack(Items.DIAMOND), new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.BEACON),
		new ItemStack(Items.DRAGON_EGG)
	};
	private static final int[] TIER_COLORS = {
		0xFF6B7078, 0xFF3E424A, 0xFFC7734B, 0xFFAEB5C0,
		0xFFE8BE43, 0xFFD9444B, 0xFF3F6BE0, 0xFF39C96E,
		0xFF3FD8E8, 0xFF5D4C59, 0xFFE6DCFF, 0xFF7CF2FF,
		0xFFA855F7
	};
	private static final int N = 4;
	private static final float SLIDE_DUR = 0.13f;

	private record Slide(int fromX, int fromY, int toX, int toY, int tier) {}

	private int[][] grid = new int[N][N];
	private float[][] pop = new float[N][N];
	private final List<Slide> slides = new ArrayList<>();
	private float slideT = 1f;
	private int score, maxTier = 1;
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
		slides.clear();
		slideT = 1f;
		score = 0;
		maxTier = 1;
		over = false;
		clearEffects();
		spawn();
		spawn();
	}

	private void spawn() {
		int free = 0;
		for (int[] r : grid) for (int v : r) if (v == 0) free++;
		if (free == 0) return;
		int k = random.nextInt(free);
		for (int x = 0; x < N; x++) {
			for (int y = 0; y < N; y++) {
				if (grid[x][y] == 0 && k-- == 0) {
					grid[x][y] = random.nextInt(10) == 0 ? 2 : 1;
					pop[x][y] = -0.6f; // negative = smooth scale-in from 0.4 -> 1.0
				}
			}
		}
	}

	private int boardCell() {
		return Math.min(54, (Math.min(contentH() - 12, 224)) / N);
	}

	private int boardX() {
		return contentX() + 8;
	}

	private int boardY() {
		return contentY() + (contentH() - boardCell() * N) / 2;
	}

	private boolean move(int dx, int dy) {
		boolean moved = false;
		boolean[][] merged = new boolean[N][N];
		slides.clear();
		int c = boardCell(), bx = boardX(), by = boardY();
		int highestMerge = 0;

		int start = dx > 0 || dy > 0 ? N - 1 : 0;
		int step = dx > 0 || dy > 0 ? -1 : 1;
		for (int i = 0; i < N; i++) {
			for (int j = start; j >= 0 && j < N; j += step) {
				int x = dx != 0 ? j : i;
				int y = dy != 0 ? j : i;
				int origTier = grid[x][y];
				if (origTier == 0) continue;
				int cx = x, cy = y;
				boolean didMerge = false;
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
						int newTier = grid[nx][ny];
						maxTier = Math.max(maxTier, newTier);
						highestMerge = Math.max(highestMerge, newTier);
						int pts = 1 << newTier;
						score += pts;
						float px = bx + (nx + 0.5f) * c;
						float py = by + (ny + 0.5f) * c;
						int col = TIER_COLORS[Math.min(TIER_COLORS.length - 1, newTier - 1)];
						spawnParticles(px, py, col, 8 + Math.min(12, newTier * 2), 62f, 80f);
						spawnPopup(px, py - 6, "+" + pts, newTier >= 8 ? 0xFF7CF2FF : 0xFFFFEB85);
						cx = nx;
						cy = ny;
						moved = true;
						didMerge = true;
						break;
					} else break;
				}
				if (cx != x || cy != y) {
					slides.add(new Slide(x, y, cx, cy, didMerge ? origTier : grid[cx][cy]));
				}
			}
		}
		if (moved) {
			slideT = 0f;
			if (highestMerge > 0) {
				sfxChime(0.85f + Math.min(0.8f, highestMerge * 0.08f));
				if (highestMerge >= 7) shake(1.8f + (highestMerge - 6) * 0.4f);
			} else {
				sfxPlace(1.35f);
			}
		}
		return moved;
	}

	private boolean canMove() {
		for (int x = 0; x < N; x++) {
			for (int y = 0; y < N; y++) {
				if (grid[x][y] == 0) return true;
				if (x + 1 < N && grid[x + 1][y] == grid[x][y]) return true;
				if (y + 1 < N && grid[x][y + 1] == grid[x][y]) return true;
			}
		}
		return false;
	}

	private void play(int dx, int dy) {
		if (over) return;
		if (move(dx, dy)) {
			spawn();
			if (!canMove()) {
				over = true;
				shake(3.5f);
				submit(score, false);
			}
		}
	}

	private void drawOreTile(DrawContext ctx, float px, float py, int cell, int tier, float scale, float a) {
		int idx = Math.max(0, Math.min(TIERS.length - 1, tier - 1));
		int col = TIER_COLORS[idx];
		float inner = (cell - 4) * scale;
		int ix = Math.round(px + (cell - inner) * 0.5f);
		int iy = Math.round(py + (cell - inner) * 0.5f);
		int is = Math.max(8, Math.round(inner));

		if (Theme.glow && tier >= 8) {
			Render.glow(ctx, ix, iy, is, is, col, 0.55f * a);
		}
		mcTile(ctx, ix, iy, is, is, Render.withAlpha(col, 210), a);
		ctx.fillGradient(ix + 1, iy + 1, ix + is - 1, iy + is - 1,
			Render.mulAlpha(0x30FFFFFF, a), Render.mulAlpha(0x38000000, a));

		if (a > 0.45f) {
			iconCentered(ctx, TIERS[idx], px + cell * 0.5f, py + cell * 0.42f, is * 0.54f, 0f);
		}
		String num = String.valueOf(1 << tier);
		ctx.drawCenteredTextWithShadow(textRenderer, num, Math.round(px + cell * 0.5f), iy + is - 11, Render.mulAlpha(0xFFFFFFFF, a));
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		tickEffects(dt);

		if (slideT < 1f) {
			slideT = Math.min(1f, slideT + dt / SLIDE_DUR);
			if (slideT >= 1f) slides.clear();
		}

		int c = boardCell();
		int bw = c * N;
		int bx = boardX() + shakeX(), by = boardY() + shakeY();

		mcFrame(ctx, bx - 2, by - 2, bw + 4, bw + 4, a);
		for (int x = 0; x < N; x++) {
			for (int y = 0; y < N; y++) {
				mcSlot(ctx, bx + x * c + 2, by + y * c + 2, c - 4, c - 4, a);
			}
		}

		// While sliding, draw moving tiles smoothly interpolated; otherwise draw stationary grid with elastic pop
		if (slideT < 1f && !slides.isEmpty()) {
			float ease = Render.easeOut(slideT);
			boolean[][] movingDst = new boolean[N][N];
			for (Slide s : slides) movingDst[s.toX()][s.toY()] = true;
			for (int x = 0; x < N; x++) {
				for (int y = 0; y < N; y++) {
					int v = grid[x][y];
					if (v != 0 && !movingDst[x][y] && pop[x][y] >= 0f) {
						drawOreTile(ctx, bx + x * c, by + y * c, c, v, 1f, a);
					}
				}
			}
			for (Slide s : slides) {
				float fx = bx + (s.fromX() + (s.toX() - s.fromX()) * ease) * c;
				float fy = by + (s.fromY() + (s.toY() - s.fromY()) * ease) * c;
				drawOreTile(ctx, fx, fy, c, s.tier(), 1f, a);
			}
		} else {
			for (int x = 0; x < N; x++) {
				for (int y = 0; y < N; y++) {
					int v = grid[x][y];
					if (v == 0) continue;
					float p = pop[x][y];
					float scale = 1f;
					if (p > 0f) {
						pop[x][y] = Math.max(0f, p - dt * 5.2f);
						scale = 1f + (float) Math.sin(p * Math.PI) * 0.16f;
					} else if (p < 0f) {
						pop[x][y] = Math.min(0f, p + dt * 5.2f);
						scale = 1f + pop[x][y];
					}
					drawOreTile(ctx, bx + x * c, by + y * c, c, v, Math.max(0.35f, scale), a);
				}
			}
		}

		// Right info panel
		int sx = bx + bw + 16;
		int panelW = Math.max(120, contentX() + contentW() - sx - 2);
		statCard(ctx, L.t("Очки"), String.valueOf(score), sx, by, panelW, 0xFFFFEB85, a);
		statCard(ctx, L.t("Рекорд"), String.valueOf(Math.max(best(), score)), sx, by + 30, panelW, Theme.accent, a);

		ctx.drawText(textRenderer, L.t("Стрелки / WASD — сдвиг"), sx, by + 64, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Соединяй одинаковые руды"), sx, by + 76, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Цель — Звезда Незера!"), sx, by + 88, Render.mulAlpha(Theme.accent, a), false);

		// Ore progression bar in Minecraft slots
		ctx.drawText(textRenderer, L.t("Цепочка руд:"), sx, by + 106, Render.mulAlpha(Theme.MUTED, a), false);
		int colsProg = 6;
		int slotS = 20;
		for (int i = 0; i < 12; i++) {
			int colI = i % colsProg;
			int rowI = i / colsProg;
			int ix = sx + colI * (slotS + 3);
			int iy = by + 118 + rowI * (slotS + 3);
			mcSlot(ctx, ix, iy, slotS, slotS, a);
			boolean unlocked = (i + 1) <= maxTier;
			if (unlocked) {
				ctx.fill(ix + 1, iy + 1, ix + slotS - 1, iy + slotS - 1, Render.mulAlpha(Render.withAlpha(TIER_COLORS[i], 64), a));
			}
			if (a > 0.45f) {
				iconCentered(ctx, TIERS[i], ix + slotS * 0.5f, iy + slotS * 0.5f, unlocked ? 14f : 11f, 0f);
				if (!unlocked) ctx.fill(ix + 1, iy + 1, ix + slotS - 1, iy + slotS - 1, Render.mulAlpha(0x880D1118, a));
			}
		}

		button(ctx, L.t("Заново"), sx, by + 170, Math.min(96, panelW), mx, my, a);

		renderEffects(ctx, a);

		if (over) overlay(ctx, bx + 8, by + bw / 2 - 22, bw - 16, 44, L.t("Ходов нет"), L.t("Очки: ") + score, a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int c = boardCell();
		int sx = boardX() + c * N + 16;
		int by = boardY();
		int panelW = Math.max(120, contentX() + contentW() - sx - 2);
		if (Render.inside(click.x(), click.y(), sx, by + 170, Math.min(96, panelW), 16)) {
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
