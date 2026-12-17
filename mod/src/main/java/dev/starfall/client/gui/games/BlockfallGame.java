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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Smooth 60-FPS Minecraft-styled Blockfall (Tetris) with:
 * 7-bag fair randomizer, Hold pocket (C/Shift), Ghost preview, Lock Delay,
 * smooth glide interpolation, glowing line-clear sweep & block burst particles.
 */
public class BlockfallGame extends GameScreen {
	private static final int COLS = 10, ROWS = 20;
	private static final ItemStack[] BLOCKS = {
		new ItemStack(Items.CYAN_CONCRETE),
		new ItemStack(Items.BLUE_CONCRETE),
		new ItemStack(Items.ORANGE_CONCRETE),
		new ItemStack(Items.YELLOW_CONCRETE),
		new ItemStack(Items.LIME_CONCRETE),
		new ItemStack(Items.PURPLE_CONCRETE),
		new ItemStack(Items.RED_CONCRETE)
	};
	private static final int[] COLORS = {
		0xFF28C6D6, 0xFF3E6CE8, 0xFFF28B2E, 0xFFF2D03B, 0xFF66D649, 0xFFA256F0, 0xFFE84A5F
	};
	private static final int[][][] SHAPES = {
		{{0, 1}, {1, 1}, {2, 1}, {3, 1}},
		{{0, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{2, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{1, 0}, {2, 0}, {1, 1}, {2, 1}},
		{{1, 0}, {2, 0}, {0, 1}, {1, 1}},
		{{1, 0}, {0, 1}, {1, 1}, {2, 1}},
		{{0, 0}, {1, 0}, {1, 1}, {2, 1}}
	};

	private int[][] board = new int[COLS][ROWS];
	private int[][] piece;
	private final Deque<Integer> bag = new ArrayDeque<>();
	private int type, next, hold = -1, px, py, score, lines, level = 1;
	private boolean over, paused, holdUsed;
	private float fall, lockTimer, visX, visY;
	private final List<Integer> clearingRows = new ArrayList<>();
	private float clearTimer;
	private long last = System.nanoTime();
	private final Random random = new Random();

	public BlockfallGame(Screen parent) {
		super(parent, "blockfall", "Блокопад");
		reset();
	}

	private int pullBag() {
		if (bag.isEmpty()) {
			List<Integer> b = new ArrayList<>();
			for (int i = 0; i < 7; i++) b.add(i);
			Collections.shuffle(b, random);
			bag.addAll(b);
		}
		return bag.pollFirst();
	}

	private void reset() {
		board = new int[COLS][ROWS];
		bag.clear();
		clearingRows.clear();
		clearTimer = 0f;
		score = lines = 0;
		level = 1;
		hold = -1;
		holdUsed = false;
		over = paused = false;
		next = pullBag();
		clearEffects();
		spawn();
	}

	private void spawn() {
		type = next;
		next = pullBag();
		spawnType(type);
		holdUsed = false;
	}

	private void spawnType(int t) {
		type = t;
		piece = new int[4][2];
		for (int i = 0; i < 4; i++) piece[i] = SHAPES[type][i].clone();
		px = 3;
		py = 0;
		visX = px;
		visY = py;
		lockTimer = 0f;
		fall = 0f;
		if (!fits(piece, px, py)) {
			over = true;
			shake(4.5f);
			sfxBoom();
			submit(score, false);
		}
	}

	private void doHold() {
		if (holdUsed || over || paused || !clearingRows.isEmpty()) return;
		holdUsed = true;
		sfxPlace(1.25f);
		if (hold == -1) {
			hold = type;
			spawn();
			holdUsed = true;
		} else {
			int prev = hold;
			hold = type;
			spawnType(prev);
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
		if (type == 3) return;
		int[][] r = new int[4][2];
		for (int i = 0; i < 4; i++) {
			r[i][0] = 2 - piece[i][1];
			r[i][1] = piece[i][0];
		}
		for (int kick : new int[]{0, -1, 1, -2, 2}) {
			if (fits(r, px + kick, py)) {
				piece = r;
				px += kick;
				lockTimer = Math.max(0f, lockTimer - 0.12f);
				sfxPlace(1.35f);
				return;
			}
		}
	}

	private int cell() {
		return Math.max(8, Math.min(13, (contentH() - 8) / ROWS));
	}

	private int boardX(int c) {
		return contentX() + contentW() / 2 - COLS * c / 2 - 42;
	}

	private int boardY() {
		return contentY() + 4;
	}

	private void lock(boolean hard) {
		int c = cell();
		int bx = boardX(c), by = boardY();
		for (int[] p : piece) {
			int gx = p[0] + px, gy = p[1] + py;
			if (gy >= 0) {
				board[gx][gy] = type + 1;
				if (hard) spawnParticles(bx + (gx + 0.5f) * c, by + (gy + 0.5f) * c, COLORS[type], 3, 42f, 90f);
			}
		}
		if (hard) shake(2.6f);
		sfxPlace(hard ? 0.85f : 1.05f);

		clearingRows.clear();
		for (int y = ROWS - 1; y >= 0; y--) {
			boolean full = true;
			for (int x = 0; x < COLS; x++) if (board[x][y] == 0) full = false;
			if (full) clearingRows.add(y);
		}
		if (!clearingRows.isEmpty()) {
			clearTimer = 0.22f;
			int n = clearingRows.size();
			for (int y : clearingRows) {
				for (int x = 0; x < COLS; x++) {
					int col = board[x][y] > 0 ? COLORS[board[x][y] - 1] : 0xFFFFFFFF;
					spawnParticles(bx + (x + 0.5f) * c, by + (y + 0.5f) * c, col, 4, 75f, 130f);
				}
			}
			int pts = new int[]{0, 100, 300, 500, 800}[Math.min(4, n)] * level;
			String label = switch (n) {
				case 1 -> "+" + pts;
				case 2 -> "DOUBLE! +" + pts;
				case 3 -> "TRIPLE! +" + pts;
				default -> "TETRIS! +" + pts;
			};
			int midY = clearingRows.get(clearingRows.size() / 2);
			spawnPopup(bx + COLS * c * 0.5f, by + midY * c, label, n >= 4 ? 0xFFFFDF59 : 0xFF7BFF9A);
			if (n >= 2) shake(2.2f + n * 1.1f);
			sfxChime(0.95f + n * 0.16f);
		} else {
			spawn();
		}
	}

	private void finishClear() {
		int n = clearingRows.size();
		Collections.sort(clearingRows);
		for (int y : clearingRows) {
			for (int yy = y; yy > 0; yy--) {
				for (int x = 0; x < COLS; x++) board[x][yy] = board[x][yy - 1];
			}
			for (int x = 0; x < COLS; x++) board[x][0] = 0;
		}
		lines += n;
		score += new int[]{0, 100, 300, 500, 800}[Math.min(4, n)] * level;
		level = 1 + lines / 10;
		clearingRows.clear();
		spawn();
	}

	private void drawBlock(DrawContext ctx, int x, int y, int size, int typeIdx, float a) {
		mcTile(ctx, x, y, size, size, COLORS[typeIdx], a);
		if (a > 0.5f && size >= 9) {
			iconCentered(ctx, BLOCKS[typeIdx], x + size * 0.5f, y + size * 0.5f, size - 2f, 0f);
		}
	}

	private void drawMiniPiece(DrawContext ctx, int t, int sx, int sy, int sw, int sh, float a) {
		if (t < 0 || a <= 0.45f) return;
		int minX = 9, maxX = -9, minY = 9, maxY = -9;
		for (int[] c : SHAPES[t]) {
			minX = Math.min(minX, c[0]); maxX = Math.max(maxX, c[0]);
			minY = Math.min(minY, c[1]); maxY = Math.max(maxY, c[1]);
		}
		int bs = 10;
		int pw = (maxX - minX + 1) * bs;
		int ph = (maxY - minY + 1) * bs;
		int ox = sx + (sw - pw) / 2;
		int oy = sy + (sh - ph) / 2;
		for (int[] c : SHAPES[t]) {
			drawBlock(ctx, ox + (c[0] - minX) * bs, oy + (c[1] - minY) * bs, bs, t, a);
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		tickEffects(dt);

		if (!over && !paused) {
			if (!clearingRows.isEmpty()) {
				clearTimer -= dt;
				if (clearTimer <= 0f) finishClear();
			} else {
				float interval = Math.max(0.075f, 0.68f - (level - 1) * 0.055f);
				if (fits(piece, px, py + 1)) {
					lockTimer = 0f;
					fall += dt;
					while (fall >= interval) {
						fall -= interval;
						if (fits(piece, px, py + 1)) py++;
						else break;
					}
				} else {
					lockTimer += dt;
					if (lockTimer >= 0.36f) lock(false);
				}
			}
		}

		// Smooth visual piece glide
		float smooth = 1f - (float) Math.exp(-26f * dt);
		visX += (px - visX) * smooth;
		visY += (py - visY) * smooth;

		int cell = cell();
		int bw = COLS * cell, bh = ROWS * cell;
		int bx = boardX(cell) + shakeX(), by = boardY() + shakeY();

		// Recessed Minecraft deepslate well
		mcFrame(ctx, bx, by, bw, bh, a);
		ctx.fillGradient(bx, by, bx + bw, by + bh, Render.mulAlpha(0xC012161E, a), Render.mulAlpha(0xD80A0D14, a));
		for (int x = 0; x < COLS; x++) {
			for (int y = 0; y < ROWS; y++) {
				int gx = bx + x * cell, gy = by + y * cell;
				if (((x + y) & 1) == 0) ctx.fill(gx, gy, gx + cell, gy + cell, Render.mulAlpha(0x12FFFFFF, a));
				if (board[x][y] != 0) {
					drawBlock(ctx, gx, gy, cell, board[x][y] - 1, a);
				}
			}
		}

		// Line clear luminous sweep flash
		if (!clearingRows.isEmpty()) {
			float f = Math.max(0f, clearTimer / 0.22f);
			for (int y : clearingRows) {
				int gy = by + y * cell;
				ctx.fill(bx, gy, bx + bw, gy + cell, Render.mulAlpha(0xCCFFF2A6, a * f));
				Render.glow(ctx, bx, gy, bw, cell, 0xFFFFDF59, f * 0.8f * a);
			}
		}

		// Ghost drop preview + smooth gliding active piece
		if (!over && clearingRows.isEmpty() && a > 0.45f) {
			int gy = py;
			while (fits(piece, px, gy + 1)) gy++;
			int ghostCol = Render.withAlpha(COLORS[type], 95);
			for (int[] c : piece) {
				if (c[1] + gy >= 0) {
					int gx = bx + (c[0] + px) * cell;
					int gyy = by + (c[1] + gy) * cell;
					ctx.fill(gx + 1, gyy + 1, gx + cell - 1, gyy + cell - 1, Render.mulAlpha(Render.withAlpha(COLORS[type], 32), a));
					Render.outline(ctx, gx, gyy, cell, cell, Render.mulAlpha(ghostCol, a));
				}
			}
			for (int[] c : piece) {
				float fy = c[1] + visY;
				if (fy >= -0.4f) {
					drawBlock(ctx, Math.round(bx + (c[0] + visX) * cell), Math.round(by + fy * cell), cell, type, a);
				}
			}
		}

		// Right side panel (Next, Hold, Stats, Controls)
		int sx = bx + bw + 14;
		int panelW = Math.max(108, contentX() + contentW() - sx - 2);
		int halfW = (panelW - 6) / 2;

		ctx.drawText(textRenderer, L.t("Следующий"), sx, by, Render.mulAlpha(Theme.MUTED, a), false);
		mcSlot(ctx, sx, by + 10, halfW, 34, a);
		drawMiniPiece(ctx, next, sx, by + 10, halfW, 34, a);

		int hx = sx + halfW + 6;
		ctx.drawText(textRenderer, L.t("Запас (C)"), hx, by, Render.mulAlpha(Theme.MUTED, a), false);
		mcSlot(ctx, hx, by + 10, halfW, 34, a);
		drawMiniPiece(ctx, hold, hx, by + 10, halfW, 34, holdUsed ? a * 0.45f : a);

		statCard(ctx, L.t("Очки"), String.valueOf(score), sx, by + 50, panelW, 0xFF7BFF9A, a);
		statCard(ctx, L.t("Ряды / Уровень"), lines + "  ·  Lv." + level, sx, by + 79, panelW, Theme.TEXT, a);
		statCard(ctx, L.t("Рекорд"), String.valueOf(Math.max(best(), score)), sx, by + 108, panelW, Theme.accent, a);

		ctx.drawText(textRenderer, L.t("← → двигать · ↑ поворот"), sx, by + 142, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Пробел — сброс · C — запас"), sx, by + 153, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("P — пауза"), sx, by + 164, Render.mulAlpha(Theme.MUTED, a), false);

		button(ctx, L.t("Заново"), sx, by + 180, Math.min(96, panelW), mx, my, a);

		renderEffects(ctx, a);

		if (over) overlay(ctx, bx + 4, by + bh / 2 - 24, bw - 8, 48, L.t("Игра окончена"), L.t("Очки: ") + score, a);
		else if (paused) overlay(ctx, bx + 4, by + bh / 2 - 22, bw - 8, 44, L.t("Пауза"), L.t("P — продолжить"), a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int cell = cell();
		int sx = boardX(cell) + COLS * cell + 14;
		int by = boardY();
		int panelW = Math.max(108, contentX() + contentW() - sx - 2);
		if (Render.inside(click.x(), click.y(), sx, by + 180, Math.min(96, panelW), 16)) {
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
		if (over && (k == GLFW.GLFW_KEY_SPACE || k == GLFW.GLFW_KEY_ENTER)) {
			reset();
			return true;
		}
		if (over || paused || !clearingRows.isEmpty()) return super.keyPressed(input);
		switch (k) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> {
				if (fits(piece, px - 1, py)) {
					px--;
					lockTimer = Math.max(0f, lockTimer - 0.08f);
				}
			}
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> {
				if (fits(piece, px + 1, py)) {
					px++;
					lockTimer = Math.max(0f, lockTimer - 0.08f);
				}
			}
			case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> rotate();
			case GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> doHold();
			case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> {
				if (fits(piece, px, py + 1)) {
					py++;
					score += 1;
				} else lock(false);
			}
			case GLFW.GLFW_KEY_SPACE -> {
				while (fits(piece, px, py + 1)) {
					py++;
					score += 2;
				}
				visY = py;
				lock(true);
			}
			default -> {
				return super.keyPressed(input);
			}
		}
		return true;
	}
}
