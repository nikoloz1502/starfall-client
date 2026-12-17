package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/** Animated 3D voxel companion that walks or floats beside the player. */
public class CompanionModule extends Module {
	public final ModeSetting companion = add(new ModeSetting("companion", "Компаньон", 0,
		"Звёздный дух", "Мини-дракон", "Котёнок", "Дрон-спутник", "Фея-огонёк", "Астральный лис",
		"Mini Me (мой скин)", "Мини-Пульсар"));
	public final ModeSetting side = add(new ModeSetting("side", "Позиция", 0, "Справа", "Слева", "Позади"));
	public final SliderSetting size = add(new SliderSetting("size", "Размер", 0.5, 1.8, 0.05, 1.0, "x"));
	public final SliderSetting distance = add(new SliderSetting("distance", "Дистанция", 0.7, 2.4, 0.1, 1.2, " бл"));
	public final SliderSetting heightOffset = add(new SliderSetting("height", "Высота полёта", -0.3, 1.0, 0.05, 0.25, ""));
	public final BoolSetting particles = add(new BoolSetting("particles", "Частицы компаньона", true));
	public final BoolSetting reactions = add(new BoolSetting("reactions", "Реакция на бой и прыжки", true));
	public final BoolSetting showFirstPerson = add(new BoolSetting("first_person", "Видно от 1-го лица", true));

	public CompanionModule() {
		super("companion", "Компаньон", "Анимированный 3D-спутник, который всегда ходит и летает рядом с тобой", Category.VISUAL, false);
	}

	/** Walking ground companions (Cat, Astral Fox, Mini Me) vs flying companions. */
	public boolean walksOnGround() {
		int t = companion.get();
		return t == 2 || t == 5 || t == 6;
	}
}
