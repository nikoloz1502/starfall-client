package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.CompanionAnthemAudio;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/** Animated 3D voxel companion that walks or floats beside the player (with classic MC mobs & Israel Mode). */
public class CompanionModule extends Module {
	public final ModeSetting companion = add(new ModeSetting("companion", "Компаньон", 0,
		"Звёздный дух", "Мини-дракон", "Котёнок", "Дрон-спутник", "Фея-огонёк", "Астральный лис",
		"Mini Me (мой скин)", "Мини-Пульсар",
		"Крипер", "Волк", "Эндермен", "Железный голем", "Пчела", "Аксолотль",
		"Израильский компаньон"));
	public final ModeSetting side = add(new ModeSetting("side", "Позиция", 0, "Справа", "Слева", "Позади"));
	public final ModeSetting moveMode = add(new ModeSetting("move_mode", "Движение питомца", 0, "Авто", "Всегда летать", "Всегда ходить"));
	public final SliderSetting size = add(new SliderSetting("size", "Размер", 0.5, 1.8, 0.05, 1.0, "x"));
	public final SliderSetting distance = add(new SliderSetting("distance", "Дистанция", 0.7, 2.4, 0.1, 1.2, " бл"));
	public final SliderSetting heightOffset = add(new SliderSetting("height", "Высота полёта", -0.3, 1.0, 0.05, 0.25, ""));
	public final BoolSetting particles = add(new BoolSetting("particles", "Частицы компаньона", true));
	public final BoolSetting reactions = add(new BoolSetting("reactions", "Реакция на бой и прыжки", true));
	public final BoolSetting showFirstPerson = add(new BoolSetting("first_person", "Видно от 1-го лица", true));
	public final BoolSetting sharePet = add(new BoolSetting("share_pet", "Показывать моего питомца друзьям", true));
	public final BoolSetting showOthers = add(new BoolSetting("show_others", "Видеть питомцев друзей", true));
	public final BoolSetting singAnthem = add(new BoolSetting("israel_anthem", "Петь гимн Израиля (Израильский компаньон)", true))
		.visibleWhen(() -> ModuleManager.INTERFACE.israelMode.on());
	public final SliderSetting anthemVolume = add(new SliderSetting("anthem_volume", "Громкость гимна", 10, 100, 5, 55, "%"))
		.visibleWhen(() -> ModuleManager.INTERFACE.israelMode.on() && singAnthem.on());

	public CompanionModule() {
		super("companion", "Компаньон", "Анимированный 3D-спутник (вкл. мобов Minecraft, Mini Me, Пульсар и Израильский режим)", Category.VISUAL, false);
	}

	/** Effective companion index (Israel Companion falls back to Star Wisp if Israel Mode is off). */
	public int effectiveKind() {
		int k = companion.get();
		if (k == 14 && !ModuleManager.INTERFACE.israelMode.on()) return 0;
		return k;
	}

	/** Walking ground companions vs flying companions (respects the player's moveMode choice!). */
	public boolean walksOnGround() {
		if (moveMode.is(1)) return false; // Always fly!
		if (moveMode.is(2)) return true;  // Always walk!
		return walksOnGround(effectiveKind());
	}

	public static boolean walksOnGround(int t) {
		return t == 2 || t == 5 || t == 6 || t == 8 || t == 9 || t == 10 || t == 11 || t == 13 || t == 14;
	}

	/** Compact MQTT payload describing our active pet for friends: "kind,scalePct,side,israelFlag,moveMode". */
	public String encodeLocal() {
		if (!isEnabled() || !sharePet.on()) return "";
		int k = effectiveKind();
		int sc = Math.max(50, Math.min(180, Math.round(size.getFloat() * 100f)));
		int sd = side.get();
		int isr = ModuleManager.INTERFACE.israelMode.on() ? 1 : 0;
		int mm = moveMode.get();
		return k + "," + sc + "," + sd + "," + isr + "," + mm;
	}

	@Override
	protected void onDisable() {
		CompanionAnthemAudio.stop();
	}
}
