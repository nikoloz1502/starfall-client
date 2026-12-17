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
 * Smooth 60-FPS Minecraft Sky Flight:
 * Parallax clouds & blocky mountains, dynamic day->sunset->starlight sky progression,
 * oak-and-leaves pillars, collectible bonus emeralds, feather wind-trail & smooth tilt.
 */
public class FlightGame extends GameScreen {
	private static final ItemStack FEATHER = new ItemStack(Items.FEATHER);
	private static final ItemStack LOG = new ItemStack(Items.OAK_LOG);
	private static final ItemStack LEAVES = new ItemStack(Items.OAK_LEAVES);
	private static final ItemStack GRASS = new ItemStack(Items.GRASS_BLOCK);
	private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);

	private static final float GRAVITY = 510f, FLAP = -172f, BASE_SPEED = 82f, GAP = 64f, PIPE_W = 20f, SPACING = 122f;

	// x, gapY, scored (0/1), hasEmerald (0/1), emeraldCollected (0/1), emeraldOffsetY
	private final List<float[]> pipes = new ArrayList<>();
	private final Random random = new Random();
	private float birdY, vel, visAngle, ground, skyScroll, hitFlash;
	private int score, emeralds;
	private boolean running, dead;
	private long lastStep;

	public FlightGame(Screen parent) {
		super(parent, "flight", "Полёт пера");
	}

	private int fieldH() {
		return contentH() - 22;
	}

	private void reset() {
		pipes.clear();
		birdY = fieldH() / 2f;
		vel = 0f;
		visAngle = 0f;
		hitFlash = 0f;
		score = 0;
		emeralds = 0;
		dead = false;
		running = false;
		clearEffects();
	}

	@Override
	protected void initContent() {
		reset();
		lastStep = System.nanoTime();
	}

	private float curSpeed() {
		return Math.min(130f, BASE_SPEED + score * 1.15f);
	}

	private void flap() {
		if (dead) {
			reset();
			return;
		}
		running = true;
		vel = FLAP;
		sfxFlap();
		int x0 = contentX(), y0 = contentY();
		spawnParticles(x0 + 58, y0 + birdY + 4, 0xFFE8F6FF, 5, 38f, 65f);
	}

	private void step(float dt) {
		float spd = curSpeed();
		skyScroll += dt * (running && !dead ? spd : 22f);
		if (!running || dead) {
			ground = (ground + dt * 24f) % 16f;
			if (!dead) {
				birdY = fieldH() * 0.48f + (float) Math.sin(vfxTime * 3.4f) * 6f;
				visAngle = (float) Math.cos(vfxTime * 3.4f) * 0.14f;
			}
			return;
		}
		int h = fieldH(), w = contentW();
		int x0 = contentX(), y0 = contentY();
		vel += GRAVITY * dt;
		birdY += vel * dt;
		float targetAng = (float) Math.toRadians(Math.max(-32f, Math.min(72f, vel * 0.16f)));
		visAngle += (targetAng - visAngle) * Math.min(1f, dt * 14f);
		ground = (ground + dt * spd) % 16f;

		if (pipes.isEmpty() || pipes.get(pipes.size() - 1)[0] < w - SPACING) {
			float gy = 44f + random.nextFloat() * Math.max(24f, h - 98f);
			boolean hasGem = random.nextInt(3) == 0;
			float gemOff = (random.nextFloat() - 0.5f) * 18f;
			pipes.add(new float[]{w + 16, gy, 0, hasGem ? 1 : 0, 0, gemOff});
		}

		for (float[] p : pipes) {
			p[0] -= spd * dt;
			if (p[2] == 0 && p[0] + PIPE_W < 64) {
				p[2] = 1;
				score++;
				sfxPop(1.05f + Math.min(0.45f, score * 0.02f));
				spawnPopup(x0 + 64, y0 + birdY - 14, "+1", 0xFFFFFFFF);
			}
			// Emerald pickup inside gap
			if (p[3] == 1 && p[4] == 0) {
				float gx = p[0] + PIPE_W * 0.5f;
				float gy = p[1] + p[5];
				float dx = gx - 64f, dy = gy - birdY;
				if (dx * dx + dy * dy < 15f * 15f) {
					p[4] = 1;
					score += 2;
					emeralds++;
					sfxChime(1.3f);
					spawnParticles(x0 + gx, y0 + gy, 0xFF47F28B, 14, 70f, 95f);
					spawnPopup(x0 + gx, y0 + gy - 8, "+2 ◆", 0xFF5CFF9A);
				}
			}
			boolean inX = 64 + 6 > p[0] && 64 - 6 < p[0] + PIPE_W;
			if (inX && (birdY - 6 < p[1] - GAP * 0.5f || birdY + 6 > p[1] + GAP * 0.5f)) {
				die(x0 + 64, y0 + birdY);
			}
		}
		pipes.removeIf(p -> p[0] < -PIPE_W - 10);
		if (birdY > h - 18 || birdY < 4) die(x0 + 64, y0 + birdY);
	}

	private void die(float cx, float cy) {
		if (dead) return;
		dead = true;
		hitFlash = 1f;
		shake(5.5f);
		spawnParticles(cx, cy, 0xFFFFFFFF, 18, 95f, 160f);
		spawnParticles(cx, cy, 0xFF7BE85B, 10, 70f, 120f);
		sfxBoom();
		submit(score, false);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - lastStep) / 1e9f);
		lastStep = now;
		tickEffects(dt);
		hitFlash = Math.max(0f, hitFlash - dt * 3.5f);
		step(dt);

		int x0 = contentX() + shakeX(), y0 = contentY() + shakeY(), w = contentW(), h = fieldH();
		mcFrame(ctx, x0, y0, w, h, a);
		ctx.enableScissor(x0, y0, x0 + w, y0 + h);

		// Dynamic Minecraft day -> golden sunset -> dusk sky gradient
		float phase = Math.min(1f, score / 28f);
		int skyTop = phase < 0.5f
			? Render.lerpColor(0xFF5D9BFF, 0xFF5C4B9E, phase * 2f)
			: Render.lerpColor(0xFF5C4B9E, 0xFF141D3D, (phase - 0.5f) * 2f);
		int skyBot = phase < 0.5f
			? Render.lerpColor(0xFFC6E2FF, 0xFFF29C6B, phase * 2f)
			: Render.lerpColor(0xFFF29C6B, 0xFF3A3059, (phase - 0.5f) * 2f);
		ctx.fillGradient(x0, y0, x0 + w, y0 + h, Render.mulAlpha(skyTop, a), Render.mulAlpha(skyBot, a));

		// Square Minecraft sun / moon
		int sunX = x0 + w - 58;
		int sunY = y0 + 18 + Math.round(phase * 28f);
		int sunCol = phase > 0.65f ? 0xFFEBF2FF : 0xFFFFEB8A;
		Render.glow(ctx, sunX - 4, sunY - 4, 24, 24, sunCol, 0.42f * a);
		ctx.fill(sunX, sunY, sunX + 16, sunY + 16, Render.mulAlpha(sunCol, a));

		// Parallax blocky Minecraft clouds
		for (int i = 0; i < 6; i++) {
			float cw = 36 + (i % 3) * 18;
			float cx = ((i * 92 - skyScroll * 0.16f) % (w + 90));
			if (cx < -60) cx += w + 90;
			int cy = y0 + 14 + (i * 23) % 58;
			int ix = x0 + Math.round(cx);
			ctx.fill(ix, cy, ix + Math.round(cw), cy + 8, Render.mulAlpha(0x70FFFFFF, a));
			ctx.fill(ix + 6, cy - 4, ix + Math.round(cw) - 6, cy, Render.mulAlpha(0x55FFFFFF, a));
		}

		// Distant Minecraft pixelated hills (parallax layer 2)
		int hillY = y0 + h - 16;
		for (int i = -1; i < w / 36 + 3; i++) {
			int hx = x0 + i * 36 - Math.round((skyScroll * 0.32f) % 36f);
			int hh = 22 + ((i * 19 + 7) & 3) * 9;
			ctx.fill(hx, hillY - hh, hx + 38, hillY, Render.mulAlpha(0x55294C36, a));
			ctx.fill(hx, hillY - hh, hx + 38, hillY - hh + 3, Render.mulAlpha(0x664C8746, a));
		}

		// Pipes (Oak Logs + Leaves capitals with subtle bevels)
		for (float[] p : pipes) {
			int px = x0 + Math.round(p[0]);
			int top = y0 + Math.round(p[1] - GAP * 0.5f);
			int bot = y0 + Math.round(p[1] + GAP * 0.5f);

			// Drop shadow
			ctx.fill(px + 2, y0, px + Math.round(PIPE_W) + 2, top, Render.mulAlpha(0x30000000, a));
			ctx.fill(px + 2, bot, px + Math.round(PIPE_W) + 2, y0 + h - 16, Render.mulAlpha(0x30000000, a));

			mcTile(ctx, px + 1, y0, Math.round(PIPE_W) - 2, Math.max(0, top - y0), 0xFF6B5036, a);
			mcTile(ctx, px + 1, bot, Math.round(PIPE_W) - 2, Math.max(0, y0 + h - 16 - bot), 0xFF6B5036, a);
			if (a > 0.45f) {
				for (int yy = top - 16; yy > y0 - 16; yy -= 16) icon(ctx, LOG, px + 2, yy, 16);
				icon(ctx, LEAVES, px, top - 17, 20);
				for (int yy = bot; yy < y0 + h - 12; yy += 16) icon(ctx, LOG, px + 2, yy, 16);
				icon(ctx, LEAVES, px, bot - 1, 20);
			}
			// Bonus emerald inside gap
			if (p[3] == 1 && p[4] == 0 && a > 0.45f) {
				float ex = px + PIPE_W * 0.5f;
				float ey = y0 + p[1] + p[5] + (float) Math.sin(vfxTime * 5f + p[0] * 0.05f) * 2.5f;
				Render.glow(ctx, Math.round(ex - 7), Math.round(ey - 7), 14, 14, 0xFF47F28B, 0.55f * a);
				iconCentered(ctx, EMERALD, ex, ey, 14f, (float) Math.sin(vfxTime * 4f) * 0.14f);
			}
		}

		// Scrolling Minecraft Grass ground
		for (int gx = -Math.round(ground); gx < w + 16; gx += 16) {
			if (a > 0.45f) icon(ctx, GRASS, x0 + gx, y0 + h - 16, 16);
		}
		ctx.fill(x0, y0 + h - 17, x0 + w, y0 + h - 16, Render.mulAlpha(0x66000000, a));

		// Smoothly rotated feather player with subtle glow
		if (a > 0.45f) {
			Render.glow(ctx, x0 + 56, y0 + Math.round(birdY) - 8, 16, 16, 0xFFFFFFFF, 0.32f * a);
			iconCentered(ctx, FEATHER, x0 + 64f, y0 + birdY, 17f, visAngle);
		}

		if (hitFlash > 0.01f) {
			ctx.fill(x0, y0, x0 + w, y0 + h, Render.mulAlpha(Render.withAlpha(0xFFFF6666, Math.round(hitFlash * 110)), a));
		}

		renderEffects(ctx, a);
		ctx.disableScissor();

		// Crisp score badge top-center
		String s = String.valueOf(score);
		var mm = ctx.getMatrices();
		mm.pushMatrix();
		mm.translate(x0 + w / 2f, y0 + 10);
		mm.scale(2f, 2f);
		ctx.drawCenteredTextWithShadow(textRenderer, s, 0, 0, Render.mulAlpha(0xFFFFFFFF, a));
		mm.popMatrix();

		// Bottom status bar
		int footY = contentY() + h + 7;
		ctx.drawText(textRenderer, L.t("Рекорд: ") + Math.max(best(), score), contentX(), footY, Render.mulAlpha(Theme.accent, a), false);
		if (emeralds > 0) {
			ctx.drawText(textRenderer, "◆ " + emeralds, contentX() + 92, footY, Render.mulAlpha(0xFF5CFF9A, a), false);
		}
		String tip = L.t("Пробел / ЛКМ — взмах · Лови изумруды (+2)");
		ctx.drawText(textRenderer, tip, contentX() + w - textRenderer.getWidth(tip), footY, Render.mulAlpha(Theme.SUBTEXT, a), false);

		if (!running && !dead) {
			overlay(ctx, x0 + w / 2 - 102, y0 + h / 2 - 22, 204, 44, L.t("Полёт пера"), L.t("Пробел или клик — взлететь"), a);
		}
		if (dead) {
			overlay(ctx, x0 + w / 2 - 102, y0 + h / 2 - 22, 204, 44, L.t("Счёт: ") + score, L.t("Пробел или клик — ещё раз"), a);
		}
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
