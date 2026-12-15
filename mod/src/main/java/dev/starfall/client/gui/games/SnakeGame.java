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
import java.util.Deque;
import java.util.Random;

/** Slime snake on a grass field; apples make it grow, golden apples give extra. */
public class SnakeGame extends GameScreen {
	private static final ItemStack HEAD = new ItemStack(Items.CREEPER_HEAD);
	private static final ItemStack BODY = new ItemStack(Items.SLIME_BLOCK);
	private static final ItemStack APPLE = new ItemStack(Items.APPLE);
	private static final ItemStack GOLDEN = new ItemStack(Items.GOLDEN_APPLE);

	private int cols = 24, rows = 14;
	private final Deque<int[]> snake = new ArrayDeque<>();
	private int dx = 1, dy = 0, ndx = 1, ndy = 0, fx, fy, grow, score;
	private boolean golden, over, started;
	private float acc;
	private long last = System.nanoTime();
	private final Random random = new Random();

	public SnakeGame(Screen parent) {
		super(parent, "snake", "Змейка");
	}

	private int cell() {
		return Math.max(8, Math.min(14, Math.min(contentW() / cols, (contentH() - 18) / rows)));
	}

	@Override
	protected void initContent() {
		if (snake.isEmpty()) reset();
	}

	private void reset() {
		snake.clear();
		for (int i = 0; i < 4; i++) snake.addLast(new int[]{6 - i, rows / 2});
		dx = ndx = 1;
		dy = ndy = 0;
		grow = score = 0;
		over = started = false;
		food();
	}

	private void food() {
		while (true) {
			fx = random.nextInt(cols);
			fy = random.nextInt(rows);
			boolean onSnake = false;
			for (int[] s : snake) if (s[0] == fx && s[1] == fy) onSnake = true;
			if (!onSnake) break;
		}
		golden = random.nextInt(6) == 0;
	}

	private void step() {
		dx = ndx;
		dy = ndy;
		int[] head = snake.peekFirst();
		int nx = head[0] + dx, ny = head[1] + dy;
		if (nx < 0 || ny < 0 || nx >= cols || ny >= rows) {
			end();
			return;
		}
		for (int[] s : snake) if (s[0] == nx && s[1] == ny) {
			end();
			return;
		}
		snake.addFirst(new int[]{nx, ny});
		if (nx == fx && ny == fy) {
			score += golden ? 3 : 1;
			grow += golden ? 3 : 1;
			food();
		}
		if (grow > 0) grow--;
		else snake.removeLast();
	}

	private void end() {
		over = true;
		submit(score, false);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		if (started && !over) {
			acc += dt;
			float interval = Math.max(0.06f, 0.14f - score * 0.002f);
			while (acc >= interval) {
				acc -= interval;
				step();
				if (over) break;
			}
		}
		int c = cell();
		int bx = contentX() + (contentW() - cols * c) / 2, by = contentY();
		for (int x = 0; x < cols; x++)
			for (int y = 0; y < rows; y++)
				ctx.fill(bx + x * c, by + y * c, bx + x * c + c, by + y * c + c, Render.mulAlpha(((x + y) & 1) == 0 ? 0xFF4F8A3A : 0xFF4A8236, a));
		if (a > 0.5f) {
			icon(ctx, golden ? GOLDEN : APPLE, bx + fx * c, by + fy * c, c);
			boolean first = true;
			for (int[] s : snake) {
				icon(ctx, first ? HEAD : BODY, bx + s[0] * c, by + s[1] * c, c);
				first = false;
			}
		}
		ctx.drawText(textRenderer, L.t("Очки: ") + score + L.t("   Рекорд: ") + Math.max(best(), score) + L.t("   Стрелки / WASD"), bx, by + rows * c + 5, Render.mulAlpha(Theme.SUBTEXT, a), false);
		if (!started) overlay(ctx, bx + cols * c / 2 - 90, by + rows * c / 2 - 20, 180, 40, L.t("Змейка"), L.t("Нажмите стрелку, чтобы начать"), a);
		if (over) overlay(ctx, bx + cols * c / 2 - 90, by + rows * c / 2 - 20, 180, 40, L.t("Очки: ") + score, L.t("Пробел — заново"), a);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (over && (k == GLFW.GLFW_KEY_SPACE || k == GLFW.GLFW_KEY_ENTER)) {
			reset();
			return true;
		}
		int ndxNew = ndx, ndyNew = ndy;
		switch (k) {
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> { ndxNew = -1; ndyNew = 0; }
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> { ndxNew = 1; ndyNew = 0; }
			case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> { ndxNew = 0; ndyNew = -1; }
			case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> { ndxNew = 0; ndyNew = 1; }
			default -> {
				return super.keyPressed(input);
			}
		}
		if (ndxNew != -dx || ndyNew != -dy) {
			ndx = ndxNew;
			ndy = ndyNew;
		}
		started = true;
		return true;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		return super.mouseClicked(click, doubled);
	}
}
