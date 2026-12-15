package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;

/** Settings for markers (see dev.starfall.client.markers.Markers). */
public class MarkersModule extends Module {
	public final SliderSetting seconds = add(new SliderSetting("seconds", "Сколько держится метка", 5, 120, 5, 30, " с"));
	public final BoolSetting share = add(new BoolSetting("share", "Показывать метки друзьям со Starfall", true));
	public final BoolSetting beam = add(new BoolSetting("beam", "Луч над меткой", true));

	public MarkersModule() {
		super("markers", "Метки", "Метка на блок по колёсику мыши; видна вам и друзьям со Starfall", Category.GAMEPLAY, true);
	}
}
