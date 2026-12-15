package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.SliderSetting;

/** Settings for the custom block selection outline (drawn by WorldOverlays). */
public class BlockOutlineModule extends Module {
	public final ColorSetting color = add(new ColorSetting("color", "Цвет обводки", 0xFF5B8CFF));
	public final BoolSetting chroma = add(new BoolSetting("chroma", "Радужная обводка", false));
	public final BoolSetting accent = add(new BoolSetting("accent", "В цвет акцента меню", false));
	public final SliderSetting width = add(new SliderSetting("width", "Толщина", 1, 8, 0.5, 3));
	public final SliderSetting opacity = add(new SliderSetting("opacity", "Непрозрачность линий", 10, 100, 5, 90, "%"));
	public final SliderSetting fill = add(new SliderSetting("fill", "Заливка блока", 0, 80, 5, 15, "%"));

	public BlockOutlineModule() {
		super("blockoutline", "Обводка блоков", "Свой цвет, толщина, заливка и радуга для выделения блока", Category.VISUAL, false);
	}
}
