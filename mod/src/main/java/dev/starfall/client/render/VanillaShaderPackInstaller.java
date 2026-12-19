package dev.starfall.client.render;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Extracts Starfall's built-in ultra-optimized Iris/OptiFine shaderpack ("Starfall-Vanilla-Plus.zip")
 * straight into the Minecraft game directory's shaderpacks/ folder so Iris users can pick it immediately!
 */
public final class VanillaShaderPackInstaller {
	public static final String PACK_FILE = "Starfall-Vanilla-Plus.zip";
	private static final String RESOURCE_PATH = "/assets/starfall/shaderpack/" + PACK_FILE;

	private VanillaShaderPackInstaller() {
	}

	/** Silently ensures Starfall-Vanilla-Plus.zip exists inside <gameDir>/shaderpacks/ on client start. */
	public static void ensureInstalledQuietly() {
		try {
			Path target = shaderPackPath();
			if (!Files.exists(target)) {
				install(false);
			}
		} catch (Throwable t) {
			StarfallClient.LOG.debug("Could not pre-install Starfall Vanilla+ shaderpack: {}", t.toString());
		}
	}

	public static Path shaderPackPath() {
		return FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(PACK_FILE);
	}

	/** Copies (or refreshes) Starfall-Vanilla-Plus.zip into shaderpacks/ and optionally notifies the user. */
	public static boolean install(boolean notify) {
		try (InputStream in = VanillaShaderPackInstaller.class.getResourceAsStream(RESOURCE_PATH)) {
			if (in == null) {
				if (notify) Toasts.push(L.t("Ванильный шейдер"), L.t("Встроенный архив шейдера не найден"));
				return false;
			}
			Path target = shaderPackPath();
			Files.createDirectories(target.getParent());
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
			if (notify) {
				Toasts.push(L.t("Ванильный шейдер"), L.t("Установлен в shaderpacks/") + PACK_FILE);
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
