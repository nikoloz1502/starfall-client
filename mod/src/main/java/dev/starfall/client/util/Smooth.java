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
 * Anti-aliased rounded shapes & Apple iOS 26-style Liquid Glass surfaces at real pixel resolution.
 * Corners, rings, glows, and curved lens specular arcs are generated once per size and cached on GPU.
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

	/**
	 * Curved optical lens specular crescent mask for Liquid Glass corners:
	 * bright luminous arc concentrated near the diagonal rim of top-left and bottom-right corners.
	 */
	private static Identifier lensSpecMask(int r, int thick) {
		String key = "lens_spec_" + r + "_" + thick;
		Identifier cached = TEXTURES.get(key);
		if (cached != null) return cached;
		int size = r * 2;
		NativeImage image = new NativeImage(size, size, false);
		float c = size / 2f;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float dx = x + 0.5f - c, dy = y + 0.5f - c;
				float d = (float) Math.sqrt(dx * dx + dy * dy);
				float ringCov = clamp(Math.min(r - d + 0.5f, d - (r - thick) + 0.5f));
				if (ringCov <= 0f || d < 0.001f) {
					image.setColorArgb(x, y, 0);
					continue;
				}
				// Diagonal directional falloff: brightest along (-0.707, -0.707) and (+0.707, +0.707)
				float nx = dx / d, ny = dy / d;
				float diag = Math.abs(nx * 0.7071f + ny * 0.7071f);
				float radial = clamp((d - (r - thick)) / Math.max(1f, thick));
				// Peak slightly inside the rim for genuine curved glass refraction
				float sheen = (float) Math.pow(diag, 2.2) * (0.35f + 0.65f * radial);
				int a = Math.round(clamp(ringCov * sheen) * 255);
				image.setColorArgb(x, y, a << 24 | 0xFFFFFF);
			}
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

	/** One-real-pixel vertical line (for glass side highlights). */
	public static void vHairline(DrawContext ctx, float x, float y1, float y2, int color) {
		if (y2 <= y1) return;
		float s = scale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.scale(1f / s, 1f / s);
		int xx = Math.round(x * s);
		ctx.fill(xx, Math.round(y1 * s), xx + 1, Math.round(y2 * s), color);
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
	 * Authentic Apple iOS 26 Liquid Glass surface:
	 *  - Crystal-clear optical lens interior (lets background shine vibrantly through the center)
	 *  - Subtle dark outer refraction edge giving physical glass thickness
	 *  - Luminous inner specular rim + bright curved corner lens crescents (top-left & bottom-right)
	 *  - Delicate prismatic chromatic edge glint (warm amber top-left & cool cyan bottom-right)
	 */
	public static void liquidGlass(DrawContext ctx, float x, float y, float w, float h, float radius, float alpha, int tint) {
		int a = Math.round(255 * Math.min(1f, Math.max(0f, alpha)));
		if (a <= 0 || w <= 1 || h <= 1) return;
		float s = scale();
		float px = 1f / s;
		float r = Math.min(radius, Math.min(w, h) * 0.5f);

		// 1. Crystal-clear glass lens body (minimal milky haze so vivid background shows cleanly)
		int bodyCol = Render.lerpColor(0xFFFFFFFF, tint, 0.08f);
		rect(ctx, x, y, w, h, Render.withAlpha(bodyCol, Math.round(a * 0.09f)), r);

		// 2. Soft top specular sheen & subtle bottom caustic glow
		float inset = Math.min(r, h * 0.5f) * 0.65f;
		if (w - inset * 2 > 2 && h > 4) {
			ctx.fillGradient(Math.round(x + inset), Math.round(y + px), Math.round(x + w - inset), Math.round(y + Math.min(h * 0.38f, 18f)),
				Render.withAlpha(0xFFFFFF, Math.round(a * 0.22f)), 0x00FFFFFF);
			ctx.fillGradient(Math.round(x + inset), Math.round(y + h - Math.min(h * 0.32f, 14f)), Math.round(x + w - inset), Math.round(y + h - px),
				0x00FFFFFF, Render.withAlpha(0xDFF6FF, Math.round(a * 0.14f)));
		}

		// 3. Outer dark optical refraction edge (gives crisp 3D lens silhouette like iOS 26)
		outline(ctx, x - px, y - px, w + px * 2, h + px * 2, Render.withAlpha(0x06101E, Math.round(a * 0.28f)), r + px, 1);

		// 4. Inner bright refractive white rim + subtle chromatic dispersion edge
		outline(ctx, x, y, w, h, Render.withAlpha(0xFFFFFF, Math.round(a * 0.52f)), r, 1);
		if (w > 10 && h > 10) {
			// Prismatic dispersion: warm gold top edge & cool cyan lower/right rim
			hairline(ctx, x + r, x + w - r, y + px, Render.withAlpha(0xFFF6DC, Math.round(a * 0.85f)));
			hairline(ctx, x + r, x + w - r, y + h - px * 2, Render.withAlpha(0xB8F0FF, Math.round(a * 0.62f)));
			vHairline(ctx, x + px, y + r, y + h - r, Render.withAlpha(0xFFFFFF, Math.round(a * 0.42f)));
			vHairline(ctx, x + w - px * 2, y + r, y + h - r, Render.withAlpha(0xD4F6FF, Math.round(a * 0.36f)));
		}

		// 5. Curved specular corner lens crescents (signature iOS 26 top-left & bottom-right highlights)
		int rp = Math.min(Math.round(r * s), Math.min(Math.round(w * s), Math.round(h * s)) / 2);
		if (rp >= 3) {
			int thick = Math.max(2, Math.min(rp / 2, Math.round(2.4f * s)));
			Identifier specTex = lensSpecMask(rp, thick);
			int t = rp * 2;
			int x1 = Math.round(x * s), y1 = Math.round(y * s), x2 = Math.round((x + w) * s), y2 = Math.round((y + h) * s);
			int hiTopLeft = Render.withAlpha(0xFFFFFF, Math.round(a * 0.92f));
			int hiBotRight = Render.withAlpha(0xE8FAFF, Math.round(a * 0.82f));
			int hiAccent = Render.withAlpha(0xFFF0D0, Math.round(a * 0.45f));
			var m = ctx.getMatrices();
			m.pushMatrix();
			m.scale(1f / s, 1f / s);
			// Top-left luminous crescent
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, specTex, x1, y1, 0, 0, rp, rp, t, t, hiTopLeft);
			// Bottom-right luminous crescent
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, specTex, x2 - rp, y2 - rp, rp, rp, rp, rp, t, t, hiBotRight);
			// Subtle opposite corner refraction catch
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, specTex, x2 - rp, y1, rp, 0, rp, rp, t, t, hiAccent);
			ctx.drawTexture(RenderPipelines.GUI_TEXTURED, specTex, x1, y2 - rp, 0, rp, rp, rp, t, t, hiAccent);
			m.popMatrix();
		}
	}

	/**
	 * Fluid morphing Liquid Glass pill (used for sliding active tabs, buttons, and hotbar selector):
	 * stretches subtly along motion delta and intensifies specular brilliance while gliding.
	 */
	public static void liquidGlassPill(DrawContext ctx, float x, float y, float w, float h, float radius, float alpha, int tint, float motion) {
		float m = Math.min(1f, Math.abs(motion));
		float padX = m * 2.2f;
		float padY = -m * 0.6f;
		float dx = x - padX * 0.5f;
		float dy = y - padY * 0.5f;
		float dw = w + padX;
		float dh = Math.max(4f, h + padY);
		// Subtle accent refraction glow inside active liquid pill
		rect(ctx, dx, dy, dw, dh, Render.withAlpha(tint, Math.round(255 * Math.min(1f, alpha) * (0.20f + m * 0.14f))), radius);
		liquidGlass(ctx, dx, dy, dw, dh, radius, Math.min(1f, alpha * (1.05f + m * 0.25f)), tint);
	}
}
