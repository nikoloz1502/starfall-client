package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.SliderSetting;

/** Strength of the walking bob and of the camera shake when taking damage. */
public class CameraShakeModule extends Module {
	public final SliderSetting walk = add(new SliderSetting("walk", "Покачивание при ходьбе", 0, 200, 5, 50, "%"));
	public final SliderSetting walkTilt = add(new SliderSetting("walk_tilt", "Наклон камеры при ходьбе", 0, 200, 5, 50, "%"));
	public final SliderSetting hurt = add(new SliderSetting("hurt", "Тряска при уроне", 0, 200, 5, 40, "%"));

	public CameraShakeModule() {
		super("camerashake", "Тряска камеры", "Сила покачивания при ходьбе и тряски при получении урона", Category.VISUAL, false);
	}
}
