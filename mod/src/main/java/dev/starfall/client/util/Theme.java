package dev.starfall.client.util;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;

public final class Theme {
   public static final int[] ACCENTS = new int[]{-10777345, -6587393, -2073601, -42130, -26035, -11685, -10755203, -11546171};
   private static final int[] THEME_ACCENTS = new int[]{
      0xFF6EA8FF, // 0 Dark (sapphire ice)
      0xFF5CC8FF, // 1 Midnight (electric sky)
      0xFF7C9CFF, // 2 OLED (neon sapphire)
      0xFFB8C8E0, // 3 Graphite (platinum mist)
      -3825409,   // 4 Amethyst (untouched)
      -6562561,   // 5 Glass (untouched)
      -14702862,  // 6 Frutiger Aero (untouched)
      0xFF86A8FF, // 7 Dreamcore (pastel periwinkle)
      0xFFF27D76, // 8 Weirdcore (vintage coral)
      -8145056,   // 9 Minecraft Weirdcore (untouched)
      0xFFFFD97A, // 10 New Year (champagne gold)
      0xFF4CF2BE, // 11 Aurora (polar mint)
      0xFFFF8FC2, // 12 Sakura (rose quartz)
      0xFFFFB85C, // 13 Dune (amber gold)
      0xFF7CE0FF  // 14 Glacier (arctic crystal)
   };
   public static int accent = ACCENTS[0];
   public static int ON_ACCENT = -16777216;
   public static int BACKDROP = -267382249;
   public static int SIDEBAR = -16052975;
   public static int CARD = -14999769;
   public static int CARD_HOVER = -14473164;
   public static int CARD_ON = -14801613;
   public static int LINE = -14012614;
   public static int TEXT = -1446670;
   public static int SUBTEXT = -7564381;
   public static int MUTED = -10656653;
   public static int SWITCH_OFF = -13288632;
   public static int radius = 4;
   public static boolean glow = true;
   public static boolean glass;
   public static boolean liquidGlass;
   public static boolean smooth = true;
   private static int lastTheme = -1;
   private static boolean lastLegacyCollection;
   private static boolean lastThemeSky = true;
   private static final int[] WALLPAPERS = new int[]{0, 12, 13, 0, 2, 15, 7, 8, 9, 10, 11, 1, 16, 17, 18};
   public static int[] gammaColors = new int[]{0xFF6EA8FF, 0xFFB57BFF};

   public static int gradientAt(float t) {
      int n = gammaColors == null ? 0 : gammaColors.length;
      if (n <= 1) return accent;
      float u = Math.max(0.0F, Math.min(1.0F, t)) * (n - 1);
      int idx = Math.min(n - 2, (int) u);
      return Render.lerpColor(gammaColors[idx], gammaColors[idx + 1], u - idx);
   }
   private static final int[] PREVIOUS_WALLPAPERS = new int[]{0, 0, 0, 0, 0, 0, 7, 8, 9, 10, 11, 1, 2, 4, 0};

   private Theme() {
   }

   public static void update() {
      InterfaceModule ui = ModuleManager.INTERFACE;
      int picked = ui.selectedTheme();
      boolean israel = ui.israelMode.on();
      boolean legacy = ui.legacyThemeLook();
      boolean legacyCollection = ui.legacyCollection();
      int opacity = (int)Math.round(ui.panelOpacity.get() * 2.55);
      int backdrop;
      int sidebar;
      switch (picked) {
         case 1: // Midnight (deep velvety cobalt)
            backdrop = 0x050C1F;
            sidebar = 0x040917;
            CARD = 0xFF0E1D3D;
            CARD_HOVER = 0xFF162A54;
            CARD_ON = 0xFF12254A;
            LINE = 0xFF233E73;
            TEXT = 0xFFF0F6FF;
            SUBTEXT = 0xFF9AB6E0;
            MUTED = 0xFF607BA8;
            SWITCH_OFF = 0xFF1E325C;
            break;
         case 2: // OLED (pure ink black + crisp contours)
            backdrop = 0x000000;
            sidebar = 0x000000;
            CARD = 0xFF0C0E14;
            CARD_HOVER = 0xFF171A26;
            CARD_ON = 0xFF111524;
            LINE = 0xFF24293B;
            TEXT = 0xFFFAFAFF;
            SUBTEXT = 0xFF9EA4B8;
            MUTED = 0xFF62687C;
            SWITCH_OFF = 0xFF202430;
            break;
         case 3: // Graphite (matte titanium carbon)
            backdrop = 0x12141A;
            sidebar = 0x0E1015;
            CARD = 0xFF1D212A;
            CARD_HOVER = 0xFF292E3A;
            CARD_ON = 0xFF232834;
            LINE = 0xFF394050;
            TEXT = 0xFFF4F6FA;
            SUBTEXT = 0xFFB0B8C8;
            MUTED = 0xFF7A8394;
            SWITCH_OFF = 0xFF323846;
            break;
         case 4:
            backdrop = 1380130;
            sidebar = 1051418;
            CARD = -14608333;
            CARD_HOVER = -13950910;
            CARD_ON = -14213827;
            LINE = -13161902;
            TEXT = -988673;
            SUBTEXT = -5925436;
            MUTED = -9543024;
            SWITCH_OFF = -12964523;
            break;
         case 5:
            backdrop = 0x0C1524;
            sidebar = 0x08101C;
            CARD = 0x24FFFFFF;
            CARD_HOVER = 0x3CFFFFFF;
            CARD_ON = 0x32FFFFFF;
            LINE = 0x66FFFFFF;
            TEXT = -1;
            SUBTEXT = 0xFFE6F0FF;
            MUTED = 0xFFB8CCE6;
            SWITCH_OFF = 0x48FFFFFF;
            break;
         case 6:
            backdrop = 1931458;
            sidebar = 1600176;
            CARD = -13660200;
            CARD_HOVER = -12278810;
            CARD_ON = -12870686;
            LINE = -9650704;
            TEXT = -1;
            SUBTEXT = -1771777;
            MUTED = -4662032;
            SWITCH_OFF = -10835746;
            break;
         case 7: // Dreamcore (airier harmonious lavender-sky pastel)
            backdrop = 0x5E72A8;
            sidebar = 0x51659B;
            CARD = 0xFF7488BF;
            CARD_HOVER = 0xFF889CD4;
            CARD_ON = 0xFF7F95CE;
            LINE = 0xFFB8CAFA;
            TEXT = 0xFFFFFFFF;
            SUBTEXT = 0xFFEBF2FF;
            MUTED = 0xFFC5D4F8;
            SWITCH_OFF = 0xFF8FA2D6;
            break;
         case 8: // Weirdcore (rich vintage charcoal-olive + warm cream)
            backdrop = 0x141916;
            sidebar = 0x101412;
            CARD = 0xFF212823;
            CARD_HOVER = 0xFF2E3730;
            CARD_ON = 0xFF2A322A;
            LINE = 0xFF475248;
            TEXT = 0xFFF7F4EA;
            SUBTEXT = 0xFFC2C6B8;
            MUTED = 0xFF888E80;
            SWITCH_OFF = 0xFF3E463F;
            break;
         case 9:
            backdrop = 1975830;
            sidebar = 1581074;
            CARD = -13747422;
            CARD_HOVER = -13088727;
            CARD_ON = -12964318;
            LINE = -12232902;
            TEXT = -1379622;
            SUBTEXT = -5588338;
            MUTED = -8746396;
            SWITCH_OFF = -11904454;
            break;
         case 10: // New Year (deep spruce evening + champagne gold)
            backdrop = 0x081C16;
            sidebar = 0x061611;
            CARD = 0xFF123026;
            CARD_HOVER = 0xFF1A4235;
            CARD_ON = 0xFF282820;
            LINE = 0xFF335948;
            TEXT = 0xFFFFF8EC;
            SUBTEXT = 0xFFE2CEA4;
            MUTED = 0xFF8FA897;
            SWITCH_OFF = 0xFF23473A;
            break;
         case 11: // Aurora (arctic fjord + luminous polar mint)
            backdrop = 0x05161C;
            sidebar = 0x041116;
            CARD = 0xFF0E2E37;
            CARD_HOVER = 0xFF153F4B;
            CARD_ON = 0xFF123A43;
            LINE = 0xFF245F6C;
            TEXT = 0xFFE9FFF8;
            SUBTEXT = 0xFF9EDBD0;
            MUTED = 0xFF629E96;
            SWITCH_OFF = 0xFF1C4A54;
            break;
         case 12: // Sakura (velvet plum dusk + rose quartz)
            backdrop = 0x1A0F1C;
            sidebar = 0x140B16;
            CARD = 0xFF2F1B32;
            CARD_HOVER = 0xFF422647;
            CARD_ON = 0xFF3B2140;
            LINE = 0xFF683E6B;
            TEXT = 0xFFFFF2FA;
            SUBTEXT = 0xFFE6BED8;
            MUTED = 0xFFA87E9B;
            SWITCH_OFF = 0xFF4E2E52;
            break;
         case 13: // Dune (cinematic desert espresso + radiant amber)
            backdrop = 0x18110B;
            sidebar = 0x120D08;
            CARD = 0xFF2D2116;
            CARD_HOVER = 0xFF3E2E1F;
            CARD_ON = 0xFF38291B;
            LINE = 0xFF664C34;
            TEXT = 0xFFFFF5E8;
            SUBTEXT = 0xFFE0C6A4;
            MUTED = 0xFF9F8466;
            SWITCH_OFF = 0xFF4A3725;
            break;
         case 14: // Glacier (arctic deep ice + crystal aqua)
            backdrop = 0x081522;
            sidebar = 0x06101B;
            CARD = 0xFF12273A;
            CARD_HOVER = 0xFF1B3852;
            CARD_ON = 0xFF17314A;
            LINE = 0xFF2E597C;
            TEXT = 0xFFF0FAFF;
            SUBTEXT = 0xFFB0D6EC;
            MUTED = 0xFF6D98B4;
            SWITCH_OFF = 0xFF22425E;
            break;
         case 15:
            backdrop = 1456996;
            sidebar = 1126226;
            CARD = -14398083;
            CARD_HOVER = -13475173;
            CARD_ON = -13672288;
            LINE = -9397552;
            TEXT = -525057;
            SUBTEXT = -3875336;
            MUTED = -5190423;
            SWITCH_OFF = -11832933;
            break;
         default: // 0 Dark (rich sapphire obsidian)
            backdrop = 0x070B14;
            sidebar = 0x050810;
            CARD = 0xFF11192B;
            CARD_HOVER = 0xFF1A2540;
            CARD_ON = 0xFF152038;
            LINE = 0xFF283654;
            TEXT = 0xFFF4F7FF;
            SUBTEXT = 0xFF9BA8C8;
            MUTED = 0xFF647190;
            SWITCH_OFF = 0xFF28334C;
      }

      glass = picked == 5;
      boolean wantSky = ui.themeSky.on();
      if (!israel && lastTheme != 15) {
         if (lastTheme >= 0 && lastLegacyCollection == legacyCollection && picked != lastTheme) {
            if (legacyCollection) {
               ui.legacyWallpaper.set(picked >= 6 ? picked + 1 : (picked == 4 ? 2 : (picked == 5 ? 3 : 0)));
            } else {
               ui.wallpaper.set(WALLPAPERS[picked]);
            }
         } else if (lastTheme < 0 && !legacyCollection && ui.wallpaper.is(PREVIOUS_WALLPAPERS[picked])) {
            ui.wallpaper.set(WALLPAPERS[picked]);
         }
      }

      if (picked != lastTheme || legacyCollection != lastLegacyCollection || wantSky != lastThemeSky) {
         if (!israel && lastTheme != -1 && lastTheme != 15 && picked >= 6) {
            int var10000;
            if (picked <= 10) {
               var10000 = picked - 1;
            } else {
               switch (picked) {
                  case 11:
                     var10000 = 0;
                     break;
                  case 12:
                     var10000 = 3;
                     break;
                  case 13:
                     var10000 = 2;
                     break;
                  default:
                     var10000 = 1;
               }
            }

            int sky = var10000;
            if (wantSky) {
               ModuleManager.SKY.style.set(sky);
            }

            ModuleManager.SKY.setEnabled(wantSky);
         }

         lastTheme = picked;
         lastLegacyCollection = legacyCollection;
         lastThemeSky = wantSky;
      }

      smooth = ui.smoothShapes.on();
      liquidGlass = (glass || ui.liquidGlass.on()) && smooth && !legacyCollection;
      if (glass) {
         BACKDROP = backdrop | Math.round(opacity * 0.14F) << 24;
         SIDEBAR = sidebar | Math.round(opacity * 0.10F) << 24;
      } else if (liquidGlass) {
         // Translucent tinted glass in the chosen theme's colors so the blurred world shines cleanly through
         BACKDROP = backdrop | Math.round(opacity * 0.44F) << 24;
         SIDEBAR = sidebar | Math.round(opacity * 0.34F) << 24;
         CARD = (CARD & 0x00FFFFFF) | 0x58000000;
         CARD_HOVER = (CARD_HOVER & 0x00FFFFFF) | 0x7A000000;
         CARD_ON = (CARD_ON & 0x00FFFFFF) | 0x6C000000;
         LINE = (LINE & 0x00FFFFFF) | 0x90000000;
      } else {
         BACKDROP = backdrop | opacity << 24;
         SIDEBAR = sidebar | Math.min(255, opacity + 10) << 24;
      }

      float sat = ui.saturation.getFloat() / 100.0F;
      int am = ui.accentMode.get();
      int var11;
      if (israel) {
         var11 = -6632449;
         gammaColors = new int[]{0xFF9AC5FF, 0xFF245DAC};
      } else {
         switch (am) {
            case 1:
               var11 = Render.hsv(ui.hue.getFloat() / 360.0F, sat, 1.0F);
               gammaColors = new int[]{var11};
               break;
            case 2:
               var11 = Render.hsv((float)(System.currentTimeMillis() % 6000L) / 6000.0F, sat, 1.0F);
               gammaColors = new int[]{
                  Render.hsv((float)(System.currentTimeMillis() % 6000L) / 6000.0F, sat, 1.0F),
                  Render.hsv((float)((System.currentTimeMillis() + 2000L) % 6000L) / 6000.0F, sat, 1.0F),
                  Render.hsv((float)((System.currentTimeMillis() + 4000L) % 6000L) / 6000.0F, sat, 1.0F)
               };
               break;
            case 3:
               var11 = legacy ? ui.accent.argb() : THEME_ACCENTS[picked];
               gammaColors = new int[]{var11, Render.lerpColor(var11, 0xFFB57BFF, 0.45F)};
               break;
            case 4: {
               gammaColors = new int[]{ui.gamma1.argb(), ui.gamma2.argb()};
               float p = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 1400.0));
               var11 = gradientAt(p);
               break;
            }
            case 5: {
               gammaColors = new int[]{ui.gamma1.argb(), ui.gamma2.argb(), ui.gamma3.argb()};
               float p = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 1600.0));
               var11 = gradientAt(p);
               break;
            }
            case 6: {
               gammaColors = new int[]{ui.gamma1.argb(), ui.gamma2.argb(), ui.gamma3.argb(), ui.gamma4.argb()};
               float p = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 1800.0));
               var11 = gradientAt(p);
               break;
            }
            default:
               var11 = ui.accent.argb();
               gammaColors = new int[]{var11};
         }
      }

      accent = var11;

      // Optional custom theme tinting (recolor any theme & UI panels to user's chosen color or gamma!)
      if (!israel && ui.customThemeTint.on()) {
         int tc = am >= 4 ? var11 : ui.themeTintColor.argb();
         float k = ui.themeTintStrength.getFloat() * 0.0085F;
         int darkTc = Render.lerpColor(0xFF060910, tc, 0.32F);
         BACKDROP = (Render.lerpColor(BACKDROP | 0xFF000000, darkTc, k) & 0x00FFFFFF) | (BACKDROP & 0xFF000000);
         SIDEBAR = (Render.lerpColor(SIDEBAR | 0xFF000000, Render.lerpColor(0xFF04060C, tc, 0.28F), k) & 0x00FFFFFF) | (SIDEBAR & 0xFF000000);
         CARD = (Render.lerpColor(CARD | 0xFF000000, Render.lerpColor(0xFF0C1018, tc, 0.42F), k) & 0x00FFFFFF) | (CARD & 0xFF000000);
         CARD_HOVER = (Render.lerpColor(CARD_HOVER | 0xFF000000, Render.lerpColor(0xFF141B28, tc, 0.52F), k) & 0x00FFFFFF) | (CARD_HOVER & 0xFF000000);
         CARD_ON = (Render.lerpColor(CARD_ON | 0xFF000000, Render.lerpColor(0xFF101824, tc, 0.48F), k) & 0x00FFFFFF) | (CARD_ON & 0xFF000000);
         LINE = (Render.lerpColor(LINE | 0xFF000000, tc, k * 0.85F) & 0x00FFFFFF) | (LINE & 0xFF000000);
      }

      radius = switch (ui.corners.get()) {
         case 0 -> 0;
         case 1 -> 2;
         default -> {
            if (legacy) {
               yield 4;
            } else {
               yield switch (picked) {
                  case 2, 8, 9 -> 0;
                  case 3, 13, 14 -> 2;
                  case 5, 6, 7, 11, 12 -> 6;
                  default -> 4;
               };
            }
         }
      };
      ON_ACCENT = 0.2126 * linear(accent >> 16 & 0xFF) + 0.7152 * linear(accent >> 8 & 0xFF) + 0.0722 * linear(accent & 0xFF) > 0.179 ? -16777216 : -1;
      glow = ui.glow.on();
   }

   private static double linear(int channel) {
      double value = channel / 255.0;
      return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
   }
}
