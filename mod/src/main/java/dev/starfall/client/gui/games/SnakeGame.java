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
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Smooth 60-FPS interpolated Slime Snake on a Minecraft grass meadow.
 * Features sub-cell gliding, 2-step turn buffer, bonus golden apples, particles & popups.
 */
public class SnakeGame extends GameScreen {
	private static final ItemStack APPLE = new ItemStack(Items.APPLE);
	private static final ItemStack GOLDEN = new ItemStack(Items.GOLDEN_APPLE);

	private final int cols = 22, rows = 14;
	private final List<int[]> snake = new ArrayList<>();
	private final List<int[]> prevSnake = new ArrayList<>();
	private final Deque<int[]> turnQueue = new ArrayDeque<>();
	private int dx = 1, dy = 0, fx, fy, grow, score, streak;
	private boolean golden, over, started;
	private float acc, foodPop, hitFlash;
	private long last = System.nanoTime();
	private final Random random = new Random();

	public SnakeGame(Screen parent) {
		super(parent, "snake", "Змейка");
	}

	private int cell() {
		return Math.max(10, Math.min(16, Math.min((contentW() - 10) / cols, (contentH() - 32) / rows)));
	}

	@Override
	protected void initContent() {
		if (snake.isEmpty()) reset();
		last = System.nanoTime();
	}

	private void reset() {
		snake.clear();
		prevSnake.clear();
		turnQueue.clear();
		for (int i = 0; i < 4; i++) {
			int[] seg = new int[]{6 - i, rows / 2};
			snake.add(seg);
			prevSnake.add(seg.clone());
		}
		dx = 1;
		dy = 0;
		grow = score = streak = 0;
		acc = 0f;
		hitFlash = 0f;
		over = started = false;
		clearEffects();
		spawnFood();
	}

	private void spawnFood() {
		for (int tries = 0; tries < 500; tries++) {
			fx = random.nextInt(cols);
			fy = random.nextInt(rows);
			boolean onSnake = false;
			for (int[] s : snake) {
				if (s[0] == fx && s[1] == fy) {
					onSnake = true;
					break;
				}
			}
			if (!onSnake) break;
		}
		golden = random.nextInt(5) == 0;
		foodPop = 1f;
	}

	private float tickInterval() {
		return Math.max(0.068f, 0.145f - score * 0.0018f);
	}

	private void snapshotPrev() {
		prevSnake.clear();
		for (int[] s : snake) prevSnake.add(s.clone());
	}

	private void step(int bx, int by, int c) {
		snapshotPrev();
		if (!turnQueue.isEmpty()) {
			int[] nextDir = turnQueue.pollFirst();
			if (nextDir[0] != -dx || nextDir[1] != -dy) {
				dx = nextDir[0];
				dy = nextDir[1];
			}
		}
		int[] head = snake.get(0);
		int nx = head[0] + dx, ny = head[1] + dy;
		if (nx < 0 || ny < 0 || nx >= cols || ny >= rows) {
			end(bx + (head[0] + 0.5f) * c, by + (head[1] + 0.5f) * c);
			return;
		}
		int checkLen = grow > 0 ? snake.size() : snake.size() - 1;
		for (int i = 0; i < checkLen; i++) {
			int[] s = snake.get(i);
			if (s[0] == nx && s[1] == ny) {
				end(bx + (nx + 0.5f) * c, by + (ny + 0.5f) * c);
				return;
			}
		}
		snake.add(0, new int[]{nx, ny});
		if (nx == fx && ny == fy) {
			int pts = golden ? 3 : 1;
			score += pts;
			grow += golden ? 2 : 1;
			streak++;
			float px = bx + (fx + 0.5f) * c;
			float py = by + (fy + 0.5f) * c;
			if (golden) {
				spawnParticles(px, py, 0xFFFFD84D, 18, 72f, 110f);
				spawnParticles(px, py, 0xFFFFF4A3, 8, 45f, 40f);
				spawnPopup(px, py - 4, "+3 ★", 0xFFFFDF59);
				sfxChime(1.25f);
				shake(2.2f);
			} else {
				spawnParticles(px, py, 0xFFFF5555, 11, 55f, 100f);
				spawnParticles(px, py, 0xFF7BE85B, 6, 40f, 80f);
				spawnPopup(px, py - 4, "+1", 0xFF8CFF78);
				sfxPop(1.0f + Math.min(0.6f, streak * 0.03f));
			}
			spawnFood();
		}
		if (grow > 0) grow--;
		else snake.remove(snake.size() - 1);
	}

	private void end(float cx, float cy) {
		over = true;
		hitFlash = 1f;
		shake(5.5f);
		spawnParticles(cx, cy, 0xFF5CE65C, 22, 80f, 130f);
		spawnParticles(cx, cy, 0xFFFF5E6C, 12, 60f, 90f);
		sfxBoom();
		submit(score, false);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - last) / 1e9f);
		last = now;
		tickEffects(dt);
		foodPop = Math.max(0f, foodPop - dt * 4.5f);
		hitFlash = Math.max(0f, hitFlash - dt * 3.2f);

		int c = cell();
		int bw = cols * c, bh = rows * c;
		int bx = contentX() + (contentW() - bw) / 2 + shakeX();
		int by = contentY() + 20 + shakeY();

		float interval = tickInterval();
		if (started && !over) {
			acc += dt;
			while (acc >= interval) {
				acc -= interval;
				step(bx, by, c);
				if (over) {
					acc = interval;
					break;
				}
			}
		}

		// Top HUD bar
		int topY = contentY() + 2;
		ctx.drawText(textRenderer, L.t("Очки: ") + score, bx, topY + 2, Render.mulAlpha(0xFF7BFF78, a), false);
		ctx.drawText(textRenderer, L.t("Рекорд: ") + Math.max(best(), score), bx + 78, topY + 2, Render.mulAlpha(Theme.accent, a), false);
		String hint = L.t("WASD / Стрелки · Пробел — старт");
		ctx.drawText(textRenderer, hint, bx + bw - textRenderer.getWidth(hint), topY + 2, Render.mulAlpha(Theme.MUTED, a), false);

		// Minecraft grass meadow board with recessed stone frame
		mcFrame(ctx, bx, by, bw, bh, a);
		for (int x = 0; x < cols; x++) {
			for (int y = 0; y < rows; y++) {
				int gx = bx + x * c, gy = by + y * c;
				boolean even = ((x + y) & 1) == 0;
				int grass = even ? 0xFF4F8E3B : 0xFF478234;
				ctx.fill(gx, gy, gx + c, gy + c, Render.mulAlpha(grass, a));
				// Subtle Minecraft grass blade pixel accents (deterministic)
				int hash = (x * 73856093) ^ (y * 19349663);
				if ((hash & 7) == 0) {
					ctx.fill(gx + 2, gy + 3, gx + 4, gy + 5, Render.mulAlpha(0x28FFFFFF, a));
				} else if ((hash & 7) == 3) {
					ctx.fill(gx + c - 4, gy + c - 4, gx + c - 2, gy + c - 2, Render.mulAlpha(0x22000000, a));
				}
			}
		}

		// Food with soft glow & smooth bobbing
		if (a > 0.45f) {
			float fcx = bx + (fx + 0.5f) * c;
			float fcy = by + (fy + 0.5f) * c + (float) Math.sin(vfxTime * 4.5f) * 1.4f;
			float popScale = 1f + foodPop * 0.45f + (float) Math.sin(vfxTime * 5f) * 0.06f;
			if (golden) {
				Render.glow(ctx, Math.round(fcx - c * 0.5f), Math.round(fcy - c * 0.5f), c, c, 0xFFFFD84D, 0.7f * a);
			} else {
				ctx.fill(Math.round(fcx - c * 0.28f), Math.round(by + (fy + 0.8f) * c),
					Math.round(fcx + c * 0.28f), Math.round(by + (fy + 0.92f) * c), Render.mulAlpha(0x45000000, a));
			}
			iconCentered(ctx, golden ? GOLDEN : APPLE, fcx, fcy, c * 0.92f * popScale,
				(float) Math.sin(vfxTime * 3.2f) * 0.1f);
		}

		// Smooth 60-FPS interpolated slime snake (drawn tail -> head)
		float prog = (!started || over) ? 1f : Math.min(1f, Math.max(0f, acc / interval));
		int len = snake.size();
		for (int i = len - 1; i >= 0; i--) {
			int[] cur = snake.get(i);
			int[] prv = i < prevSnake.size() ? prevSnake.get(i) : prevSnake.get(prevSnake.size() - 1);
			float ix = prv[0] + (cur[0] - prv[0]) * prog;
			float iy = prv[1] + (cur[1] - prv[1]) * prog;
			float cx = bx + (ix + 0.5f) * c;
			float cy = by + (iy + 0.5f) * c;

			float frac = len <= 1 ? 0f : (float) i / (len - 1);
			float scale = i == 0 ? 0.96f : (0.90f - frac * 0.22f);
			int segSize = Math.max(5, Math.round(c * scale));
			int sx = Math.round(cx - segSize * 0.5f);
			int sy = Math.round(cy - segSize * 0.5f);

			// Drop shadow
			ctx.fill(sx + 1, sy + 2, sx + segSize + 1, sy + segSize + 2, Render.mulAlpha(0x38000000, a));

			// Emerald/Slime Minecraft beveled block body
			int col = i == 0
				? 0xFF66E85E
				: Render.lerpColor(0xFF56CC4E, 0xFF2D8C4E, frac);
			if (hitFlash > 0.01f && i == 0) {
				col = Render.lerpColor(col, 0xFFFF5566, hitFlash);
			}
			mcTile(ctx, sx, sy, segSize, segSize, col, a);

			// Inner slime core highlight
			if (segSize >= 8 && i > 0) {
				int pad = Math.max(2, segSize / 4);
				ctx.fill(sx + pad, sy + pad, sx + segSize - pad, sy + segSize - pad, Render.mulAlpha(0x38B8FF9E, a));
			}

			// Expressive Creeper/Slime face on head
			if (i == 0) {
				int ex1, ey1, ex2, ey2;
				int eyeS = Math.max(2, segSize / 5);
				if (dx > 0) {
					ex1 = sx + segSize - eyeS - 2; ey1 = sy + 2;
					ex2 = sx + segSize - eyeS - 2; ey2 = sy + segSize - eyeS - 2;
				} else if (dx < 0) {
					ex1 = sx + 2; ey1 = sy + 2;
					ex2 = sx + 2; ey2 = sy + segSize - eyeS - 2;
				} else if (dy > 0) {
					ex1 = sx + 2; ey1 = sy + segSize - eyeS - 2;
					ex2 = sx + segSize - eyeS - 2; ey2 = sy + segSize - eyeS - 2;
				} else {
					ex1 = sx + 2; ey1 = sy + 2;
					ex2 = sx + segSize - eyeS - 2; ey2 = sy + 2;
				}
				ctx.fill(ex1, ey1, ex1 + eyeS, ey1 + eyeS, Render.mulAlpha(0xFF102214, a));
				ctx.fill(ex2, ey2, ex2 + eyeS, ey2 + eyeS, Render.mulAlpha(0xFF102214, a));
				ctx.fill(ex1, ey1, ex1 + 1, ey1 + 1, Render.mulAlpha(0xCCFFFFFF, a));
				ctx.fill(ex2, ey2, ex2 + 1, ey2 + 1, Render.mulAlpha(0xCCFFFFFF, a));
			}
		}

		renderEffects(ctx, a);

		if (!started) {
			overlay(ctx, bx + bw / 2 - 102, by + bh / 2 - 22, 204, 44, L.t("Змейка"), L.t("Нажмите WASD / стрелку для старта"), a);
		} else if (over) {
			overlay(ctx, bx + bw / 2 - 102, by + bh / 2 - 22, 204, 44, L.t("Игра окончена · ") + score, L.t("Пробел или клик — заново"), a);
		}
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (over && (k == GLFW.GLFW_KEY_SPACE || k == GLFW.GLFW_KEY_ENTER)) {
			reset();
			started = true;
			return true;
		}
		int ndx, ndy;
		switch (k) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> { ndx = -1; ndy = 0; }
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> { ndx = 1; ndy = 0; }
			case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> { ndx = 0; ndy = -1; }
			case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> { ndx = 0; ndy = 1; }
			case GLFW.GLFW_KEY_SPACE -> {
				if (!started) {
					started = true;
					return true;
				}
				return super.keyPressed(input);
			}
			default -> {
				return super.keyPressed(input);
			}
		}
		int[] ref = turnQueue.isEmpty() ? new int[]{dx, dy} : turnQueue.peekLast();
		if ((ndx != ref[0] || ndy != ref[1]) && (ndx != -ref[0] || ndy != -ref[1])) {
			if (turnQueue.size() < 2) turnQueue.addLast(new int[]{ndx, ndy});
		}
		started = true;
		return true;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		if (over) {
			click();
			reset();
			started = true;
			return true;
		}
		return false;
	}
}
