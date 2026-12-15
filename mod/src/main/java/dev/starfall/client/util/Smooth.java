package dev.starfall.client.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Anti-aliased rounded shapes at the window's real pixel resolution.
 * Corners, rings and glows come from small white alpha-mask textures generated once per size and cached, so a
 * rounded rectangle costs 3 fills + 4 textured quads (the same order as a plain pixel rectangle).
 */
public final class Smooth {
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();

	private Smooth() {
	}

	public static float scale() {
		return Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
	}

	private interface Coverage {
		float at(float d);
	}

	private static float clamp(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	/** A size×size white texture whose alpha is coverage(distance from the centre). */
	private static Identifier mask(String key, int size, Coverage coverage) {
		Identifier cached = TEXTURES.get(key);
		if (cached != null) return cached;
		NativeImage image = new NativeImage(size, size, false);
		float c = size / 2f;
		for (int y = 0; y < size; y++)
			for (int x = 0; x < size; x++) {
				float dx = x + 0.5f - c, dy = y + 0.5f - c;
				int a = Math.round(clamp(coverage.at((float) Math.sqrt(dx * dx + dy * dy))) * 255);
				image.setColorArgb(x, y, a << 24 | 0xFFFFFF);
			}
		Identifier id = Identifier.of("starfall", "dynamic/" + key);
		MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "starfall " + key, image));
		TEXTURES.put(key, id);
		return id;
	}

	private static Identifier circle(int r) {
		return mask("circle_" + r, r * 2, d -> r - d + 0.5f);
	}

	private static Identifier ring(int r, int t) {
		return mask("ring_" + r + "_" + t, r * 2, d -> Math.min(r - d + 0.5f, d - (r - t) + 0.5f));
	}

	private static Identifier glowMask(int r, int g) {
		return mask("glow_" + r + "_" + g, (r + g) * 2, d -> {
			if (d <= r) return 0f;
			float t = 1f - (d - r) / g;
			return t * t;
		});
	}

	private static void corners(DrawContext ctx, Identifier tex, int x1, int y1, int x2, int y2, int r, int color) {
		int t = r * 2;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x1, y1, 0, 0, r, r, t, t, color);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x2 - r, y1, r, 0, r, r, t, t, color);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x1, y2 - r, 0, r, r, r, t, t, color);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x2 - r, y2 - r, r, r, r, r, t, t, color);
	}

	/** Filled rounded rectangle; x/y/w/h/radius in GUI units. */
	public static void rect(DrawContext ctx, float x, float y, float w, float h, int color, float radius) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		float s = scale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.scale(1f / s, 1f / s);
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
		m.popMatrix();
	}

	/** Rounded outline; thickness in real pixels (1 = hairline). */
	public static void outline(DrawContext ctx, float x, float y, float w, float h, int color, float radius, int thickness) {
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
		float s = scale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.scale(1f / s, 1f / s);
		int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
		int t = Math.max(1, thickness);
		int r = Math.min(Math.round(radius * s), Math.min(x2 - x1, y2 - y1) / 2);
		ctx.fill(x1 + r, y1, x2 - r, y1 + t, color);
		ctx.fill(x1 + r, y2 - t, x2 - r, y2, color);
		ctx.fill(x1, y1 + r, x1 + t, y2 - r, color);
		ctx.fill(x2 - t, y1 + r, x2, y2 - r, color);
		if (r > 0) corners(ctx, ring(r, Math.min(t, r)), x1, y1, x2, y2, r, color);
		m.popMatrix();
	}

	/** One-real-pixel horizontal line (for glass highlights). */
	public static void hairline(DrawContext ctx, float x1, float x2, float y, int color) {
		if (x2 <= x1) return;
		float s = scale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.scale(1f / s, 1f / s);
		int yy = Math.round(y * s);
		ctx.fill(Math.round(x1 * s), yy, Math.round(x2 * s), yy + 1, color);
		m.popMatrix();
	}

	/** Soft glow around a rounded rectangle: 4 corner quads + 4 stretched edge strips from one cached mask. */
	public static void glow(DrawContext ctx, float x, float y, float w, float h, int color, float strength, float radius) {
		int a = Math.round(150 * Math.max(0, Math.min(1, strength)));
		if (a <= 0 || w <= 0 || h <= 0) return;
		float s = scale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.scale(1f / s, 1f / s);
		int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
		int r = Math.min(Math.round(radius * s), Math.min(x2 - x1, y2 - y1) / 2);
		int g = Math.max(2, Math.round(5 * s));
		int c = a << 24 | (color & 0xFFFFFF);
		Identifier tex = glowMask(r, g);
		int k = r + g, t = k * 2;
		int ox1 = x1 - g, oy1 = y1 - g, ox2 = x2 + g, oy2 = y2 + g;
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox1, oy1, 0, 0, k, k, t, t, c);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox2 - k, oy1, k, 0, k, k, t, t, c);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox1, oy2 - k, 0, k, k, k, t, t, c);
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox2 - k, oy2 - k, k, k, k, k, t, t, c);
		int midW = (ox2 - k) - (ox1 + k), midH = (oy2 - k) - (oy1 + k);
		if (midW > 0) {
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox1 + k, oy1, k - 1, 0, midW, k, 1, k, t, t, c);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox1 + k, oy2 - k, k - 1, k, midW, k, 1, k, t, t, c);
		}
		if (midH > 0) {
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox1, oy1 + k, 0, k - 1, k, midH, k, 1, t, t, c);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, ox2 - k, oy1 + k, k, k - 1, k, midH, k, 1, t, t, c);
		}
		m.popMatrix();
	}

	/**
	 * "Liquid glass" surface: translucent body, glossy top, darker bottom, bright hairline rim and a specular glint.
	 * Looks best over a blurred background (menus); on the HUD it reads as clear glass.
	 */
	public static void liquidGlass(DrawContext ctx, float x, float y, float w, float h, float radius, float alpha, int tint) {
		int a = Math.round(255 * Math.min(1f, alpha));
		if (a <= 0) return;
		rect(ctx, x, y, w, h, Render.withAlpha(Render.lerpColor(0xFFFFFFFF, tint, 0.12f), Math.round(a * 0.13f)), radius);
		float inset = Math.min(radius, h / 2) * 0.7f;
		ctx.fillGradient(Math.round(x + inset), Math.round(y + 1), Math.round(x + w - inset), Math.round(y + h * 0.5f),
			Render.withAlpha(0xFFFFFF, Math.round(a * 0.16f)), 0x00FFFFFF);
		ctx.fillGradient(Math.round(x + inset), Math.round(y + h * 0.55f), Math.round(x + w - inset), Math.round(y + h - 1),
			0x00000000, Render.withAlpha(0x000000, Math.round(a * 0.10f)));
		outline(ctx, x, y, w, h, Render.withAlpha(0xFFFFFF, Math.round(a * 0.30f)), radius, 1);
		hairline(ctx, x + radius, x + w - radius, y + 1f / scale(), Render.withAlpha(0xFFFFFF, Math.round(a * 0.75f)));
		hairline(ctx, x + radius, x + w - radius, y + h - 2f / scale(), Render.withAlpha(0x000000, Math.round(a * 0.18f)));
		if (w > 24 && h > 10) {
			float gw = Math.min(w * 0.22f, 40), gh = Math.max(1.2f, Math.min(h * 0.12f, 3f));
			rect(ctx, x + radius * 0.8f + 2, y + 2, gw, gh, Render.withAlpha(0xFFFFFF, Math.round(a * 0.22f)), gh / 2);
		}
	}
}
