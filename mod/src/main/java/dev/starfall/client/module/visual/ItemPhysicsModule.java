package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;

/**
 * Item Physics (Физика предметов):
 * Dropped items tumble naturally through the air and rest flat on block surfaces instead of hovering and spinning.
 */
public class ItemPhysicsModule extends Module {
	public final BoolSetting layFlat = add(new BoolSetting("lay_flat", "Класть предметы плашмя на землю", true));
	public final BoolSetting blockFlat = add(new BoolSetting("block_flat", "Ставить блоки ровно на грань", true));
	public final SliderSetting spinSpeed = add(new SliderSetting("spin_speed", "Скорость вращения в воздухе", 0.2, 3.0, 0.1, 1.2, "x"));
	public final SliderSetting scale = add(new SliderSetting("scale", "Размер предметов на земле", 0.6, 1.6, 0.05, 1.0, "x"));
	public final BoolSetting waterBob = add(new BoolSetting("water_bob", "Плавное покачивание в воде", true));

	public ItemPhysicsModule() {
		super("item_physics", "Физика предметов (Item Physics)", "Реалистичное падение и укладка выброшенных предметов на поверхности блоков", Category.VISUAL, true);
	}
}
