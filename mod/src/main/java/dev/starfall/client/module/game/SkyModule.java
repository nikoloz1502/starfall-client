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
	public final ModeSetting shaderCompat = add(new ModeSetting("shader_compat", "Совместимость с шейдерами (Photon / Iris)", 0,
		"Авто (Iris / Photon)", "Поверх шейдера всегда", "Только без шейдеров"));
	public final ModeSetting shaderBlend = add(new ModeSetting("shader_blend", "Смешивание поверх шейдера", 0,
		"Перекрытие (Чёткое небо)", "Свечение (Поверх облаков)"))
		.visibleWhen(() -> !shaderCompat.is(2));
	public final SliderSetting shaderOpacity = add(new SliderSetting("shader_opacity", "Видимость поверх шейдера", 15, 100, 5, 92, "%"))
		.visibleWhen(() -> !shaderCompat.is(2));

	/** Daytime skies replace the day sky too, so "only at night" does not apply to them. */
	public boolean daySky() {
		int st = style.get();
		return (st >= 5 && st <= 8) || st == 10;
	}

	public SkyModule() {
		super("sky", "Шейдер неба", "Анимированное небо: сияние, космос, закат, неон, звездопад и небо тем Starfall", Category.VISUAL, false);
	}
}
