package dev.starfall.core.util;

import dev.starfall.core.gfx.G;

/** Shapes of the Starfall UI (same code as the 1.21.11 client, drawn through G). */
public final class Render {
	private static final int[][] INSETS = {{}, {2, 1}, {4, 2, 1, 1}};

	private Render() {
	}

	public static void rect(G ctx, int x, int y, int w, int h, int color) {
		ctx.fill(x, y, x + w, y + h, color);
	}

	private static int[] insets(int r) {
		return r >= 4 ? INSETS[2] : r >= 2 ? INSETS[1] : INSETS[0];
	}

	public static void round(G ctx, int x, int y, int w, int h, int color, int r) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		if (Theme.smooth) {
			Smooth.rect(ctx, x, y, w, h, color, r * 1.5f);
			return;
		}
		int[] in = insets(Math.min(r, Math.min(w, h) / 2));
		int n = in.length;
		for (int i = 0; i < n; i++) {
			ctx.fill(x + in[i], y + i, x + w - in[i], y + i + 1, color);
			ctx.fill(x + in[i], y + h - 1 - i, x + w - in[i], y + h - i, color);
		}
		ctx.fill(x, y + n, x + w, y + h - n, color);
	}

	public static void round(G ctx, int x, int y, int w, int h, int color) {
		round(ctx, x, y, w, h, color, Math.min(Theme.radius, 2));
	}

	public static void roundT(G ctx, int x, int y, int w, int h, int color) {
		round(ctx, x, y, w, h, color, Theme.radius);
		if (Theme.glass && Theme.smooth && (color & 0xFFFFFF) == 0xFFFFFF && (color >>> 24) < 0x70 && w > 8 && h > 8) {
			float a = (color >>> 24) / 255f;
			Smooth.outline(ctx, x, y, w, h, withAlpha(0xFFFFFF, Math.round(255 * Math.min(1f, a * 1.6f))), Theme.radius * 1.5f, 1);
			Smooth.hairline(ctx, x + Theme.radius * 1.5f, x + w - Theme.radius * 1.5f, y + 1f / Smooth.scale(ctx), withAlpha(0xFFFFFF, Math.round(255 * Math.min(1f, a * 3f))));
		}
	}

	public static void roundOutline(G ctx, int x, int y, int w, int h, int color, int r) {
		if ((color >>> 24) == 0) return;
		if (Theme.smooth) {
			Smooth.outline(ctx, x, y, w, h, color, r * 1.5f, Math.max(1, Math.round(Smooth.scale(ctx) * 0.67f)));
			return;
		}
		int[] in = insets(Math.min(r, Math.min(w, h) / 2));
		int n = in.length;
		if (n == 0) {
			outline(ctx, x, y, w, h, color);
			return;
		}
		ctx.fill(x + in[0], y, x + w - in[0], y + 1, color);
		ctx.fill(x + in[0], y + h - 1, x + w - in[0], y + h, color);
		ctx.fill(x, y + n, x + 1, y + h - n, color);
		ctx.fill(x + w - 1, y + n, x + w, y + h - n, color);
		for (int i = 1; i < n; i++) {
			int a = in[i], b = in[i - 1];
			int lo = Math.min(a, b), hi = Math.max(a, b);
			if (hi == lo) hi = lo + 1;
			ctx.fill(x + lo, y + i, x + hi, y + i + 1, color);
			ctx.fill(x + w - hi, y + i, x + w - lo, y + i + 1, color);
			ctx.fill(x + lo, y + h - 1 - i, x + hi, y + h - i, color);
			ctx.fill(x + w - hi, y + h - 1 - i, x + w - lo, y + h - i, color);
		}
	}

	public static void roundOutline(G ctx, int x, int y, int w, int h, int color) {
		roundOutline(ctx, x, y, w, h, color, Math.min(Theme.radius, 2));
	}

	public static void outline(G ctx, int x, int y, int w, int h, int color) {
		ctx.fill(x, y, x + w, y + 1, color);
		ctx.fill(x, y + h - 1, x + w, y + h, color);
		ctx.fill(x, y + 1, x + 1, y + h - 1, color);
		ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	public static void glow(G ctx, int x, int y, int w, int h, int color, float strength) {
		if (Theme.smooth) {
			Smooth.glow(ctx, x, y, w, h, color, strength, Theme.radius * 1.5f);
			return;
		}
		for (int i = 1; i <= 4; i++) {
			int a = Math.round(90 * strength * (5 - i) / 4f);
			roundOutline(ctx, x - i, y - i, w + i * 2, h + i * 2, withAlpha(color, a), Theme.radius + (i > 1 ? 2 : 0));
		}
	}

	public static void toggle(G ctx, int x, int y, float t, float alpha) {
		int track = lerpColor(Theme.SWITCH_OFF, Theme.accent, t);
		round(ctx, x, y, 22, 12, mulAlpha(track, alpha), 4);
		int knobX = x + 2 + Math.round(easeOut(t) * 10);
		round(ctx, knobX, y + 2, 8, 8, mulAlpha(0xFFFFFFFF, alpha), 4);
	}

	public static void toggle(G ctx, int x, int y, float t) {
		toggle(ctx, x, y, t, 1f);
	}

	public static int lerpColor(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
		int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
		return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
	}

	public static int withAlpha(int color, int alpha) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0xFFFFFF);
	}

	public static int mulAlpha(int color, float f) {
		if (f >= 1f) return color;
		return withAlpha(color, Math.round((color >>> 24) * Math.max(0f, f)));
	}

	public static int chroma(float offset) {
		float hue = ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
		return hsv(hue, 0.55f, 1f);
	}

	public static int hsv(float h, float s, float v) {
		h = h - (float) Math.floor(h);
		int i = (int) Math.floor(h * 6) % 6;
		float f = h * 6 - (float) Math.floor(h * 6);
		float p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
		float r, g, b;
		switch (i) {
			case 0: r = v; g = t; b = p; break;
			case 1: r = q; g = v; b = p; break;
			case 2: r = p; g = v; b = t; break;
			case 3: r = p; g = q; b = v; break;
			case 4: r = t; g = p; b = v; break;
			default: r = v; g = p; b = q;
		}
		return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}

	public static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	public static float easeOut(float t) {
		t = Math.max(0, Math.min(1, t));
		float u = 1 - t;
		return 1 - u * u * u;
	}
}
