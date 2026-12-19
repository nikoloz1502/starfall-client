package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

public class StarfallScreen extends Screen {
   private static final int SIDEBAR = 122;
   private static final int GAP = 9;
   private static final int ROW_H = 26;
   private static final Category[] LISTED = new Category[]{Category.HUD, Category.COMBAT, Category.GAMEPLAY, Category.VISUAL, Category.PERFORMANCE};
   @Nullable
   private final Screen parent;
   @Nullable
   private Category category;
   private boolean favoritesTab;
   @Nullable
   private Module page;
   private TextFieldWidget search;
   private final FrameTimer timer = new FrameTimer();
   private final InterfaceModule ui = ModuleManager.INTERFACE;
   private float open;
   private boolean closing;
   @Nullable
   private Screen closeTarget;
   private float pageTime = 10.0F;
   private int pageDir = 1;
   private float indicatorY = -1.0F;
   private float indicatorX = -1.0F;
   private float panelShift;
   private float scroll;
   private float scrollTarget;
   private float maxScroll;
   private float scrollbarAlpha;
   private final float[] sideHover = new float[LISTED.length + 6];
   private float alpha = 1.0F;
   private float curScale = 1.0F;
   private float curTy;
   private float editorHover;
   @Nullable
   private SliderSetting dragging;
   private int dragX;
   private int dragW;
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int cx;
   private int cy;
   private int cw;
   private int ch;
   private float styleAnim = -1.0F;

   public StarfallScreen(@Nullable Screen parent) {
      this(parent, null);
   }

   public StarfallScreen(@Nullable Screen parent, @Nullable Module openSettings) {
      super(Text.literal("Starfall"));
      this.parent = parent;
      this.page = openSettings;
   }

   protected void init() {
      if (this.search == null) {
         UiSounds.open();
      }

      String previous = this.search != null ? this.search.getText() : "";
      this.search = new TextFieldWidget(this.textRenderer, 0, 0, 104, 10, Text.literal(L.t("Поиск")));
      this.search.setDrawsBackground(false);
      this.search.setMaxLength(32);
      this.search.setPlaceholder(Text.literal(L.t("Поиск модулей...")).withColor(14212842));
      this.search.setText(previous);
      this.search.setChangedListener(s -> this.scrollTarget = 0.0F);
      this.addDrawableChild(this.search);
      this.layout();
   }

   private float speed() {
      return this.ui.animations.on() ? this.ui.animSpeed.getFloat() : 1000.0F;
   }

   private boolean livePreview() {
      return this.client != null
         && this.client.world != null
         && (
            this.page == ModuleManager.HANDS
               || this.page == ModuleManager.SKY
               || this.page == ModuleManager.VANILLA_SHADER
               || this.page == ModuleManager.CROSSHAIR
               || this.page == ModuleManager.COLOR_GRADE
               || this.page == ModuleManager.BLOCK_OUTLINE
               || this.page == ModuleManager.HITBOX
               || this.page == ModuleManager.CAMERA_SHAKE
               || this.page == ModuleManager.GLINT
               || this.page == ModuleManager.COMPANION
               || this.page == ModuleManager.MOTION_BLUR
               || this.page == ModuleManager.EMOTES
               || this.page == ModuleManager.ITEM_PHYSICS
         );
   }

   private int navMode() {
      return Math.max(0, Math.min(4, this.ui.menuLayout.get()));
   }

   private int navWidth() {
      int m = this.navMode();
      if (m == 4) return 44;
      return (m == 0 || m == 1) ? SIDEBAR : 0;
   }

   private int navX() {
      return this.navMode() == 1 ? this.px + this.pw - SIDEBAR : this.px;
   }

   private void layout() {
      float s = this.ui.scale.getFloat();
      int vw = (int)(this.width / s);
      int vh = (int)(this.height / s);
      this.pw = Math.min(vw - 16, 676);
      this.ph = Math.min(vh - 16, 374);
      this.px = (this.width - this.pw) / 2 - Math.round(this.panelShift);
      this.py = (this.height - this.ph) / 2;
      int m = this.navMode();
      int nw = this.navWidth();
      int topPad = (m == 2) ? 46 : 0;
      int botPad = (m == 3) ? 46 : 0;
      if (m == 0 || m == 4) {
         this.cx = this.px + nw + 16;
         this.cw = this.pw - nw - 32;
      } else if (m == 1) {
         this.cx = this.px + 16;
         this.cw = this.pw - nw - 32;
      } else {
         this.cx = this.px + 16;
         this.cw = this.pw - 32;
      }
      int headerTop = this.py + topPad;
      this.cy = headerTop + (this.page == null ? 72 : 46);
      this.ch = this.py + this.ph - botPad - 14 - this.cy;
      this.search.setPosition(this.cx + 22, headerTop + 46);
      this.search.setWidth(Math.max(30, this.cw - 34));
   }

   private int headerY() {
      return this.py + (this.navMode() == 2 ? 46 : 0);
   }

   private void setPage(@Nullable Category newCategory, @Nullable Module newPage, int dir) {
      this.category = newCategory;
      this.page = newPage;
      this.pageTime = 0.0F;
      this.pageDir = dir;
      this.scroll = this.scrollTarget = 0.0F;
      this.dragging = null;
      this.search.setFocused(false);
   }

   public boolean shouldPause() {
      return false;
   }

   public void close() {
      this.closeTo(this.parent);
   }

   private void closeTo(@Nullable Screen target) {
      if (!this.closing) {
         UiSounds.close();
         Config.save();
         if (!this.ui.animations.on()) {
            this.client.setScreen(target);
         } else {
            this.closing = true;
            this.closeTarget = target;
         }
      }
   }

   private void click(boolean on) {
      UiSounds.click(on);
   }

   private double vx(double mx) {
      return (mx - this.width / 2.0) / this.curScale + this.width / 2.0;
   }

   private double vy(double my) {
      return (my - this.height / 2.0 - this.curTy) / this.curScale + this.height / 2.0;
   }

   private int c(int color) {
      return Render.mulAlpha(color, this.alpha);
   }

   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      float e = Render.easeOut(this.open);
      if (this.client.world == null) {
         this.renderPanoramaBackground(context, deltaTicks);
         if (this.ui.blur.on() || Theme.liquidGlass) {
            this.applyBlur(context);
         }

         context.fill(0, 0, this.width, this.height, Render.withAlpha(0, (int)(this.ui.dim.get() * 2.55 * e)));
      } else if (!this.livePreview()) {
         if ((this.ui.blur.on() || Theme.liquidGlass) && e > 0.05F) {
            this.applyBlur(context);
         }

         context.fill(0, 0, this.width, this.height, Render.withAlpha(0, (int)(this.ui.dim.get() * 2.55 * e)));
      }
   }

   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      Theme.update();
      float dt = this.timer.tick();
      float sp = this.speed();
      this.open = this.closing ? Math.max(0.0F, this.open - dt * 5.5F * sp) : Math.min(1.0F, this.open + dt * 4.5F * sp);
      if (this.closing && this.open <= 0.0F) {
         this.client.setScreen(this.closeTarget);
      } else {
         this.pageTime += dt * sp;
         this.scroll = this.timer.approach(this.scroll, this.scrollTarget, 16.0F * Math.min(sp, 3.0F));
         this.panelShift = this.timer
            .approach(this.panelShift, this.livePreview() ? Math.max(0.0F, (this.width / this.ui.scale.getFloat() - 500.0F) / 2.0F - 8.0F) : 0.0F, 9.0F * sp);
         this.layout();
         float e = Render.easeOut(this.open);
         int style = this.ui.animations.on() ? this.ui.openStyle.get() : 2;
         this.alpha = e;
         this.curScale = this.ui.scale.getFloat() * (style == 0 ? 0.9F + 0.1F * e : 1.0F);
         this.curTy = style == 1 ? (1.0F - e) * 28.0F : 0.0F;
         int mx = (int)this.vx(mouseX);
         int my = (int)this.vy(mouseY);
         if (this.closing) {
            my = -10000;
            mx = -10000;
         }

         Matrix3x2fStack m = context.getMatrices();
         m.pushMatrix();
         m.translate(this.width / 2.0F, this.height / 2.0F + this.curTy);
         m.scale(this.curScale, this.curScale);
         m.translate(-this.width / 2.0F, -this.height / 2.0F);
         int nm = this.navMode();
         int nw = this.navWidth();
         int nx = this.navX();
         if (Theme.liquidGlass) {
            float r = Math.max(9.0F, Theme.radius * 1.85F);
            Smooth.rect(context, this.px, this.py, this.pw, this.ph, this.c(Theme.BACKDROP), r);
            if (nm == 0 || nm == 1 || nm == 4) {
               Smooth.rect(context, nx, this.py, nw, this.ph, this.c(Theme.SIDEBAR), r);
               int sepX = nm == 1 ? nx : nx + nw;
               context.fill(sepX, this.py + 10, sepX + 1, this.py + this.ph - 10, this.c(0x45FFFFFF));
            } else if (nm == 2) {
               Smooth.rect(context, this.px, this.py, this.pw, 44, this.c(Theme.SIDEBAR), r);
               context.fill(this.px + 10, this.py + 44, this.px + this.pw - 10, this.py + 45, this.c(0x45FFFFFF));
            } else {
               Smooth.rect(context, this.px, this.py + this.ph - 44, this.pw, 44, this.c(Theme.SIDEBAR), r);
               context.fill(this.px + 10, this.py + this.ph - 45, this.px + this.pw - 10, this.py + this.ph - 44, this.c(0x45FFFFFF));
            }
            Smooth.liquidGlass(context, this.px, this.py, this.pw, this.ph, r, this.alpha, Theme.accent);
            if (Theme.glow) {
               Smooth.glow(context, this.px, this.py, this.pw, this.ph, Theme.accent, 0.30F * this.alpha, r);
            }
            ThemeDecor.panel(context, this.px, this.py, this.pw, this.ph, this.alpha);
         } else {
            Render.shadow(context, this.px, this.py, this.pw, this.ph, Theme.radius, this.alpha);
            if (Theme.glow) {
               Render.glow(context, this.px, this.py, this.pw, this.ph, Theme.accent, 0.42F * this.alpha);
            }

            Render.roundT(context, this.px, this.py, this.pw, this.ph, this.c(Theme.BACKDROP));
            if (nm == 0 || nm == 1 || nm == 4) {
               Render.roundT(context, nx, this.py, nw, this.ph, this.c(Theme.SIDEBAR));
               int sepX = nm == 1 ? nx : nx + nw;
               context.fill(sepX, this.py + 8, sepX + 1, this.py + this.ph - 8, this.c(Render.mulAlpha(Theme.LINE, 0.85F)));
            } else if (nm == 2) {
               Render.roundT(context, this.px, this.py, this.pw, 44, this.c(Theme.SIDEBAR));
               context.fill(this.px + 8, this.py + 44, this.px + this.pw - 8, this.py + 45, this.c(Render.mulAlpha(Theme.LINE, 0.85F)));
            } else {
               Render.roundT(context, this.px, this.py + this.ph - 44, this.pw, 44, this.c(Theme.SIDEBAR));
               context.fill(this.px + 8, this.py + this.ph - 45, this.px + this.pw - 8, this.py + this.ph - 44, this.c(Render.mulAlpha(Theme.LINE, 0.85F)));
            }
            if (!Theme.glass) {
               context.fillGradient(this.px + 4, this.py + 1, this.px + this.pw - 4, this.py + 30, this.c(0x16FFFFFF), 0x00FFFFFF);
            }

            if (Theme.glass) {
               Panels.glassFrame(context, this.px, this.py, this.pw, this.ph, this.alpha);
            }

            Render.roundOutline(context, this.px, this.py, this.pw, this.ph, this.c(Theme.LINE), Theme.radius);
            int topBeam = Math.max(48, this.pw - 80);
            context.fill(this.px + (this.pw - topBeam) / 2, this.py, this.px + (this.pw + topBeam) / 2, this.py + 1, this.c(Render.mulAlpha(Theme.accent, 0.82F)));
            ThemeDecor.panel(context, this.px, this.py, this.pw, this.ph, this.alpha);
         }
         this.renderSidebar(context, mx, my);
         float pe = Render.easeOut(Math.min(1.0F, this.pageTime * 4.0F));
         float saved = this.alpha;
         this.alpha *= pe;
         m.pushMatrix();
         m.translate((1.0F - pe) * 14.0F * this.pageDir, 0.0F);
         if (this.page == null) {
            this.renderGrid(context, mx, my);
         } else {
            this.renderSettings(context, mx, my, this.page);
         }

         m.popMatrix();
         this.alpha = saved;
         this.search.visible = this.page == null && this.alpha > 0.6F;
         super.render(context, mx, my, deltaTicks);
         m.popMatrix();
      }
   }

   private static final String[] NAV_ICONS = {"✦", "★", "◧", "⚔", "◈", "◉", "⚡", "⚙", "❖", "⧉"};

   private int navItemCount() {
      return LISTED.length + 5; // 0:All, 1:Favorites, 2..6:LISTED, 7:Interface, 8:Tools, 9:Configs
   }

   private int selectedNavIndex() {
      if (this.page == null) {
         if (this.favoritesTab) return 1;
         return this.category == null ? 0 : indexOf(this.category) + 2;
      }
      if (this.page == this.ui) return LISTED.length + 2;
      return -1;
   }

   private int[] horizNavRect(int i) {
      int barY = this.navMode() == 2 ? this.py + 12 : this.py + this.ph - 33;
      int totalW = this.pw - 118;
      int n = this.navItemCount();
      int gap = 3;
      int w = Math.max(24, (totalW - gap * (n - 1)) / n);
      return new int[]{this.px + 10 + i * (w + gap), barY, w, 20};
   }

   private void renderSidebar(DrawContext ctx, int mx, int my) {
      int nm = this.navMode();
      if (nm == 2 || nm == 3) {
         this.renderHorizontalNav(ctx, mx, my);
         return;
      }
      int nx = this.navX();
      int nw = this.navWidth();
      boolean iconOnly = nm == 4;

      if (iconOnly) {
         Matrix3x2fStack m = ctx.getMatrices();
         m.pushMatrix();
         m.translate(nx + 15, this.py + 12);
         m.scale(1.55F, 1.55F);
         ctx.drawText(this.textRenderer, "✦", 0, 0, this.c(Theme.accent), false);
         m.popMatrix();
      } else {
         Matrix3x2fStack m = ctx.getMatrices();
         m.pushMatrix();
         m.translate(nx + 13, this.py + 13);
         m.scale(1.55F, 1.55F);
         ctx.drawText(this.textRenderer, "✦", 0, 0, this.c(Theme.accent), false);
         ctx.drawText(this.textRenderer, "STARFALL", 9, 0, this.c(Theme.TEXT), false);
         m.popMatrix();
         ctx.drawText(this.textRenderer, "v" + StarfallClient.VERSION, nx + 14, this.py + 31, this.c(Theme.MUTED), false);
         this.renderStyleSwitch(ctx, mx, my);
         String langLabel = L.code().toUpperCase(Locale.ROOT);
         boolean lh = Render.inside(mx, my, nx + nw - 34, this.py + 28, 26, 13);
         Render.round(ctx, nx + nw - 34, this.py + 28, 26, 13, this.c(lh ? Theme.accent : Theme.CARD), 3);
         Render.roundOutline(ctx, nx + nw - 34, this.py + 28, 26, 13, this.c(lh ? Theme.accent : Theme.LINE), 3);
         ctx.drawCenteredTextWithShadow(this.textRenderer, langLabel, nx + nw - 21, this.py + 31, this.c(lh ? Theme.ON_ACCENT : Theme.TEXT));
      }

      int selIndex = this.selectedNavIndex();
      int pad = iconOnly ? 6 : 8;
      int itemW = nw - pad * 2;
      int targetY = selIndex < 0 ? -1 : this.itemY(selIndex);
      if (targetY >= 0) {
         float prevY = this.indicatorY < 0.0F ? targetY : this.indicatorY;
         this.indicatorY = this.indicatorY < 0.0F ? targetY : this.timer.approach(this.indicatorY, targetY, 15.0F * this.speed());
         float motion = Math.min(1.0F, Math.abs(this.indicatorY - prevY) * 0.22F);
         int iy = Math.round(this.indicatorY);
         int h = this.itemHeight(selIndex);
         if (Theme.liquidGlass) {
            Smooth.liquidGlassPill(ctx, nx + pad, this.indicatorY, itemW, h, Math.min(h / 2.0F, 9.0F), this.alpha, Theme.accent, motion);
         } else {
            int pillBg = Render.lerpColor(Theme.CARD, Theme.accent, 0.16F);
            Render.roundT(ctx, nx + pad, iy, itemW, h, this.c(pillBg));
            Render.roundOutline(ctx, nx + pad, iy, itemW, h, this.c(Render.mulAlpha(Theme.accent, 0.45F)), Theme.radius);
            Render.round(ctx, nx + pad, iy + 3, 2, h - 6, this.c(Theme.accent), 1);
         }
      }

      for (int i = 0; i < this.navItemCount(); i++) {
         int y = this.itemY(i);
         int h = this.itemHeight(i);
         int labelY = y + (h - 8) / 2;
         boolean hovered = Render.inside(mx, my, nx + pad, y, itemW, h);
         this.sideHover[i] = this.timer.approach(this.sideHover[i], hovered ? 1.0F : 0.0F, 14.0F * this.speed());
         if (this.sideHover[i] > 0.01F && i != selIndex) {
            if (Theme.liquidGlass) {
               Smooth.liquidGlass(ctx, nx + pad, y, itemW, h, Math.min(h / 2.0F, 8.0F), this.sideHover[i] * this.alpha * 0.82F, Theme.accent);
            } else {
               Render.roundT(ctx, nx + pad, y, itemW, h, this.c(Render.mulAlpha(Theme.CARD, this.sideHover[i] * 0.65F)));
            }
         }

         boolean selected = i == selIndex;
         int textColor = Render.lerpColor(Theme.SUBTEXT, Theme.TEXT, Math.max(selected ? 1.0F : 0.0F, this.sideHover[i]));
         if (iconOnly) {
            int icCol = i == 1 ? 0xFFFFD84D : (i >= LISTED.length + 3 ? Theme.accent : (selected ? Theme.accent : textColor));
            this.drawCenteredLabel(ctx, NAV_ICONS[Math.min(i, NAV_ICONS.length - 1)], nx + nw / 2, labelY, this.c(icCol));
            continue;
         }

         int tx = nx + 15 + Math.round(this.sideHover[i] * 2.0F);
         if (i == LISTED.length + 2) {
            ctx.drawText(this.textRenderer, L.t("⚙ Интерфейс"), tx, labelY, this.c(textColor), false);
         } else if (i == LISTED.length + 3) {
            ctx.drawText(this.textRenderer, L.t("✦ Инструменты"), tx, labelY, this.c(Render.lerpColor(Theme.accent, Theme.TEXT, this.sideHover[i])), false);
         } else if (i == LISTED.length + 4) {
            ctx.drawText(this.textRenderer, L.t("⧉ Конфиги"), tx, labelY, this.c(Render.lerpColor(Theme.accent, Theme.TEXT, this.sideHover[i])), false);
         } else if (i == 1) {
            int favCount = 0;
            for (Module mod : ModuleManager.all()) if (mod.category.listed() && mod.favorite) favCount++;
            ctx.drawText(this.textRenderer, L.t("★ Избранное"), tx, labelY, this.c(selected ? 0xFFFFDF59 : Render.lerpColor(0xFFE6C55A, 0xFFFFDF59, this.sideHover[i])), false);
            String cnt = String.valueOf(favCount);
            ctx.drawText(this.textRenderer, cnt, nx + nw - 14 - this.textRenderer.getWidth(cnt), labelY, this.c(selected ? 0xFFFFDF59 : Theme.MUTED), false);
         } else {
            Category cat = i == 0 ? null : LISTED[i - 2];
            ctx.drawText(this.textRenderer, cat == null ? L.t("Все") : cat.label(), tx, labelY, this.c(textColor), false);
            int on = 0;
            int total = 0;
            for (Module mod : ModuleManager.all()) {
               if (mod.category.listed() && (cat == null || mod.category == cat)) {
                  total++;
                  if (mod.isEnabled()) on++;
               }
            }
            String count = on + "/" + total;
            ctx.drawText(this.textRenderer, count, nx + nw - 14 - this.textRenderer.getWidth(count), labelY, this.c(selected ? Theme.accent : Theme.MUTED), false);
         }
      }

      int by = this.py + this.ph - 30;
      boolean hb = Render.inside(mx, my, nx + pad, by, itemW, 21);
      this.editorHover = this.timer.approach(this.editorHover, hb ? 1.0F : 0.0F, 14.0F * this.speed());
      if (Theme.glow && this.editorHover > 0.01F) {
         Render.glow(ctx, nx + pad, by, itemW, 21, Theme.accent, this.editorHover * this.alpha * 0.75F);
      }

      String hudLabel = iconOnly ? "⊞" : L.t("Редактор HUD");
      if (Theme.liquidGlass) {
         Smooth.rect(ctx, nx + pad, by, itemW, 21, this.c(Render.withAlpha(Theme.accent, Math.round(140 + 55 * this.editorHover))), 10.5F);
         Smooth.liquidGlass(ctx, nx + pad, by, itemW, 21, 10.5F, this.alpha * (0.95F + this.editorHover * 0.2F), Theme.accent);
         this.drawCenteredLabel(ctx, hudLabel, nx + nw / 2, by + 6, this.c(0xFFFFFFFF));
      } else {
         Render.roundT(ctx, nx + pad, by, itemW, 21, this.c(Render.lerpColor(Theme.accent, -1, this.editorHover * 0.18F)));
         Render.roundOutline(ctx, nx + pad, by, itemW, 21, this.c(0x45FFFFFF), Theme.radius);
         this.drawCenteredLabel(ctx, hudLabel, nx + nw / 2, by + 6, this.c(Theme.ON_ACCENT));
      }
   }

   private void renderHorizontalNav(DrawContext ctx, int mx, int my) {
      int selIndex = this.selectedNavIndex();
      if (selIndex >= 0) {
         int[] sr = this.horizNavRect(selIndex);
         float prevX = this.indicatorX < 0.0F ? sr[0] : this.indicatorX;
         this.indicatorX = this.indicatorX < 0.0F ? sr[0] : this.timer.approach(this.indicatorX, sr[0], 16.0F * this.speed());
         float motion = Math.min(1.0F, Math.abs(this.indicatorX - prevX) * 0.18F);
         if (Theme.liquidGlass) {
            Smooth.liquidGlassPill(ctx, this.indicatorX, sr[1], sr[2], sr[3], 9.0F, this.alpha, Theme.accent, motion);
         } else {
            Render.roundT(ctx, Math.round(this.indicatorX), sr[1], sr[2], sr[3], this.c(Render.lerpColor(Theme.CARD, Theme.accent, 0.22F)));
            Render.roundOutline(ctx, Math.round(this.indicatorX), sr[1], sr[2], sr[3], this.c(Theme.accent), Theme.radius);
         }
      }

      for (int i = 0; i < this.navItemCount(); i++) {
         int[] r = this.horizNavRect(i);
         boolean hovered = Render.inside(mx, my, r[0], r[1], r[2], r[3]);
         this.sideHover[i] = this.timer.approach(this.sideHover[i], hovered ? 1.0F : 0.0F, 14.0F * this.speed());
         boolean selected = i == selIndex;
         if (this.sideHover[i] > 0.01F && !selected) {
            Render.roundT(ctx, r[0], r[1], r[2], r[3], this.c(Render.mulAlpha(Theme.CARD, this.sideHover[i] * 0.72F)));
         }
         String lbl = switch (i) {
            case 0 -> L.t("Все");
            case 1 -> "★";
            case 7 -> "⚙";
            case 8 -> L.t("✦ Инстр.");
            case 9 -> L.t("⧉ Конф.");
            default -> LISTED[i - 2].label();
         };
         int col = i == 1 ? 0xFFFFDF59 : Render.lerpColor(Theme.SUBTEXT, Theme.TEXT, Math.max(selected ? 1.0F : 0.0F, this.sideHover[i]));
         this.drawCenteredLabel(ctx, this.textRenderer.trimToWidth(lbl, r[2] - 4), r[0] + r[2] / 2, r[1] + 6, this.c(col));
      }

      int barY = this.navMode() == 2 ? this.py + 12 : this.py + this.ph - 33;
      int hudX = this.px + this.pw - 100;
      boolean hb = Render.inside(mx, my, hudX, barY, 90, 20);
      this.editorHover = this.timer.approach(this.editorHover, hb ? 1.0F : 0.0F, 14.0F * this.speed());
      Render.roundT(ctx, hudX, barY, 90, 20, this.c(Render.lerpColor(Theme.accent, -1, this.editorHover * 0.18F)));
      this.drawCenteredLabel(ctx, L.t("Редактор HUD"), hudX + 45, barY + 6, this.c(Theme.ON_ACCENT));
   }

   private int itemY(int i) {
      if (i == LISTED.length + 2) {
         return this.py + this.ph - 52;
      } else if (i == LISTED.length + 3) {
         return this.py + this.ph - 74;
      } else if (i == LISTED.length + 4) {
         return this.py + this.ph - 96;
      } else {
         int top = this.navMode() == 4 ? 38 : 64;
         return this.py + top + i * this.categorySpacing();
      }
   }

   private int categorySpacing() {
      int top = this.navMode() == 4 ? 38 : 64;
      return Math.max(13, Math.min(21, (this.ph - top - 104) / (LISTED.length + 2)));
   }

   private int itemHeight(int index) {
      return index > LISTED.length + 1 ? 19 : Math.min(19, this.categorySpacing() - 1);
   }

   private void drawCenteredLabel(DrawContext ctx, String label, int center, int y, int color) {
      ctx.drawText(this.textRenderer, label, center - this.textRenderer.getWidth(label) / 2, y, color, false);
   }

   private static int indexOf(Category c) {
      for (int i = 0; i < LISTED.length; i++) {
         if (LISTED[i] == c) {
            return i;
         }
      }

      return -1;
   }

   private List<Module> visibleModules() {
      String q = this.search.getText().trim().toLowerCase(Locale.ROOT);
      List<Module> out = new ArrayList<>();

      for (Module m : ModuleManager.all()) {
         if (m.category.listed()
            && (!this.favoritesTab || m.favorite)
            && (this.category == null || m.category == this.category)
            && (q.isEmpty() || m.label().toLowerCase(Locale.ROOT).contains(q) || m.info().toLowerCase(Locale.ROOT).contains(q))) {
            out.add(m);
         }
      }
      if (!q.isEmpty() || (this.category == null && !this.favoritesTab)) {
         out.sort((a, b) -> Boolean.compare(b.favorite, a.favorite));
      }

      return out;
   }

   private int columns() {
      int mode = this.ui.columns.get();
      int fit = Math.max(1, Math.min(4, (this.cw + 8) / 112));
      return mode > 0 ? Math.min(mode + 1, fit) : fit;
   }

   private int cardWidth() {
      int cols = this.columns();
      return (this.cw - 8 * (cols - 1)) / cols;
   }

   private int cardHeight() {
      return this.ui.compact.on() ? 34 : 52;
   }

   private void renderGrid(DrawContext ctx, int mx, int my) {
      List<Module> list = this.visibleModules();
      int hy = this.headerY();
      String emblem = this.favoritesTab ? "★" : ThemeDecor.emblem();
      ctx.drawText(this.textRenderer, emblem, this.cx, hy + 18, this.c(this.favoritesTab ? 0xFFFFDF59 : Theme.accent), false);
      String headTitle = this.favoritesTab ? L.t("Избранные модули") : (this.category == null ? L.t("Все модули") : this.category.label());
      ctx.drawText(
         this.textRenderer,
         headTitle,
         this.cx + this.textRenderer.getWidth(emblem) + 5,
         hy + 18,
         this.c(Theme.TEXT),
         false
      );
      // Quick button to cycle menu button layout (Слева / Справа / Сверху / Снизу / Иконки)
      int layBtnX = this.cx + this.cw - 48;
      boolean layHov = Render.inside(mx, my, layBtnX, hy + 15, 22, 14);
      Render.round(ctx, layBtnX, hy + 15, 22, 14, this.c(layHov ? Theme.accent : Theme.CARD), 4);
      Render.roundOutline(ctx, layBtnX, hy + 15, 22, 14, this.c(layHov ? Theme.accent : Theme.LINE), 4);
      ctx.drawCenteredTextWithShadow(this.textRenderer, "⊞", layBtnX + 11, hy + 18, this.c(layHov ? Theme.ON_ACCENT : Theme.TEXT));

      String count = Integer.toString(list.size());
      ctx.drawText(this.textRenderer, count, this.cx + this.cw - 8 - this.textRenderer.getWidth(count), hy + 18, this.c(Theme.accent), false);
      ctx.fill(this.cx, hy + 34, this.cx + this.cw, hy + 35, this.c(Theme.LINE));
      Panels.button(ctx, this.cx, hy + 39, this.cw, 21, this.search.isFocused(), true, this.alpha);
      ctx.drawText(this.textRenderer, "⌕", this.cx + 8, hy + 45, this.c(Theme.accent), false);
      int cols = this.columns();
      int cardW = this.cardWidth();
      int cardH = this.cardHeight();
      int rows = (list.size() + cols - 1) / cols;
      this.maxScroll = Math.max(0, rows * (cardH + 8) - 8 - this.ch);
      this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget));
      ctx.enableScissor(this.cx - 6, this.cy - 4, this.cx + this.cw + 6, this.cy + this.ch);
      boolean inContent = Render.inside(mx, my, this.cx, this.cy, this.cw, this.ch);

      for (int i = 0; i < list.size(); i++) {
         Module mod = list.get(i);
         float local = Render.easeOut((this.pageTime - i * 0.03F) * 4.5F);
         if (!(local <= 0.0F)) {
            int x = this.cx + i % cols * (cardW + 8);
            int y = this.cy + i / cols * (cardH + 8) - Math.round(this.scroll) + Math.round((1.0F - local) * 8.0F);
            float saved = this.alpha;
            this.alpha *= local;
            boolean hovered = inContent && Render.inside(mx, my, x, y, cardW, cardH);
            mod.hover = this.timer.approach(mod.hover, hovered ? 1.0F : 0.0F, 14.0F * this.speed());
            mod.anim = this.timer.approach(mod.anim, mod.isEnabled() ? 1.0F : 0.0F, 12.0F * this.speed());
            if (Theme.glow && mod.hover > 0.01F) {
               Render.glow(ctx, x, y, cardW, cardH, Theme.accent, mod.hover * this.alpha * 0.55F);
            }

            int bg = Render.lerpColor(Render.lerpColor(Theme.CARD, Theme.CARD_ON, mod.anim), Theme.CARD_HOVER, mod.hover);
            if (Theme.liquidGlass) {
               float r = Math.min(cardH * 0.35F, 9.0F);
               if (!Theme.glass) {
                  Smooth.rect(ctx, x, y, cardW, cardH, this.c(Render.mulAlpha(bg, 0.72F)), r);
               }
               if (mod.anim > 0.01F) {
                  Smooth.rect(ctx, x, y, cardW, cardH, this.c(Render.withAlpha(Theme.accent, Math.round(38 * mod.anim))), r);
               }
               Smooth.liquidGlass(ctx, x, y, cardW, cardH, r, this.alpha * (0.88F + mod.hover * 0.24F), Theme.accent);
               if (mod.anim > 0.02F || mod.hover > 0.02F) {
                  Smooth.outline(ctx, x, y, cardW, cardH, this.c(Render.withAlpha(Theme.accent, Math.round(190 * Math.max(mod.anim * 0.75F, mod.hover)))), r, 1);
               }
            } else {
               Render.roundT(ctx, x, y, cardW, cardH, this.c(bg));
               if (!Theme.glass && Theme.smooth) {
                  ctx.fillGradient(x + 3, y + 1, x + cardW - 3, y + Math.min(14, cardH / 2), this.c(0x14FFFFFF), 0x00FFFFFF);
               }
               int borderCol = Render.lerpColor(
                  Render.mulAlpha(Theme.LINE, 0.72F),
                  Theme.accent,
                  Math.max(mod.anim * 0.65F, mod.hover * 0.85F)
               );
               Render.roundOutline(ctx, x, y, cardW, cardH, this.c(borderCol), Theme.radius);
               if (mod.anim > 0.01F) {
                  int lineW = Math.round((cardW - 14) * Render.easeOut(mod.anim));
                  ctx.fill(x + cardW / 2 - lineW / 2, y, x + cardW / 2 + lineW / 2, y + 1, this.c(Render.mulAlpha(Theme.accent, mod.anim)));
               }
            }

            int dotColor = Render.lerpColor(Theme.MUTED, Theme.accent, mod.anim);
            Render.round(ctx, x + 8, y + 10, 4, 4, this.c(dotColor), 2);
            ctx.drawText(this.textRenderer, this.textRenderer.trimToWidth(mod.label(), cardW - 36), x + 16, y + 8, this.c(Theme.TEXT), false);
            boolean starHov = inContent && Render.inside(mx, my, x + cardW - 18, y + 5, 14, 13);
            int starCol = mod.favorite ? 0xFFFFDF59 : (starHov ? 0xFFFFEB99 : Render.mulAlpha(Theme.MUTED, 0.72F));
            ctx.drawText(this.textRenderer, mod.favorite ? "★" : "☆", x + cardW - 14, y + 7, this.c(starCol), false);
            if (!this.ui.compact.on()) {
               String info = mod.info();
               String desc = this.textRenderer.trimToWidth(info, cardW - 16);
               if (desc.length() < info.length()) {
                  desc = this.textRenderer.trimToWidth(info, cardW - 22) + "…";
               }

               ctx.drawText(this.textRenderer, desc, x + 8, y + 20, this.c(Theme.SUBTEXT), false);
            }

            int dy = y + cardH - 17;
            boolean dotsHover = inContent && Render.inside(mx, my, x + 5, dy, 20, 13);
            if (dotsHover) {
               Render.round(ctx, x + 5, dy, 20, 13, this.c(Theme.LINE), 2);
            }

            int dc = dotsHover ? Theme.TEXT : Theme.MUTED;

            for (int d = 0; d < 3; d++) {
               ctx.fill(x + 9 + d * 5, dy + 6, x + 11 + d * 5, dy + 8, this.c(dc));
            }

            Render.toggle(ctx, x + cardW - 30, dy, mod.anim, this.alpha);
            this.alpha = saved;
         }
      }

      if (list.isEmpty()) {
         ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Ничего не найдено"), this.cx + this.cw / 2, this.cy + 30, this.c(Theme.MUTED));
      }

      ctx.disableScissor();
      this.renderScrollbar(ctx, mx, my);
   }

   private void renderScrollbar(DrawContext ctx, int mx, int my) {
      boolean show = this.maxScroll > 0.0F
         && (Render.inside(mx, my, this.cx, this.cy, this.cw + 10, this.ch) || Math.abs(this.scroll - this.scrollTarget) > 0.5F);
      this.scrollbarAlpha = this.timer.approach(this.scrollbarAlpha, show ? 1.0F : (this.maxScroll > 0.0F ? 0.35F : 0.0F), 8.0F);
      if (!(this.maxScroll <= 0.0F) && !(this.scrollbarAlpha < 0.01F)) {
         int thumb = Math.max(20, (int)(this.ch * (this.ch / (this.ch + this.maxScroll))));
         int ty = this.cy + (int)((this.ch - thumb) * (this.scroll / this.maxScroll));
         Render.round(ctx, this.cx + this.cw + 4, ty, 3, thumb, this.c(Render.mulAlpha(Theme.accent, this.scrollbarAlpha * 0.8F)), 2);
      }
   }

   private List<Setting<?>> visibleSettings(Module m) {
      List<Setting<?>> out = new ArrayList<>();

      for (Setting<?> s : m.settings) {
         if (s.isVisible()) {
            out.add(s);
         }
      }

      return out;
   }

   private void renderSettings(DrawContext ctx, int mx, int my, Module mod) {
      int hy = this.headerY();
      boolean backHover = Render.inside(mx, my, this.cx - 2, hy + 9, 54, 18);
      Panels.button(ctx, this.cx - 2, hy + 9, 54, 18, backHover, true, this.alpha);
      ctx.drawText(this.textRenderer, L.t("‹ Назад"), this.cx + 6 - (backHover ? 1 : 0), hy + 14, this.c(Theme.TEXT), false);
      ctx.drawText(this.textRenderer, mod.label(), this.cx + 62, hy + 14, this.c(Theme.TEXT), false);
      if (mod.category.listed()) {
         int sx = this.cx + this.cw - (mod.isToggleable() ? 42 : 18);
         boolean sh = Render.inside(mx, my, sx, hy + 10, 16, 16);
         ctx.drawCenteredTextWithShadow(this.textRenderer, mod.favorite ? "★" : "☆", sx + 8, hy + 14, this.c(mod.favorite ? 0xFFFFDF59 : (sh ? 0xFFFFEB99 : Theme.MUTED)));
      }
      if (mod.isToggleable()) {
         mod.anim = this.timer.approach(mod.anim, mod.isEnabled() ? 1.0F : 0.0F, 12.0F * this.speed());
         Render.toggle(ctx, this.cx + this.cw - 22, hy + 12, mod.anim, this.alpha);
      }

      if (this.livePreview()) {
         String hint = L.t("живой предпросмотр");
         ctx.drawText(
            this.textRenderer,
            hint,
            this.cx + this.cw - (mod.isToggleable() ? 50 : 26) - this.textRenderer.getWidth(hint),
            hy + 14,
            this.c(Theme.accent),
            false
         );
      }

      List<Setting<?>> settings = this.visibleSettings(mod);
      int extraRows = (mod.keyBinding != null ? 1 : 0) + (mod instanceof HudModule ? 1 : 0) + 1;
      int contentH = 16 + (settings.size() + extraRows) * 28;
      this.maxScroll = Math.max(0, contentH - this.ch);
      this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget));
      ctx.enableScissor(this.cx - 4, this.cy, this.cx + this.cw + 4, this.cy + this.ch);
      int y = this.cy - Math.round(this.scroll);
      ctx.drawText(this.textRenderer, this.textRenderer.trimToWidth(mod.info(), this.cw - 4), this.cx + 2, y + 2, this.c(Theme.SUBTEXT), false);
      y += 16;
      int i = 0;

      for (Setting<?> s : settings) {
         float local = Render.easeOut((this.pageTime - i * 0.025F) * 5.0F);
         float saved = this.alpha;
         this.alpha *= local;
         this.renderSettingRow(ctx, mx, my, s, y + Math.round((1.0F - local) * 6.0F));
         this.alpha = saved;
         y += 28;
         i++;
      }

      if (mod.keyBinding != null) {
         Render.roundT(ctx, this.cx, y, this.cw, 24, this.c(Theme.CARD));
         ctx.drawText(this.textRenderer, L.t("Клавиша"), this.cx + 8, y + 8, this.c(Theme.TEXT), false);
         String key = mod.keyBinding.getBoundKeyLocalizedText().getString() + L.t("  (Настройки → Управление)");
         ctx.drawText(this.textRenderer, key, this.cx + this.cw - 8 - this.textRenderer.getWidth(key), y + 8, this.c(Theme.SUBTEXT), false);
         y += 28;
      }

      if (mod instanceof HudModule) {
         y = this.buttonRow(ctx, mx, my, y, L.t("Позиция на экране"), L.t("Сбросить"));
      }

      this.buttonRow(ctx, mx, my, y, L.t("Все настройки модуля"), L.t("По умолчанию"));
      ctx.disableScissor();
      this.renderScrollbar(ctx, mx, my);
   }

   private int buttonRow(DrawContext ctx, int mx, int my, int y, String label, String button) {
      Render.roundT(ctx, this.cx, y, this.cw, 24, this.c(Theme.CARD));
      ctx.drawText(this.textRenderer, label, this.cx + 8, y + 8, this.c(Theme.TEXT), false);
      int bw = this.textRenderer.getWidth(button) + 14;
      int bx = this.cx + this.cw - 6 - bw;
      boolean h = Render.inside(mx, my, bx, y + 4, bw, 16);
      Render.round(ctx, bx, y + 4, bw, 16, this.c(h ? Theme.accent : Theme.LINE), Math.min(Theme.radius, 2));
      ctx.drawText(this.textRenderer, button, bx + 7, y + 8, this.c(Theme.TEXT), false);
      return y + 24 + 4;
   }

   private void renderSettingRow(DrawContext ctx, int mx, int my, Setting<?> s, int y) {
      boolean rowHover = Render.inside(mx, my, this.cx, y, this.cw, 24);
      if (Theme.liquidGlass) {
         if (!Theme.glass) {
            Smooth.rect(ctx, this.cx, y, this.cw, 24, this.c(Render.mulAlpha(rowHover ? Theme.CARD_HOVER : Theme.CARD, 0.68F)), 7.0F);
         }
         Smooth.liquidGlass(ctx, this.cx, y, this.cw, 24, 7.0F, this.alpha * (rowHover ? 1.06F : 0.85F), Theme.accent);
      } else {
         Render.roundT(ctx, this.cx, y, this.cw, 24, this.c(rowHover ? Theme.CARD_HOVER : Theme.CARD));
      }
      ctx.drawText(this.textRenderer, s.label(), this.cx + 8, y + 8, this.c(Theme.TEXT), false);
      int right = this.cx + this.cw - 8;
      if (s instanceof BoolSetting b) {
         b.anim = this.timer.approach(b.anim, b.on() ? 1.0F : 0.0F, 12.0F * this.speed());
         Render.toggle(ctx, right - 22, y + 6, b.anim, this.alpha);
      } else if (s instanceof SliderSetting sl) {
         int tw = 110;
         int tx = right - 46 - tw;
         int ty = y + 12 - 1;
         Render.round(ctx, tx, ty - 1, tw, 4, this.c(Theme.SWITCH_OFF), 2);
         int fill = (int)Math.round(tw * sl.fraction());
         if (fill > 0) {
            Render.round(ctx, tx, ty - 1, Math.max(4, fill), 4, this.c(Theme.accent), 2);
         }

         boolean active = this.dragging == sl || Render.inside(mx, my, tx - 6, y, tw + 12, 24);
         int kw = active ? 10 : 8;
         Render.round(ctx, tx + fill - kw / 2, ty - (active ? 5 : 4), kw, active ? 12 : 10, this.c(-1), 4);
         String v = sl.display();
         ctx.drawText(this.textRenderer, v, right - this.textRenderer.getWidth(v), y + 8, this.c(active ? Theme.TEXT : Theme.SUBTEXT), false);
      } else if (s instanceof ColorSetting col) {
         int[] pal = col.palette;
         int x = right - pal.length * 13 + 3;

         for (int p : pal) {
            boolean sel = (p | 0xFF000000) == col.argb();
            boolean h = Render.inside(mx, my, x - 1, y + 6, 12, 12);
            int sz = !h && !sel ? 10 : 12;
            Render.round(ctx, x + 5 - sz / 2, y + 12 - sz / 2, sz, sz, this.c(p), 4);
            if (sel) {
               Render.roundOutline(ctx, x + 5 - sz / 2 - 1, y + 12 - sz / 2 - 1, sz + 2, sz + 2, this.c(-1), 4);
            }

            x += 13;
         }
      } else if (s instanceof ModeSetting md) {
         String v = md.mode();
         int bw = Math.max(96, this.textRenderer.getWidth(v) + 34);
         int bx = right - bw;
         boolean hl = Render.inside(mx, my, bx, y + 4, bw / 2, 16);
         boolean hr = Render.inside(mx, my, bx + bw / 2, y + 4, bw / 2, 16);
         Render.round(ctx, bx, y + 4, bw, 16, this.c(!hl && !hr ? Theme.LINE : Theme.CARD_HOVER), Math.min(Theme.radius, 2));
         ctx.drawText(this.textRenderer, "‹", bx + 6, y + 8, this.c(hl ? Theme.accent : Theme.MUTED), false);
         ctx.drawText(this.textRenderer, "›", bx + bw - 10, y + 8, this.c(hr ? Theme.accent : Theme.MUTED), false);
         ctx.drawCenteredTextWithShadow(this.textRenderer, v, bx + bw / 2, y + 8, this.c(Theme.TEXT));
      } else if (s instanceof ActionSetting act) {
         int bw = this.textRenderer.getWidth(act.buttonLabel()) + 14;
         int bx = right + 2 - bw;
         boolean h = Render.inside(mx, my, bx, y + 4, bw, 16);
         Render.round(ctx, bx, y + 4, bw, 16, this.c(h ? Theme.accent : Theme.LINE), Math.min(Theme.radius, 2));
         ctx.drawText(this.textRenderer, act.buttonLabel(), bx + 7, y + 8, this.c(Theme.TEXT), false);
      }
   }

   private Click map(Click click) {
      return new Click(this.vx(click.x()), this.vy(click.y()), click.buttonInfo());
   }

   public boolean mouseClicked(Click click, boolean doubled) {
      if (this.closing) {
         return true;
      } else {
         Click clickx = this.map(click);
         double mx = clickx.x();
         double my = clickx.y();
         int button = clickx.button();
         if (super.mouseClicked(clickx, doubled)) {
            return true;
         } else {
            if (!Render.inside(mx, my, this.search.getX() - 6, this.search.getY() - 5, this.search.getWidth() + 12, this.search.getHeight() + 10)) {
               this.search.setFocused(false);
            }

            if (!Render.inside(mx, my, this.px, this.py, this.pw, this.ph)) {
               return false;
            } else if (this.clickSidebar(mx, my)) {
               return true;
            } else {
               return this.page == null ? this.clickGrid(mx, my, button) : this.clickSettings(mx, my, button, this.page);
            }
         }
      }
   }

   private void renderStyleSwitch(DrawContext ctx, int mx, int my) {
      int x = this.navX() + 8;
      int y = this.py + 44;
      int w = SIDEBAR - 16;
      int h = 16;
      float target = this.ui.smoothShapes.on() ? 1.0F : 0.0F;
      this.styleAnim = this.styleAnim < 0.0F ? target : this.timer.approach(this.styleAnim, target, 14.0F * this.speed());
      Render.round(ctx, x, y, w, h, this.c(Render.lerpColor(Theme.CARD, -16777216, 0.3F)), 4);
      Render.roundOutline(ctx, x, y, w, h, this.c(Render.mulAlpha(Theme.LINE, 0.7F)), 4);
      int half = w / 2;
      int kx = x + 1 + Math.round(this.styleAnim * (half - 1));
      Render.round(ctx, kx, y + 1, half - 1, h - 2, this.c(Theme.accent), 3);
      boolean hl = Render.inside(mx, my, x, y, half, h);
      boolean hr = Render.inside(mx, my, x + half, y, half, h);
      this.drawCenteredLabel(ctx, L.t("Пиксели"), x + half / 2, y + 4, this.c(this.styleAnim < 0.5F ? Theme.ON_ACCENT : (hl ? Theme.TEXT : Theme.SUBTEXT)));
      this.drawCenteredLabel(
         ctx, L.t("Плавно"), x + half + half / 2, y + 4, this.c(this.styleAnim >= 0.5F ? Theme.ON_ACCENT : (hr ? Theme.TEXT : Theme.SUBTEXT))
      );
   }

   private void selectNavItem(int i) {
      this.click(true);
      if (i == LISTED.length + 4) {
         Config.save();
         this.client.setScreen(new ConfigsScreen(this));
      } else if (i == LISTED.length + 3) {
         Config.save();
         this.client.setScreen(new ToolsScreen(this));
      } else if (i == LISTED.length + 2) {
         this.favoritesTab = false;
         this.setPage(this.category, this.ui, 1);
      } else if (i == 1) {
         int from = this.selectedNavIndex();
         this.favoritesTab = true;
         this.setPage(null, null, i >= from ? 1 : -1);
      } else {
         int from = this.selectedNavIndex();
         this.favoritesTab = false;
         Category target = i == 0 ? null : LISTED[i - 2];
         this.setPage(target, null, i >= from ? 1 : -1);
      }
   }

   private boolean clickSidebar(double mx, double my) {
      int nm = this.navMode();
      if (nm == 2 || nm == 3) {
         for (int i = 0; i < this.navItemCount(); i++) {
            int[] r = this.horizNavRect(i);
            if (Render.inside(mx, my, r[0], r[1], r[2], r[3])) {
               this.selectNavItem(i);
               return true;
            }
         }
         int barY = nm == 2 ? this.py + 12 : this.py + this.ph - 33;
         if (Render.inside(mx, my, this.px + this.pw - 100, barY, 90, 20)) {
            this.click(true);
            Config.save();
            this.client.setScreen(new HudEditorScreen(this));
            return true;
         }
         return false;
      }

      int nx = this.navX();
      int nw = this.navWidth();
      boolean iconOnly = nm == 4;
      if (!iconOnly && Render.inside(mx, my, nx + nw - 34, this.py + 28, 26, 13)) {
         ModeSetting var10000 = this.ui.language;
         String var12 = L.code();
         var10000.set(switch (var12) {
            case "ru" -> 2;
            case "en" -> 3;
            case "es" -> 4;
            case "uk" -> 5;
            case "de" -> 6;
            case "fr" -> 7;
            case "pt" -> 8;
            case "pl" -> 9;
            default -> 1;
         });
         this.click(true);
         Config.save();
         return true;
      }
      int pad = iconOnly ? 6 : 8;
      int itemW = nw - pad * 2;
      if (!iconOnly && Render.inside(mx, my, nx + 8, this.py + 44, SIDEBAR - 16, 16)) {
         boolean smooth = mx >= nx + 8 + (SIDEBAR - 16) / 2.0;
         if (this.ui.smoothShapes.on() != smooth) {
            this.ui.smoothShapes.set(smooth);
            Theme.update();
            this.click(true);
         }
         return true;
      }
      for (int i = 0; i < this.navItemCount(); i++) {
         int y = this.itemY(i);
         if (Render.inside(mx, my, nx + pad, y, itemW, this.itemHeight(i))) {
            this.selectNavItem(i);
            return true;
         }
      }
      if (Render.inside(mx, my, nx + pad, this.py + this.ph - 30, itemW, 21)) {
         this.click(true);
         Config.save();
         this.client.setScreen(new HudEditorScreen(this));
         return true;
      }
      return false;
   }

   private boolean clickGrid(double mx, double my, int button) {
      int hy = this.headerY();
      int layBtnX = this.cx + this.cw - 48;
      if (Render.inside(mx, my, layBtnX, hy + 15, 22, 14)) {
         this.ui.menuLayout.cycle(1);
         this.indicatorX = -1.0F;
         this.indicatorY = -1.0F;
         this.click(true);
         Config.save();
         return true;
      }
      if (!Render.inside(mx, my, this.cx, this.cy, this.cw, this.ch)) {
         return false;
      } else {
         List<Module> list = this.visibleModules();
         int cols = this.columns();
         int cardW = this.cardWidth();
         int cardH = this.cardHeight();

         for (int i = 0; i < list.size(); i++) {
            int x = this.cx + i % cols * (cardW + 8);
            int y = this.cy + i / cols * (cardH + 8) - Math.round(this.scroll);
            if (Render.inside(mx, my, x, y, cardW, cardH)) {
               Module mod = list.get(i);
               if (Render.inside(mx, my, x + cardW - 18, y + 5, 14, 13)) {
                  mod.favorite = !mod.favorite;
                  this.click(mod.favorite);
                  Config.save();
                  return true;
               }
               if (button != 1 && !Render.inside(mx, my, x + 5, y + cardH - 17, 20, 13)) {
                  mod.toggle();
                  this.click(mod.isEnabled());
               } else {
                  this.click(true);
                  this.setPage(this.category, mod, 1);
               }

               return true;
            }
         }

         return false;
      }
   }

   private boolean clickSettings(double mx, double my, int button, Module mod) {
      int hy = this.headerY();
      if (Render.inside(mx, my, this.cx - 2, hy + 9, 54, 18)) {
         this.click(false);
         this.setPage(this.category, null, -1);
         return true;
      } else if (mod.category.listed() && Render.inside(mx, my, this.cx + this.cw - (mod.isToggleable() ? 42 : 18), hy + 10, 16, 16)) {
         mod.favorite = !mod.favorite;
         this.click(mod.favorite);
         Config.save();
         return true;
      } else if (mod.isToggleable() && Render.inside(mx, my, this.cx + this.cw - 22, hy + 12, 22, 12)) {
         mod.toggle();
         this.click(mod.isEnabled());
         return true;
      } else if (!Render.inside(mx, my, this.cx, this.cy, this.cw, this.ch)) {
         return false;
      } else {
         int y = this.cy - Math.round(this.scroll) + 16;
         int right = this.cx + this.cw - 8;

         for (Setting<?> s : this.visibleSettings(mod)) {
            if (Render.inside(mx, my, this.cx, y, this.cw, 24)) {
               if (s instanceof BoolSetting b) {
                  b.toggle();
                  this.click(b.on());
               } else if (s instanceof SliderSetting sl) {
                  int tw = 110;
                  int tx = right - 46 - tw;
                  if (Render.inside(mx, my, tx - 6, y, tw + 12, 24)) {
                     this.dragging = sl;
                     this.dragX = tx;
                     this.dragW = tw;
                     sl.setFraction((mx - tx) / tw);
                  }
               } else if (s instanceof ColorSetting col) {
                  int x = right - col.palette.length * 13 + 3;

                  for (int p : col.palette) {
                     if (Render.inside(mx, my, x - 1, y + 6, 12, 12)) {
                        col.set(p);
                        this.click(true);
                     }

                     x += 13;
                  }
               } else if (s instanceof ModeSetting md) {
                  int bw = Math.max(96, this.textRenderer.getWidth(md.mode()) + 34);
                  boolean leftHalf = mx < right - bw / 2.0;
                  md.cycle(button != 1 && !leftHalf ? 1 : -1);
                  this.click(true);
               } else if (s instanceof ActionSetting act) {
                  act.run();
                  this.click(true);
               }

               return true;
            }

            y += 28;
         }

         if (mod.keyBinding != null) {
            y += 28;
         }

         if (mod instanceof HudModule hud) {
            if (Render.inside(mx, my, this.cx, y, this.cw, 24)) {
               hud.resetPosition();
               this.click(true);
               return true;
            }

            y += 28;
         }

         if (Render.inside(mx, my, this.cx, y, this.cw, 24)) {
            mod.resetToDefaults();
            this.click(true);
            return true;
         } else {
            return false;
         }
      }
   }

   public boolean mouseDragged(Click click, double offsetX, double offsetY) {
      if (this.dragging != null) {
         this.dragging.setFraction((this.vx(click.x()) - this.dragX) / this.dragW);
         return true;
      } else {
         return super.mouseDragged(this.map(click), offsetX / this.curScale, offsetY / this.curScale);
      }
   }

   public boolean mouseReleased(Click click) {
      this.dragging = null;
      return super.mouseReleased(this.map(click));
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      double mx = this.vx(mouseX);
      double my = this.vy(mouseY);
      if (Render.inside(mx, my, this.cx, this.cy, this.cw + 10, this.ch)) {
         this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget - (float)verticalAmount * 28.0F));
         return true;
      } else {
         return super.mouseScrolled(mx, my, horizontalAmount, verticalAmount);
      }
   }

   public boolean keyPressed(KeyInput input) {
      if (this.closing) {
         return true;
      } else if (input.key() == 256 && this.page != null) {
         this.click(false);
         this.setPage(this.category, null, -1);
         return true;
      } else if (!this.search.isFocused() && StarfallClient.menuKey.matchesKey(input)) {
         this.close();
         return true;
      } else {
         return super.keyPressed(input);
      }
   }
}
