package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.sky.CustomSkyMedia;

/** Settings for the animated sky shader (colors, 2-4 color gammas & custom photo/video sky). */
public class SkyModule extends Module {
	public static final int STYLE_CUSTOM_MEDIA = 11;

	public final ModeSetting style = add(new ModeSetting("style", "Стиль неба", 0,
		"Северное сияние", "Космос", "Вечный закат", "Неон", "Звездопад",
		"Frutiger Aero", "Dreamcore", "Weirdcore", "Minecraft Weirdcore", "Новогодняя ночь", "Пульсар",
		"Своё фото / видео"));
	public final ActionSetting pickMedia = add(new ActionSetting("pick_media", "Своё фото или видео для неба", "Выбрать файл…", CustomSkyMedia::chooseFile))
		.visibleWhen(() -> style.is(STYLE_CUSTOM_MEDIA));
	public final SliderSetting intensity = add(new SliderSetting("intensity", "Яркость эффекта", 5, 100, 1, 85, "%"));
	public final SliderSetting speed = add(new SliderSetting("speed", "Скорость анимации", 0.1, 3, 0.1, 1, "x"));
	public final SliderSetting hue = add(new SliderSetting("hue", "Сдвиг цвета", 0, 360, 1, 0, "°"));

	// Custom Sky Color & 2/3/4-Color Gamma (just like the launcher!)
	public final ModeSetting colorMode = add(new ModeSetting("color_mode", "Цвет неба", 0,
		"Оригинал", "Свой цвет", "Гамма (2 цвета)", "Гамма (3 цвета)", "Гамма (4 цвета)"));
	public final ColorSetting skyColor1 = add(new ColorSetting("sky_color_1", "Цвет неба 1", 0xFF5B8CFF))
		.visibleWhen(() -> colorMode.get() >= 1);
	public final ColorSetting skyColor2 = add(new ColorSetting("sky_color_2", "Цвет неба 2 (Гамма)", 0xFFB57BFF))
		.visibleWhen(() -> colorMode.get() >= 2);
	public final ColorSetting skyColor3 = add(new ColorSetting("sky_color_3", "Цвет неба 3 (Гамма)", 0xFFFF6BD6))
		.visibleWhen(() -> colorMode.get() >= 3);
	public final ColorSetting skyColor4 = add(new ColorSetting("sky_color_4", "Цвет неба 4 (Гамма)", 0xFF4CF2BE))
		.visibleWhen(() -> colorMode.get() >= 4);
	public final SliderSetting colorStrength = add(new SliderSetting("color_strength", "Сила окрашивания", 10, 100, 5, 78, "%"))
		.visibleWhen(() -> colorMode.get() >= 1);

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
		return (st >= 5 && st <= 8) || st == 10 || st == STYLE_CUSTOM_MEDIA;
	}

	public SkyModule() {
		super("sky", "Шейдер неба", "Анимированное небо, цвета/гаммы (2–4 цвета) и своё фото или видео", Category.VISUAL, false);
	}
}
