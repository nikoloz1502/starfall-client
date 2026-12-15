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
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Keep a feather in the air and fly through gaps between log columns. */
public class FlightGame extends GameScreen {
	private static final ItemStack FEATHER = new ItemStack(Items.FEATHER);
	private static final ItemStack LOG = new ItemStack(Items.OAK_LOG);
	private static final ItemStack LEAVES = new ItemStack(Items.OAK_LEAVES);
	private static final ItemStack GRASS = new ItemStack(Items.GRASS_BLOCK);
	private static final float GRAVITY = 520f, FLAP = -175f, SPEED = 78f, GAP = 62f, PIPE_W = 18f, SPACING = 120f;

	private final List<float[]> pipes = new ArrayList<>(); // x, gapY, scored
	private final Random random = new Random();
	private float birdY, vel, ground;
	private int score;
	private boolean running, dead;
	private long lastStep;

	public FlightGame(Screen parent) {
		super(parent, "flight", "Полёт пера");
	}

	private int fieldH() {
		return contentH() - 18;
	}

	private void reset() {
		pipes.clear();
		birdY = fieldH() / 2f;
		vel = 0;
		score = 0;
		dead = false;
		running = false;
	}

	@Override
	protected void initContent() {
		reset();
		lastStep = System.nanoTime();
	}

	private void flap() {
		if (dead) {
			reset();
			return;
		}
		running = true;
		vel = FLAP;
	}

	private void step(float dt) {
		if (!running || dead) {
			ground = (ground + dt * SPEED * 0.3f) % 16;
			return;
		}
		int h = fieldH(), w = contentW();
		vel += GRAVITY * dt;
		birdY += vel * dt;
		ground = (ground + dt * SPEED) % 16;
		if (pipes.isEmpty() || pipes.get(pipes.size() - 1)[0] < w - SPACING) {
			pipes.add(new float[]{w + 10, 40 + random.nextFloat() * (h - 80 - 16), 0});
		}
		for (float[] p : pipes) {
			p[0] -= SPEED * dt;
			if (p[2] == 0 && p[0] + PIPE_W < 60) {
				p[2] = 1;
				score++;
			}
			boolean inX = 60 + 6 > p[0] && 60 - 6 < p[0] + PIPE_W;
			if (inX && (birdY - 6 < p[1] - GAP / 2 || birdY + 6 > p[1] + GAP / 2)) die();
		}
		pipes.removeIf(p -> p[0] < -PIPE_W - 4);
		if (birdY > h - 16 - 6 || birdY < 0) die();
	}

	private void die() {
		if (dead) return;
		dead = true;
		submit(score, false);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - lastStep) / 1e9f);
		lastStep = now;
		step(dt);

		int x0 = contentX(), y0 = contentY(), w = contentW(), h = fieldH();
		ctx.enableScissor(x0, y0, x0 + w, y0 + h);
		ctx.fillGradient(x0, y0, x0 + w, y0 + h, Render.mulAlpha(0xFF79A6FF, a), Render.mulAlpha(0xFFC4DBFF, a));
		for (float[] p : pipes) {
			int px = x0 + Math.round(p[0]);
			int top = y0 + Math.round(p[1] - GAP / 2), bottom = y0 + Math.round(p[1] + GAP / 2);
			for (int yy = top - 16; yy > y0 - 16; yy -= 16) icon(ctx, LOG, px, yy, 16);
			icon(ctx, LEAVES, px - 1, top - 16, 18);
			for (int yy = bottom; yy < y0 + h; yy += 16) icon(ctx, LOG, px, yy, 16);
			icon(ctx, LEAVES, px - 1, bottom - 1, 18);
		}
		for (int gx = -Math.round(ground); gx < w; gx += 16) icon(ctx, GRASS, x0 + gx, y0 + h - 16, 16);
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x0 + 60, y0 + birdY);
		m.rotate((float) Math.toRadians(Math.max(-30, Math.min(70, vel * 0.15f))));
		ctx.drawItem(FEATHER, -8, -8);
		m.popMatrix();
		ctx.disableScissor();

		String s = String.valueOf(score);
		var mm = ctx.getMatrices();
		mm.pushMatrix();
		mm.translate(x0 + w / 2f, y0 + 10);
		mm.scale(2f, 2f);
		ctx.drawCenteredTextWithShadow(textRenderer, s, 0, 0, Render.mulAlpha(0xFFFFFFFF, a));
		mm.popMatrix();
		ctx.drawText(textRenderer, L.t("Рекорд: ") + best() + L.t("   Пробел / клик — взмах"), x0, y0 + h + 6, Render.mulAlpha(Theme.SUBTEXT, a), false);
		if (!running && !dead) overlay(ctx, x0 + w / 2 - 90, y0 + h / 2 - 20, 180, 40, L.t("Полёт пера"), L.t("Пробел или клик — начать"), a);
		if (dead) overlay(ctx, x0 + w / 2 - 90, y0 + h / 2 - 20, 180, 40, L.t("Счёт: ") + score, L.t("Пробел — ещё раз"), a);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		if (Render.inside(click.x(), click.y(), contentX(), contentY(), contentW(), fieldH())) {
			flap();
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_SPACE || input.key() == GLFW.GLFW_KEY_UP || input.key() == GLFW.GLFW_KEY_W) {
			flap();
			return true;
		}
		return super.keyPressed(input);
	}
}
