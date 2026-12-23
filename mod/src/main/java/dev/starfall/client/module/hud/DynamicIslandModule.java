package dev.starfall.client.module.hud;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class DynamicIslandModule extends Module {
   private final ModeSetting position = this.add(new ModeSetting("position", "Расположение острова", 0, "Плавающий", "У края"));
   private final SliderSetting size = this.add(new SliderSetting("size", "Размер", 65.0, 115.0, 5.0, 80.0, "%"));
   private final BoolSetting hideDuplicate = this.add(new BoolSetting("hide_duplicate", "Скрывать копию HUD-виджета", true));
   private final List<HudModule> widgets;
   private final ModeSetting widget;

   public DynamicIslandModule(List<HudModule> widgets) {
      super("dynamic_island", "Dynamic Island", "Выводит выбранный HUD-виджет вверху экрана", Category.HUD, false);
      this.widgets = List.copyOf(widgets);
      this.widget = this.add(new ModeSetting("widget", "HUD-виджет", 0, widgets.stream().map(w -> w.name).toArray(String[]::new)));
   }

   public HudModule render(DrawContext ctx) {
      if (!this.isEnabled()) {
         return null;
      } else {
         HudModule content = this.widgets.get(this.widget.get());
         if (!content.shouldRender()) {
            return null;
         } else {
            int sw = ctx.getScaledWindowWidth();
            int sh = ctx.getScaledWindowHeight();
            int contentW = Math.max(1, content.getWidth(false));
            int contentH = Math.max(1, content.getHeight(false));
            float zoom = this.size.getFloat() / 100.0F;
            float scale = Math.min(0.88F * zoom, Math.min(Math.min(190.0F * zoom, sw * 0.58F) / contentW, Math.min(36.0F * zoom, sh * 0.2F) / contentH));
            if (scale < 0.38F) {
               return null;
            } else {
               int width = Math.max(Math.round(78.0F * zoom), Math.round(contentW * scale + 27.0F * zoom));
               int height = Math.max(Math.round(18.0F * zoom), Math.round(contentH * scale + 4.0F * zoom));
               boolean atEdge = this.position.is(1);
               int x = (sw - width) / 2;
               int y = atEdge ? 0 : 6;
               int radius = ModuleManager.INTERFACE.smoothShapes.on() ? height / 2 : 0;
               int face = 0xF2080B14;
               int outlineCol = Render.withAlpha(dev.starfall.client.util.Theme.accent, 118);
               if (atEdge) {
                  // Attached notch at top edge: flat top, rounded bottom, matching U-outline & clean downward shadow!
                  ctx.enableScissor(0, 0, sw, sh);
                  try {
                     // Soft bottom-only drop shadow (never bleeds above y=0 or clips unevenly!)
                     int shPad = 3;
                     for (int s = shPad; s >= 1; s--) {
                        int sa = (int) (34 * (1.0f - (s - 1f) / (shPad + 1f)));
                        int col = (sa << 24);
                        Render.round(ctx, x - s, 0, width + s * 2, height + s + 1, col, Math.max(0, radius + s));
                        if (radius > 0) ctx.fill(x - s, 0, x + width + s, Math.max(1, radius), col);
                     }
                     if (dev.starfall.client.util.Theme.glow) {
                        Render.glow(ctx, x, 1, width, height, dev.starfall.client.util.Theme.accent, 0.22F);
                     }
                     // Body: flat top + rounded bottom
                     Render.round(ctx, x, 0, width, height, face, radius);
                     if (radius > 0) {
                        ctx.fill(x, 0, x + width, radius, face);
                     }
                     // Exact U-shaped outline matching flat top + rounded bottom corners!
                     int flatH = Math.max(1, height - radius);
                     ctx.fill(x, 0, x + 1, flatH, outlineCol);
                     ctx.fill(x + width - 1, 0, x + width, flatH, outlineCol);
                  } finally {
                     ctx.disableScissor();
                  }
                  // Lower rounded arc + bottom border clipped cleanly below flatH
                  ctx.enableScissor(x - 1, Math.max(0, height - radius), x + width + 1, height + 2);
                  try {
                     Render.roundOutline(ctx, x, 0, width, height, outlineCol, radius);
                  } finally {
                     ctx.disableScissor();
                  }
               } else {
                  Render.shadow(ctx, x, y, width, height, radius, 0.72F);
                  if (dev.starfall.client.util.Theme.glow) {
                     Render.glow(ctx, x, y, width, height, dev.starfall.client.util.Theme.accent, 0.28F);
                  }
                  Render.round(ctx, x, y, width, height, face, radius);
                  Render.roundOutline(ctx, x, y, width, height, outlineCol, radius);
               }

               TextRenderer font = MinecraftClient.getInstance().textRenderer;
               float pulse = 0.78F + 0.22F * (float)Math.sin(System.currentTimeMillis() / 420.0);
               ctx.getMatrices().pushMatrix();
               ctx.getMatrices().translate(x + 8.0F * zoom, y + (height - (9 - 1) * zoom) / 2.0F);
               ctx.getMatrices().scale(zoom, zoom);
               ctx.drawText(font, "✦", 0, 0, Render.mulAlpha(dev.starfall.client.util.Theme.accent, pulse), false);
               ctx.getMatrices().popMatrix();
               int contentStart = x + Math.round(17.0F * zoom);
               ctx.enableScissor(contentStart, y, x + width - Math.round(5.0F * zoom), y + height);

               try {
                  float contentLeft = Math.max((float)contentStart, x + (width - contentW * scale) / 2.0F + 3.0F * zoom);
                  content.renderInIsland(ctx, contentLeft, y + (height - contentH * scale) / 2.0F, scale);
               } finally {
                  ctx.disableScissor();
               }

               return this.hideDuplicate.on() ? content : null;
            }
         }
      }
   }
}
