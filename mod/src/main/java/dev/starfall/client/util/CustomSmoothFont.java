package dev.starfall.client.util;

import dev.starfall.client.Config;
import dev.starfall.client.mixin.FontStorageAccessor;
import dev.starfall.client.module.ModuleManager;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontFilterType;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.FreeTypeUtil;
import net.minecraft.client.font.Glyph;
import net.minecraft.client.font.GlyphBaker;
import net.minecraft.client.font.TrueTypeFont;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Smooth-style font manager for Starfall Client.
 * Supports curated smooth system fonts AND user-selected .ttf / .otf files loaded from Windows Explorer
 * with live hot-swap (no restart required) and automatic Inter fallback for Starfall UI glyphs.
 */
public final class CustomSmoothFont {
	private static final Logger LOG = LoggerFactory.getLogger("starfall");
	public static final int CUSTOM_VARIANT = 7;

	public static final String[] VARIANT_NAMES = {
		"Inter (Стандарт)",
		"Segoe UI (Чистый)",
		"Calibri (Мягкий)",
		"Trebuchet MS (Чёткий)",
		"Verdana (Широкий)",
		"Georgia (Книжный)",
		"Consolas (Техно)",
		"Свой шрифт (.ttf / .otf)"
	};

	private static final String[] WIN_FONT_FILES = {
		"",             // 0: built-in inter.ttf
		"segoeui.ttf",  // 1: Segoe UI
		"calibri.ttf",  // 2: Calibri
		"trebuc.ttf",   // 3: Trebuchet MS
		"verdana.ttf",  // 4: Verdana
		"georgia.ttf",  // 5: Georgia
		"consola.ttf",  // 6: Consolas
		""              // 7: user custom font
	};

	private static final Path CUSTOM_FONT_PATH = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("custom_font.ttf");
	private static final Path CUSTOM_NAME_PATH = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("custom_font.name");

	private static volatile int version = 1;
	private static volatile String customDisplayName = loadSavedName();

	private static String cachedKey = "";
	private static FontStorage cachedStorage;
	private static int atlasSeq = 0;

	private CustomSmoothFont() {
	}

	private static String loadSavedName() {
		try {
			if (Files.exists(CUSTOM_NAME_PATH)) {
				String s = Files.readString(CUSTOM_NAME_PATH, StandardCharsets.UTF_8).trim();
				if (!s.isEmpty()) return s;
			}
		} catch (Exception ignored) {
		}
		return Files.exists(CUSTOM_FONT_PATH) ? "custom_font.ttf" : "";
	}

	public static String customName() {
		return customDisplayName;
	}

	/** Opens the native OS file explorer so the player can pick any .ttf or .otf font file. */
	public static void chooseCustom() {
		MinecraftClient mc = MinecraftClient.getInstance();
		CompletableFuture.runAsync(() -> {
			String selected;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(2);
				filters.put(stack.UTF8("*.ttf"));
				filters.put(stack.UTF8("*.otf"));
				filters.flip();
				selected = TinyFileDialogs.tinyfd_openFileDialog(
					L.t("Выберите шрифт (.ttf или .otf)"),
					"",
					filters,
					"TrueType / OpenType (*.ttf, *.otf)",
					false
				);
			}
			if (selected == null || selected.isBlank()) return;
			try {
				Path src = Path.of(selected);
				String lower = src.getFileName().toString().toLowerCase(Locale.ROOT);
				if (!Files.isRegularFile(src) || (!lower.endsWith(".ttf") && !lower.endsWith(".otf"))) {
					throw new IOException("Выберите файл .ttf или .otf");
				}
				if (Files.size(src) > 32L * 1024L * 1024L) {
					throw new IOException("Файл шрифта слишком большой (макс. 32 МБ)");
				}
				// Validate font face with FreeType before copying
				byte[] bytes = Files.readAllBytes(src);
				TrueTypeFont probe = buildTrueType(bytes, 9.0f);
				probe.close();

				Files.createDirectories(CUSTOM_FONT_PATH.getParent());
				Files.copy(src, CUSTOM_FONT_PATH, StandardCopyOption.REPLACE_EXISTING);
				String name = src.getFileName().toString();
				Files.writeString(CUSTOM_NAME_PATH, name, StandardCharsets.UTF_8);
				customDisplayName = name;
				version++;

				mc.execute(() -> {
					ModuleManager.INTERFACE.smoothShapes.set(true);
					ModuleManager.INTERFACE.smoothFont.set(true);
					ModuleManager.INTERFACE.smoothFontVariant.set(CUSTOM_VARIANT);
					Config.save();
					UiSounds.notification();
					SystemToast.show(
						mc.getToastManager(),
						SystemToast.Type.PERIODIC_NOTIFICATION,
						Text.literal("Starfall · " + L.t("Шрифт обновлён")),
						Text.literal(name)
					);
				});
			} catch (Throwable ex) {
				LOG.warn("Starfall custom font load failed: {}", ex.toString());
				mc.execute(() -> SystemToast.show(
					mc.getToastManager(),
					SystemToast.Type.PERIODIC_NOTIFICATION,
					Text.literal("Starfall"),
					Text.literal(L.t("Не удалось загрузить шрифт (.ttf / .otf)"))
				));
			}
		});
	}

	/**
	 * Resolves the FontStorage for starfall:smooth.
	 * Returns null when the standard bundled Inter smooth font should be used.
	 */
	public static FontStorage resolveStorage(Map<Identifier, FontStorage> fontStorages, TextureManager textureManager, Identifier smoothId) {
		if (!ModuleManager.INTERFACE.smoothFontActive()) return null;
		int variant = ModuleManager.INTERFACE.smoothFontVariant.get();
		if (variant <= 0 || variant >= VARIANT_NAMES.length) return null;

		FontStorage baseSmooth = fontStorages.get(smoothId);
		int baseIdentity = baseSmooth == null ? 0 : System.identityHashCode(baseSmooth);
		String key = variant + "|" + version + "|" + baseIdentity;
		if (key.equals(cachedKey) && cachedStorage != null) {
			return cachedStorage;
		}

		Path path = resolveFontPath(variant);
		if (path == null || !Files.isRegularFile(path)) {
			cachedKey = key;
			return null;
		}

		try {
			byte[] primaryBytes = Files.readAllBytes(path);
			float size = variant == 4 ? 8.4f : (variant == 6 ? 8.6f : 9.0f);
			TrueTypeFont primary = buildTrueType(primaryBytes, size);

			List<Font.FontFilterPair> pairs = new ArrayList<>();
			pairs.add(new Font.FontFilterPair(primary, FontFilterType.FilterMap.NO_FILTER));

			// Add bundled Inter as a smooth fallback for Latin/Cyrillic symbols
			try (InputStream interIn = CustomSmoothFont.class.getResourceAsStream("/assets/starfall/font/inter.ttf")) {
				if (interIn != null) {
					byte[] interBytes = interIn.readAllBytes();
					TrueTypeFont interFallback = buildTrueType(interBytes, 9.0f);
					pairs.add(new Font.FontFilterPair(interFallback, FontFilterType.FilterMap.NO_FILTER));
				}
			} catch (Throwable ignored) {
			}

			// CRITICAL: Append all providers from minecraft:default (non-closing wrappers!) so Starfall UI icons
			// (✦, ★, ⚙, ⊞, ⧉, ☰, ♪, ▶, etc.) and Unicode symbols NEVER turn into missing-glyph rectangles (□)!
			FontStorage defaultStorage = fontStorages.get(Identifier.ofVanilla("default"));
			if (defaultStorage instanceof FontStorageAccessor acc) {
				List<Font.FontFilterPair> defFonts = acc.starfall$getAllFonts();
				if (defFonts != null) {
					for (Font.FontFilterPair p : defFonts) {
						if (p != null && p.provider() != null) {
							pairs.add(new Font.FontFilterPair(new NonClosingFont(p.provider()), p.filter()));
						}
					}
				}
			}

			FontStorage next = new FontStorage(new GlyphBaker(textureManager, Identifier.of("starfall", "smooth_custom_" + (++atlasSeq))));
			next.setFonts(pairs, Set.of());

			FontStorage prev = cachedStorage;
			cachedStorage = next;
			cachedKey = key;
			if (prev != null) {
				try {
					prev.close();
				} catch (Throwable ignored) {
				}
			}
			return cachedStorage;
		} catch (Throwable ex) {
			LOG.warn("Starfall smooth font variant {} failed: {}", variant, ex.toString());
			cachedKey = key;
			return null;
		}
	}

	private static Path resolveFontPath(int variant) {
		if (variant == CUSTOM_VARIANT) {
			return Files.isRegularFile(CUSTOM_FONT_PATH) ? CUSTOM_FONT_PATH : null;
		}
		if (variant >= 1 && variant < WIN_FONT_FILES.length) {
			String file = WIN_FONT_FILES[variant];
			if (file.isEmpty()) return null;
			String winDir = System.getenv("WINDIR");
			if (winDir == null || winDir.isBlank()) winDir = "C:\\Windows";
			Path p = Path.of(winDir, "Fonts", file);
			if (Files.isRegularFile(p)) return p;
			// Fallback to local user fonts folder on Windows 10/11
			String localApp = System.getenv("LOCALAPPDATA");
			if (localApp != null && !localApp.isBlank()) {
				Path p2 = Path.of(localApp, "Microsoft", "Windows", "Fonts", file);
				if (Files.isRegularFile(p2)) return p2;
			}
		}
		return null;
	}

	private static TrueTypeFont buildTrueType(byte[] data, float size) throws IOException {
		ByteBuffer buf = MemoryUtil.memAlloc(data.length);
		buf.put(data);
		buf.flip();
		FT_Face face = null;
		try {
			synchronized (FreeTypeUtil.LOCK) {
				try (MemoryStack stack = MemoryStack.stackPush()) {
					PointerBuffer ptr = stack.mallocPointer(1);
					FreeTypeUtil.checkFatalError(
						FreeType.FT_New_Memory_Face(FreeTypeUtil.initialize(), buf, 0L, ptr),
						"Initializing Starfall smooth font face"
					);
					face = FT_Face.create(ptr.get());
				}
				FreeTypeUtil.checkFatalError(
					FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE),
					"Selecting unicode charmap"
				);
				return new TrueTypeFont(buf, face, size, 4.0f, 0.0f, 0.0f, "");
			}
		} catch (Throwable t) {
			if (face != null) {
				synchronized (FreeTypeUtil.LOCK) {
					try {
						FreeType.FT_Done_Face(face);
					} catch (Throwable ignored) {
					}
				}
			}
			MemoryUtil.memFree(buf);
			if (t instanceof IOException io) throw io;
			throw new IOException("Font initialization failed: " + t.getMessage(), t);
		}
	}

	/** Wraps a shared vanilla Font provider so closing our custom FontStorage never closes minecraft:default's fonts. */
	private record NonClosingFont(Font delegate) implements Font {
		@Override
		public void close() {
			// Intentionally no-op: owned by minecraft:default
		}

		@Override
		public Glyph getGlyph(int codePoint) {
			return delegate.getGlyph(codePoint);
		}

		@Override
		public IntSet getProvidedGlyphs() {
			return delegate.getProvidedGlyphs();
		}
	}
}
