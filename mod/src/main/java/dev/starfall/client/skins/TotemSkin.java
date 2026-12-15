package dev.starfall.client.skins;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;

import java.io.InputStream;

/**
 * The "My skin" totem: a small 3D player (models/item/skin/totem_self*.json) textured with your own Minecraft skin.
 * The skin is copied straight into the item atlas over the placeholder sprite starfall:item/skin/totem_self_skin, so
 * only totems that use that model (yours) show it.
 */
public final class TotemSkin {
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("starfall");
	private static final Identifier SPRITE = Identifier.of("starfall", "item/skin/totem_self_skin");
	private static boolean slim;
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
			if (sprite.getContents().getWidth() != 64 || sprite.getContents().getHeight() != 64) return;
			var skinTextures = mc.player.getSkin();
			Identifier skin = skinTextures.body().texturePath();
			slim = skinTextures.model() == PlayerSkinType.SLIM;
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
			try (NativeImage f = build(src)) {
				upload(gpu, f, sprite);
			} finally {
				if (own) src.close();
			}
			done = key;
		} catch (Throwable e) {
			LOG.warn("Starfall: totem skin failed: {}", e.toString());
			wait = 200;
		}
	}

	private static void upload(GpuTexture gpu, NativeImage img, Sprite sprite) {
		var enc = RenderSystem.getDevice().createCommandEncoder();
		int size = img.getWidth();
		enc.writeToTexture(gpu, img, 0, 0, sprite.getX(), sprite.getY(), size, size, 0, 0);
		for (int l = 1; l < gpu.getMipLevels() && (size >> l) > 0; l++) {
			try (NativeImage mip = downscale(img, size >> l)) {
				enc.writeToTexture(gpu, mip, l, 0, sprite.getX() >> l, sprite.getY() >> l, size >> l, size >> l, 0, 0);
			}
		}
	}

	/** Forces a repaint (after the skin changes or the option is turned on). */
	public static void refresh() {
		done = "";
		wait = 0;
	}

	/** True when your skin has slim (3 pixel) arms: the totem then uses its slim model. */
	public static boolean slim() {
		return slim;
	}

	// base parts of a 64x64 skin (x, y, w, h): drawn opaque, like the game does
	private static final int[][] BASE = {{0, 0, 32, 16}, {16, 16, 24, 16}, {40, 16, 16, 16}, {0, 16, 16, 16}, {16, 48, 16, 16}, {32, 48, 16, 16}};

	/** The skin as a 64x64 image: HD skins are scaled down, old 64x32 skins get their left arm and leg from the right ones. */
	static NativeImage build(NativeImage s) {
		int k = Math.max(1, s.getWidth() / 64);
		boolean old = s.getHeight() * 2 == s.getWidth();
		NativeImage t = new NativeImage(64, 64, true);
		for (int y = 0; y < 64; y++)
			for (int x = 0; x < 64; x++) {
				int sx = x, sy = y;
				if (old && y >= 32) {
					if (x >= 16 && x < 32 && y >= 48) { sx = x - 16; sy = y - 32; }        // left leg <- right leg
					else if (x >= 32 && x < 48 && y >= 48) { sx = x + 8; sy = y - 32; }   // left arm <- right arm
					else { t.setColorArgb(x, y, 0); continue; }
				}
				t.setColorArgb(x, y, s.getColorArgb(sx * k, sy * k));
			}
		for (int[] r : BASE)
			for (int y = r[1]; y < r[1] + r[3]; y++)
				for (int x = r[0]; x < r[0] + r[2]; x++) t.setColorArgb(x, y, t.getColorArgb(x, y) | 0xFF000000);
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
