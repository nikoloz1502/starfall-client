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
   public final BoolSetting shareServer = this.add(new BoolSetting("share_server", "Друзья видят, на каком сервере я играю", true));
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
   public final ModeSetting accentMode = this.add(
         new ModeSetting("accent_mode", "Акцент и цветовая гамма", 3, "Палитра", "Свой оттенок", "Радуга", "Цвет темы", "Гамма (2 цвета)", "Гамма (3 цвета)", "Гамма (4 цвета)")
      )
      .visibleWhen(() -> !this.israelMode.on());
   public final ColorSetting accent = this.add(new ColorSetting("accent", "Цвет акцента", Theme.ACCENTS[0], Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.is(0));
   public final ColorSetting gamma1 = this.add(new ColorSetting("gamma_1", "Цвет гаммы 1", 0xFF6EA8FF, Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.get() >= 4);
   public final ColorSetting gamma2 = this.add(new ColorSetting("gamma_2", "Цвет гаммы 2", 0xFFB57BFF, Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.get() >= 4);
   public final ColorSetting gamma3 = this.add(new ColorSetting("gamma_3", "Цвет гаммы 3", 0xFFFF6BD6, Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.get() >= 5);
   public final ColorSetting gamma4 = this.add(new ColorSetting("gamma_4", "Цвет гаммы 4", 0xFF4CF2BE, Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.get() >= 6);
   public final BoolSetting customThemeTint = this.add(new BoolSetting("custom_theme_tint", "Свой цвет темы и интерфейса", false))
      .visibleWhen(() -> !this.israelMode.on());
   public final ColorSetting themeTintColor = this.add(new ColorSetting("theme_tint_color", "Цвет фона темы", 0xFF142240, Theme.ACCENTS))
      .visibleWhen(() -> !this.israelMode.on() && this.customThemeTint.on());
   public final SliderSetting themeTintStrength = this.add(new SliderSetting("theme_tint_str", "Сила окрашивания темы", 10.0, 100.0, 5.0, 55.0, "%"))
      .visibleWhen(() -> !this.israelMode.on() && this.customThemeTint.on());
   public final SliderSetting hue = this.add(new SliderSetting("hue", "Оттенок", 0.0, 360.0, 1.0, 220.0, "°"))
      .visibleWhen(() -> !this.israelMode.on() && this.accentMode.is(1));
   public final SliderSetting saturation = this.add(new SliderSetting("saturation", "Насыщенность", 20.0, 100.0, 1.0, 70.0, "%"))
      .visibleWhen(() -> !this.israelMode.on() && (this.accentMode.is(1) || this.accentMode.is(2)));
   public final BoolSetting smoothShapes = this.add(new BoolSetting("smooth", "Плавное оформление (выкл = пиксельное)", true));
   public final ModeSetting pixelButtonShape = this.add(
         new ModeSetting("pixel_btn_shape", "Форма пиксельных кнопок", 0, "Квадратные", "Скошенные углы", "Ступенчатый пиксель", "Кристалл (Заострённые)", "Двойная рамка")
      )
      .visibleWhen(() -> !this.smoothShapes.on());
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
   public final ModeSetting hotbarBarsStyle = this.add(
         new ModeSetting(
            "hotbar_bars_style",
            "Значки хотбара (сердечки, броня, еда)",
            1,
            "Полоски (Starfall)",
            "Классика HD (Сердца / Щиты / Еда)",
            "Кристаллы (Рубины / Сапфиры)",
            "Неон Кибер",
            "Золотой Роял",
            "Зимние ❄",
            "Стеклянные (Liquid Glass)"
         )
      )
      .visibleWhen(() -> this.customHotbar.on());
   public final BoolSetting customXp = this.add(new BoolSetting("custom_xp", "Своя полоса опыта", true)).visibleWhen(() -> this.customHotbar.on());
   public final ModeSetting xpBarStyle = this.add(
         new ModeSetting(
            "xp_bar_style",
            "Стиль полосы опыта (XP)",
            0,
            "Starfall (Классика)",
            "Rainbow XP Bar (Радуга)",
            "Пульсар (Космос)",
            "Гамма темы (Градиент)",
            "Сегменты (Ячейки)"
         )
      )
      .visibleWhen(() -> this.customHotbar.on() && this.customXp.on());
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
   public final BoolSetting customOptions = this.add(new BoolSetting("custom_options", "Свои настройки игры (с расстановкой иконок)", true));
   public final BoolSetting themeWidgets = this.add(new BoolSetting("theme_widgets", "Оформлять кнопки и окна игры", true));
   public final BoolSetting themeInventory = this.add(new BoolSetting("theme_inventory", "Оформлять инвентарь и сундуки", true));
   public final ModeSetting wallpaper = this.add(
         new ModeSetting(
            "wallpaper",
            "Обои меню",
            0,
            "Планета с кольцами",
            "Северное сияние",
            "Туманность",
            "Стеклянные волны",
            "Песчаные дюны",
            "Планета с кольцами (Альт.)",
            "Ванильная панорама",
            "Frutiger Aero",
            "Dreamcore",
            "Weirdcore",
            "Minecraft Weirdcore",
            "Новогодняя",
            "Закат",
            "Горизонт событий",
            "Космос",
            "Стеклянные волны (2)",
            "Цветение сакуры",
            "Песчаные дюны (2)",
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
   public final BoolSetting menu3dEnabled = this.add(new BoolSetting("menu3d_in_ui", "3D-меню клиента в мире (Right Shift)", true));
   public final ActionSetting openMenu3dSettings = this.add(
      new ActionSetting("open_menu3d_cfg", "Настройки 3D-меню в мире", "Настроить 3D-меню", () -> {
         net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
         mc.setScreen(new dev.starfall.client.gui.StarfallScreen(null, dev.starfall.client.module.ModuleManager.WORLD_MENU_3D));
      })
   );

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
      return this.legacyCollection();
   }

   public boolean legacyWallpaperLook() {
      return this.legacyCollection();
   }

   public boolean smoothFontActive() {
      return this.smoothShapes.on() && this.smoothFont.on();
   }

   @Override
   public boolean isToggleable() {
      return false;
   }
}
