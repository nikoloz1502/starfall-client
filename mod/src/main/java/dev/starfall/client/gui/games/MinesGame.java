package dev.starfall.client.gui.games;

import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * Smooth 60-FPS Minecraft Minesweeper:
 * Cascading wave-reveal animation, smooth hover highlights, chord-click on numbers,
 * pulsing redstone-torch flags, TNT blast shockwave & emerald victory fireworks.
 */
public class MinesGame extends GameScreen {
	private static final int[][] LEVELS = {{9, 9, 10}, {14, 10, 22}, {18, 11, 38}};
	private static final String[] LEVEL_NAMES = {"Лёгкий", "Средний", "Сложный"};
	private static final int[] NUMBER_COLORS = {0, 0xFF639BFF, 0xFF5CE882, 0xFFFF6374, 0xFFA682FF, 0xFFFFA052, 0xFF4FE3D6, 0xFFFFFFFF, 0xFFB8C0CC};
	private static final ItemStack GRASS = new ItemStack(Items.GRASS_BLOCK);
	private static final ItemStack TNT = new ItemStack(Items.TNT);
	private static final ItemStack FLAG = new ItemStack(Items.REDSTONE_TORCH);
	private static final ItemStack WRONG = new ItemStack(Items.BARRIER);

	private int level = 1, cols, rows, mines;
	private boolean[][] mine, open, flag;
	private float[][] hoverAnim, revealProg, revealDelay;
	private boolean started, lost, won;
	private long startTime, endTime, last = System.nanoTime();
	private float blastFlash;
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
		hoverAnim = new float[cols][rows];
		revealProg = new float[cols][rows];
		revealDelay = new float[cols][rows];
		started = lost = won = false;
		blastFlash = 0f;
		clearEffects();
	}

	private int cell() {
		return Math.min(20, Math.min((contentW() - 12) / cols, (contentH() - 34) / rows));
	}

	private int boardX() {
		return contentX() + (contentW() - cols * cell()) / 2;
	}

	private int boardY() {
		return contentY() + 26;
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

	private int flagsAround(int x, int y) {
		int n = 0;
		for (int dx = -1; dx <= 1; dx++)
			for (int dy = -1; dy <= 1; dy++) {
				int nx = x + dx, ny = y + dy;
				if (nx >= 0 && ny >= 0 && nx < cols && ny < rows && flag[nx][ny]) n++;
			}
		return n;
	}

	/** Breadth-first flood-reveal with smooth concentric ripple timing. */
	private void reveal(int sx, int sy) {
		if (sx < 0 || sy < 0 || sx >= cols || sy >= rows || open[sx][sy] || flag[sx][sy]) return;
		int c = cell(), bx = boardX(), by = boardY();
		if (mine[sx][sy]) {
			open[sx][sy] = true;
			revealProg[sx][sy] = 1f;
			lost = true;
			blastFlash = 1f;
			endTime = System.currentTimeMillis();
			float cx = bx + (sx + 0.5f) * c, cy = by + (sy + 0.5f) * c;
			shake(7.5f);
			spawnParticles(cx, cy, 0xFFFF5A36, 26, 120f, 150f);
			spawnParticles(cx, cy, 0xFFFFD84D, 16, 95f, 100f);
			spawnParticles(cx, cy, 0xFF42464D, 14, 65f, 40f);
			spawnPopup(cx, cy - 6, "BOOM!", 0xFFFF6E6E);
			sfxBoom();
			return;
		}

		Deque<int[]> q = new ArrayDeque<>();
		q.add(new int[]{sx, sy, 0});
		open[sx][sy] = true;
		revealDelay[sx][sy] = 0f;
		revealProg[sx][sy] = 0.01f;
		int revealed = 0;

		while (!q.isEmpty()) {
			int[] cur = q.pollFirst();
			int x = cur[0], y = cur[1], dist = cur[2];
			revealed++;
			if (revealed <= 14) {
				spawnParticles(bx + (x + 0.5f) * c, by + (y + 0.5f) * c, 0xFF66B84B, 2, 36f, 90f);
			}
			if (around(x, y) == 0) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = -1; dy <= 1; dy++) {
						int nx = x + dx, ny = y + dy;
						if (nx >= 0 && ny >= 0 && nx < cols && ny < rows && !open[nx][ny] && !flag[nx][ny] && !mine[nx][ny]) {
							open[nx][ny] = true;
							revealDelay[nx][ny] = Math.min(0.28f, (dist + 1) * 0.024f);
							revealProg[nx][ny] = 0.01f;
							q.addLast(new int[]{nx, ny, dist + 1});
						}
					}
				}
			}
		}
		sfxPlace(revealed > 4 ? 1.25f : 1.05f);
	}

	private void checkWin() {
		for (int x = 0; x < cols; x++)
			for (int y = 0; y < rows; y++)
				if (!mine[x][y] && !open[x][y]) return;
		won = true;
		endTime = System.currentTimeMillis();
		int c = cell(), bx = boardX(), by = boardY();
		for (int i = 0; i < 4; i++) {
			float fx = bx + (0.2f + i * 0.2f) * cols * c;
			float fy = by + (0.35f + (i % 2) * 0.3f) * rows * c;
			spawnParticles(fx, fy, i % 2 == 0 ? 0xFF5CFF9A : 0xFFFFDF59, 18, 95f, 120f);
		}
		sfxWin();
		if (level == 1) submit((int) ((endTime - startTime) / 1000), true);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		tickEffects(dt);
		blastFlash = Math.max(0f, blastFlash - dt * 2.8f);

		int flags = 0;
		for (int x = 0; x < cols; x++) for (int y = 0; y < rows; y++) if (flag[x][y]) flags++;
		long secs = !started ? 0 : ((lost || won) ? endTime : System.currentTimeMillis()) - startTime;

		int tx = contentX(), ty = contentY();
		mcSlot(ctx, tx, ty, 78, 17, a);
		ctx.drawText(textRenderer, "TNT: " + (mines - flags), tx + 6, ty + 5, Render.mulAlpha(0xFFFF7A7A, a), false);
		mcSlot(ctx, tx + 84, ty, 78, 17, a);
		ctx.drawText(textRenderer, L.t("Время: ") + secs / 1000 + L.t("с"), tx + 90, ty + 5, Render.mulAlpha(Theme.TEXT, a), false);

		button(ctx, L.t(LEVEL_NAMES[level]), contentX() + contentW() - 162, ty, 78, mx, my, a);
		button(ctx, L.t("Заново"), contentX() + contentW() - 78, ty, 78, mx, my, a);

		int c = cell();
		int bw = cols * c, bh = rows * c;
		int bx = boardX() + shakeX(), by = boardY() + shakeY();

		mcFrame(ctx, bx, by, bw, bh, a);
		float smooth = 1f - (float) Math.exp(-18f * dt);

		for (int x = 0; x < cols; x++) {
			for (int y = 0; y < rows; y++) {
				int px = bx + x * c, py = by + y * c;
				boolean over = !lost && !won && Render.inside(mx, my, px, py, c, c);
				hoverAnim[x][y] += ((over ? 1f : 0f) - hoverAnim[x][y]) * smooth;

				if (open[x][y]) {
					if (revealDelay[x][y] > 0f) {
						revealDelay[x][y] = Math.max(0f, revealDelay[x][y] - dt);
					} else if (revealProg[x][y] < 1f) {
						revealProg[x][y] = Math.min(1f, revealProg[x][y] + dt * 7f);
					}
				}

				float rev = open[x][y] ? Render.easeOut(revealProg[x][y]) : 0f;
				if (rev > 0.5f) {
					// Revealed stone/dirt floor
					int floor = ((x + y) & 1) == 0 ? 0xFF474E5A : 0xFF3F4652;
					ctx.fill(px, py, px + c, py + c, Render.mulAlpha(floor, a));
					ctx.fill(px, py, px + c, py + 1, Render.mulAlpha(0x28000000, a));
					ctx.fill(px, py, px + 1, py + c, Render.mulAlpha(0x22000000, a));

					if (mine[x][y]) {
						ctx.fill(px + 1, py + 1, px + c - 1, py + c - 1, Render.mulAlpha(0xAAFF3B3B, a));
						if (a > 0.45f) iconCentered(ctx, TNT, px + c * 0.5f, py + c * 0.5f, (c - 2) * rev, 0f);
					} else {
						int n = around(x, y);
						if (n > 0) {
							ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(n),
								px + c / 2, py + (c - 8) / 2, Render.mulAlpha(NUMBER_COLORS[n], a * rev));
						}
					}
				} else {
					// Unrevealed Minecraft grass block with smooth hover highlight
					int gCol = ((x + y) & 1) == 0 ? 0xFF569A42 : 0xFF4C8C3A;
					mcTile(ctx, px, py, c, c, Render.lerpColor(gCol, 0xFF77C95B, hoverAnim[x][y] * 0.5f), a);
					if (a > 0.45f) {
						float sc = (c - 2f) * (1f - rev * 0.5f) + hoverAnim[x][y] * 1.1f;
						iconCentered(ctx, GRASS, px + c * 0.5f, py + c * 0.5f - hoverAnim[x][y] * 0.6f, sc, 0f);
					}
					if (hoverAnim[x][y] > 0.02f) {
						Render.outline(ctx, px, py, c, c, Render.mulAlpha(0xA0FFFFFF, a * hoverAnim[x][y]));
					}
					if (flag[x][y] && a > 0.45f) {
						if (!lost || mine[x][y]) {
							float pulse = 0.5f + 0.5f * (float) Math.sin(vfxTime * 5.2f + x + y);
							Render.glow(ctx, px + 2, py + 2, c - 4, c - 4, 0xFFFF4545, (0.35f + pulse * 0.35f) * a);
						}
						iconCentered(ctx, lost && !mine[x][y] ? WRONG : FLAG, px + c * 0.5f, py + c * 0.5f, c - 2f, 0f);
					} else if (lost && mine[x][y] && a > 0.45f) {
						iconCentered(ctx, TNT, px + c * 0.5f, py + c * 0.5f, c - 2f, 0f);
					}
				}
			}
		}

		if (blastFlash > 0.01f) {
			ctx.fill(bx, by, bx + bw, by + bh, Render.mulAlpha(Render.withAlpha(0xFFFF8A4D, Math.round(blastFlash * 115)), a));
		}

		renderEffects(ctx, a);

		if (lost) {
			overlay(ctx, bx + bw / 2 - 108, by + bh / 2 - 22, 216, 44, L.t("БАБАХ! Вы нашли TNT"), L.t("Нажмите «Заново»"), a);
		}
		if (won) {
			String sub = L.t("Время: ") + secs / 1000 + L.t(" с") + (level == 1 ? L.t(" · рекорд: ") + best() + L.t(" с") : "");
			overlay(ctx, bx + bw / 2 - 114, by + bh / 2 - 22, 228, 44, L.t("Поле очищено!"), sub, a);
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		if (Render.inside(mx, my, contentX() + contentW() - 162, contentY(), 78, 16)) {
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
			if (!open[x][y]) {
				flag[x][y] = !flag[x][y];
				sfxPlace(flag[x][y] ? 1.45f : 0.9f);
				if (flag[x][y]) {
					spawnParticles(boardX() + (x + 0.5f) * c, boardY() + (y + 0.5f) * c, 0xFFFF4D4D, 6, 40f, 60f);
				}
			}
			return true;
		}
		if (!started) place(x, y);
		if (open[x][y]) {
			// Chord reveal when flags around match the number
			int need = around(x, y);
			if (need > 0 && flagsAround(x, y) == need) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = -1; dy <= 1; dy++) {
						if (!lost) reveal(x + dx, y + dy);
					}
				}
				if (!lost) checkWin();
			}
			return true;
		}
		reveal(x, y);
		if (!lost) checkWin();
		return true;
	}
}
