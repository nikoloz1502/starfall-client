package dev.starfall.client.cosmetics;

import dev.starfall.client.Config;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CosmeticsModule;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class WardrobeScreen extends StarfallWindow {
   private static final String[] TABS = new String[]{"Шляпы", "Крылья", "Ауры"};
   private static final String[][] MODELS = new String[][]{Cosmetics.HATS, Cosmetics.WINGS, Cosmetics.AURAS};
   private final int[] draft = new int[3];
   private int tab;
   private int scroll;
   private int slot;
   private float yaw = 0.35F;
   private float zoom = 1.0F;
   private boolean rotating;

   public WardrobeScreen(@Nullable Screen parent) {
      super(parent, "Гардероб Starfall");
      this.load(Cosmetics.mine());
   }

   @Override
   protected int prefWidth() {
      return 495;
   }

   @Override
   protected int prefHeight() {
      return 320;
   }

   private int listW() {
      return Math.max(76, (this.contentW() - 9) * 48 / 100);
   }

   private int previewX() {
      return this.contentX() + this.listW() + 9;
   }

   private int previewW() {
      return this.contentW() - this.listW() - 9;
   }

   private int bottom() {
      return this.contentY() + this.contentH();
   }

   private int optionCount() {
      return Cosmetics.visibleCount(MODELS[this.tab]);
   }

   private int rows() {
      return Math.max(1, Math.min(this.optionCount(), (this.contentH() - 75) / 19));
   }

   private int listY() {
      return this.contentY() + 26;
   }

   private int presetY() {
      return this.bottom() - 44;
   }

   private int quarter() {
      return Math.max(16, this.listW() / 4);
   }

   public Cosmetics.Set preview() {
      return Cosmetics.available(new Cosmetics.Set(this.draft[0], this.draft[1], this.draft[2], ModuleManager.COSMETICS.style.get()));
   }

   private void load(Cosmetics.Set set) {
      set = Cosmetics.available(set);
      this.draft[0] = set.hat();
      this.draft[1] = set.wings();
      this.draft[2] = set.aura();
   }

   @Override
   protected void renderContent(DrawContext ctx, int mx, int my, float delta, float alpha) {
      this.scroll = Math.min(this.scroll, this.optionCount() - this.rows());
      int x = this.contentX();
      int y = this.contentY();
      int w = this.listW();
      int px = this.previewX();
      int pw = this.previewW();
      int tabW = (w - 4) / 3;

      for (int i = 0; i < TABS.length; i++) {
         int tx = x + i * (tabW + 2);
         this.drawChoice(ctx, L.t(TABS[i]), tx, y, tabW, 20, this.tab == i, mx, my, alpha);
      }

      for (int i = 0; i < this.rows(); i++) {
         int id = this.scroll + i;
         this.drawChoice(ctx, L.t(MODELS[this.tab][id]), x, this.listY() + i * 19, w, 17, this.draft[this.tab] == id, mx, my, alpha);
      }

      int q = this.quarter();

      for (int i = 0; i < 3; i++) {
         this.drawChoice(ctx, " " + (i + 1) + " ", x + i * q, this.presetY(), q - 2, 19, i == this.slot, mx, my, alpha);
      }

      this.drawChoice(ctx, "↥", x + 3 * q, this.presetY(), q - 2, 19, false, mx, my, alpha);

      for (int i = 0; i < 3; i++) {
         if (ModuleManager.COSMETICS.hasOutfit(i)) {
            ctx.fill(x + i * q + q / 2 - 2, this.presetY() + 16, x + i * q + q / 2 + 2, this.presetY() + 17, Theme.accent);
         }
      }

      String action = Render.inside(mx, my, x + 3 * q, this.presetY(), q, 19) ? L.t("Сохранить образ") : L.t("Образы 1–3");
      ctx.drawText(this.textRenderer, this.textRenderer.trimToWidth(action, w), x, this.bottom() - 16, Render.mulAlpha(Theme.SUBTEXT, alpha), false);
      Render.roundT(ctx, px, y, pw, this.contentH() - 25, Render.mulAlpha(Theme.CARD, alpha));
      Render.roundOutline(ctx, px, y, pw, this.contentH() - 25, Render.mulAlpha(Theme.LINE, alpha), Theme.radius);
      if (this.client.player != null && alpha > 0.5F) {
         this.renderPlayer(ctx, px, y, pw);
      } else if (this.client.player == null) {
         ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Зайдите в мир"), px + pw / 2, y + 40, Theme.SUBTEXT);
      }

      int control = Math.max(24, (pw - 9) / 4);
      this.drawChoice(ctx, "↺", px + 3, this.bottom() - 46, control, 17, false, mx, my, alpha);
      this.drawChoice(ctx, "−", px + 4 + control, this.bottom() - 46, control, 17, false, mx, my, alpha);
      this.drawChoice(ctx, "+", px + 5 + control * 2, this.bottom() - 46, control, 17, false, mx, my, alpha);
      this.drawChoice(ctx, "×", px + 6 + control * 3, this.bottom() - 46, control, 17, false, mx, my, alpha);
      this.drawChoice(ctx, L.t("Надеть образ"), px, this.bottom() - 21, pw, 20, true, mx, my, alpha);
   }

   private void renderPlayer(DrawContext ctx, int x, int y, int w) {
      EntityRenderManager dispatcher = this.client.getEntityRenderDispatcher();
      EntityRenderer<? super ClientPlayerEntity, ?> renderer = dispatcher.getRenderer(this.client.player);
      EntityRenderState state = renderer.getAndUpdateRenderState(this.client.player, 1.0F);
      if (state instanceof LivingEntityRenderState living) {
         living.bodyYaw = 180.0F;
         living.relativeHeadYaw = 0.0F;
         living.pitch = 0.0F;
      }

      state.light = 15728880;
      state.shadowPieces.clear();
      state.outlineColor = 0;
      int h = this.contentH() - 52;
      float scale = Math.min(w * 0.34F, h * 0.35F) * this.zoom;
      Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateY(this.yaw).rotateX(0.12F);
      ctx.addEntity(state, scale, new Vector3f(0.0F, state.height / 2.0F, 0.0F), rotation, new Quaternionf(), x + 2, y + 2, x + w - 2, y + h);
   }

   private void drawChoice(DrawContext ctx, String title, int x, int y, int w, int h, boolean chosen, int mx, int my, float alpha) {
      boolean over = Render.inside(mx, my, x, y, w, h);
      Panels.button(ctx, x, y, w, h, over, true, alpha);
      if (chosen) {
         Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha), Theme.radius);
      }

      ctx.drawCenteredTextWithShadow(
         this.textRenderer, this.textRenderer.trimToWidth(title, Math.max(1, w - 8)), x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, alpha)
      );
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
      if (super.mouseClicked(click, doubled)) {
         return true;
      } else {
         int x = this.contentX();
         int y = this.contentY();
         int w = this.listW();
         int px = this.previewX();
         int pw = this.previewW();
         double mx = click.x();
         double my = click.y();
         CosmeticsModule module = ModuleManager.COSMETICS;
         if (Render.inside(mx, my, x, y, w, 20)) {
            this.tab = Math.min(2, (int)(mx - x) * 3 / w);
            this.scroll = Math.min(this.draft[this.tab], this.optionCount() - this.rows());
         } else if (Render.inside(mx, my, x, this.listY(), w, this.rows() * 19)) {
            this.draft[this.tab] = this.scroll + (int)(my - this.listY()) / 19;
         } else if (Render.inside(mx, my, x, this.presetY(), 4 * this.quarter(), 19)) {
            int picked = (int)(mx - x) / this.quarter();
            if (picked < 3) {
               this.slot = picked;
               if (module.hasOutfit(this.slot)) {
                  this.load(module.outfit(this.slot));
                  this.scroll = Math.min(this.draft[this.tab], this.optionCount() - this.rows());
               }
            } else {
               module.saveOutfit(this.slot, this.preview());
               Config.save();
            }
         } else if (Render.inside(mx, my, px, this.bottom() - 21, pw, 20)) {
            module.wear(this.preview());
            module.setEnabled(true);
            module.showOwn.set(true);
            Config.save();
            this.close();
         } else {
            if (!Render.inside(mx, my, px, this.bottom() - 46, pw, 17)) {
               if (Render.inside(mx, my, px, y, pw, this.contentH() - 52)) {
                  this.rotating = true;
                  return true;
               }

               return false;
            }

            int action = Math.min(3, (int)(mx - px) * 4 / pw);
            switch (action) {
               case 0:
                  this.yaw = 0.35F;
                  this.zoom = 1.0F;
                  break;
               case 1:
                  this.zoom = Math.max(0.65F, this.zoom - 0.1F);
                  break;
               case 2:
                  this.zoom = Math.min(1.2F, this.zoom + 0.1F);
                  break;
               case 3:
                  this.load(Cosmetics.Set.NONE);
            }
         }

         this.click();
         return true;
      }
   }

   public boolean mouseDragged(Click click, double offsetX, double offsetY) {
      if (!this.rotating) {
         return super.mouseDragged(click, offsetX, offsetY);
      } else {
         this.yaw = (this.yaw + (float)offsetX * 0.025F) % (float) (Math.PI * 2);
         return true;
      }
   }

   public boolean mouseReleased(Click click) {
      this.rotating = false;
      return super.mouseReleased(click);
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (Render.inside(mouseX, mouseY, this.contentX(), this.listY(), this.listW(), this.rows() * 19)) {
         this.scroll = Math.max(0, Math.min(this.optionCount() - this.rows(), this.scroll - (int)Math.signum(verticalAmount)));
         return true;
      } else if (Render.inside(mouseX, mouseY, this.previewX(), this.contentY(), this.previewW(), this.contentH() - 25)) {
         this.zoom = Math.max(0.65F, Math.min(1.2F, this.zoom + (float)verticalAmount * 0.07F));
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
      }
   }
}
