package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/** Settings for the animated sky shader (drawn by SkyShaderRenderer). */
public class SkyModule extends Module {
	public final ModeSetting style = add(new ModeSetting("style", "Стиль неба", 0, "Северное сияние", "Космос", "Вечный закат", "Неон", "Звездопад",
		"Frutiger Aero", "Dreamcore", "Weirdcore", "Minecraft Weirdcore", "Новогодняя ночь", "Пульсар"));
	public final SliderSetting intensity = add(new SliderSetting("intensity", "Яркость эффекта", 5, 100, 1, 85, "%"));
	public final SliderSetting speed = add(new SliderSetting("speed", "Скорость анимации", 0.1, 3, 0.1, 1, "x"));
	public final SliderSetting hue = add(new SliderSetting("hue", "Сдвиг цвета", 0, 360, 1, 0, "°"));
	public final BoolSetting nightOnly = add(new BoolSetting("night_only", "Только ночью", true));
	public final BoolSetting rainFade = add(new BoolSetting("rain_fade", "Скрывать в дождь", true));

	/** Daytime skies replace the day sky too, so "only at night" does not apply to them. */
	public boolean daySky() {
		int st = style.get();
		return (st >= 5 && st <= 8) || st == 10;
	}

	public SkyModule() {
		super("sky", "Шейдер неба", "Анимированное небо: сияние, космос, закат, неон, звездопад и небо тем Starfall", Category.VISUAL, false);
	}
}
