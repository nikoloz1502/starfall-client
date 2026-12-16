package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;

/** Customizes the shimmering enchantment glint colour on items and armor. */
public class GlintModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("mode", "Режим цвета", 0, "Палитра", "Свой оттенок", "Цвет темы", "Радуга", "Пульсар"));
	public final ColorSetting color = add(new ColorSetting("color", "Цвет свечения", 0xFF5CE8FF,
		new int[]{0xFF5CE8FF, 0xFF7C9CFF, 0xFFFF5BD6, 0xFFFF5E73, 0xFFFFC857, 0xFF4BE08A, 0xFFB86BFF, 0xFFFFFFFF}))
		.visibleWhen(() -> mode.is(0));
	public final SliderSetting hue = add(new SliderSetting("hue", "Оттенок", 0, 360, 1, 195, "°"))
		.visibleWhen(() -> mode.is(1));
	public final SliderSetting saturation = add(new SliderSetting("saturation", "Насыщенность", 20, 100, 1, 88, "%"))
		.visibleWhen(() -> mode.is(1) || mode.is(3));
	public final SliderSetting brightness = add(new SliderSetting("brightness", "Яркость", 35, 160, 5, 105, "%"));
	public final SliderSetting speed = add(new SliderSetting("speed", "Скорость перелива", 0.2, 3.0, 0.1, 1.0, "x"))
		.visibleWhen(() -> mode.is(3) || mode.is(4));

	public GlintModule() {
		super("glint", "Цвет зачарования", "Меняет переливающийся эффект зачарования на предметах и броне", Category.VISUAL, false);
	}

	public int targetRgb() {
		float sat = saturation.getFloat() / 100f;
		long now = System.currentTimeMillis();
		double spd = speed.get();
		return switch (mode.get()) {
			case 1 -> Render.hsv(hue.getFloat() / 360f, sat, 1f);
			case 2 -> Theme.accent;
			case 3 -> {
				float h = (float) ((now * 0.00022 * spd) % 1.0);
				yield Render.hsv(h, sat, 1f);
			}
			case 4 -> {
				float mix = 0.5f + 0.5f * (float) Math.sin(now * 0.0032 * spd);
				yield Render.lerpColor(0xFF4AF4FF, 0xFFA663FF, mix);
			}
			default -> color.argb();
		};
	}
}
