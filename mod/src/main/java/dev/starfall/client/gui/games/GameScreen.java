package dev.starfall.client.gui.games;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Enhanced base for Starfall mini-games:
 * 60-FPS particle bursts, floating score popups, smooth screen shake,
 * crisp Minecraft-styled beveled frames/slots, and subtle game sound effects.
 */
public abstract class GameScreen extends StarfallWindow {
	private static final Map<String, Integer> BEST = new HashMap<>();

	private static final SoundEvent SFX_POP = SoundEvent.of(Identifier.ofVanilla("entity.experience_orb.pickup"));
	private static final SoundEvent SFX_CHIME = SoundEvent.of(Identifier.ofVanilla("block.amethyst_block.chime"));
	private static final SoundEvent SFX_PLACE = SoundEvent.of(Identifier.ofVanilla("block.stone.place"));
	private static final SoundEvent SFX_BOOM = SoundEvent.of(Identifier.ofVanilla("entity.generic.explode"));
	private static final SoundEvent SFX_WIN = SoundEvent.of(Identifier.ofVanilla("ui.toast.challenge_complete"));
	private static final SoundEvent SFX_SPLASH = SoundEvent.of(Identifier.ofVanilla("entity.player.splash"));
	private static final SoundEvent SFX_FLAP = SoundEvent.of(Identifier.ofVanilla("entity.phantom.flap"));

	private static final class Particle {
		float x, y, vx, vy, size, life, maxLife, gravity;
		int color;
	}

	private static final class Popup {
		float x, y, vy, life, maxLife;
		String text;
		int color;
	}

	private final String id;
	private final List<Particle> particles = new ArrayList<>();
	private final List<Popup> popups = new ArrayList<>();
	private final Random vfxRng = new Random();
	private float shakeTime;
	private float shakeStrength;
	private float shakeOx;
	private float shakeOy;
	protected float vfxTime;

	protected GameScreen(@Nullable Screen parent, String id, String title) {
		super(parent, title);
		this.id = id;
	}

	@Override
	protected int prefWidth() {
		return 472;
	}

	@Override
	protected int prefHeight() {
		return 316;
	}

	public static int best(String id) {
		return BEST.getOrDefault(id, 0);
	}

	protected int best() {
		return best(id);
	}

	public static void record(String gameId, int score, boolean lowerIsBetter) {
		Integer b = BEST.get(gameId);
		if (b == null || (lowerIsBetter ? score < b : score > b)) BEST.put(gameId, score);
		dev.starfall.client.Config.save();
	}

	/** Records a score; higher is better unless lowerIsBetter. */
	protected void submit(int score, boolean lowerIsBetter) {
		record(id, score, lowerIsBetter);
	}

	// ---- Smooth 60-FPS VFX helpers ----

	protected void clearEffects() {
		particles.clear();
		popups.clear();
		shakeTime = 0f;
		shakeStrength = 0f;
		shakeOx = 0f;
		shakeOy = 0f;
	}

	protected void shake(float strength) {
		shakeStrength = Math.max(shakeStrength, strength);
		shakeTime = Math.max(shakeTime, 0.24f);
	}

	protected int shakeX() {
		return Math.round(shakeOx);
	}

	protected int shakeY() {
		return Math.round(shakeOy);
	}

	protected void spawnParticles(float x, float y, int color, int count, float speed, float gravity) {
		if (particles.size() > 220) return;
		for (int i = 0; i < count; i++) {
			Particle p = new Particle();
			float ang = vfxRng.nextFloat() * (float) (Math.PI * 2.0);
			float spd = speed * (0.35f + vfxRng.nextFloat() * 0.85f);
			p.x = x + (vfxRng.nextFloat() - 0.5f) * 3f;
			p.y = y + (vfxRng.nextFloat() - 0.5f) * 3f;
			p.vx = (float) Math.cos(ang) * spd;
			p.vy = (float) Math.sin(ang) * spd - gravity * 0.14f;
			p.size = 2f + vfxRng.nextFloat() * 2.2f;
			p.maxLife = 0.35f + vfxRng.nextFloat() * 0.38f;
			p.life = p.maxLife;
			p.gravity = gravity;
			p.color = color;
			particles.add(p);
		}
	}

	protected void spawnPopup(float x, float y, String text, int color) {
		Popup pop = new Popup();
		pop.x = x;
		pop.y = y;
		pop.vy = -24f;
		pop.maxLife = 0.85f;
		pop.life = pop.maxLife;
		pop.text = text;
		pop.color = color;
		popups.add(pop);
	}

	protected void tickEffects(float dt) {
		vfxTime += dt;
		if (shakeTime > 0f) {
			shakeTime = Math.max(0f, shakeTime - dt);
			float mag = shakeStrength * (shakeTime / 0.24f);
			shakeOx = (vfxRng.nextFloat() * 2f - 1f) * mag;
			shakeOy = (vfxRng.nextFloat() * 2f - 1f) * mag;
			if (shakeTime <= 0f) {
				shakeStrength = 0f;
				shakeOx = 0f;
				shakeOy = 0f;
			}
		}

		Iterator<Particle> pit = particles.iterator();
		while (pit.hasNext()) {
			Particle p = pit.next();
			p.life -= dt;
			if (p.life <= 0f) {
				pit.remove();
				continue;
			}
			p.vy += p.gravity * dt;
			p.x += p.vx * dt;
			p.y += p.vy * dt;
			p.vx *= (float) Math.pow(0.18, dt);
		}

		Iterator<Popup> tit = popups.iterator();
		while (tit.hasNext()) {
			Popup pop = tit.next();
			pop.life -= dt;
			if (pop.life <= 0f) {
				tit.remove();
				continue;
			}
			pop.y += pop.vy * dt;
			pop.vy *= (float) Math.pow(0.25, dt);
		}
	}

	protected void renderEffects(DrawContext ctx, float a) {
		for (Particle p : particles) {
			float t = Math.max(0f, p.life / p.maxLife);
			float s = Math.max(1f, p.size * (0.4f + 0.6f * t));
			int ix = Math.round(p.x - s * 0.5f);
			int iy = Math.round(p.y - s * 0.5f);
			int is = Math.max(1, Math.round(s));
			int col = Render.mulAlpha(p.color, a * t);
			ctx.fill(ix, iy, ix + is, iy + is, col);
			if (is >= 2) {
				ctx.fill(ix, iy, ix + is, iy + 1, Render.mulAlpha(0x66FFFFFF, a * t));
			}
		}
		for (Popup pop : popups) {
			float t = Math.max(0f, pop.life / pop.maxLife);
			float alpha = t < 0.25f ? (t / 0.25f) : 1f;
			ctx.drawCenteredTextWithShadow(textRenderer, pop.text, Math.round(pop.x), Math.round(pop.y), Render.mulAlpha(pop.color, a * alpha));
		}
	}

	// ---- Subtle game audio ----

	private void playSfx(SoundEvent sound, float pitch, float gain) {
		if (!ModuleManager.INTERFACE.sounds.on()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null) return;
		float vol = (ModuleManager.INTERFACE.soundVolume.getFloat() * 0.01f) * mc.options.getSoundVolume(SoundCategory.MASTER) * gain;
		if (vol <= 0.004f) return;
		mc.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, Math.min(1f, vol)));
	}

	protected void sfxPop(float pitch) { playSfx(SFX_POP, pitch, 0.42f); }
	protected void sfxChime(float pitch) { playSfx(SFX_CHIME, pitch, 0.52f); }
	protected void sfxPlace(float pitch) { playSfx(SFX_PLACE, pitch, 0.38f); }
	protected void sfxBoom() { playSfx(SFX_BOOM, 0.95f, 0.48f); }
	protected void sfxWin() { playSfx(SFX_WIN, 1.0f, 0.52f); }
	protected void sfxSplash() { playSfx(SFX_SPLASH, 1.2f, 0.35f); }
	protected void sfxFlap() { playSfx(SFX_FLAP, 1.45f, 0.28f); }

	// ---- Minecraft-styled crisp UI primitives ----

	/** Draws a deep-slate/stone Minecraft-inspired board frame with soft inner bevel. */
	protected static void mcFrame(DrawContext ctx, int x, int y, int w, int h, float a) {
		Render.round(ctx, x - 3, y - 3, w + 6, h + 6, Render.mulAlpha(0xCC12161E, a), 4);
		ctx.fill(x - 2, y - 2, x + w + 2, y - 1, Render.mulAlpha(0x52FFFFFF, a));
		ctx.fill(x - 2, y - 2, x - 1, y + h + 2, Render.mulAlpha(0x3AFFFFFF, a));
		ctx.fill(x - 2, y + h + 1, x + w + 2, y + h + 2, Render.mulAlpha(0x75000000, a));
		ctx.fill(x + w + 1, y - 2, x + w + 2, y + h + 2, Render.mulAlpha(0x65000000, a));
		Render.roundOutline(ctx, x - 3, y - 3, w + 6, h + 6, Render.mulAlpha(Theme.LINE, a * 0.75f), 4);
	}

	/** Draws a recessed Minecraft inventory slot. */
	protected static void mcSlot(DrawContext ctx, int x, int y, int w, int h, float a) {
		ctx.fill(x, y, x + w, y + h, Render.mulAlpha(0xA8161B24, a));
		ctx.fill(x, y, x + w, y + 1, Render.mulAlpha(0x9005070A, a));
		ctx.fill(x, y, x + 1, y + h, Render.mulAlpha(0x8005070A, a));
		ctx.fill(x, y + h - 1, x + w, y + h, Render.mulAlpha(0x40FFFFFF, a));
		ctx.fill(x + w - 1, y, x + w, y + h, Render.mulAlpha(0x32FFFFFF, a));
	}

	/** Draws a beveled Minecraft-style pixel block tile. */
	protected static void mcTile(DrawContext ctx, int x, int y, int w, int h, int baseColor, float a) {
		ctx.fill(x, y, x + w, y + h, Render.mulAlpha(baseColor, a));
		if (w >= 4 && h >= 4) {
			ctx.fill(x, y, x + w, y + 1, Render.mulAlpha(0x48FFFFFF, a));
			ctx.fill(x, y, x + 1, y + h, Render.mulAlpha(0x30FFFFFF, a));
			ctx.fill(x, y + h - 1, x + w, y + h, Render.mulAlpha(0x52000000, a));
			ctx.fill(x + w - 1, y, x + w, y + h, Render.mulAlpha(0x40000000, a));
		}
	}

	/** Draws an item icon scaled to size×size pixels at integer coordinates. */
	protected static void icon(DrawContext ctx, ItemStack stack, int x, int y, int size) {
		if (size == 16) {
			ctx.drawItem(stack, x, y);
			return;
		}
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(size / 16f, size / 16f);
		ctx.drawItem(stack, 0, 0);
		m.popMatrix();
	}

	/** Smooth sub-pixel centered item icon with optional rotation (radians). */
	protected static void iconCentered(DrawContext ctx, ItemStack stack, float cx, float cy, float size, float angleRad) {
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(cx, cy);
		if (angleRad != 0f) m.rotate(angleRad);
		float s = size / 16f;
		m.scale(s, s);
		ctx.drawItem(stack, -8, -8);
		m.popMatrix();
	}

	protected void stat(DrawContext ctx, String label, String value, int x, int y, float a) {
		ctx.drawText(textRenderer, label, x, y, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, value, x, y + 10, Render.mulAlpha(Theme.TEXT, a), false);
	}

	protected void statCard(DrawContext ctx, String label, String value, int x, int y, int w, int valueColor, float a) {
		mcSlot(ctx, x, y, w, 25, a);
		ctx.drawText(textRenderer, label, x + 5, y + 3, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, value, x + 5, y + 13, Render.mulAlpha(valueColor, a), false);
	}

	protected void overlay(DrawContext ctx, int x, int y, int w, int h, String title, String sub, float a) {
		if (Theme.glow) Render.glow(ctx, x, y, w, h, Theme.accent, 0.35f * a);
		Render.round(ctx, x, y, w, h, Render.mulAlpha(0xD80D1119, a), 5);
		Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, a * 0.72f), 5);
		ctx.fill(x + 6, y + 1, x + w - 6, y + 2, Render.mulAlpha(0x45FFFFFF, a));
		ctx.drawCenteredTextWithShadow(textRenderer, title, x + w / 2, y + h / 2 - 11, Render.mulAlpha(Theme.accent, a));
		ctx.drawCenteredTextWithShadow(textRenderer, sub, x + w / 2, y + h / 2 + 2, Render.mulAlpha(Theme.TEXT, a * 0.92f));
	}

	protected boolean button(DrawContext ctx, String label, int x, int y, int w, int mx, int my, float a) {
		return Panels.labeledButton(ctx, textRenderer, label, x, y, w, 16, mx, my, a);
	}

	public static JsonObject scoresJson() {
		JsonObject o = new JsonObject();
		BEST.forEach(o::addProperty);
		return o;
	}

	public static void loadScores(JsonElement e) {
		BEST.clear();
		if (e == null || !e.isJsonObject()) return;
		for (var entry : e.getAsJsonObject().entrySet()) BEST.put(entry.getKey(), entry.getValue().getAsInt());
	}
}
