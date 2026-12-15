package dev.starfall.core.module.hud;

import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ModeSetting;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ClockModule extends TextHudModule {
	private final ModeSetting format = add(new ModeSetting("format", "Формат", 0, "24 часа", "12 часов"));
	private final BoolSetting seconds = add(new BoolSetting("seconds", "Секунды", false));

	public ClockModule() {
		super("clock", "Часы", "Реальное время на компьютере", false, 0.005f, 0.13f, 46);
	}

	@Override
	protected String text(boolean editor) {
		String pattern = format.is(0) ? (seconds.on() ? "HH:mm:ss" : "HH:mm") : (seconds.on() ? "h:mm:ss a" : "h:mm a");
		return new SimpleDateFormat(pattern, Locale.ENGLISH).format(new Date());
	}
}
