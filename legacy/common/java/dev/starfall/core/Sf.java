package dev.starfall.core;

import dev.starfall.core.module.ModuleManager;

/** Shared entry point: the running version's Platform and global switches. */
public final class Sf {
	private Sf() {
	}

	public static Platform platform;

	/** Smooth font is used for Starfall's own text when the interface asks for it. */
	public static boolean smoothFont() {
		return ModuleManager.INTERFACE != null && ModuleManager.INTERFACE.smoothFontActive();
	}

	public static void init(Platform p) {
		platform = p;
		ModuleManager.init();
		Config.load();
	}
}
