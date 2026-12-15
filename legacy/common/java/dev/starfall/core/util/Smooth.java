package dev.starfall.core.util;

import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.gfx.Tex;

import java.util.HashMap;
import java.util.Map;

/**
 * Anti-aliased rounded shapes at the real pixel resolution (port of the 1.21.11 Smooth class): corners, rings and
 * glows come from small cached white alpha masks, so a rounded rectangle is 3 fills + 4 textured quads.
 */
public final class Smooth {
	private static final Map<String, Tex> TEXTURES = new HashMap<String, Tex>();

	private Smooth() {
	}

	public static float scale(G ctx) {
		return Math.max(1, ctx.guiScale());
	}

	private interface Coverage {
		float at(float d);
	}

	private static float clamp(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	private static Tex mask(String key, int size, Coverage coverage) {
		Tex cached = TEXTURES.get(key);
		if (cached != null) return cached;
		int[] argb = new int[size * size];
		float c = size / 2f;
		for (int y = 0; y < size; y++)
			for (int x = 0; x < size; x++) {
				float dx = x + 0.5f - c, dy = y + 0.5f - c;
				int a = Math.round(clamp(coverage.at((float) Math.sqrt(dx * dx + dy * dy))) * 255);
				argb[y * size + x] = a << 24 | 0xFFFFFF;
			}
		Tex t = Sf.platform.createTexture(key, size, size, argb);
		TEXTURES.put(key, t);
		return t;
	}

	private static Tex circle(final int r) {
		return mask("circle_" + r, r * 2, new Coverage() {
			public float at(float d) {
				return r - d + 0.5f;
			}
		});
	}

	private static Tex ring(final int r, final int t) {
		return mask("ring_" + r + "_" + t, r * 2, new Coverage() {
			public float at(float d) {
				return Math.min(r - d + 0.5f, d - (r - t) + 0.5f);
			}
		});
	}

	private static Tex glowMask(final int r, final int g) {
		return mask("glow_" + r + "_" + g, (r + g) * 2, new Coverage() {
			public float at(float d) {
				if (d <= r) return 0f;
				float t = 1f - (d - r) / g;
				return t * t;
			}
		});
	}

	private static void corners(G ctx, Tex tex, int x1, int y1, int x2, int y2, int r, int color) {
		ctx.texture(tex, x1, y1, 0, 0, r, r, color);
		ctx.texture(tex, x2 - r, y1, r, 0, r, r, color);
		ctx.texture(tex, x1, y2 - r, 0, r, r, r, color);
		ctx.texture(tex, x2 - r, y2 - r, r, r, r, r, color);
	}

	public static void rect(G ctx, float x, float y, float w, float h, int color, float radius) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		float s = scale(ctx);
		ctx.push();
		ctx.scale(1f / s, 1f / s);
		int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
		int r = Math.min(Math.round(radius * s), Math.min(x2 - x1, y2 - y1) / 2);
		if (r <= 0) {
			ctx.fill(x1, y1, x2, y2, color);
		} else {
			ctx.fill(x1 + r, y1, x2 - r, y2, color);
			ctx.fill(x1, y1 + r, x1 + r, y2 - r, color);
			ctx.fill(x2 - r, y1 + r, x2, y2 - r, color);
			corners(ctx, circle(r), x1, y1, x2, y2, r, color);
		}
		ctx.pop();
	}

	public static void outline(G ctx, float x, float y, float w, float h, int color, float radius, int thickness) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		float s = scale(ctx);
		ctx.push();
		ctx.scale(1f / s, 1f / s);
		int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
		int t = Math.max(1, thickness);
		int r = Math.min(Math.round(radius * s), Math.min(x2 - x1, y2 - y1) / 2);
		ctx.fill(x1 + r, y1, x2 - r, y1 + t, color);
		ctx.fill(x1 + r, y2 - t, x2 - r, y2, color);
		ctx.fill(x1, y1 + r, x1 + t, y2 - r, color);
		ctx.fill(x2 - t, y1 + r, x2, y2 - r, color);
		if (r > 0) corners(ctx, ring(r, Math.min(t, r)), x1, y1, x2, y2, r, color);
		ctx.pop();
	}

	public static void hairline(G ctx, float x1, float x2, float y, int color) {
		if (x2 <= x1) return;
		float s = scale(ctx);
		ctx.push();
		ctx.scale(1f / s, 1f / s);
		int yy = Math.round(y * s);
		ctx.fill(Math.round(x1 * s), yy, Math.round(x2 * s), yy + 1, color);
		ctx.pop();
	}

	public static void glow(G ctx, float x, float y, float w, float h, int color, float strength, float radius) {
		int a = Math.round(150 * Math.max(0, Math.min(1, strength)));
		if (a <= 0 || w <= 0 || h <= 0) return;
		float s = scale(ctx);
		ctx.push();
		ctx.scale(1f / s, 1f / s);
		int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
		int r = Math.min(Math.round(radius * s), Math.min(x2 - x1, y2 - y1) / 2);
		int g = Math.max(2, Math.round(5 * s));
		int c = a << 24 | (color & 0xFFFFFF);
		Tex tex = glowMask(r, g);
		int k = r + g;
		int ox1 = x1 - g, oy1 = y1 - g, ox2 = x2 + g, oy2 = y2 + g;
		ctx.texture(tex, ox1, oy1, 0, 0, k, k, c);
		ctx.texture(tex, ox2 - k, oy1, k, 0, k, k, c);
		ctx.texture(tex, ox1, oy2 - k, 0, k, k, k, c);
		ctx.texture(tex, ox2 - k, oy2 - k, k, k, k, k, c);
		int midW = (ox2 - k) - (ox1 + k), midH = (oy2 - k) - (oy1 + k);
		if (midW > 0) {
			ctx.texture(tex, ox1 + k, oy1, k - 1, 0, midW, k, 1, k, c);
			ctx.texture(tex, ox1 + k, oy2 - k, k - 1, k, midW, k, 1, k, c);
		}
		if (midH > 0) {
			ctx.texture(tex, ox1, oy1 + k, 0, k - 1, k, midH, k, 1, c);
			ctx.texture(tex, ox2 - k, oy1 + k, k, k - 1, k, midH, k, 1, c);
		}
		ctx.pop();
	}

	public static void liquidGlass(G ctx, float x, float y, float w, float h, float radius, float alpha, int tint) {
		int a = Math.round(255 * Math.min(1f, alpha));
		if (a <= 0) return;
		rect(ctx, x, y, w, h, Render.withAlpha(Render.lerpColor(0xFFFFFFFF, tint, 0.12f), Math.round(a * 0.13f)), radius);
		float inset = Math.min(radius, h / 2) * 0.7f;
		ctx.gradient(Math.round(x + inset), Math.round(y + 1), Math.round(x + w - inset), Math.round(y + h * 0.5f),
			Render.withAlpha(0xFFFFFF, Math.round(a * 0.16f)), 0x00FFFFFF);
		ctx.gradient(Math.round(x + inset), Math.round(y + h * 0.55f), Math.round(x + w - inset), Math.round(y + h - 1),
			0x00000000, Render.withAlpha(0x000000, Math.round(a * 0.10f)));
		outline(ctx, x, y, w, h, Render.withAlpha(0xFFFFFF, Math.round(a * 0.30f)), radius, 1);
		hairline(ctx, x + radius, x + w - radius, y + 1f / scale(ctx), Render.withAlpha(0xFFFFFF, Math.round(a * 0.75f)));
		hairline(ctx, x + radius, x + w - radius, y + h - 2f / scale(ctx), Render.withAlpha(0x000000, Math.round(a * 0.18f)));
		if (w > 24 && h > 10) {
			float gw = Math.min(w * 0.22f, 40), gh = Math.max(1.2f, Math.min(h * 0.12f, 3f));
			rect(ctx, x + radius * 0.8f + 2, y + 2, gw, gh, Render.withAlpha(0xFFFFFF, Math.round(a * 0.22f)), gh / 2);
		}
	}
}
