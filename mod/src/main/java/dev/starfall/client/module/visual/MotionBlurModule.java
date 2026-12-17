package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/** Configurable GPU Motion Blur (camera velocity directional blur, frame accumulation, or combined). */
public class MotionBlurModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("mode", "Режим размытия", 0,
		"Поворот камеры", "Накопление (Шлейф)", "Комбинированный"));
	public final SliderSetting strength = add(new SliderSetting("strength", "Сила размытия", 10, 100, 5, 55, "%"));
	public final SliderSetting samples = add(new SliderSetting("samples", "Качество (сэмплы)", 6, 16, 1, 10))
		.visibleWhen(() -> !mode.is(1));
	public final SliderSetting smoothness = add(new SliderSetting("smoothness", "Плавность затухания", 10, 100, 5, 60, "%"))
		.visibleWhen(() -> !mode.is(1));
	public final SliderSetting sprintRadial = add(new SliderSetting("sprint_radial", "Размытие при беге", 0, 100, 5, 25, "%"))
		.visibleWhen(() -> !mode.is(1));
	public final BoolSetting disableInGui = add(new BoolSetting("disable_gui", "Отключать в меню", true));

	public MotionBlurModule() {
		super("motion_blur", "Размытие движения", "Плавный Motion Blur при повороте камеры и быстром движении с гибкой настройкой", Category.VISUAL, false);
	}
}
