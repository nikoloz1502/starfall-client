package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

public abstract class StarfallWindow extends Screen {
   @Nullable
   protected final Screen parent;
   protected final FrameTimer timer = new FrameTimer();
   protected float open;
   protected int wx;
   protected int wy;
   protected int ww;
   protected int wh;

   protected StarfallWindow(@Nullable Screen parent, String title) {
      super(Text.literal(title));
      this.parent = parent;
   }

   protected int prefWidth() {
      return 420;
   }

   protected int prefHeight() {
      return 280;
   }

   protected void init() {
      this.ww = Math.min(this.width - 16, this.prefWidth());
      this.wh = Math.min(this.height - 16, this.prefHeight());
      this.wx = (this.width - this.ww) / 2;
      this.wy = (this.height - this.wh) / 2;
      this.initContent();
   }

   protected void initContent() {
   }

   protected int contentX() {
      return this.wx + 10;
   }

   protected int contentY() {
      return this.wy + 30;
   }

   protected int contentW() {
      return this.ww - 20;
   }

   protected int contentH() {
      return this.wh - 40;
   }

   public boolean shouldPause() {
      return false;
   }

   public void close() {
      Config.save();
      this.client.setScreen(this.parent);
   }

   protected void click() {
      UiSounds.click(true);
   }

   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      if (this.client.world == null) {
         this.renderPanoramaBackground(context, deltaTicks);
      } else {
         if (ModuleManager.INTERFACE.blur.on() || Theme.liquidGlass) {
            this.applyBlur(context);
         }

         context.fill(0, 0, this.width, this.height, Render.withAlpha(0, (int)(ModuleManager.INTERFACE.dim.get() * 2.55)));
      }
   }

   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      Theme.update();
      this.timer.tick();
      this.open = Math.min(
         1.0F, this.open + this.timer.delta() * 5.0F * (ModuleManager.INTERFACE.animations.on() ? ModuleManager.INTERFACE.animSpeed.getFloat() : 100.0F)
      );
      float e = Render.easeOut(this.open);
      Matrix3x2fStack m = context.getMatrices();
      m.pushMatrix();
      float s = 0.94F + 0.06F * e;
      m.translate(this.width / 2.0F, this.height / 2.0F);
      m.scale(s, s);
      m.translate(-this.width / 2.0F, -this.height / 2.0F);
      Panels.window(context, this.wx, this.wy, this.ww, this.wh, e);
      // subtle top accent beam
      int beamW = Math.max(40, this.ww - 48);
      context.fill(this.wx + (this.ww - beamW) / 2, this.wy, this.wx + (this.ww + beamW) / 2, this.wy + 1, Render.mulAlpha(Theme.accent, 0.78F * e));
      context.drawText(this.textRenderer, "✦", this.wx + 11, this.wy + 10, Render.mulAlpha(Theme.accent, e), false);
      context.drawText(this.textRenderer, L.t(this.title.getString()), this.wx + 23, this.wy + 10, Render.mulAlpha(Theme.TEXT, e), false);
      boolean backHover = Render.inside(mouseX, mouseY, this.wx + this.ww - 64, this.wy + 6, 56, 16);
      Panels.button(context, this.wx + this.ww - 64, this.wy + 6, 56, 16, backHover, true, e);
      context.drawCenteredTextWithShadow(this.textRenderer, L.t("‹ Назад"), this.wx + this.ww - 36, this.wy + 10, Render.mulAlpha(Theme.TEXT, e));
      context.fill(this.wx + 10, this.wy + 25, this.wx + this.ww - 10, this.wy + 26, Render.mulAlpha(Theme.LINE, 0.75F * e));
      this.renderContent(context, mouseX, mouseY, deltaTicks, e);
      super.render(context, mouseX, mouseY, deltaTicks);
      m.popMatrix();
   }

   protected abstract void renderContent(DrawContext var1, int var2, int var3, float var4, float var5);

   public boolean mouseClicked(Click click, boolean doubled) {
      if (Render.inside(click.x(), click.y(), this.wx + this.ww - 64, this.wy + 6, 56, 16)) {
         this.click();
         this.close();
         return true;
      } else {
         return super.mouseClicked(click, doubled);
      }
   }
}
