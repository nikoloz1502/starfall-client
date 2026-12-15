package dev.starfall.core.gfx;

import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;

/**
 * The drawing surface the whole Starfall UI uses on every Minecraft version, shaped like 1.21's DrawContext:
 * fills, gradients, tinted textures, text, items, a matrix stack and scissoring. Each version implements the
 * primitives; transforms are tracked here too, so scissor rectangles can be mapped to window pixels.
 */
public abstract class G {
	private float tx, ty, sx = 1f, sy = 1f;
	private final ArrayDeque<float[]> stack = new ArrayDeque<float[]>();

	/** Scaled GUI width / height (what 1.21 calls getScaledWindowWidth/Height). */
	public abstract int width();

	public abstract int height();

	/** Window pixels per GUI unit. */
	public abstract float guiScale();

	/** Framebuffer height in pixels (scissor uses a bottom-left origin). */
	public abstract int framebufferHeight();

	// ------------------------------------------------------------------ matrix

	protected abstract void glPush();

	protected abstract void glPop();

	protected abstract void glTranslate(float x, float y);

	protected abstract void glScale(float x, float y);

	public final void push() {
		stack.push(new float[]{tx, ty, sx, sy});
		glPush();
	}

	public final void pop() {
		float[] s = stack.pop();
		tx = s[0];
		ty = s[1];
		sx = s[2];
		sy = s[3];
		glPop();
	}

	public final void translate(float x, float y) {
		tx += x * sx;
		ty += y * sy;
		glTranslate(x, y);
	}

	public final void scale(float x, float y) {
		sx *= x;
		sy *= y;
		glScale(x, y);
	}

	/** Maps a local point to GUI coordinates through the current transform. */
	public final float toGuiX(float x) {
		return tx + x * sx;
	}

	public final float toGuiY(float y) {
		return ty + y * sy;
	}

	// ------------------------------------------------------------------ shapes

	public abstract void fill(int x1, int y1, int x2, int y2, int color);

	/** Vertical gradient from top colour to bottom colour. */
	public abstract void gradient(int x1, int y1, int x2, int y2, int top, int bottom);

	/** Draws a textured quad tinted by color: x/y/w/h in local units, u/v in 0..1. */
	public abstract void quad(Tex tex, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color);

	/** 1.21-style drawTexture: (u,v) and region in texture pixels, drawn w×h. */
	public final void texture(Tex tex, float x, float y, float u, float v, float w, float h, float regionW, float regionH, int color) {
		if (tex == null || w <= 0 || h <= 0) return;
		quad(tex, x, y, w, h, u / tex.width, v / tex.height, (u + regionW) / tex.width, (v + regionH) / tex.height, color);
	}

	public final void texture(Tex tex, float x, float y, float u, float v, float w, float h, int color) {
		texture(tex, x, y, u, v, w, h, w, h, color);
	}

	// ------------------------------------------------------------------ scissor

	/** Clips drawing to a local-coordinate rectangle (not nested: a new call replaces the old one). */
	public final void scissor(int x1, int y1, int x2, int y2) {
		float s = guiScale();
		int left = Math.round(toGuiX(x1) * s), top = Math.round(toGuiY(y1) * s);
		int right = Math.round(toGuiX(x2) * s), bottom = Math.round(toGuiY(y2) * s);
		int w = Math.max(0, right - left), h = Math.max(0, bottom - top);
		flush();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(left, framebufferHeight() - bottom, w, h);
	}

	public final void noScissor() {
		flush();
		GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	/** Draws anything the platform batched before scissor state changes (no-op where nothing is batched). */
	protected void flush() {
	}

	// ------------------------------------------------------------------ text

	protected abstract void vanillaText(String s, float x, float y, int color, boolean shadow);

	protected abstract int vanillaWidth(String s);

	public final void text(String s, float x, float y, int color, boolean shadow) {
		if (s == null || s.isEmpty() || (color >>> 24) < 4) return;
		if (SmoothFont.active()) SmoothFont.draw(this, s, x, y, color, shadow);
		else vanillaText(s, x, y, color, shadow);
	}

	public final void text(String s, int x, int y, int color) {
		text(s, x, y, color, false);
	}

	public final void textShadow(String s, int x, int y, int color) {
		text(s, x, y, color, true);
	}

	/** Centered text with shadow (drawCenteredTextWithShadow). */
	public final void centered(String s, int cx, int y, int color) {
		text(s, cx - textWidth(s) / 2f, y, color, true);
	}

	public final int textWidth(String s) {
		if (s == null || s.isEmpty()) return 0;
		return SmoothFont.active() ? Math.round(SmoothFont.width(s)) : vanillaWidth(s);
	}

	public final int fontHeight() {
		return 9;
	}

	/** Longest prefix of s that fits in width. */
	public final String trim(String s, int width) {
		if (textWidth(s) <= width) return s;
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (textWidth(s.substring(0, mid)) <= width) lo = mid;
			else hi = mid - 1;
		}
		return s.substring(0, lo);
	}

	// ------------------------------------------------------------------ items

	/** Draws an item stack (the platform's own ItemStack object) as a 16×16 GUI icon. */
	public abstract void item(Object stack, int x, int y);

	/** Draws the stack count / durability bar over an item icon. */
	public abstract void itemOverlay(Object stack, int x, int y);

	/** Draws a status effect icon (Platform.Effect.icon) at 18×18. */
	public abstract void effectIcon(Object icon, int x, int y);

	/** Text width outside of drawing (HUD layout), honouring the smooth font. */
	public static int width(String s) {
		if (s == null || s.isEmpty()) return 0;
		return SmoothFont.active() ? Math.round(SmoothFont.width(s)) : dev.starfall.core.Sf.platform.vanillaTextWidth(s);
	}
}
