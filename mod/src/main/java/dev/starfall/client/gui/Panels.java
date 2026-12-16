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
         float r = Theme.radius * 1.5F;
         Smooth.liquidGlass(ctx, x, y, w, h, r, alpha * 0.9F, Theme.accent);
      } else {
         Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(1627389951, alpha), Theme.radius);
         ctx.fillGradient(x + 3, y + 1, x + w - 3, y + Math.min(24, h / 3), Render.mulAlpha(587202559, alpha), 16777215);
      }
   }

   public static void window(DrawContext ctx, int x, int y, int w, int h, float alpha) {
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
      if (Theme.glass && Theme.smooth) {
         float r = Math.min(h / 2.0F, Theme.radius * 1.5F + 1.0F);
         Smooth.liquidGlass(ctx, x, y, w, h, r, alpha * (active ? (hovered ? 1.25F : 0.9F) : 0.45F), Theme.accent);
         if (hovered && active) {
            Smooth.outline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha), r, Math.max(1, Math.round(Smooth.scale() * 0.67F)));
         }

         ThemeDecor.button(ctx, x, y, w, h, hovered && active, alpha);
      } else {
         int bg = !active ? Render.mulAlpha(Theme.CARD, 0.55F) : (hovered ? Theme.CARD_HOVER : Theme.CARD);
         int radius = Math.min(Theme.radius, h / 2);
         if (hovered && active && Theme.glow) {
            Render.glow(ctx, x, y, w, h, Theme.accent, 0.35F * alpha);
         }
         Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, alpha), radius);
         if (active && Theme.smooth && w > 12) {
            Smooth.hairline(ctx, x + radius * 1.2F + 1, x + w - radius * 1.2F - 1, y + 1.0F / Smooth.scale(), Render.mulAlpha(hovered ? 0x3CFFFFFF : 0x1EFFFFFF, alpha));
         }
         if (hovered && active) {
            Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha * 0.9F), radius);
            int barW = Math.max(4, w - 10);
            ctx.fill(x + (w - barW) / 2, y + h - 1, x + (w + barW) / 2, y + h, Render.mulAlpha(Theme.accent, alpha));
         } else {
            Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.glass ? 822083583 : Theme.LINE, alpha * 0.72F), Math.min(Theme.radius, radius));
         }

         ThemeDecor.button(ctx, x, y, w, h, hovered && active, alpha);
      }
   }

   public static boolean labeledButton(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, int h, int mx, int my, float alpha) {
      boolean hovered = Render.inside(mx, my, x, y, w, h);
      button(ctx, x, y, w, h, hovered, true, alpha);
      ctx.drawCenteredTextWithShadow(tr, label, x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, alpha));
      return hovered;
   }

   public static void slot(DrawContext ctx, int x, int y, int size) {
      if (Theme.glass && Theme.smooth) {
         Smooth.rect(ctx, x, y, size, size, 637534208, 3.0F);
         Smooth.outline(ctx, x, y, size, size, 1090519039, 3.0F, 1);
         Smooth.hairline(ctx, x + 3, x + size - 3, y + 1.0F / Smooth.scale(), 1627389951);
      } else {
         Render.round(ctx, x, y, size, size, Theme.glass ? 805306368 : Render.lerpColor(Theme.CARD, -16777216, 0.35F), 2);
         Render.roundOutline(ctx, x, y, size, size, Theme.glass ? 822083583 : Theme.LINE, 2);
      }
   }

   public static TextRenderer font() {
      return MinecraftClient.getInstance().textRenderer;
   }
}
