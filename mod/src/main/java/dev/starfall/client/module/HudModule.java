package dev.starfall.client.module;

import com.google.gson.JsonObject;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public abstract class HudModule extends Module {
   public final SliderSetting scale = this.add(new SliderSetting("scale", "Размер", 0.5, 2.0, 0.05, 1.0, "x"));
   public final BoolSetting background = this.add(new BoolSetting("background", "Фон", true));
   public final SliderSetting bgOpacity = this.add(new SliderSetting("bg_opacity", "Прозрачность фона", 0.0, 100.0, 5.0, 45.0, "%"))
      .visibleWhen(() -> this.background.on());
   public final BoolSetting shadow = this.add(new BoolSetting("shadow", "Тень текста", true));
   public final ColorSetting color = this.add(new ColorSetting("color", "Цвет текста", -1));
   public final BoolSetting chroma = this.add(new BoolSetting("chroma", "Радужный текст", false));
   public float x;
   public float y;
   private final float defaultX;
   private final float defaultY;
   private boolean inIsland;

   protected HudModule(String id, String name, String description, Category category, boolean enabled, float defaultX, float defaultY) {
      super(id, name, description, category, enabled);
      this.x = this.defaultX = defaultX;
      this.y = this.defaultY = defaultY;
   }

   protected HudModule(String id, String name, String description, boolean enabled, float defaultX, float defaultY) {
      this(id, name, description, Category.HUD, enabled, defaultX, defaultY);
   }

   protected static MinecraftClient mc() {
      return MinecraftClient.getInstance();
   }

   protected static TextRenderer font() {
      return MinecraftClient.getInstance().textRenderer;
   }

   public abstract int getWidth(boolean var1);

   public abstract int getHeight(boolean var1);

   public boolean shouldRender() {
      return true;
   }

   public abstract void draw(DrawContext var1, boolean var2);

   public int screenX(int screenWidth, boolean editor) {
      float w = this.getWidth(editor) * this.scale.getFloat();
      return Math.round(Math.max(0.0F, Math.min(screenWidth - w, this.x * screenWidth)));
   }

   public int screenY(int screenHeight, boolean editor) {
      float h = this.getHeight(editor) * this.scale.getFloat();
      return Math.round(Math.max(0.0F, Math.min(screenHeight - h, this.y * screenHeight)));
   }

   public void renderAt(DrawContext ctx, boolean editor) {
      int sw = ctx.getScaledWindowWidth();
      int sh = ctx.getScaledWindowHeight();
      int px = this.screenX(sw, editor);
      int py = this.screenY(sh, editor);
      float s = this.scale.getFloat();
      ctx.getMatrices().pushMatrix();
      ctx.getMatrices().translate(px, py);
      ctx.getMatrices().scale(s, s);
      this.draw(ctx, editor);
      ctx.getMatrices().popMatrix();
   }

   public void renderInIsland(DrawContext ctx, float px, float py, float scale) {
      ctx.getMatrices().pushMatrix();
      this.inIsland = true;

      try {
         ctx.getMatrices().translate(px, py);
         ctx.getMatrices().scale(scale, scale);
         this.draw(ctx, false);
      } finally {
         this.inIsland = false;
         ctx.getMatrices().popMatrix();
      }
   }

   public void resetPosition() {
      this.x = this.defaultX;
      this.y = this.defaultY;
   }

   protected static boolean themed() {
      return ModuleManager.INTERFACE.hudTheme.on();
   }

   protected int textColor(float offset) {
      if (this.chroma.on()) {
         return Render.chroma(offset);
      } else {
         return themed() && this.color.argb() == -1 ? Theme.TEXT : this.color.argb();
      }
   }

   protected int bgColor() {
      int alpha = (int)Math.round(this.bgOpacity.get() * 2.55);
      if (themed()) {
         return Theme.glass ? Render.withAlpha(16777215, alpha / 3) : Render.withAlpha(Theme.CARD, Math.min(255, alpha + 40));
      } else {
         return Render.withAlpha(0, alpha);
      }
   }

   protected void drawBackground(DrawContext ctx, int w, int h) {
      if (this.background.on() && !this.inIsland) {
         if (themed() && Theme.liquidGlass) {
            float r = Math.min(6.0F, h / 2.0F);
            if (!Theme.glass) Smooth.rect(ctx, 0.0F, 0.0F, w, h, Render.withAlpha(Theme.BACKDROP, (int)Math.round(this.bgOpacity.get() * 1.45)), r);
            Smooth.liquidGlass(ctx, 0.0F, 0.0F, w, h, r, Math.min(1.0F, this.bgOpacity.getFloat() / 42.0F), Theme.accent);
         } else {
            int r = themed() ? Math.min(Theme.radius, 4) : Math.min(Theme.radius, 3);
            Render.round(ctx, 0, 0, w, h, this.bgColor(), r);
            if (this.bgOpacity.get() >= 15.0) {
               int rim = themed() ? Render.withAlpha(Theme.LINE, 115) : 0x26FFFFFF;
               Render.roundOutline(ctx, 0, 0, w, h, rim, r);
               if (Theme.smooth && w > 12) {
                  Smooth.hairline(ctx, r + 1, w - r - 1, 1.0F / Smooth.scale(), 0x22FFFFFF);
               }
            }
         }
      }
   }

   protected void text(DrawContext ctx, String s, int x, int y, int color) {
      ctx.drawText(font(), s, x, y, color, this.shadow.on());
   }

   @Override
   public JsonObject toJson() {
      JsonObject o = super.toJson();
      o.addProperty("x", this.x);
      o.addProperty("y", this.y);
      return o;
   }

   @Override
   public void fromJson(JsonObject o) {
      super.fromJson(o);
      if (o.has("x")) {
         this.x = Math.max(0.0F, Math.min(1.0F, o.get("x").getAsFloat()));
      }

      if (o.has("y")) {
         this.y = Math.max(0.0F, Math.min(1.0F, o.get("y").getAsFloat()));
      }
   }

   @Override
   public void resetToDefaults() {
      super.resetToDefaults();
      this.resetPosition();
   }
}
