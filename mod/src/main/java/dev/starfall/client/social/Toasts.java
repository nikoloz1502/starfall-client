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
            int w = Math.max(tr.getWidth(t.title()), tr.getWidth(text)) + 22;
            int x = ctx.getScaledWindowWidth() / 2 - w / 2;
            int yy = y - Math.round((1.0F - in) * 10.0F);
            Render.round(ctx, x, yy, w, 26, Render.mulAlpha(Theme.glass ? 1627389951 : Render.withAlpha(Theme.CARD, 240), a), 4);
            Render.round(ctx, x, yy, 2, 26, Render.mulAlpha(Theme.accent, a), 0);
            ctx.drawText(tr, "✦ " + t.title(), x + 8, yy + 4, Render.mulAlpha(Theme.accent, a), true);
            ctx.drawText(tr, text, x + 8, yy + 15, Render.mulAlpha(Theme.TEXT, a), true);
            y += 30;
         }
      }
   }

   private record Toast(String title, String text, long born) {
   }
}
