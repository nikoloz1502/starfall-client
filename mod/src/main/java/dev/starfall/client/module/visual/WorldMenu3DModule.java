package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.render.WorldMenu3D;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * 3D Holographic World Menu:
 *  - Opens Starfall menu directly in the 3D Minecraft world anchored in place
 *  - Choose between 2D-like smooth high-res UI in 3D OR classic voxel 3D panel
 *  - Controlled with your right hand (toggleable)
 *  - Auto-dissolves with a crisp click when you walk 2-3 blocks away
 *  - Resizable directly in 3D (- / +) or via slider
 *  - Friends see your 3D menu AND your vanilla Minecraft menus + live cursor & clicks
 */
public class WorldMenu3DModule extends Module {
	public final ModeSetting menuStyle = add(new ModeSetting("menu_style", "Вид 3D-меню", 0,
		"Как 2D-меню (Гладкое)", "Классический 3D"));
	public final BoolSetting handControl = add(new BoolSetting("hand_control", "Управление правой рукой", true));
	public final SliderSetting closeDistance = add(new SliderSetting("close_dist", "Дистанция растворения", 2.0, 5.0, 0.25, 2.8, " бл"));
	public final SliderSetting menuScale = add(new SliderSetting("menu_scale", "Размер 3D-меню", 0.5, 2.2, 0.1, 1.0, "x"));
	public final BoolSetting showToFriends = add(new BoolSetting("show_friends", "Друзья видят моё 3D-меню и клики", true));
	public final BoolSetting showVanillaToFriends = add(new BoolSetting("show_vanilla", "Друзья видят 3D-меню самого Minecraft", true));
	public final BoolSetting allowFriendControl = add(new BoolSetting("friend_control", "Разрешить менять мои настройки (пока меню открыто)", true));
	public final BoolSetting friendsOnlyControl = add(new BoolSetting("friends_only_ctrl", "Доступ к 3D-меню только друзьям Starfall", false));
	public final ActionSetting toggleNow = add(new ActionSetting("open_now", "Открыть / закрыть 3D-меню сейчас", "Переключить", () -> {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world != null) {
			mc.setScreen(null);
			WorldMenu3D.toggle(mc);
		}
	}));

	public WorldMenu3DModule() {
		super("menu_3d", "3D-меню в мире", "Открывает меню Starfall прямо в 3D-мире (управление рукой, видно друзьям, масштаб, удалённое управление)", Category.VISUAL, true);
	}

	@Override
	protected void onDisable() {
		WorldMenu3D.closeImmediate();
	}
}
