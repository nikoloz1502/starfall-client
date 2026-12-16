package dev.starfall.client.social;

import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class Toasts {
   private static final List<Toasts.Toast> LIST = new ArrayList<>();
   private static final long LIFE = 4500L;

   private Toasts() {
   }

   public static void push(String title, String text) {
      MinecraftClient mc = MinecraftClient.getInstance();
      mc.execute(() -> {
         LIST.add(new Toasts.Toast(title, text, System.currentTimeMillis()));
         if (LIST.size() > 4) {
            LIST.remove(0);
         }

         UiSounds.notification();
      });
   }

   public static void render(DrawContext ctx) {
      if (!LIST.isEmpty()) {
         TextRenderer tr = MinecraftClient.getInstance().textRenderer;
         long now = System.currentTimeMillis();
         LIST.removeIf(tx -> now - tx.born() > 4500L);
         int y = 6;

         for (Toasts.Toast t : LIST) {
            long age = now - t.born();
            float in = Render.easeOut((float)age / 220.0F);
            float out = age > 4100L ? (float)(4500L - age) / 400.0F : 1.0F;
            float a = Math.max(0.0F, Math.min(in, out));
            String text = tr.trimToWidth(t.text(), 220);
            int w = Math.max(tr.getWidth("✦ " + t.title()), tr.getWidth(text)) + 24;
            int x = ctx.getScaledWindowWidth() / 2 - w / 2;
            int yy = y - Math.round((1.0F - in) * 10.0F);
            int r = Math.min(Math.max(Theme.radius, 3), 5);
            if (Theme.liquidGlass) {
               if (!Theme.glass) dev.starfall.client.util.Smooth.rect(ctx, x, yy, w, 28, Render.mulAlpha(Theme.BACKDROP, a * 0.72F), 8.0F);
               dev.starfall.client.util.Smooth.liquidGlass(ctx, x, yy, w, 28, 8.0F, a, Theme.accent);
               if (Theme.glow) dev.starfall.client.util.Smooth.glow(ctx, x, yy, w, 28, Theme.accent, 0.28F * a, 8.0F);
            } else {
               Render.shadow(ctx, x, yy, w, 28, r, a * 0.85F);
               if (Theme.glow) {
                  Render.glow(ctx, x, yy, w, 28, Theme.accent, 0.30F * a);
               }
               Render.round(ctx, x, yy, w, 28, Render.mulAlpha(Theme.glass ? 0x62FFFFFF : Render.withAlpha(Theme.BACKDROP, 242), a), r);
               Render.roundOutline(ctx, x, yy, w, 28, Render.mulAlpha(Render.withAlpha(Theme.accent, 130), a), r);
            }
            Render.round(ctx, x + 2, yy + 5, 2, 18, Render.mulAlpha(Theme.accent, a), 1);
            ctx.drawText(tr, "✦ " + t.title(), x + 9, yy + 4, Render.mulAlpha(Theme.accent, a), true);
            ctx.drawText(tr, text, x + 9, yy + 15, Render.mulAlpha(Theme.TEXT, a), true);
            float leftFrac = Math.max(0.0F, 1.0F - (float)age / 4500.0F);
            int barW = Math.round((w - 12) * leftFrac);
            if (barW > 1) {
               ctx.fill(x + 6, yy + 26, x + 6 + barW, yy + 27, Render.mulAlpha(Theme.accent, 0.8F * a));
            }
            y += 33;
         }
      }
   }

   private record Toast(String title, String text, long born) {
   }
}
