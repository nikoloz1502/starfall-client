package dev.starfall.client.util;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;

public final class Theme {
   public static final int[] ACCENTS = new int[]{-10777345, -6587393, -2073601, -42130, -26035, -11685, -10755203, -11546171};
   private static final int[] THEME_ACCENTS = new int[]{
      -7951873, -7883265, -4667905, -4799525, -3825409, -6562561, -14702862, -8410881, -2725274, -8145056, -2927522, -9050940, -677938, -1524354, -6891024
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
   public static boolean smooth = true;
   private static int lastTheme = -1;
   private static boolean lastLegacyCollection;
   private static boolean lastThemeSky = true;
   private static final int[] WALLPAPERS = new int[]{0, 12, 13, 14, 2, 15, 7, 8, 9, 10, 11, 1, 16, 17, 18};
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
         case 1:
            backdrop = 922660;
            sidebar = 659228;
            CARD = -15327176;
            CARD_HOVER = -14800312;
            CARD_ON = -15063228;
            LINE = -14142122;
            TEXT = -1643270;
            SUBTEXT = -7496774;
            MUTED = -10852472;
            SWITCH_OFF = -13879208;
            break;
         case 2:
            backdrop = 0;
            sidebar = 0;
            CARD = -15856112;
            CARD_HOVER = -15198180;
            CARD_ON = -15592936;
            LINE = -14540250;
            TEXT = -855310;
            SUBTEXT = -7434602;
            MUTED = -10987425;
            SWITCH_OFF = -14013904;
            break;
         case 3:
            backdrop = 1842207;
            sidebar = 1447448;
            CARD = -14277078;
            CARD_HOVER = -13619147;
            CARD_ON = -13948111;
            LINE = -13092802;
            TEXT = -1184275;
            SUBTEXT = -6645086;
            MUTED = -9803150;
            SWITCH_OFF = -12698043;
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
         case 7:
            backdrop = 6980292;
            sidebar = 6124726;
            CARD = -8547376;
            CARD_HOVER = -7429158;
            CARD_ON = -7692576;
            LINE = -5653782;
            TEXT = -1;
            SUBTEXT = -1380097;
            MUTED = -3549966;
            SWITCH_OFF = -7100966;
            break;
         case 8:
            backdrop = 1974820;
            sidebar = 1579805;
            CARD = -13881036;
            CARD_HOVER = -13222848;
            CARD_ON = -13420486;
            LINE = -12498868;
            TEXT = -855318;
            SUBTEXT = -4932944;
            MUTED = -8617350;
            SWITCH_OFF = -12235696;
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
         case 10:
            backdrop = 992282;
            sidebar = 662034;
            CARD = -14993880;
            CARD_HOVER = -14399948;
            CARD_ON = -12837854;
            LINE = -13676996;
            TEXT = -2070;
            SUBTEXT = -1651570;
            MUTED = -7364472;
            SWITCH_OFF = -13546436;
            break;
         case 11:
            backdrop = 795944;
            sidebar = 596768;
            CARD = -15321027;
            CARD_HOVER = -14660528;
            CARD_ON = -14660528;
            LINE = -12817558;
            TEXT = -1507336;
            SUBTEXT = -5252657;
            MUTED = -5252657;
            SWITCH_OFF = -12817558;
            break;
         case 12:
            backdrop = 2693928;
            sidebar = 1971231;
            CARD = -12900039;
            CARD_HOVER = -11782840;
            CARD_ON = -11782840;
            LINE = -9416598;
            TEXT = -3334;
            SUBTEXT = -1916970;
            MUTED = -1916970;
            SWITCH_OFF = -9416598;
            break;
         case 13:
            backdrop = 2630171;
            sidebar = 1841171;
            CARD = -13029340;
            CARD_HOVER = -11846097;
            CARD_ON = -11846097;
            LINE = -9544893;
            TEXT = -2587;
            SUBTEXT = -2242390;
            MUTED = -2242390;
            SWITCH_OFF = -9544893;
            break;
         case 14:
            backdrop = 1253678;
            sidebar = 858146;
            CARD = -14732476;
            CARD_HOVER = -13941414;
            CARD_ON = -13941414;
            LINE = -11966338;
            TEXT = -984321;
            SUBTEXT = -4335642;
            MUTED = -4335642;
            SWITCH_OFF = -11966338;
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
         default:
            backdrop = 0x0B0F1A;
            sidebar = 0x080B14;
            CARD = 0xFF141B2B;
            CARD_HOVER = 0xFF1E2840;
            CARD_ON = 0xFF18243C;
            LINE = 0xFF28344E;
            TEXT = 0xFFF2F5FC;
            SUBTEXT = 0xFF9AA6C2;
            MUTED = 0xFF66728E;
            SWITCH_OFF = 0xFF2B354C;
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
      if (glass) {
         BACKDROP = backdrop | Math.round(opacity * 0.14F) << 24;
         SIDEBAR = sidebar | Math.round(opacity * 0.10F) << 24;
      } else {
         BACKDROP = backdrop | opacity << 24;
         SIDEBAR = sidebar | Math.min(255, opacity + 10) << 24;
      }

      float sat = ui.saturation.getFloat() / 100.0F;
      int var11;
      if (israel) {
         var11 = -6632449;
      } else {
         switch (ui.accentMode.get()) {
            case 1:
               var11 = Render.hsv(ui.hue.getFloat() / 360.0F, sat, 1.0F);
               break;
            case 2:
               var11 = Render.hsv((float)(System.currentTimeMillis() % 6000L) / 6000.0F, sat, 1.0F);
               break;
            case 3:
               var11 = legacy ? ui.accent.argb() : THEME_ACCENTS[picked];
               break;
            default:
               var11 = ui.accent.argb();
         }
      }

      accent = var11;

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
