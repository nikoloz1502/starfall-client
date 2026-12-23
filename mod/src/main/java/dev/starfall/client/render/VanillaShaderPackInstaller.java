package dev.starfall.client.render;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Extracts & automatically refreshes Starfall's built-in ultra-optimized Iris/OptiFine shaderpack
 * ("Starfall-Vanilla-Plus.zip") into <gameDir>/shaderpacks/ whenever the bundled shaderpack updates.
 */
public final class VanillaShaderPackInstaller {
	public static final String PACK_FILE = "Starfall-Realistic.zip";
	public static final String LEGACY_PACK_FILE = "Starfall-Vanilla-Plus.zip";
	private static final String RESOURCE_PATH = "/assets/starfall/shaderpack/" + PACK_FILE;

	private VanillaShaderPackInstaller() {
	}

	/** Silently installs or updates Starfall-Realistic.zip (and refreshes Starfall-Vanilla-Plus.zip) in <gameDir>/shaderpacks/. */
	public static void ensureInstalledQuietly() {
		try {
			byte[] bundled = readBundled();
			if (bundled == null) return;
			Path dir = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
			Files.createDirectories(dir);
			for (String name : new String[]{PACK_FILE, LEGACY_PACK_FILE}) {
				Path target = dir.resolve(name);
				if (Files.exists(target) && Arrays.equals(Files.readAllBytes(target), bundled)) continue;
				Files.write(target, bundled);
			}
			StarfallClient.LOG.info("Updated Starfall Realistic Iris shaderpack in {}", dir);
		} catch (Throwable t) {
			StarfallClient.LOG.debug("Could not pre-install Starfall Realistic shaderpack: {}", t.toString());
		}
	}

	private static byte[] readBundled() throws Exception {
		try (InputStream in = VanillaShaderPackInstaller.class.getResourceAsStream(RESOURCE_PATH)) {
			return in == null ? null : in.readAllBytes();
		}
	}

	public static Path shaderPackPath() {
		return FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(PACK_FILE);
	}

	public static boolean install(boolean notify) {
		try {
			byte[] bundled = readBundled();
			if (bundled == null) {
				if (notify) Toasts.push(L.t("Ванильный шейдер"), L.t("Встроенный архив шейдера не найден"));
				return false;
			}
			Path target = shaderPackPath();
			Files.createDirectories(target.getParent());
			Files.write(target, bundled);
			if (notify) {
				Toasts.push(L.t("Ванильный шейдер"), L.t("Обновлён в shaderpacks/") + PACK_FILE);
			}
			StarfallClient.LOG.info("Installed Starfall Vanilla+ Iris shaderpack to {}", target);
			return true;
		} catch (Throwable t) {
			StarfallClient.LOG.warn("Failed to install Starfall Vanilla+ shaderpack", t);
			if (notify) Toasts.push(L.t("Ванильный шейдер"), L.t("Ошибка установки: ") + t.getMessage());
			return false;
		}
	}
}
