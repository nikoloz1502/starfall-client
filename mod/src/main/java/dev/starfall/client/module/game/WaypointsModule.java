package dev.starfall.client.module.game;

import dev.starfall.client.gui.WaypointEditScreen;
import dev.starfall.client.gui.WaypointListScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import net.minecraft.client.MinecraftClient;

/** Settings for waypoints and GPS (see dev.starfall.client.waypoints.Waypoints). */
public class WaypointsModule extends Module {
	public final BoolSetting chatLinks = add(new BoolSetting("chat_links", "Координаты в чате можно нажать", true));
	public final BoolSetting chatButton = add(new BoolSetting("chat_button", "Кнопка GPS в чате", true));
	public final BoolSetting arrow = add(new BoolSetting("arrow", "Стрелка GPS под прицелом", true));
	public final BoolSetting beam = add(new BoolSetting("beam", "Луч над точками", true));
	public final BoolSetting arrive = add(new BoolSetting("arrive", "Убирать GPS, когда дошёл", true));
	private final ActionSetting list = add(new ActionSetting("list", "Мои точки", "Открыть", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new WaypointListScreen(mc.currentScreen));
	}));
	private final ActionSetting create = add(new ActionSetting("create", "Новая точка", "Создать", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.setScreen(new WaypointEditScreen(mc.currentScreen, null));
	}));

	public WaypointsModule() {
		super("waypoints", "Точки и GPS", "Точки с названием и GPS: кнопка GPS в чате, нажатие на координаты в чате", Category.GAMEPLAY, true);
	}
}
