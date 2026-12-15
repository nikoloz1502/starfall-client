package dev.starfall.client.module.combat;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.SliderSetting;

/** Settings for custom entity hitboxes (drawn by WorldOverlays). */
public class HitboxModule extends Module {
	public final ColorSetting playerColor = add(new ColorSetting("player_color", "Цвет игроков", 0xFFFF5B6E));
	public final ColorSetting mobColor = add(new ColorSetting("mob_color", "Цвет мобов", 0xFF5BE37D));
	public final ColorSetting hitColor = add(new ColorSetting("hit_color", "Цвет цели после удара", 0xFFFFD25B));
	public final BoolSetting mobs = add(new BoolSetting("mobs", "Показывать мобов", true));
	public final BoolSetting items = add(new BoolSetting("items", "Показывать предметы", false));
	public final BoolSetting look = add(new BoolSetting("look", "Линия взгляда", true));
	public final BoolSetting fill = add(new BoolSetting("fill", "Заливка", false));
	public final SliderSetting width = add(new SliderSetting("width", "Толщина линий", 1, 6, 0.5, 2));
	public final SliderSetting range = add(new SliderSetting("range", "Дальность", 8, 96, 4, 48, " бл."));

	public HitboxModule() {
		super("hitbox", "Хитбоксы", "Свои хитбоксы сущностей: цвета, заливка, линия взгляда", Category.COMBAT, false);
	}
}
