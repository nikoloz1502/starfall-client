package dev.starfall.client.gui;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class ThemeDecor {
   private ThemeDecor() {
   }

   private static int theme() {
      return ModuleManager.INTERFACE.selectedTheme();
   }

   public static String emblem() {
      return switch (theme()) {
         case 1 -> "☾";
         case 2 -> "▪";
         case 3 -> "▤";
         case 4 -> "◆";
         case 5 -> "◇";
         case 6 -> "◉";
         case 7 -> "✧";
         case 8 -> "⊙";
         case 9 -> "▣";
         case 10 -> "❄";
         case 11 -> "≈";
         case 12 -> "✿";
         case 13 -> "≋";
         case 14 -> "◈";
         case 15 -> "✡";
         default -> "✦";
      };
   }

   private static float time() {
      return !ModuleManager.INTERFACE.animations.on() ? 0.0F : (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;
   }

   private static float hash(int i) {
      float x = (float)Math.sin(i * 12.9898F + 78.233F) * 43758.547F;
      return x - (float)Math.floor(x);
   }

   public static void panel(DrawContext ctx, int x, int y, int w, int h, float a) {
      if (!(a <= 0.02F)) {
         TextRenderer tr = MinecraftClient.getInstance().textRenderer;
         float t = time();
         switch (theme()) {
            case 6:
               ctx.fillGradient(x + 2, y + 1, x + w - 2, y + Math.min(46, h / 3), Render.mulAlpha(1358954495, a), 16777215);
               ctx.fill(x + 6, y + 1, x + w - 6, y + 2, Render.mulAlpha(-1862270977, a));

               for (int i = 0; i < 7; i++) {
                  float rise = (t * (8.0F + hash(i) * 10.0F) + hash(i + 7) * h) % h;
                  int bx = x + w - 10 - (int)(hash(i + 3) * 18.0F);
                  int by = y + h - 4 - (int)rise;
                  int r = 2 + (int)(hash(i + 5) * 3.0F);
                  Render.roundOutline(ctx, bx - r, by - r, r * 2, r * 2, Render.mulAlpha(-1863779585, a * (1.0F - rise / h)), r);
               }
               break;
            case 7:
               ctx.fillGradient(x + 2, y + 1, x + w - 2, y + 18, Render.mulAlpha(1442840575, a), 16777215);
               ctx.fillGradient(x + 2, y + h - 26, x + w - 2, y + h - 1, 16777215, Render.mulAlpha(1728053247, a));

               for (int i = 0; i < 9; i++) {
                  float tw = 0.3F + 0.7F * (float)Math.abs(Math.sin(t * (0.6 + hash(i) * 1.2) + i));
                  int sx = x + 8 + (int)(hash(i + 11) * (w - 20));
                  int sy = y + 6 + (int)(hash(i + 23) * (h - 30));
                  ctx.drawText(tr, i % 2 == 0 ? "✦" : "✧", sx, sy, Render.mulAlpha(-1, a * tw * 0.75F), false);
               }

               for (int i = 0; i < 6; i++) {
                  int cx = x + 10 + (int)((hash(i + 40) * w + t * (3 + i)) % (w - 30));
                  int r = 5 + (int)(hash(i + 50) * 5.0F);
                  Render.round(ctx, cx, y + h - 6 - r, r * 3, r + 2, Render.mulAlpha(1895825407, a), r / 2 + 1);
               }

               String[] dream = new String[]{"это всего лишь сон", "здесь всегда лето", "не просыпайся"};
               String cap = L.t(dream[(int)(t / 9.0F) % dream.length]);
               float fade = (float)Math.abs(Math.sin(t / 9.0F * Math.PI));
               ctx.drawText(tr, cap, x + w - tr.getWidth(cap) - 10, y + h - 14, Render.mulAlpha(-1, a * 0.7F * fade), false);
               break;
            case 8:
               for (int yy = y + 1; yy < y + h - 1; yy += 2) {
                  ctx.fill(x + 1, yy, x + w - 1, yy + 1, Render.mulAlpha(335544320, a));
               }
               break;
            case 9:
               ctx.fill(x, y, x + w, y + 1, Render.mulAlpha(1895825407, a));
               ctx.fill(x, y, x + 1, y + h, Render.mulAlpha(1895825407, a));
               ctx.fill(x, y + h - 1, x + w, y + h, Render.mulAlpha(-1879048192, a));
               ctx.fill(x + w - 1, y, x + w, y + h, Render.mulAlpha(-1879048192, a));
               int b = 4;
               int bx = x + 2;

               for (int k = 0; bx < x + w - 2; k++) {
                  float s = 0.85F + hash(k) * 0.15F;
                  ctx.fill(bx, y + h - 8, Math.min(bx + b, x + w - 2), y + h - 6, Render.mulAlpha(shade(-10709444, s), a * 0.8F));
                  ctx.fill(bx, y + h - 6, Math.min(bx + b, x + w - 2), y + h - 2, Render.mulAlpha(shade(-9022408, hash(k + 40) * 0.15F + 0.85F), a * 0.8F));
                  bx += b;
               }

               if (t % 20.0F < 8.0F) {
                  ctx.drawText(tr, "<???> " + L.t("привет?"), x + 8, y + h - 20, Render.mulAlpha(-1140850689, a), true);
               }
               break;
            case 10:
               int[] colors = new int[]{-50373, -12845206, -9925, -11698689};
               int sx = x + 3;

               for (int k = 0; sx < x + w - 3; k++) {
                  int hh = 2 + (int)(hash(k) * 3.0F);
                  Render.round(ctx, sx, y - hh + 2, 7, hh + 2, Render.mulAlpha(-722689, a), 2);
                  sx += 6;
               }

               sx = Math.max(6, w / 22);

               for (int i = 0; i < sx; i++) {
                  float f = (i + 0.5F) / sx;
                  int gx = x + (int)(f * w);
                  int gy = y + 6 + (int)(4.0F * (1.0F - (2.0F * f - 1.0F) * (2.0F * f - 1.0F)));
                  boolean on = (t * 0.8F + i * 0.37F) % 1.0F > 0.5F;
                  ctx.fill(gx - 1, gy - 1, gx + 2, gy + 2, Render.mulAlpha(colors[i % 4], a * (on ? 1.0F : 0.35F)));
               }

               for (int i = 0; i < 8; i++) {
                  float fall = (t * (6.0F + hash(i) * 6.0F) + hash(i + 4) * h) % h;
                  int fx = x + 6 + (int)(hash(i + 9) * (w - 12) + Math.sin(t + i) * 3.0);
                  ctx.drawText(tr, "❄", fx, y + (int)fall, Render.mulAlpha(-1, a * 0.35F * (1.0F - fall / h)), false);
               }
         }
      }
   }

   public static void button(DrawContext ctx, int x, int y, int w, int h, boolean hovered, float a) {
      if (!(a <= 0.02F) && w >= 10 && h >= 8) {
         switch (theme()) {
            case 1:
               ctx.fill(x + 6, y + h - 2, x + w - 6, y + h - 1, Render.mulAlpha(-2139838217, a));
               break;
            case 2:
               Render.outline(ctx, x, y, w, h, Render.mulAlpha(hovered ? -2695425 : -12434356, a));
               break;
            case 3:
               ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, Render.mulAlpha(822083583, a), Render.mulAlpha(805306368, a));
               break;
            case 4:
               ctx.fill(x + 3, y + 2, x + 13, y + 3, Render.mulAlpha(-3168769, a));
               ctx.fill(x + w - 13, y + h - 3, x + w - 3, y + h - 2, Render.mulAlpha(-3168769, a));
            case 5:
            default:
               break;
            case 6:
               ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h / 2, Render.mulAlpha(hovered ? 1895825407 : 1224736767, a), Render.mulAlpha(285212671, a));
               break;
            case 7:
               ctx.fill(x + 3, y + h - 1, x + w - 3, y + h, Render.mulAlpha(-18212, a * (hovered ? 1.0F : 0.5F)));
               break;
            case 8:
               for (int i = 2; i < w - 3; i += 5) {
                  ctx.fill(x + i, y, x + i + 2, y + 1, Render.mulAlpha(-524594587, a));
                  ctx.fill(x + i, y + h - 1, x + i + 2, y + h, Render.mulAlpha(-1333469990, a));
               }
               break;
            case 9:
               ctx.fill(x, y, x + w, y + 1, Render.mulAlpha(-2130706433, a));
               ctx.fill(x, y, x + 1, y + h, Render.mulAlpha(-2130706433, a));
               ctx.fill(x, y + h - 1, x + w, y + h, Render.mulAlpha(-1610612736, a));
               ctx.fill(x + w - 1, y, x + w, y + h, Render.mulAlpha(-1610612736, a));
               if (hovered) {
                  Render.outline(ctx, x - 1, y - 1, w + 2, h + 2, Render.mulAlpha(-1, a));
               }
               break;
            case 10:
               ctx.fill(x + 2, y, x + w - 2, y + 2, Render.mulAlpha(-520816385, a));
               ctx.fill(x + 4, y - 1, x + Math.min(w - 4, 14), y, Render.mulAlpha(-520816385, a));
               break;
            case 11:
               ctx.fillGradient(x + 2, y + 1, x + w - 2, y + h - 1, Render.mulAlpha(1349903556, a), Render.mulAlpha(1078491347, a));
               break;
            case 12:
               Render.round(ctx, x + w - 13, y + 2, 6, 3, Render.mulAlpha(-1326078002, a), 2);
               Render.round(ctx, x + w - 8, y + 5, 4, 2, Render.mulAlpha(-1593845524, a), 1);
               break;
            case 13:
               ctx.fill(x + 2, y + h - 4, x + w - 2, y + h - 3, Render.mulAlpha(-1863795330, a));
               ctx.fill(x + 6, y + h - 2, x + w - 6, y + h - 1, Render.mulAlpha(1625865598, a));
               break;
            case 14:
               ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, Render.mulAlpha(1888934384, a), 9886192);
               ctx.fill(x + w - 17, y + 1, x + w - 3, y + 2, Render.mulAlpha(-1058998273, a));
               break;
            case 15:
               ctx.fill(x + 2, y + 1, x + w - 2, y + 2, Render.mulAlpha(-1327632641, a));
               ctx.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, Render.mulAlpha(-1870811403, a));
         }
      }
   }

   private static int shade(int argb, float s) {
      int r = Math.min(255, (int)((argb >> 16 & 0xFF) * s));
      int g = Math.min(255, (int)((argb >> 8 & 0xFF) * s));
      int b = Math.min(255, (int)((argb & 0xFF) * s));
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }
}
