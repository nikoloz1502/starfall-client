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
 * The "My skin" totem: a little figure built from your own Minecraft skin. It is painted straight into the item atlas
 * over the placeholder sprite starfall:item/skin/totem_self, so only totems that use that model (yours) show it.
 */
public final class TotemSkin {
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("starfall");
	private static final Identifier SPRITE = Identifier.of("starfall", "item/skin/totem_self");
	private static final Identifier SPRITE_BACK = Identifier.of("starfall", "item/skin/totem_self_back");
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
			Sprite front = atlas.getSprite(SPRITE), back = atlas.getSprite(SPRITE_BACK);
			if (front == null || back == null || !front.getContents().getId().equals(SPRITE) || !back.getContents().getId().equals(SPRITE_BACK)) return;
			int size = front.getContents().getWidth();
			if (size != 32 || back.getContents().getWidth() != 32) return;
			var skinTextures = mc.player.getSkin();
			Identifier skin = skinTextures.body().texturePath();
			boolean slim = skinTextures.model() == PlayerSkinType.SLIM;
			GpuTexture gpu = atlas.getGlTexture();
			String key = skin + "|" + slim + "|" + System.identityHashCode(gpu) + "|" + front.getX() + "," + front.getY() + "|" + back.getX() + "," + back.getY();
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
			try (NativeImage f = build(src, slim, false); NativeImage b = build(src, slim, true)) {
				upload(gpu, f, front);
				upload(gpu, b, back);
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

	private static int px(NativeImage s, int x, int y, int ox, int oy) {
		int base = s.getColorArgb(x, y);
		if (ox >= 0 && oy >= 0 && ox < s.getWidth() && oy < s.getHeight()) {
			int o = s.getColorArgb(ox, oy);
			if ((o >>> 24) > 128) return o | 0xFF000000;
		}
		return base | 0xFF000000;
	}

	/** Copies a w x h face of the skin (plus its outer layer, if any) to (dx, dy), optionally mirrored. */
	private static void face(NativeImage t, NativeImage s, int dx, int dy, int w, int h, int u, int v, int ou, int ov, boolean mirror) {
		for (int j = 0; j < h; j++)
			for (int i = 0; i < w; i++) {
				int si = mirror ? w - 1 - i : i;
				t.setColorArgb(dx + i, dy + j, px(s, u + si, v + j, ou < 0 ? -1 : ou + si, ov < 0 ? -1 : ov + j));
			}
	}

	/**
	 * The player at real proportions on a 32x32 picture: head 8, body 12, legs 12, arms down to the hands.
	 * back = the figure seen from behind (for the other side of the totem).
	 */
	static NativeImage build(NativeImage s, boolean slim, boolean back) {
		boolean wide = s.getHeight() >= 64;
		int aw = slim ? 3 : 4;
		int x0 = (32 - (2 * aw + 8)) / 2, bx = x0 + aw;
		NativeImage t = new NativeImage(32, 32, true);
		for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) t.setColorArgb(x, y, 0);
		if (!back) {
			face(t, s, bx, 0, 8, 8, 8, 8, 40, 8, false);                                   // head + hat
			face(t, s, bx, 8, 8, 12, 20, 20, wide ? 20 : -1, 36, false);                   // body + jacket
			face(t, s, x0, 8, aw, 12, 44, 20, wide ? 44 : -1, 36, false);                  // right arm (viewer's left)
			if (wide) face(t, s, bx + 8, 8, aw, 12, 36, 52, 52, 52, false);                 // left arm
			else face(t, s, bx + 8, 8, aw, 12, 44, 20, -1, -1, true);
			face(t, s, bx, 20, 4, 12, 4, 20, wide ? 4 : -1, 36, false);                    // right leg
			if (wide) face(t, s, bx + 4, 20, 4, 12, 20, 52, 4, 52, false);                  // left leg
			else face(t, s, bx + 4, 20, 4, 12, 4, 20, -1, -1, true);
		} else {
			face(t, s, bx, 0, 8, 8, 24, 8, 56, 8, false);
			face(t, s, bx, 8, 8, 12, 32, 20, wide ? 32 : -1, 36, false);
			// seen from behind the left arm and leg are on the viewer's left
			if (wide) face(t, s, x0, 8, aw, 12, 40 + aw, 52, 56 + aw, 52, false);
			else face(t, s, x0, 8, aw, 12, 48 + aw, 20, -1, -1, true);
			face(t, s, bx + 8, 8, aw, 12, 48 + aw, 20, wide ? 48 + aw : -1, 36, false);
			if (wide) face(t, s, bx, 20, 4, 12, 28, 52, 12, 52, false);
			else face(t, s, bx, 20, 4, 12, 12, 20, -1, -1, true);
			face(t, s, bx + 4, 20, 4, 12, 12, 20, wide ? 12 : -1, 36, false);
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
