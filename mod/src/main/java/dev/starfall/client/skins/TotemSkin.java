package dev.starfall.client.skins;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;

import java.io.InputStream;

/**
 * The "My skin" totem: a little figure built from your own Minecraft skin. It is painted straight into the item atlas
 * over the placeholder sprite starfall:item/skin/totem_self, so only totems that use that model (yours) show it.
 */
public final class TotemSkin {
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("starfall");
	private static final Identifier SPRITE = Identifier.of("starfall", "item/skin/totem_self");
	private static String done = "";
	private static int wait;

	private TotemSkin() {
	}

	public static void tick(MinecraftClient mc) {
		if (mc.player == null || --wait > 0) return;
		wait = 20;
		if (!"self".equals(WeaponSkins.chosen(WeaponSkins.Kind.TOTEM, ""))) return;
		try {
			SpriteAtlasTexture atlas = mc.getAtlasManager().getAtlasTexture(Atlases.ITEMS);
			Sprite sprite = atlas.getSprite(SPRITE);
			if (sprite == null || !sprite.getContents().getId().equals(SPRITE)) return;
			Identifier skin = mc.player.getSkin().body().texturePath();
			GpuTexture gpu = atlas.getGlTexture();
			String key = skin + "|" + System.identityHashCode(gpu) + "|" + sprite.getX() + "," + sprite.getY();
			if (key.equals(done)) return;
			NativeImage src = null;
			boolean own = false;
			AbstractTexture t = mc.getTextureManager().getTexture(skin);
			if (t instanceof NativeImageBackedTexture n) src = n.getImage();
			if (src == null) {
				try (InputStream in = mc.getResourceManager().open(skin)) {
					src = NativeImage.read(in);
					own = true;
				}
			}
			if (src == null) return;
			try (NativeImage totem = build(src)) {
				var enc = RenderSystem.getDevice().createCommandEncoder();
				int levels = gpu.getMipLevels();
				enc.writeToTexture(gpu, totem, 0, 0, sprite.getX(), sprite.getY(), 16, 16, 0, 0);
				for (int l = 1; l < levels && (16 >> l) > 0; l++) {
					try (NativeImage mip = downscale(totem, 16 >> l)) {
						enc.writeToTexture(gpu, mip, l, 0, sprite.getX() >> l, sprite.getY() >> l, 16 >> l, 16 >> l, 0, 0);
					}
				}
			} finally {
				if (own) src.close();
			}
			done = key;
		} catch (Throwable e) {
			LOG.warn("Starfall: totem skin failed: {}", e.toString());
			wait = 200;
		}
	}

	/** Forces a repaint (after the skin changes or the option is turned on). */
	public static void refresh() {
		done = "";
		wait = 0;
	}

	private static int px(NativeImage s, int x, int y, int ox, int oy) {
		int base = s.getColorArgb(x, y);
		if (ox >= 0 && oy >= 0 && ox < s.getWidth() && oy < s.getHeight()) {
			int o = s.getColorArgb(ox, oy);
			if ((o >>> 24) > 128) return o | 0xFF000000;
		}
		return base | 0xFF000000;
	}

	/** Head on top, body, arms out to the sides and short legs, like a classic totem. */
	static NativeImage build(NativeImage s) {
		boolean wide = s.getHeight() >= 64;
		NativeImage t = new NativeImage(16, 16, true);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) t.setColorArgb(x, y, 0);
		for (int j = 0; j < 8; j++)
			for (int i = 0; i < 8; i++) t.setColorArgb(4 + i, j, px(s, 8 + i, 8 + j, 40 + i, 8 + j));
		for (int j = 0; j < 6; j++)
			for (int i = 0; i < 8; i++) t.setColorArgb(4 + i, 8 + j, px(s, 20 + i, 20 + 2 * j, wide ? 20 + i : -1, wide ? 36 + 2 * j : -1));
		for (int j = 0; j < 5; j++)
			for (int i = 0; i < 2; i++) {
				t.setColorArgb(2 + i, 8 + j, px(s, 45 + i, 20 + 2 * j, wide ? 45 + i : -1, wide ? 36 + 2 * j : -1));
				t.setColorArgb(12 + i, 8 + j, wide ? px(s, 37 + i, 52 + 2 * j, 53 + i, 52 + 2 * j) : px(s, 46 - i, 20 + 2 * j, -1, -1));
			}
		for (int j = 0; j < 2; j++)
			for (int i = 0; i < 4; i++) {
				t.setColorArgb(4 + i, 14 + j, px(s, 4 + i, 26 + 4 * j, wide ? 4 + i : -1, wide ? 42 + 4 * j : -1));
				t.setColorArgb(8 + i, 14 + j, wide ? px(s, 20 + i, 58 + 4 * j, 4 + i, 58 + 4 * j) : px(s, 7 - i, 26 + 4 * j, -1, -1));
			}
		return t;
	}

	private static NativeImage downscale(NativeImage src, int size) {
		NativeImage out = new NativeImage(size, size, true);
		int k = src.getWidth() / size;
		for (int y = 0; y < size; y++)
			for (int x = 0; x < size; x++) {
				int a = 0, r = 0, g = 0, b = 0, n = 0;
				for (int j = 0; j < k; j++)
					for (int i = 0; i < k; i++) {
						int c = src.getColorArgb(x * k + i, y * k + j);
						int ca = c >>> 24;
						a += ca;
						if (ca > 0) {
							r += (c >> 16) & 255;
							g += (c >> 8) & 255;
							b += c & 255;
							n++;
						}
					}
				out.setColorArgb(x, y, n == 0 ? 0 : (a / (k * k)) << 24 | (r / n) << 16 | (g / n) << 8 | (b / n));
			}
		return out;
	}
}
