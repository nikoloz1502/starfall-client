package dev.starfall.client.module.hud;

import dev.starfall.client.module.TextHudModule;

public class FpsModule extends TextHudModule {
	public FpsModule() {
		super("fps", "FPS", "Количество кадров в секунду", true, 0.005f, 0.01f, 58);
	}

	@Override
	protected String text(boolean editor) {
		return mc().getCurrentFps() + " FPS";
	}
}
