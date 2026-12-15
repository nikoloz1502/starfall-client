package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.util.L;

public class PingModule extends TextHudModule {
	public PingModule() {
		super("ping", "Пинг", "Задержка до сервера", true, 0.005f, 0.09f, 58);
	}

	@Override
	protected String text(boolean editor) {
		if (!Sf.platform.inWorld()) return L.t("42 мс");
		return Sf.platform.ping() + L.t(" мс");
	}
}
