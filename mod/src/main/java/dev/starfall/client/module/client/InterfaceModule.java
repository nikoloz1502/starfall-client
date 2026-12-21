package dev.starfall.client.module.client;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;

public class InterfaceModule extends Module {
   public static final int ISRAEL_THEME = 15;
   public static final int ISRAEL_WALLPAPER = 19;
   public final ModeSetting language = this.add(
      new ModeSetting("language", "Язык / Language", 0, "Авто (как в игре)", "Русский", "English", "Español", "Українська", "Deutsch", "Français", "Português", "Polski", "Türkçe")
   );
   public final BoolSetting borderlessFullscreen = this.add(new BoolSetting("borderless_fullscreen", "Полный экран без чёрного экрана (F11)", true));
   public final ActionSetting hdrSettings = this.add(new ActionSetting("hdr_settings", "Настройки HDR", "Открыть", dev.starfall.client.util.HdrCompat::openSettings))
      .visibleWhen(dev.starfall.client.util.HdrCompat::installed);
   public final BoolSetting israelMode = this.add(new BoolSetting("israel_mode", "Режим Израиля", false));
   public final ModeSetting themePack = this.add(new ModeSetting("theme_pack", "Набор тем", 0, "Новые", "Legacy")).visibleWhen(() -> !this.israelMode.on());
   public final ModeSetting theme = this.add(
         new ModeSetting(
            "theme",
            "Тема",
            0,
            "Тёмная",
            "Полночь",
            "OLED",
            "Графит",
            "Аметист",
            "Стекло",
            "Frutiger Aero",
            "Dreamcore",
            "Weirdcore",
            "Minecraft Weirdcore",
            "Новогодняя",
            "Aurora",
            "Sakura",
            "Dune",
            "Glacier"
         )
      )
      .visibleWhen(() -> !this.israelMode.on() && !this.legacyCollection());
   public final ModeSetting legacyTheme = this.add(
         new ModeSetting(
            "legacy_theme",
            "Тема Legacy",
            0,
            "Тёмная · Legacy",
            "Полночь · Legacy",
            "OLED · Legacy",
            "Графит · Legacy",
            "Аметист · Legacy",
            "Стекло · Legacy",
            "Frutiger Aero · Legacy",
            "Dreamcore · Legacy",
            "Weirdcore · Legacy",
            "Minecraft Weirdcore · Legacy",
            "Новогодняя · Legacy"
         )
      )
      .visibleWhen(this::legacyCollection);
   public final BoolSetting themeSky = this.add(new BoolSetting("theme_sky", "Небо темы (Aero, Dreamcore, Weirdcore, MC Weirdcore, Новогодняя)", true));
   public final ModeSetting accentMode = this.add(new ModeSetting("accent_mode", "Акцентный цвет", 3, "Палитра", "Свой оттенок", "Радуга", "Цвет темы"))
      .visibleWhen(() -> !this.israelMode.on());
   public final ColorSetting accent = this.add(new ColorSetting("accent", "Цвет акцента", Theme.ACCENTS[0], Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.is(0));
   public final SliderSetting hue = this.add(new SliderSetting("hue", "Оттенок", 0.0, 360.0, 1.0, 220.0, "°"))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.is(1));
   public final SliderSetting saturation = this.add(new SliderSetting("saturation", "Насыщенность", 20.0, 100.0, 1.0, 70.0, "%"))
      .visibleWhen(() -> !this.israelMode.on() && (this.accentMode.is(1) || this.accentMode.is(2)));
   public final BoolSetting smoothShapes = this.add(new BoolSetting("smooth", "Плавное оформление (выкл = пиксельное)", true));
   public final BoolSetting liquidGlass = this.add(new BoolSetting("liquid_glass", "Жидкое стекло (Liquid Glass) на всех темах", true))
      .visibleWhen(() -> this.smoothShapes.on() && !this.legacyCollection());
   public final BoolSetting smoothFont = this.add(new BoolSetting("smooth_font", "Гладкий шрифт во всей игре", true)).visibleWhen(() -> this.smoothShapes.on());
   public final ModeSetting smoothFontVariant = this.add(
         new ModeSetting("smooth_font_variant", "Шрифт (только в стиле Гладкий)", 0, dev.starfall.client.util.CustomSmoothFont.VARIANT_NAMES)
      )
      .visibleWhen(this::smoothFontActive);
   public final ActionSetting customFontPick = this.add(
         new ActionSetting("custom_font_pick", "Загрузить свой шрифт (.ttf / .otf)", "Выбрать из Проводника", dev.starfall.client.util.CustomSmoothFont::chooseCustom)
      )
      .visibleWhen(this::smoothFontActive);
   public final BoolSetting glow = this.add(new BoolSetting("glow", "Свечение акцента", true));
   public final ModeSetting corners = this.add(new ModeSetting("corners", "Углы", 2, "Острые", "Мягкие", "Круглые"));
   public final SliderSetting panelOpacity = this.add(new SliderSetting("panel_opacity", "Непрозрачность панели", 60.0, 100.0, 1.0, 96.0, "%"));
   public final BoolSetting blur = this.add(new BoolSetting("blur", "Размытие фона", true));
   public final SliderSetting dim = this.add(new SliderSetting("dim", "Затемнение фона", 0.0, 90.0, 1.0, 35.0, "%"));
   public final SliderSetting scale = this.add(new SliderSetting("scale", "Масштаб меню", 0.7, 1.3, 0.05, 1.0, "x"));
   public final ModeSetting menuLayout = this.add(
      new ModeSetting("menu_layout", "Расположение кнопок меню клиента", 0, "Слева (Классика)", "Справа", "Сверху (Вкладки)", "Снизу (Dock)", "Иконки слева")
   );
   public final ModeSetting columns = this.add(new ModeSetting("columns", "Колонки карточек", 0, "Авто", "2", "3", "4"));
   public final BoolSetting compact = this.add(new BoolSetting("compact", "Компактные карточки", false));
   public final BoolSetting animations = this.add(new BoolSetting("animations", "Анимации", true));
   public final ModeSetting openStyle = this.add(new ModeSetting("open_style", "Анимация открытия", 0, "Масштаб", "Снизу", "Затухание"))
      .visibleWhen(() -> this.animations.on());
   public final SliderSetting animSpeed = this.add(new SliderSetting("anim_speed", "Скорость анимаций", 0.5, 2.5, 0.1, 1.0, "x"))
      .visibleWhen(() -> this.animations.on());
   public final BoolSetting hudTheme = this.add(new BoolSetting("hud_theme", "HUD в стиле темы", true));
   public final BoolSetting customHotbar = this.add(new BoolSetting("custom_hotbar", "Своя нижняя панель: ячейки, здоровье, голод", true));
   public final ModeSetting hotbarStyle = this.add(
         new ModeSetting(
            "hotbar_style",
            "Стиль хотбара",
            0,
            "Starfall (Стекло)",
            "Liquid Glass Капсула",
            "Неон Кибер",
            "Минимал (Полоса)",
            "Minecraft Classic+",
            "Плавающий Dock",
            "Прозрачный"
         )
      )
      .visibleWhen(() -> this.customHotbar.on());
   public final ModeSetting hotbarOrientation = this.add(
         new ModeSetting("hotbar_orient", "Ориентация хотбара", 0, "Горизонтальный", "Вертикальный")
      )
      .visibleWhen(() -> this.customHotbar.on());
   public final SliderSetting hotbarScale = this.add(new SliderSetting("hotbar_scale", "Масштаб хотбара", 0.65, 1.45, 0.05, 1.0, "x"))
      .visibleWhen(() -> this.customHotbar.on());
   public final SliderSetting hotbarPosX = this.add(new SliderSetting("hotbar_x", "Позиция хотбара X (или в редакторе HUD)", 0.0, 100.0, 0.5, 50.0, "%"))
      .visibleWhen(() -> this.customHotbar.on());
   public final SliderSetting hotbarPosY = this.add(new SliderSetting("hotbar_y", "Позиция хотбара Y (или в редакторе HUD)", 0.0, 100.0, 0.5, 100.0, "%"))
      .visibleWhen(() -> this.customHotbar.on());
   public final ActionSetting resetHotbar = this.add(new ActionSetting("hotbar_reset", "Сбросить позицию хотбара", "В центр снизу", () -> {
      this.hotbarPosX.set(50.0);
      this.hotbarPosY.set(100.0);
      this.hotbarScale.set(1.0);
      this.hotbarOrientation.set(0);
      dev.starfall.client.Config.save();
   })).visibleWhen(() -> this.customHotbar.on());
   public final BoolSetting barNumbers = this.add(new BoolSetting("bar_numbers", "Числа на полосах здоровья и голода", true))
      .visibleWhen(() -> this.customHotbar.on());
   public final BoolSetting customXp = this.add(new BoolSetting("custom_xp", "Своя полоса опыта", true)).visibleWhen(() -> this.customHotbar.on());
   public final BoolSetting inventoryLogo = this.add(new BoolSetting("inventory_logo", "Логотип Starfall над инвентарём", true));
   public final BoolSetting customTitle = this.add(new BoolSetting("custom_title", "Своё главное меню Starfall", true));
   public final ModeSetting titleLayout = this.add(
         new ModeSetting(
            "title_layout",
            "Кнопки в главном меню",
            0,
            "Сбоку слева",
            "По центру (Вертикально)",
            "Сбоку справа",
            "Нижний Dock (В ряд)",
            "Левая панель (Во всю высоту)",
            "Сетка по центру (2×3)"
         )
      )
      .visibleWhen(() -> this.customTitle.on());
   public final BoolSetting customPause = this.add(new BoolSetting("custom_pause", "Своё плавное меню паузы (Esc)", true));
   public final BoolSetting themeWidgets = this.add(new BoolSetting("theme_widgets", "Оформлять кнопки и окна игры", true));
   public final BoolSetting themeInventory = this.add(new BoolSetting("theme_inventory", "Оформлять инвентарь и сундуки", true));
   public final ModeSetting wallpaper = this.add(
         new ModeSetting(
            "wallpaper",
            "Обои меню",
            0,
            "Планета с кольцами",
            "Северное сияние",
            "Аметистовая туманность",
            "Стеклянные волны (старый слот)",
            "Песчаные дюны (старый слот)",
            "Планета с кольцами (старый слот)",
            "Ванильная панорама",
            "Frutiger Aero",
            "Dreamcore",
            "Weirdcore",
            "Minecraft Weirdcore",
            "Новогодняя",
            "Маяк",
            "Горизонт событий",
            "Графитовый цех",
            "Стеклянные волны",
            "Цветение сакуры",
            "Песчаные дюны",
            "Ледяная пещера"
         )
      )
      .visibleWhen(() -> !this.israelMode.on() && !this.legacyCollection());
   public final ModeSetting legacyWallpaper = this.add(
         new ModeSetting(
            "legacy_wallpaper",
            "Обои Legacy",
            0,
            "Космос",
            "Сияние",
            "Туманность",
            "Волны",
            "Закат",
            "Звездопад",
            "Ванильная панорама",
            "Холмы и пузыри",
            "Лестница в облака",
            "Пустое поле",
            "Пиксельная равнина",
            "Зимняя деревня"
         )
      )
      .visibleWhen(this::legacyCollection);
   public final SliderSetting wallpaperSpeed = this.add(new SliderSetting("wallpaper_speed", "Скорость обоев", 0.1, 3.0, 0.1, 1.0, "x"))
      .visibleWhen(() -> this.selectedWallpaper() != 6);
   public final BoolSetting wallpaperAccent = this.add(new BoolSetting("wallpaper_accent", "Обои в цвет акцента", false))
      .visibleWhen(() -> this.selectedWallpaper() != 6);
   public final BoolSetting sounds = this.add(new BoolSetting("sounds", "Звуки интерфейса", true));
   public final ModeSetting soundPack = this.add(
      new ModeSetting("sound_pack", "Звуковой набор", 0, "Бархат", "Стекло (Капля)", "Механика (Lo-Fi)", "Свой звук")
   );
   public final ActionSetting customSound = this.add(new ActionSetting("custom_sound", "Свой звук интерфейса (WAV)", "Выбрать", UiSounds::chooseCustom));
   public final SliderSetting soundVolume = this.add(new SliderSetting("sound_volume", "Громкость интерфейса", 0.0, 100.0, 5.0, 35.0, "%"));
   public final BoolSetting soundNavigation = this.add(new BoolSetting("sound_navigation", "Звук открытия и закрытия меню", true));
   public final BoolSetting soundNotifications = this.add(new BoolSetting("sound_notifications", "Звук уведомлений", true));
   public final ActionSetting soundPreview = this.add(new ActionSetting("sound_preview", "Проверка звука", "Прослушать", UiSounds::preview));
   public final BoolSetting titleButton = this.add(new BoolSetting("title_button", "Кнопка в главном меню и паузе", true));

   public InterfaceModule() {
      super("interface", "Интерфейс", "Тема, цвета, анимации и размер меню Starfall", Category.CLIENT, true);
   }

   public boolean legacyCollection() {
      return !this.israelMode.on() && this.themePack.is(1);
   }

   public int selectedTheme() {
      return this.israelMode.on() ? 15 : (this.legacyCollection() ? this.legacyTheme : this.theme).get();
   }

   public int selectedWallpaper() {
      return this.israelMode.on() ? 19 : (this.legacyCollection() ? this.legacyWallpaper : this.wallpaper).get();
   }

   public boolean legacyThemeLook() {
      int id = this.selectedTheme();
      return this.legacyCollection() != (id >= 6 && id <= 10);
   }

   public boolean legacyWallpaperLook() {
      int id = this.selectedWallpaper();
      return this.legacyCollection() != (id >= 7 && id <= 11);
   }

   public boolean smoothFontActive() {
      return this.smoothShapes.on() && this.smoothFont.on();
   }

   @Override
   public boolean isToggleable() {
      return false;
   }
}
