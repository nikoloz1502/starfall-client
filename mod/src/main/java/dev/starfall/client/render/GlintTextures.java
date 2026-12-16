package dev.starfall.client.render;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.GlintModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;

/**
 * Generates recolored dynamic copies of Minecraft's enchanted_glint_item and enchanted_glint_entity textures
 * so every enchanted item, armor piece, shield and trident shimmers in the user's chosen colour.
 */
public final class GlintTextures {
	private static final class Slot {
		final Identifier vanillaId;
		final String name;
		float[] lum;
		int w, h;
		NativeImageBackedTexture tex;
		int lastKey = Integer.MIN_VALUE;
		long lastUpdateMs;

		Slot(Identifier vanillaId, String name) {
			this.vanillaId = vanillaId;
			this.name = name;
		}

		boolean ensureBase() {
			if (lum != null) return true;
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc == null || mc.getResourceManager() == null) return false;
			try (InputStream in = mc.getResourceManager().open(vanillaId);
			     NativeImage src = NativeImage.read(in)) {
				w = src.getWidth();
				h = src.getHeight();
				lum = new float[w * h];
				float maxLum = 0.001f;
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						int argb = src.getColorArgb(x, y);
						int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
						// vanilla glint is strongly purple (high R & B, lower G): take perceptual max so recolor is crisp
						float l = (0.38f * r + 0.24f * g + 0.38f * b) / 255f;
						lum[y * w + x] = l;
						if (l > maxLum) maxLum = l;
					}
				}
				float norm = maxLum > 0.1f ? 1f / maxLum : 1f;
				for (int i = 0; i < lum.length; i++) lum[i] = Math.min(1f, lum[i] * norm);
			} catch (Throwable e) {
				// Procedural seamless diagonal shimmer fallback
				w = h = 64;
				lum = new float[w * h];
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						double u = x * Math.PI * 2 / w, v = y * Math.PI * 2 / h;
						double val = 0.5 + 0.35 * Math.sin(u * 2 + v * 2) + 0.15 * Math.cos(u * 4 - v * 3);
						lum[y * w + x] = (float) Math.max(0, Math.min(1, val * val));
					}
				}
			}
			tex = new NativeImageBackedTexture(() -> "starfall_" + name, new NativeImage(w, h, false));
			return true;
		}

		@Nullable
		AbstractTexture resolve(GlintModule m) {
			if (!ensureBase() || tex == null) return null;
			long now = System.currentTimeMillis();
			boolean animated = m.mode.is(3) || m.mode.is(4);
			if (animated && now - lastUpdateMs < 45L && lastKey != Integer.MIN_VALUE) {
				return tex;
			}
			int rgb = m.targetRgb() & 0xFFFFFF;
			int bright = Math.round(m.brightness.getFloat());
			int key = (rgb << 8) ^ bright;
			if (key != lastKey) {
				lastKey = key;
				lastUpdateMs = now;
				NativeImage img = tex.getImage();
				if (img != null) {
					float br = (rgb >> 16 & 255) / 255f;
					float bg = (rgb >> 8 & 255) / 255f;
					float bb = (rgb & 255) / 255f;
					float scale = bright / 100f;
					for (int y = 0; y < h; y++) {
						int row = y * w;
						for (int x = 0; x < w; x++) {
							float l = lum[row + x] * scale;
							// bright peaks slightly shift towards white for sparkling sheen
							float hot = Math.max(0f, l - 0.85f) * 0.55f;
							int r = Math.min(255, Math.round((br * l + hot) * 255f));
							int g = Math.min(255, Math.round((bg * l + hot) * 255f));
							int b = Math.min(255, Math.round((bb * l + hot) * 255f));
							img.setColorArgb(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
						}
					}
					tex.upload();
				}
			}
			return tex;
		}
	}

	private static final Slot ITEM = new Slot(ItemRenderer.ITEM_ENCHANTMENT_GLINT, "glint_item");
	private static final Slot ENTITY = new Slot(ItemRenderer.ENTITY_ENCHANTMENT_GLINT, "glint_entity");

	private GlintTextures() {
	}

	@Nullable
	public static AbstractTexture get(Identifier id) {
		GlintModule m = ModuleManager.GLINT;
		if (m == null || !m.isEnabled() || id == null) return null;
		if (id.equals(ItemRenderer.ITEM_ENCHANTMENT_GLINT)) return ITEM.resolve(m);
		if (id.equals(ItemRenderer.ENTITY_ENCHANTMENT_GLINT)) return ENTITY.resolve(m);
		return null;
	}
}
