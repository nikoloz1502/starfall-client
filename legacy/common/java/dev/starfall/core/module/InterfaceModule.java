package dev.starfall.core.module;

import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ColorSetting;
import dev.starfall.core.setting.ModeSetting;
import dev.starfall.core.setting.Setting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.Theme;

/** Look and feel of the Starfall menu (same options as the 1.21.11 client). */
public class InterfaceModule extends Module {
	public final ModeSetting language = add(new ModeSetting("language", "Язык / Language", 0, "Авто (как в игре)", "Русский", "English"));
	public final ModeSetting theme = add(new ModeSetting("theme", "Тема", 0, "Тёмная", "Полночь", "OLED", "Графит", "Аметист", "Стекло",
		"Frutiger Aero", "Dreamcore", "Weirdcore", "Minecraft Weirdcore", "Новогодняя"));
	public final ModeSetting accentMode = add(new ModeSetting("accent_mode", "Акцентный цвет", 0, "Палитра", "Свой оттенок", "Радуга"));
	public final ColorSetting accent = add(new ColorSetting("accent", "Цвет акцента", Theme.ACCENTS[0], Theme.ACCENTS))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return accentMode.is(0);
			}
		});
	public final SliderSetting hue = add(new SliderSetting("hue", "Оттенок", 0, 360, 1, 220, "°"))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return accentMode.is(1);
			}
		});
	public final SliderSetting saturation = add(new SliderSetting("saturation", "Насыщенность", 20, 100, 1, 70, "%"))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return !accentMode.is(0);
			}
		});
	public final BoolSetting smoothShapes = add(new BoolSetting("smooth", "Плавное оформление (выкл = пиксельное)", true));
	public final BoolSetting smoothFont = add(new BoolSetting("smooth_font", "Гладкий шрифт во всей игре", true))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return smoothShapes.on();
			}
		});
	public final BoolSetting glow = add(new BoolSetting("glow", "Свечение акцента", true));
	public final ModeSetting corners = add(new ModeSetting("corners", "Углы", 2, "Острые", "Мягкие", "Круглые"));
	public final SliderSetting panelOpacity = add(new SliderSetting("panel_opacity", "Непрозрачность панели", 60, 100, 1, 96, "%"));
	public final BoolSetting blur = add(new BoolSetting("blur", "Размытие фона", true));
	public final SliderSetting dim = add(new SliderSetting("dim", "Затемнение фона", 0, 90, 1, 35, "%"));
	public final SliderSetting scale = add(new SliderSetting("scale", "Масштаб меню", 0.7, 1.3, 0.05, 1.0, "x"));
	public final ModeSetting columns = add(new ModeSetting("columns", "Колонки карточек", 0, "Авто", "2", "3", "4"));
	public final BoolSetting compact = add(new BoolSetting("compact", "Компактные карточки", false));
	public final BoolSetting animations = add(new BoolSetting("animations", "Анимации", true));
	public final ModeSetting openStyle = add(new ModeSetting("open_style", "Анимация открытия", 0, "Масштаб", "Снизу", "Затухание"))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return animations.on();
			}
		});
	public final SliderSetting animSpeed = add(new SliderSetting("anim_speed", "Скорость анимаций", 0.5, 2.5, 0.1, 1.0, "x"))
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return animations.on();
			}
		});
	public final BoolSetting hudTheme = add(new BoolSetting("hud_theme", "HUD в стиле темы", true));
	public final BoolSetting sounds = add(new BoolSetting("sounds", "Звук нажатий", true));

	public InterfaceModule() {
		super("interface", "Интерфейс", "Тема, цвета, анимации и размер меню Starfall", Category.CLIENT, true);
	}

	public boolean smoothFontActive() {
		return smoothShapes.on() && smoothFont.on();
	}

	@Override
	public boolean isToggleable() {
		return false;
	}
}
