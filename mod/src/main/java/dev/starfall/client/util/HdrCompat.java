package dev.starfall.client.util;

import dev.starfall.client.StarfallClient;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/**
 * rrtt217's HDR Mod (installed by the launcher's HDR button). Starfall does not depend on it: the settings screen is
 * opened through reflection, the same way the mod's own Mod Menu entry does it.
 */
public final class HdrCompat {
	private HdrCompat() {
	}

	public static boolean installed() {
		return FabricLoader.getInstance().isModLoaded("hdr_mod");
	}

	public static void openSettings() {
		if (!installed()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		try {
			Class<?> config = Class.forName("xyz.rrtt217.HDRMod.config.HDRModConfig");
			Class<?> autoConfig = Class.forName("me.shedaniel.autoconfig.AutoConfigClient");
			Supplier<?> screen = (Supplier<?>) autoConfig.getMethod("getConfigScreen", Class.class, Screen.class).invoke(null, config, mc.currentScreen);
			mc.setScreen((Screen) screen.get());
		} catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
			StarfallClient.LOG.warn("Could not open HDR settings: {}", e.toString());
		}
	}
}
