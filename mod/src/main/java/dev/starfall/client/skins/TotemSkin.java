package dev.starfall.client.skins;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.ReloadableTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * The "My skin" totem: a small 3D player (models/item/skin/totem_self*.json) textured with your own Minecraft skin.
 * Supports online Mojang skins, default skins, HD skins, legacy 64x32 skins, and offline Starfall skins cleanly.
 */
public final class TotemSkin {
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("starfall");
	private static final Identifier SPRITE = Identifier.of("starfall", "item/skin/totem_self_skin");
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
	private static boolean slim;
	private static String done = "";
	private static int wait;
	private static volatile NativeImage downloaded;
	private static volatile String downloadingUrl = "";

	private TotemSkin() {
	}

	public static void tick(MinecraftClient mc) {
		if (mc.player == null || --wait > 0) return;
		wait = 15;
		if (!"self".equals(WeaponSkins.chosen(WeaponSkins.Kind.TOTEM, ""))) return;
		try {
			SpriteAtlasTexture atlas = mc.getAtlasManager().getAtlasTexture(Atlases.ITEMS);
			Sprite sprite = atlas.getSprite(SPRITE);
			if (sprite == null || !sprite.getContents().getId().equals(SPRITE)) return;
			if (sprite.getContents().getWidth() != 64 || sprite.getContents().getHeight() != 64) return;

			var skinTextures = mc.player.getSkin();
			var bodyAsset = skinTextures.body();
			Identifier skin = bodyAsset.texturePath();
			slim = skinTextures.model() == PlayerSkinType.SLIM;
			GpuTexture gpu = atlas.getGlTexture();

			String url = bodyAsset instanceof AssetInfo.SkinAssetInfo sai ? sai.url() : "";
			AbstractTexture tex = mc.getTextureManager().getTexture(skin);
			int imgHash = tex instanceof NativeImageBackedTexture nb && nb.getImage() != null ? System.identityHashCode(nb.getImage()) : 0;
			String key = skin + "|" + url + "|" + imgHash + "|" + System.identityHashCode(gpu) + "|" + sprite.getX() + "," + sprite.getY();
			if (key.equals(done)) return;

			NativeImage src = null;
			boolean own = false;

			// 1. Direct CPU-backed texture (offline Starfall skins & downloaded Mojang textures)
			AbstractTexture t = tex;
			if (t instanceof NativeImageBackedTexture n) {
				src = n.getImage();
			}
			// 2. ReloadableTexture (e.g. built-in Steve/Alex/etc.)
			if (src == null && t instanceof ReloadableTexture rt) {
				try {
					var contents = rt.loadContents(mc.getResourceManager());
					if (contents != null) {
						src = contents.image();
						own = true;
					}
				} catch (Throwable ignored) {
				}
			}
			// 3. ResourceManager fallback
			if (src == null) {
				try (InputStream in = mc.getResourceManager().open(skin)) {
					src = NativeImage.read(in);
					own = true;
				} catch (Throwable ignored) {
				}
			}
			// 4. Async Mojang skin URL download fallback (if texture wasn't readable locally)
			if (src == null && !url.isEmpty()) {
				if (downloaded != null && url.equals(downloadingUrl)) {
					src = downloaded;
					downloaded = null;
					own = true;
				} else if (!url.equals(downloadingUrl)) {
					downloadingUrl = url;
					String fetchUrl = url;
					java.util.concurrent.CompletableFuture.runAsync(() -> {
						try {
							var req = HttpRequest.newBuilder(URI.create(fetchUrl)).timeout(Duration.ofSeconds(8)).GET().build();
							var resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
							if (resp.statusCode() == 200) {
								try (InputStream in = resp.body()) {
									downloaded = NativeImage.read(in);
								}
							}
						} catch (Throwable ignored) {
						}
					});
					return;
				} else {
					return;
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
			wait = 120;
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
		downloadingUrl = "";
		wait = 0;
	}

	/** True when your skin has slim (3 pixel) arms: the totem then uses its slim model. */
	public static boolean slim() {
		return slim;
	}

	// Base opaque regions of a 64x64 player skin
	private static final int[][] BASE = {
		{0, 0, 32, 16},   // head
		{16, 16, 24, 16}, // body
		{40, 16, 16, 16}, // right arm
		{0, 16, 16, 16},  // right leg
		{16, 48, 16, 16}, // left leg
		{32, 48, 16, 16}  // left arm
	};

	// Overlay -> base pairs (ox, oy, bx, by, w, h) so semi-transparent details blend cleanly and never produce dark fringes
	private static final int[][] OVERLAYS = {
		{32, 0, 0, 0, 32, 16},    // hat -> head
		{16, 32, 16, 16, 24, 16}, // jacket -> body
		{40, 32, 40, 16, 16, 16}, // right sleeve -> right arm
		{0, 32, 0, 16, 16, 16},   // right pants -> right leg
		{0, 48, 16, 48, 16, 16},  // left pants -> left leg
		{48, 48, 32, 48, 16, 16}  // left sleeve -> left arm
	};

	/**
	 * Produces a crisp 64x64 skin atlas image suitable for Minecraft's cutout item renderer:
	 *  - Properly downscales HD skins (128x128+) with box averaging
	 *  - Handles legacy 64x32 skins cleanly
	 *  - Forces opaque base regions and clean alpha-cutout overlays (eliminating black fringes / transparent holes)
	 */
	static NativeImage build(NativeImage s) {
		int sw = s.getWidth(), sh = s.getHeight();
		int k = Math.max(1, sw / 64);
		boolean old = sh * 2 == sw;
		NativeImage t = new NativeImage(64, 64, true);

		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				int sx = x, sy = y;
				if (old && y >= 32) {
					if (x >= 16 && x < 32 && y >= 48) {
						sx = x - 16;
						sy = y - 32;
					} else if (x >= 32 && x < 48 && y >= 48) {
						sx = x + 8;
						sy = y - 32;
					} else {
						t.setColorArgb(x, y, 0);
						continue;
					}
				}
				int c = sampleBlock(s, sx * k, sy * k, k);
				t.setColorArgb(x, y, c);
			}
		}

		// Ensure base parts are always fully opaque (alpha = 255)
		for (int[] r : BASE) {
			for (int y = r[1]; y < r[1] + r[3]; y++) {
				for (int x = r[0]; x < r[0] + r[2]; x++) {
					int c = t.getColorArgb(x, y);
					t.setColorArgb(x, y, (c & 0x00FFFFFF) | 0xFF000000);
				}
			}
		}

		// Clean overlay regions: alpha-blend semi-transparent overlay pixels over base & crisp-cutout overlay pixels
		for (int[] o : OVERLAYS) {
			int ox = o[0], oy = o[1], bx = o[2], by = o[3], w = o[4], h = o[5];
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int oc = t.getColorArgb(ox + x, oy + y);
					int oa = (oc >>> 24) & 255;
					if (oa < 128) {
						// Clear invisible pixels completely to transparent 0 so mipmaps never bleed garbage RGB
						t.setColorArgb(ox + x, oy + y, 0);
					} else if (oa < 255) {
						// Blend semi-transparent overlay pixel against underlying base pixel so cutout renders smoothly
						int bc = t.getColorArgb(bx + x, by + y);
						float a = oa / 255f;
						int r = Math.round(((oc >> 16) & 255) * a + ((bc >> 16) & 255) * (1f - a));
						int g = Math.round(((oc >> 8) & 255) * a + ((bc >> 8) & 255) * (1f - a));
						int b = Math.round((oc & 255) * a + (bc & 255) * (1f - a));
						t.setColorArgb(ox + x, oy + y, 0xFF000000 | (r << 16) | (g << 8) | b);
					}
				}
			}
		}
		return t;
	}

	private static int sampleBlock(NativeImage s, int x0, int y0, int k) {
		if (k <= 1) return s.getColorArgb(Math.min(x0, s.getWidth() - 1), Math.min(y0, s.getHeight() - 1));
		int a = 0, r = 0, g = 0, b = 0, n = 0;
		for (int dy = 0; dy < k; dy++) {
			int yy = Math.min(y0 + dy, s.getHeight() - 1);
			for (int dx = 0; dx < k; dx++) {
				int xx = Math.min(x0 + dx, s.getWidth() - 1);
				int c = s.getColorArgb(xx, yy);
				int ca = (c >>> 24) & 255;
				a += ca;
				if (ca > 0) {
					r += (c >> 16) & 255;
					g += (c >> 8) & 255;
					b += c & 255;
					n++;
				}
			}
		}
		return n == 0 ? 0 : ((a / (k * k)) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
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
