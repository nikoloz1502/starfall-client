package dev.starfall.client.skins;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * User-drawn custom pixel-art Shield skin (12x22 front face) saved to config/starfall/custom_shield.png
 * and uploaded live into Minecraft's ITEMS sprite atlas (starfall:item/skin/shield_custom) without a resource reload!
 */
public final class CustomShieldSkin {
	private static final Logger LOG = LoggerFactory.getLogger("starfall");
	public static final int W = 12;
	public static final int H = 22;
	private static final Identifier SPRITE = Identifier.of("starfall", "item/skin/shield_custom");
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("custom_shield.png");

	private static final int[] PIXELS = new int[W * H];
	private static boolean loaded;
	private static int version = 1;
	private static String uploadedKey = "";
	private static int wait;

	private CustomShieldSkin() {
	}

	private static void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		if (Files.isRegularFile(FILE)) {
			try {
				BufferedImage bi = ImageIO.read(FILE.toFile());
				if (bi != null && bi.getWidth() >= W && bi.getHeight() >= H) {
					for (int y = 0; y < H; y++) {
						for (int x = 0; x < W; x++) {
							PIXELS[y * W + x] = (bi.getRGB(x, y) & 0x00FFFFFF) | 0xFF000000;
						}
					}
					return;
				}
			} catch (Throwable ex) {
				LOG.warn("Starfall custom shield load failed: {}", ex.toString());
			}
		}
		applyStarfallPreset(PIXELS);
	}

	public static int[] copyPixels() {
		ensureLoaded();
		return Arrays.copyOf(PIXELS, PIXELS.length);
	}

	public static void savePixels(int[] next) {
		ensureLoaded();
		if (next == null || next.length != W * H) return;
		for (int i = 0; i < PIXELS.length; i++) {
			PIXELS[i] = (next[i] & 0x00FFFFFF) | 0xFF000000;
		}
		version++;
		uploadedKey = "";
		wait = 0;
		try {
			Files.createDirectories(FILE.getParent());
			BufferedImage bi = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < H; y++) {
				for (int x = 0; x < W; x++) {
					bi.setRGB(x, y, PIXELS[y * W + x]);
				}
			}
			ImageIO.write(bi, "png", FILE.toFile());
		} catch (Throwable ex) {
			LOG.warn("Starfall custom shield save failed: {}", ex.toString());
		}
	}

	public static void refresh() {
		uploadedKey = "";
		wait = 0;
	}

	/** Default Starfall starry crest template. */
	public static void applyStarfallPreset(int[] out) {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				boolean edge = x == 0 || x == W - 1 || y == 0 || y == H - 1;
				int bg = edge ? 0xFF5D76A8 : ((y < 11) ? 0xFF15203B : 0xFF1B2B4F);
				out[y * W + x] = bg;
			}
		}
		// Golden-cyan Starfall emblem in center
		int[][] star = {
			{5, 6}, {6, 6}, {5, 7}, {6, 7},
			{4, 8}, {5, 8}, {6, 8}, {7, 8},
			{2, 9}, {3, 9}, {4, 9}, {5, 9}, {6, 9}, {7, 9}, {8, 9}, {9, 9},
			{3, 10}, {4, 10}, {5, 10}, {6, 10}, {7, 10}, {8, 10},
			{4, 11}, {5, 11}, {6, 11}, {7, 11},
			{5, 12}, {6, 12}, {5, 13}, {6, 13}
		};
		for (int[] p : star) out[p[1] * W + p[0]] = 0xFF7CE8FF;
		out[9 * W + 5] = 0xFFFFFFFF;
		out[9 * W + 6] = 0xFFFFFFFF;
		out[10 * W + 5] = 0xFFFFFFFF;
		out[10 * W + 6] = 0xFFFFFFFF;
	}

	public static void applyKnightPreset(int[] out) {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				boolean border = x == 0 || x == W - 1 || y == 0 || y == H - 1;
				boolean cross = (x == 5 || x == 6) || (y == 7 || y == 8);
				out[y * W + x] = border ? 0xFFB8C2D1 : (cross ? 0xFFF2C94C : 0xFFA61C2E);
			}
		}
	}

	public static void applyWinterTreePreset(int[] out) {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				boolean border = x == 0 || x == W - 1 || y == 0 || y == H - 1;
				out[y * W + x] = border ? 0xFFD9F3FF : (y < 16 ? 0xFF153257 : 0xFFE8F6FF);
			}
		}
		// Christmas tree + star + ornaments
		out[3 * W + 5] = 0xFFFFE156;
		out[3 * W + 6] = 0xFFFFE156;
		for (int row = 0; row < 10; row++) {
			int half = 1 + row / 2;
			int yy = 4 + row;
			for (int xx = Math.max(1, 5 - half); xx <= Math.min(W - 2, 6 + half); xx++) {
				out[yy * W + xx] = ((xx + yy) % 2 == 0) ? 0xFF1E7E42 : 0xFF289652;
			}
		}
		out[14 * W + 5] = 0xFF6B4226;
		out[14 * W + 6] = 0xFF6B4226;
		out[15 * W + 5] = 0xFF6B4226;
		out[15 * W + 6] = 0xFF6B4226;
		out[6 * W + 5] = 0xFFFF4D5A;
		out[8 * W + 7] = 0xFFFFD84D;
		out[10 * W + 4] = 0xFF5CE1FF;
		out[12 * W + 6] = 0xFFFF4D5A;
		out[12 * W + 8] = 0xFFFFD84D;
	}

	public static void applyCreeperPreset(int[] out) {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				boolean border = x == 0 || x == W - 1 || y == 0 || y == H - 1;
				int shade = ((x * 7 + y * 13) % 3 == 0) ? 0xFF4CA844 : (((x + y) % 2 == 0) ? 0xFF59BA4F : 0xFF3E9438);
				out[y * W + x] = border ? 0xFF2E6B2B : shade;
			}
		}
		int blk = 0xFF101810;
		for (int y = 6; y <= 8; y++) {
			out[y * W + 2] = blk; out[y * W + 3] = blk;
			out[y * W + 8] = blk; out[y * W + 9] = blk;
		}
		for (int y = 9; y <= 13; y++) {
			out[y * W + 5] = blk; out[y * W + 6] = blk;
		}
		for (int y = 11; y <= 15; y++) {
			out[y * W + 3] = blk; out[y * W + 4] = blk;
			out[y * W + 7] = blk; out[y * W + 8] = blk;
		}
		out[14 * W + 5] = out[14 * W + 6] = 0xFF4CA844;
		out[15 * W + 5] = out[15 * W + 6] = 0xFF4CA844;
	}

	public static void tick(MinecraftClient mc) {
		if (mc == null || mc.getAtlasManager() == null) return;
		if (--wait > 0) return;
		wait = 15;
		ensureLoaded();
		try {
			SpriteAtlasTexture atlas = mc.getAtlasManager().getAtlasTexture(Atlases.ITEMS);
			Sprite sprite = atlas.getSprite(SPRITE);
			if (sprite == null || !sprite.getContents().getId().equals(SPRITE)) return;
			if (sprite.getContents().getWidth() != 64 || sprite.getContents().getHeight() != 64) return;
			GpuTexture gpu = atlas.getGlTexture();
			String key = version + "|" + System.identityHashCode(gpu) + "|" + sprite.getX() + "," + sprite.getY();
			if (key.equals(uploadedKey)) return;

			try (NativeImage img = buildAtlasImage()) {
				upload(gpu, img, sprite);
			}
			uploadedKey = key;
		} catch (Throwable ex) {
			LOG.warn("Starfall custom shield atlas upload failed: {}", ex.toString());
			wait = 120;
		}
	}

	private static NativeImage buildAtlasImage() {
		NativeImage img = new NativeImage(64, 64, true);
		// Clear transparent
		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				img.setColorArgb(x, y, 0);
			}
		}

		// 1. Front face: (1..12, 1..22) = user's 12x22 pixel art!
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				img.setColorArgb(1 + x, 1 + y, PIXELS[y * W + x]);
			}
		}

		// 2. Side edges inherit darkened edge colors of the user's drawing so the rim looks seamless!
		for (int y = 0; y < H; y++) {
			img.setColorArgb(0, 1 + y, darken(PIXELS[y * W], 0.72f));
			img.setColorArgb(13, 1 + y, darken(PIXELS[y * W + (W - 1)], 0.72f));
		}
		for (int x = 0; x < W; x++) {
			img.setColorArgb(1 + x, 0, darken(PIXELS[x], 0.76f));
			img.setColorArgb(13 + x, 0, darken(PIXELS[(H - 1) * W + x], 0.65f));
		}

		// 3. Back face (14..25, 1..22): classic warm shield timber planks with subtle frame
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				boolean rim = x == 0 || x == W - 1 || y == 0 || y == H - 1;
				int plank = ((x / 3) % 2 == 0) ? 0xFF7B5634 : 0xFF6B4A2B;
				if ((y + x * 5) % 7 == 0) plank = darken(plank, 0.92f);
				img.setColorArgb(14 + x, 1 + y, rim ? 0xFF4A3B2F : plank);
			}
		}

		// 4. Handle block (26..33, 0..11)
		for (int y = 0; y < 12; y++) {
			for (int x = 26; x < 34; x++) {
				int wood = ((x + y) % 3 == 0) ? 0xFF5A3B22 : 0xFF6D482A;
				img.setColorArgb(x, y, wood);
			}
		}
		return img;
	}

	private static int darken(int argb, float k) {
		int r = Math.max(0, Math.min(255, Math.round(((argb >> 16) & 255) * k)));
		int g = Math.max(0, Math.min(255, Math.round(((argb >> 8) & 255) * k)));
		int b = Math.max(0, Math.min(255, Math.round((argb & 255) * k)));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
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

	private static NativeImage downscale(NativeImage src, int size) {
		NativeImage out = new NativeImage(size, size, true);
		int k = src.getWidth() / size;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int a = 0, r = 0, g = 0, b = 0, n = 0;
				for (int j = 0; j < k; j++) {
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
				}
				out.setColorArgb(x, y, n == 0 ? 0 : ((a / (k * k)) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n));
			}
		}
		return out;
	}
}
