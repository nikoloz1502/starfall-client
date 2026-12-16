package dev.starfall.client.gui;

import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class Panels {
   private Panels() {
   }

   public static void glassFrame(DrawContext ctx, int x, int y, int w, int h, float alpha) {
      if (Theme.smooth) {
         float r = Math.max(8.0F, Theme.radius * 1.85F);
         Smooth.liquidGlass(ctx, x, y, w, h, r, alpha, Theme.accent);
      } else {
         Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(0x78FFFFFF, alpha), Theme.radius);
         ctx.fillGradient(x + 3, y + 1, x + w - 3, y + Math.min(24, h / 3), Render.mulAlpha(0x28FFFFFF, alpha), 0x00FFFFFF);
      }
   }

   public static void window(DrawContext ctx, int x, int y, int w, int h, float alpha) {
      if (Theme.liquidGlass) {
         // Authentic Apple iOS 26 Liquid Glass tinted with the active theme's palette
         float r = Math.max(8.0F, Theme.radius * 1.85F);
         int tintFill = Theme.glass ? 0x240A1424 : Theme.BACKDROP;
         Smooth.rect(ctx, x, y, w, h, Render.mulAlpha(tintFill, alpha), r);
         Smooth.liquidGlass(ctx, x, y, w, h, r, alpha, Theme.accent);
         if (Theme.glow) {
            Smooth.glow(ctx, x, y, w, h, Theme.accent, 0.28F * alpha, r);
         }
         ThemeDecor.panel(ctx, x, y, w, h, alpha);
         return;
      }

      Render.shadow(ctx, x, y, w, h, Theme.radius, alpha);
      if (Theme.glow) {
         Render.glow(ctx, x, y, w, h, Theme.accent, 0.42F * alpha);
      }

      Render.roundT(ctx, x, y, w, h, Render.mulAlpha(Theme.BACKDROP, alpha));
      if (!Theme.glass && h > 24) {
         int inset = Math.max(2, Theme.radius);
         ctx.fillGradient(
            x + inset, y + 1, x + w - inset, y + Math.min(28, h / 3),
            Render.mulAlpha(0x16FFFFFF, alpha), 0x00FFFFFF
         );
         if (Theme.smooth) {
            Smooth.hairline(ctx, x + Theme.radius * 1.5F, x + w - Theme.radius * 1.5F, y + 1.0F / Smooth.scale(), Render.mulAlpha(0x38FFFFFF, alpha));
         }
      }
      Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.LINE, alpha), Theme.radius);
      if (Theme.glass) {
         glassFrame(ctx, x, y, w, h, alpha);
      }

      ThemeDecor.panel(ctx, x, y, w, h, alpha);
   }

   public static void button(DrawContext ctx, int x, int y, int w, int h, boolean hovered, boolean active, float alpha) {
      buttonSmooth(ctx, x, y, w, h, hovered ? 1.0F : 0.0F, active, alpha);
   }

   /** Smoothly interpolated button surface (hoverT in 0..1) for fluid Liquid Glass & Cosmic hover transitions. */
   public static void buttonSmooth(DrawContext ctx, int x, int y, int w, int h, float hoverT, boolean active, float alpha) {
      float ht = active ? Math.max(0.0F, Math.min(1.0F, hoverT)) : 0.0F;
      if (Theme.liquidGlass) {
         float r = Math.min(h / 2.0F, Math.max(6.0F, Theme.radius * 1.7F + 1.0F));
         if (!Theme.glass) {
            int baseTint = Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, ht);
            Smooth.rect(ctx, x, y, w, h, Render.mulAlpha(baseTint, alpha * 0.72F), r);
         }
         if (ht > 0.01F) {
            Smooth.rect(ctx, x, y, w, h, Render.mulAlpha(Render.withAlpha(Theme.accent, Math.round(52 * ht)), alpha), r);
            if (Theme.glow) {
               Smooth.glow(ctx, x, y, w, h, Theme.accent, 0.34F * ht * alpha, r);
            }
         }
         Smooth.liquidGlass(ctx, x, y, w, h, r, alpha * (active ? (0.86F + ht * 0.28F) : 0.42F), Theme.accent);
         if (ht > 0.02F) {
            Smooth.outline(ctx, x, y, w, h, Render.mulAlpha(Render.withAlpha(Theme.accent, Math.round(210 * ht)), alpha), r, 1);
         }
         ThemeDecor.button(ctx, x, y, w, h, ht > 0.5F, alpha);
      } else {
         int bg = !active ? Render.mulAlpha(Theme.CARD, 0.55F) : Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, ht);
         int radius = Math.min(Theme.radius, h / 2);
         if (ht > 0.02F && Theme.glow) {
            Render.glow(ctx, x, y, w, h, Theme.accent, 0.36F * ht * alpha);
         }
         Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, alpha), radius);
         if (active && Theme.smooth && w > 12) {
            int hiAlpha = Math.round((0x1E + (0x46 - 0x1E) * ht));
            Smooth.hairline(ctx, x + radius * 1.2F + 1, x + w - radius * 1.2F - 1, y + 1.0F / Smooth.scale(), Render.mulAlpha((hiAlpha << 24) | 0xFFFFFF, alpha));
         }
         int baseLine = Theme.glass ? 0x31FFFFFF : Theme.LINE;
         int rimCol = Render.lerpColor(Render.mulAlpha(baseLine, 0.72F), Render.mulAlpha(Theme.accent, 0.92F), ht);
         Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(rimCol, alpha), radius);
         if (ht > 0.05F) {
            int barW = Math.round(Math.max(4, w - 10) * ht);
            ctx.fill(x + (w - barW) / 2, y + h - 1, x + (w + barW) / 2, y + h, Render.mulAlpha(Theme.accent, alpha * ht));
         }

         ThemeDecor.button(ctx, x, y, w, h, ht > 0.5F, alpha);
      }
   }

   public static boolean labeledButton(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, int h, int mx, int my, float alpha) {
      boolean hovered = Render.inside(mx, my, x, y, w, h);
      button(ctx, x, y, w, h, hovered, true, alpha);
      ctx.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, alpha));
      return hovered;
   }

   public static void slot(DrawContext ctx, int x, int y, int size) {
      if (Theme.liquidGlass) {
         Smooth.rect(ctx, x, y, size, size, Theme.glass ? 0x2008101E : Render.withAlpha(Theme.BACKDROP, 0x45), 4.0F);
         Smooth.outline(ctx, x, y, size, size, 0x56FFFFFF, 4.0F, 1);
         Smooth.hairline(ctx, x + 3, x + size - 3, y + 1.0F / Smooth.scale(), 0x88FFFFFF);
      } else {
         Render.round(ctx, x, y, size, size, Theme.glass ? 0x30000000 : Render.lerpColor(Theme.CARD, -16777216, 0.35F), 2);
         Render.roundOutline(ctx, x, y, size, size, Theme.glass ? 0x31FFFFFF : Theme.LINE, 2);
      }
   }

   public static TextRenderer font() {
      return MinecraftClient.getInstance().textRenderer;
   }
}
