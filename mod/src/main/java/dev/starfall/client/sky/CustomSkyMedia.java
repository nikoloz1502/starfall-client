package dev.starfall.client.sky;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.game.SkyModule;
import dev.starfall.client.util.L;
import dev.starfall.client.util.UiSounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Custom Photo & Video Sky Media Manager:
 *  - Supports static photos (.png, .jpg, .jpeg, .bmp)
 *  - Supports animated GIFs (.gif) natively via ImageIO
 *  - Supports videos (.mp4, .webm, .mov, .mkv, .avi) via ffmpeg (if installed) or native Windows WPF MediaPlayer frame extraction!
 */
public final class CustomSkyMedia {
	private static final Logger LOG = LoggerFactory.getLogger("starfall");
	private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("starfall");
	private static final Path SAVED_PATH_FILE = CONFIG_DIR.resolve("custom_sky_media.txt");
	private static final Path FRAMES_DIR = CONFIG_DIR.resolve("sky_video_frames");
	private static final Identifier TEX_ID = Identifier.of("starfall", "dynamic/custom_sky_media");

	private static volatile List<int[]> frames = List.of();
	private static volatile int frameW = 0;
	private static volatile int frameH = 0;
	private static volatile int frameDelayMs = 80;
	private static volatile boolean dirty = false;
	private static volatile boolean initialized = false;
	private static volatile boolean loading = false;

	private static NativeImageBackedTexture gpuTexture;
	private static int texW = 0;
	private static int texH = 0;
	private static int lastFrameIdx = -1;
	private static long startMs = System.currentTimeMillis();

	private CustomSkyMedia() {
	}

	public static void initIfNeeded() {
		if (initialized) return;
		initialized = true;
		CompletableFuture.runAsync(() -> {
			try {
				if (Files.exists(SAVED_PATH_FILE)) {
					String saved = Files.readString(SAVED_PATH_FILE, StandardCharsets.UTF_8).trim();
					if (!saved.isEmpty() && Files.isRegularFile(Path.of(saved))) {
						loadMediaInternal(Path.of(saved), false);
					}
				}
			} catch (Throwable ignored) {
			}
		});
	}

	public static void chooseFile() {
		MinecraftClient mc = MinecraftClient.getInstance();
		CompletableFuture.runAsync(() -> {
			String selected;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(8);
				filters.put(stack.UTF8("*.png"));
				filters.put(stack.UTF8("*.jpg"));
				filters.put(stack.UTF8("*.jpeg"));
				filters.put(stack.UTF8("*.bmp"));
				filters.put(stack.UTF8("*.gif"));
				filters.put(stack.UTF8("*.mp4"));
				filters.put(stack.UTF8("*.webm"));
				filters.put(stack.UTF8("*.mov"));
				filters.flip();
				selected = TinyFileDialogs.tinyfd_openFileDialog(
					L.t("Выберите фото или видео для неба"),
					"",
					filters,
					"Фото и видео (*.png, *.jpg, *.gif, *.mp4, *.webm, *.mov)",
					false
				);
			}
			if (selected == null || selected.isBlank()) return;
			Path file = Path.of(selected);
			if (!Files.isRegularFile(file)) return;
			try {
				Files.createDirectories(CONFIG_DIR);
				Files.writeString(SAVED_PATH_FILE, file.toAbsolutePath().toString(), StandardCharsets.UTF_8);
			} catch (Throwable ignored) {
			}
			mc.execute(() -> {
				ModuleManager.SKY.style.set(SkyModule.STYLE_CUSTOM_MEDIA);
				ModuleManager.SKY.setEnabled(true);
				Config.save();
				SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
					Text.literal("Starfall · " + L.t("Небо")), Text.literal(L.t("Загрузка: ") + file.getFileName()));
			});
			loadMediaInternal(file, true);
		});
	}

	private static void loadMediaInternal(Path file, boolean notify) {
		if (loading) return;
		loading = true;
		MinecraftClient mc = MinecraftClient.getInstance();
		try {
			String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
			if (name.endsWith(".gif")) {
				loadGif(file);
			} else if (name.endsWith(".mp4") || name.endsWith(".webm") || name.endsWith(".mov") || name.endsWith(".mkv") || name.endsWith(".avi")) {
				loadVideo(file);
			} else {
				loadStaticPhoto(file);
			}
			if (notify && !frames.isEmpty()) {
				mc.execute(() -> {
					UiSounds.notification();
					SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
						Text.literal("Starfall · " + L.t("Своё небо готово!")), Text.literal(file.getFileName().toString()));
				});
			}
		} catch (Throwable ex) {
			LOG.warn("Starfall custom sky media failed: {}", ex.toString());
			if (notify) {
				mc.execute(() -> SystemToast.show(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
					Text.literal("Starfall"), Text.literal(L.t("Не удалось загрузить файл неба"))));
			}
		} finally {
			loading = false;
		}
	}

	private static void loadStaticPhoto(Path file) throws Exception {
		BufferedImage raw = ImageIO.read(file.toFile());
		if (raw == null) throw new IllegalStateException("Unsupported image");
		int w = Math.min(2048, Math.max(64, raw.getWidth()));
		int h = Math.min(1024, Math.max(64, raw.getHeight()));
		int[] px = toArgbPixels(raw, w, h);
		frameW = w;
		frameH = h;
		frameDelayMs = 1000;
		frames = List.of(px);
		startMs = System.currentTimeMillis();
		dirty = true;
	}

	private static void loadGif(Path file) throws Exception {
		List<int[]> list = new ArrayList<>();
		int w = 512, h = 256;
		try (ImageInputStream iis = ImageIO.createImageInputStream(file.toFile())) {
			Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
			if (!readers.hasNext()) {
				loadStaticPhoto(file);
				return;
			}
			ImageReader reader = readers.next();
			reader.setInput(iis, false);
			int count = Math.min(90, reader.getNumImages(true));
			for (int i = 0; i < count; i++) {
				BufferedImage bi = reader.read(i);
				if (i == 0) {
					w = Math.min(768, Math.max(128, bi.getWidth()));
					h = Math.min(384, Math.max(64, bi.getHeight()));
				}
				list.add(toArgbPixels(bi, w, h));
			}
			reader.dispose();
		}
		if (list.isEmpty()) throw new IllegalStateException("Empty GIF");
		frameW = w;
		frameH = h;
		frameDelayMs = 75;
		frames = list;
		startMs = System.currentTimeMillis();
		dirty = true;
	}

	private static void loadVideo(Path file) throws Exception {
		Files.createDirectories(FRAMES_DIR);
		// Clear old cached frames
		try (var stream = Files.list(FRAMES_DIR)) {
			stream.forEach(p -> {
				try { Files.deleteIfExists(p); } catch (Throwable ignored) {}
			});
		}

		boolean extracted = tryFfmpegExtract(file);
		if (!extracted) {
			extracted = tryWindowsWpfExtract(file);
		}

		List<Path> pngs;
		try (var stream = Files.list(FRAMES_DIR)) {
			pngs = stream.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png"))
				.sorted(Comparator.comparing(p -> p.getFileName().toString()))
				.toList();
		}
		if (pngs.isEmpty()) throw new IllegalStateException("No video frames extracted");

		List<int[]> list = new ArrayList<>();
		int w = 640, h = 360;
		int max = Math.min(96, pngs.size());
		for (int i = 0; i < max; i++) {
			BufferedImage bi = ImageIO.read(pngs.get(i).toFile());
			if (bi == null) continue;
			if (list.isEmpty()) {
				w = Math.min(640, Math.max(128, bi.getWidth()));
				h = Math.min(360, Math.max(64, bi.getHeight()));
			}
			list.add(toArgbPixels(bi, w, h));
		}
		if (list.isEmpty()) throw new IllegalStateException("Decoded 0 video frames");
		frameW = w;
		frameH = h;
		frameDelayMs = 85;
		frames = list;
		startMs = System.currentTimeMillis();
		dirty = true;
	}

	private static boolean tryFfmpegExtract(Path file) {
		try {
			ProcessBuilder pb = new ProcessBuilder(
				"ffmpeg", "-y", "-i", file.toAbsolutePath().toString(),
				"-t", "8", "-vf", "fps=12,scale=640:360:flags=bilinear",
				FRAMES_DIR.resolve("f_%04d.png").toAbsolutePath().toString()
			);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			p.getInputStream().readAllBytes();
			return p.waitFor() == 0;
		} catch (Throwable ignored) {
			return false;
		}
	}

	/** Uses built-in Windows WPF MediaPlayer (no ffmpeg needed!) to capture smooth looping sky frames from .mp4/.mov/.wmv. */
	private static boolean tryWindowsWpfExtract(Path file) {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return false;
		try {
			String vid = file.toAbsolutePath().toString().replace("'", "''");
			String out = FRAMES_DIR.toAbsolutePath().toString().replace("'", "''");
			String ps = "$ErrorActionPreference='Stop';"
				+ "Add-Type -AssemblyName PresentationCore,PresentationFramework,WindowsBase;"
				+ "$mp = New-Object System.Windows.Media.MediaPlayer;"
				+ "$mp.ScrubbingEnabled = $true; $mp.IsMuted = $true;"
				+ "$mp.Open([Uri]'" + vid + "');"
				+ "$t0 = Get-Date; while (-not $mp.NaturalDuration.HasTimeSpan -and ((Get-Date)-$t0).TotalSeconds -lt 8) { Start-Sleep -Milliseconds 60 };"
				+ "if (-not $mp.NaturalDuration.HasTimeSpan) { exit 1 };"
				+ "$dur = [Math]::Min(7.0, $mp.NaturalDuration.TimeSpan.TotalSeconds);"
				+ "$n = [Math]::Max(8, [Math]::Min(64, [int]($dur * 10)));"
				+ "$w = 512; $h = 288;"
				+ "for ($i = 0; $i -lt $n; $i++) {"
				+ "  $mp.Position = [TimeSpan]::FromSeconds(($dur * $i) / $n);"
				+ "  Start-Sleep -Milliseconds 55;"
				+ "  $dv = New-Object System.Windows.Media.DrawingVisual;"
				+ "  $dc = $dv.RenderOpen(); $dc.DrawVideo($mp, (New-Object System.Windows.Rect(0,0,$w,$h))); $dc.Close();"
				+ "  $rtb = New-Object System.Windows.Media.Imaging.RenderTargetBitmap($w,$h,96,96,[System.Windows.Media.PixelFormats]::Pbgra32);"
				+ "  $rtb.Render($dv);"
				+ "  $enc = New-Object System.Windows.Media.Imaging.PngBitmapEncoder;"
				+ "  $enc.Frames.Add([System.Windows.Media.Imaging.BitmapFrame]::Create($rtb));"
				+ "  $fs = [System.IO.File]::Create((Join-Path '" + out + "' ('f_{0:D4}.png' -f $i)));"
				+ "  $enc.Save($fs); $fs.Close();"
				+ "}; $mp.Close();";
			ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-STA", "-Command", ps);
			pb.redirectErrorStream(true);
			Process p = pb.start();
			p.getInputStream().readAllBytes();
			return p.waitFor() == 0;
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static int[] toArgbPixels(BufferedImage src, int w, int h) {
		BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = scaled.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return scaled.getRGB(0, 0, w, h, null, 0, w);
	}

	/** Uploads the current photo/video frame on the render thread and returns the bound texture, or null if none loaded. */
	public static NativeImageBackedTexture currentTexture(MinecraftClient mc, float speedMul) {
		initIfNeeded();
		List<int[]> list = frames;
		if (list.isEmpty() || frameW <= 0 || frameH <= 0) return null;

		int idx = 0;
		if (list.size() > 1) {
			long elapsed = Math.max(0L, System.currentTimeMillis() - startMs);
			float delay = Math.max(20f, frameDelayMs / Math.max(0.1f, speedMul));
			idx = (int) ((elapsed / delay) % list.size());
		}

		if (gpuTexture == null || texW != frameW || texH != frameH) {
			if (gpuTexture != null) {
				try { gpuTexture.close(); } catch (Throwable ignored) {}
			}
			texW = frameW;
			texH = frameH;
			gpuTexture = new NativeImageBackedTexture(() -> "Starfall Custom Sky Media", new NativeImage(texW, texH, true));
			mc.getTextureManager().registerTexture(TEX_ID, gpuTexture);
			dirty = true;
			lastFrameIdx = -1;
		}

		if (dirty || idx != lastFrameIdx) {
			dirty = false;
			lastFrameIdx = idx;
			int[] px = list.get(idx);
			NativeImage img = gpuTexture.getImage();
			if (img != null && px.length == texW * texH) {
				for (int y = 0; y < texH; y++) {
					int row = y * texW;
					for (int x = 0; x < texW; x++) {
						img.setColorArgb(x, y, px[row + x]);
					}
				}
				gpuTexture.upload();
			}
		}
		return gpuTexture;
	}
}
