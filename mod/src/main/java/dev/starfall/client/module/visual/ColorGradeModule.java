package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.SliderSetting;

/** Colour saturation and grading of the world image (drawn by ColorGradeRenderer). */
public class ColorGradeModule extends Module {
	public final SliderSetting saturation = add(new SliderSetting("saturation", "Насыщенность цвета", 0, 250, 5, 140, "%"));
	public final SliderSetting vibrance = add(new SliderSetting("vibrance", "Сочность (тусклым цветам)", 0, 100, 5, 20, "%"));
	public final SliderSetting contrast = add(new SliderSetting("contrast", "Контраст", 50, 150, 5, 105, "%"));
	public final SliderSetting brightness = add(new SliderSetting("brightness", "Яркость", 50, 150, 5, 100, "%"));
	public final SliderSetting warmth = add(new SliderSetting("warmth", "Тёплый / холодный оттенок", -100, 100, 5, 0, "%"));
	public final SliderSetting vignette = add(new SliderSetting("vignette", "Виньетка", 0, 100, 5, 0, "%"));

	public ColorGradeModule() {
		super("colorgrade", "Насыщенность", "Насыщенность цвета, контраст, яркость, оттенок и виньетка мира", Category.VISUAL, false);
	}
}
