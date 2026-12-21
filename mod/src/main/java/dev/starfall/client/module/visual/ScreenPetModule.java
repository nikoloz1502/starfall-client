package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/**
 * Cute animated 2D mini-pet living on your screen!
 * Walks along the screen edge, sits and blinks, curls up to sleep (Zzz), and munches popcorn with flying crumbs.
 */
public class ScreenPetModule extends Module {
	public final ModeSetting petType = add(new ModeSetting(
		"pet_type",
		"Вид питомца на экране",
		0,
		"Котёнок",
		"Лисичка",
		"Аксолотль",
		"Панда",
		"Пингвин ❄",
		"Мини-Крипер"
	));

	public final ModeSetting behavior = add(new ModeSetting(
		"behavior",
		"Поведение",
		0,
		"Живой (Авто)",
		"Ходить",
		"Сидеть",
		"Спать",
		"Кушать попкорн"
	));

	public final SliderSetting size = add(new SliderSetting("size", "Размер питомца", 0.7, 2.2, 0.1, 1.2, "x"));
	public final SliderSetting bottomOffset = add(new SliderSetting("bottom_offset", "Высота от низа экрана", 0.0, 120.0, 2.0, 26.0, "px"));
	public final SliderSetting walkSpeed = add(new SliderSetting("walk_speed", "Скорость прогулки", 0.5, 2.0, 0.1, 1.0, "x"));
	public final BoolSetting showInMenus = add(new BoolSetting("show_in_menus", "Показывать в меню", true));

	public ScreenPetModule() {
		super(
			"screen_pet",
			"Мини-питомец на экран",
			"Милый питомец на экране: гуляет, сидит, спит (Zzz) и хрустит попкорном!",
			Category.HUD,
			false
		);
	}
}
