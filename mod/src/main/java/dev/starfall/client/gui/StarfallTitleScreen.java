package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.account.AccountSwitcher;
import dev.starfall.client.gui.games.GamesScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.FriendsScreen;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

/**
 * Custom Starfall Title Screen with 6 selectable button layouts:
 *  0 = Сбоку слева, 1 = По центру (Вертикально), 2 = Сбоку справа,
 *  3 = Нижний Dock (В ряд), 4 = Левая панель (Во всю высоту), 5 = Сетка по центру (2×3)
 */
public class StarfallTitleScreen extends Screen {
   public static boolean showVanillaOnce;
   private static final String[] LAYOUT_PILLS = {
      "◧ Слева", "☰ Центр", "◨ Справа", "▬ Нижний Dock", "▌ Левый бар", "⊞ Сетка"
   };
   private List<StarfallTitleScreen.Entry> entries;
   private final FrameTimer timer = new FrameTimer();
   private float open;
   private final float[] hover = new float[8];
   private float pillX = -1, pillY = -1, pillW = 0, pillH = 0, pillAlpha = 0;
   private boolean accountOpen;
   private TextFieldWidget accountField;
   private String accountError = "";

   public StarfallTitleScreen() {
      super(Text.literal("Starfall"));
   }

   @Override
   protected void init() {
      this.entries = List.of(
         new StarfallTitleScreen.Entry("▶", L.t("Одиночная игра"), true, () -> this.client.setScreen(new SelectWorldScreen(this))),
         new StarfallTitleScreen.Entry("◎", L.t("Сетевая игра"), true, () -> this.client.setScreen(new MultiplayerScreen(this))),
         new StarfallTitleScreen.Entry("✦", L.t("Меню Starfall"), false, () -> this.client.setScreen(new StarfallScreen(this))),
         new StarfallTitleScreen.Entry("◈", L.t("Друзья"), false, () -> this.client.setScreen(new FriendsScreen(this))),
         new StarfallTitleScreen.Entry("❖", L.t("Мини-игры"), false, () -> this.client.setScreen(new GamesScreen(this))),
         new StarfallTitleScreen.Entry("⚙", L.t("Настройки игры"), false, () -> this.client.setScreen(new OptionsScreen(this, this.client.options))),
         new StarfallTitleScreen.Entry("⏻", L.t("Выход"), false, () -> this.client.scheduleStop())
      );
      int ax = this.accountPillX();
      this.accountField = new TextFieldWidget(this.textRenderer, ax + 8, 48, 132, 16, Text.literal(L.t("Ник")));
      this.accountField.setMaxLength(16);
      this.accountField.setPlaceholder(Text.literal(L.t("Новый ник...")));
      this.accountField.setText(AccountSwitcher.currentName());
      this.accountField.setVisible(this.accountOpen);
      this.addDrawableChild(this.accountField);
   }

   private int accountPillX() {
      return this.layoutMode() == 4 ? (14 + this.panelWidth() + 10) : 10;
   }

   private void openAccountBox(boolean openNow) {
      this.accountOpen = openNow;
      this.accountError = "";
      if (this.accountField != null) {
         this.accountField.setX(this.accountPillX() + 8);
         this.accountField.setVisible(openNow);
         if (openNow) {
            this.accountField.setText(AccountSwitcher.currentName());
            this.setFocused(this.accountField);
            this.accountField.setFocused(true);
         } else {
            this.accountField.setFocused(false);
         }
      }
   }

   private void submitAccountNick() {
      if (this.accountField == null) return;
      String err = AccountSwitcher.switchToNickname(this.accountField.getText());
      if (err != null) {
         this.accountError = err;
         UiSounds.click(false);
      } else {
         this.openAccountBox(false);
      }
   }

   @Override
   public boolean shouldCloseOnEsc() {
      return false;
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      this.renderPanoramaBackground(context, deltaTicks);
   }

   private int layoutMode() {
      return Math.max(0, Math.min(5, ModuleManager.INTERFACE.titleLayout.get()));
   }

   private int panelWidth() {
      return switch (this.layoutMode()) {
         case 1 -> Math.min(238, this.width - 28);
         case 3 -> Math.min(590, this.width - 24);
         case 4 -> Math.min(212, this.width / 2);
         case 5 -> Math.min(340, this.width - 28);
         default -> Math.min(290, this.width - 28);
      };
   }

   private int panelHeight() {
      return switch (this.layoutMode()) {
         case 1 -> 236;
         case 3 -> 72;
         case 4 -> Math.max(230, this.height - 28);
         case 5 -> 164;
         default -> 158;
      };
   }

   private int panelX() {
      int pw = this.panelWidth();
      return switch (this.layoutMode()) {
         case 1, 3, 5 -> (this.width - pw) / 2;
         case 2 -> Math.max(18, this.width - pw - Math.max(18, this.width / 22));
         case 4 -> 14;
         default -> Math.max(18, this.width / 22);
      };
   }

   private int panelY() {
      int ph = this.panelHeight();
      return switch (this.layoutMode()) {
         case 1, 5 -> Math.max(20, (this.height - ph) / 2);
         case 3 -> Math.max(24, this.height - ph - 28);
         case 4 -> 14;
         default -> Math.max(20, this.height - ph - 28);
      };
   }

   private int[] buttonRect(int i) {
      int mode = this.layoutMode();
      int px = this.panelX();
      int py = this.panelY();
      int pw = this.panelWidth();
      int ph = this.panelHeight();
      int pad = 13;
      int innerW = pw - pad * 2;

      if (mode == 1) { // Center vertical stack
         int bh = i == 0 ? 24 : 21;
         int y = py + 45 + (i == 0 ? 0 : 28 + (i - 1) * 25);
         return new int[]{px + pad, y, innerW, bh};
      }
      if (mode == 4) { // Full-height left sidebar
         int bh = i < 2 ? 25 : 22;
         int startY = py + 54;
         if (i == this.entries.size() - 1) {
            return new int[]{px + pad, py + ph - pad - 22, innerW, 22};
         }
         int y = startY + (i < 2 ? i * 29 : 64 + (i - 2) * 26);
         return new int[]{px + pad, y, innerW, bh};
      }
      if (mode == 3) { // Bottom Horizontal Dock
         int n = this.entries.size();
         int gap = 5;
         int bw = (innerW - gap * (n - 1)) / n;
         return new int[]{px + pad + i * (bw + gap), py + 36, bw, 24};
      }
      // Modes 0 (Left), 2 (Right), 5 (Center 2x3 Grid)
      int gap = 7;
      int halfW = (innerW - gap) / 2;
      if (i < 2) {
         return new int[]{px + pad + i * (halfW + gap), py + 45, halfW, 25};
      }
      if (i < 6) {
         int j = i - 2;
         return new int[]{px + pad + (j % 2) * (halfW + gap), py + 77 + (j / 2) * 23, halfW, 20};
      }
      return new int[]{px + pad, py + 126, innerW, 20};
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      Theme.update();
      float dt = this.timer.tick();
      float sp = ModuleManager.INTERFACE.animations.on() ? ModuleManager.INTERFACE.animSpeed.getFloat() : 100.0F;
      this.open = Math.min(1.0F, this.open + dt * 3.8F * sp);
      float e = Render.easeOut(this.open);
      int mode = this.layoutMode();

      int theme = ModuleManager.INTERFACE.selectedTheme();
      boolean legacy = ModuleManager.INTERFACE.legacyThemeLook();
      boolean dream = !legacy && theme == 7;
      boolean liquidGlass = Theme.liquidGlass && !legacy;
      int radius = theme != 8 && theme != 9 ? Math.max(Theme.radius, 5) : 0;

      int face = switch (theme) {
         case 5 -> 0x220A1424;
         case 6 -> 0xEB165A8E;
         case 7 -> liquidGlass ? 0x625E72A8 : 0xEBF2F6FF;
         case 8 -> liquidGlass ? 0x72141916 : 0xEC141916;
         case 9 -> 0xEC1D281C;
         case 10 -> liquidGlass ? 0x6E081C16 : 0xEC081C16;
         case 15 -> 0xF2EDF6FF;
         default -> liquidGlass ? Render.withAlpha(Theme.BACKDROP, 118) : Render.withAlpha(Theme.BACKDROP, 224);
      };

      int rim = switch (theme) {
         case 6 -> 0x999CE4FF;
         case 7 -> 0xE8FFFFFF;
         case 8 -> 0x99A5AB95;
         case 9 -> 0xAA83B760;
         case 10 -> 0xB5E0C280;
         case 15 -> 0xC8245DAC;
         default -> Render.withAlpha(Theme.LINE, 210);
      };
      int ink = ((dream && !liquidGlass) || theme == 15) ? 0xFF1C2D4F : Theme.TEXT;
      int subInk = ((dream && !liquidGlass) || theme == 15) ? 0xFF4A628A : Theme.SUBTEXT;
      int star = switch (theme) {
         case 6 -> 0xFF83E0FF;
         case 7 -> 0xFF6E94E8;
         case 8 -> 0xFFF2958E;
         case 9 -> 0xFFD9ED9C;
         case 10 -> 0xFFFFD98A;
         default -> Theme.accent;
      };

      // In Dock mode (3), also draw a bold floating STARFALL centerpiece logo in the upper sky!
      if (mode == 3) {
         Matrix3x2fStack lm = context.getMatrices();
         lm.pushMatrix();
         float titleScale = 3.0f;
         int tw = this.textRenderer.getWidth("✦ STARFALL");
         lm.translate(this.width / 2f - tw * titleScale / 2f, this.height * 0.28f - (1f - e) * 12f);
         lm.scale(titleScale, titleScale);
         context.drawTextWithShadow(this.textRenderer, "✦", 0, 0, Render.mulAlpha(star, e));
         context.drawTextWithShadow(this.textRenderer, " STARFALL", 7, 0, Render.mulAlpha(0xFFFFFFFF, e));
         lm.popMatrix();
      }

      int px = this.panelX();
      int py = this.panelY() + Math.round((1.0F - e) * 14.0F);
      int pw = this.panelWidth();
      int ph = this.panelHeight();

      if (liquidGlass) {
         Smooth.rect(context, px, py, pw, ph, Render.mulAlpha(face, e), 13.0F);
         Smooth.liquidGlass(context, px, py, pw, ph, 13.0F, e, star);
         if (Theme.glow) Smooth.glow(context, px, py, pw, ph, star, 0.28F * e, 13.0F);
      } else {
         Render.shadow(context, px, py, pw, ph, radius, e);
         if (Theme.glow) Render.glow(context, px, py, pw, ph, star, 0.38F * e);
         if (legacy) {
            Render.round(context, px, py, pw, ph, Render.mulAlpha(Theme.BACKDROP, 0.88F * e), Theme.radius);
            Render.roundOutline(context, px, py, pw, ph, Render.mulAlpha(Theme.LINE, e), Theme.radius);
         } else {
            Render.round(context, px, py, pw, ph, Render.mulAlpha(face, e), radius);
            context.fillGradient(px + 4, py + 1, px + pw - 4, py + 32, Render.mulAlpha(0x1EFFFFFF, e), 0x00FFFFFF);
            Render.roundOutline(context, px, py, pw, ph, Render.mulAlpha(rim, e), radius);
         }
         int beamW = Math.round((pw - 32) * e);
         context.fill(px + (pw - beamW) / 2, py, px + (pw + beamW) / 2, py + 1, Render.mulAlpha(star, 0.85F * e));
      }

      // Header inside panel
      Matrix3x2fStack m = context.getMatrices();
      m.pushMatrix();
      m.translate(px + 13, py + (mode == 3 ? 10 : 13));
      float logoSc = mode == 3 ? 1.25F : 1.6F;
      m.scale(logoSc, logoSc);
      context.drawText(this.textRenderer, "✦", 0, 0, Render.mulAlpha(legacy ? Theme.accent : star, e), false);
      context.drawText(this.textRenderer, "STARFALL", 10, 0, Render.mulAlpha(ink, e), false);
      m.popMatrix();

      String ver = "v" + StarfallClient.VERSION;
      int vwBadge = this.textRenderer.getWidth(ver) + 10;
      int vbx = px + pw - 13 - vwBadge;
      int vby = py + (mode == 3 ? 9 : 13);
      if (liquidGlass) {
         Smooth.liquidGlass(context, vbx, vby, vwBadge, 13, 6.5F, e * 0.92F, star);
      } else {
         Render.round(context, vbx, vby, vwBadge, 13, Render.mulAlpha(Render.withAlpha(star, 44), e), 4);
         Render.roundOutline(context, vbx, vby, vwBadge, 13, Render.mulAlpha(Render.withAlpha(star, 120), e), 4);
      }
      context.drawText(this.textRenderer, ver, vbx + 5, vby + 3, Render.mulAlpha(liquidGlass ? 0xFFFFFFFF : star, e), false);
      context.fill(px + 13, py + (mode == 3 ? 28 : 36), px + pw - 13, py + (mode == 3 ? 29 : 37),
         Render.mulAlpha(liquidGlass ? 0x45FFFFFF : rim, 0.55F * e));

      // Detect hovered entry
      int hoveredIdx = -1;
      for (int i = 0; i < this.entries.size(); i++) {
         int[] r = this.buttonRect(i);
         int by = r[1] + Math.round((1.0F - e) * 14.0F);
         if (Render.inside(mouseX, mouseY, r[0], by, r[2], r[3])) {
            hoveredIdx = i;
            break;
         }
      }
      float pillMotion = 0f;
      if (hoveredIdx >= 0) {
         int[] hr = this.buttonRect(hoveredIdx);
         float tx = hr[0], ty = hr[1] + Math.round((1.0F - e) * 14.0F), tw = hr[2], th = hr[3];
         if (this.pillAlpha < 0.04F || this.pillX < 0) {
            this.pillX = tx; this.pillY = ty; this.pillW = tw; this.pillH = th;
         } else {
            float prevX = this.pillX, prevY = this.pillY;
            this.pillX = this.timer.approach(this.pillX, tx, 18.0F * sp);
            this.pillY = this.timer.approach(this.pillY, ty, 18.0F * sp);
            this.pillW = this.timer.approach(this.pillW, tw, 18.0F * sp);
            this.pillH = this.timer.approach(this.pillH, th, 18.0F * sp);
            pillMotion = Math.min(1.0F, (float) Math.hypot(this.pillX - prevX, this.pillY - prevY) * 0.14F);
         }
         this.pillAlpha = this.timer.approach(this.pillAlpha, 1.0F, 16.0F * sp);
      } else {
         this.pillAlpha = this.timer.approach(this.pillAlpha, 0.0F, 14.0F * sp);
      }

      boolean centerText = (mode == 1 || mode == 3);
      for (int i = 0; i < this.entries.size(); i++) {
         Entry entry = this.entries.get(i);
         int[] r = this.buttonRect(i);
         int bx = r[0];
         int by = r[1] + Math.round((1.0F - e) * 14.0F);
         int bw = r[2];
         int bh = r[3];
         boolean h = (i == hoveredIdx);
         this.hover[i] = this.timer.approach(this.hover[i], h ? 1.0F : 0.0F, 15.0F * sp);
         float ht = this.hover[i];

         boolean primaryVisual = (i == 0) || (mode != 1 && mode != 4 && entry.primary());
         if (primaryVisual) {
            if (Theme.glow && ht > 0.02F) Render.glow(context, bx, by, bw, bh, star, 0.50F * ht * e);
            if (liquidGlass) {
               if (i == 0) {
                  Smooth.rect(context, bx, by, bw, bh, Render.mulAlpha(Render.withAlpha(star, Math.round(130 + 55 * ht)), e), bh / 2.0F);
               }
               Smooth.liquidGlass(context, bx, by, bw, bh, Math.min(bh / 2.0F, 9.0F), e * (0.92F + ht * 0.22F), star);
            } else {
               int pBg = i == 0
                  ? Render.lerpColor(Render.withAlpha(star, 215), Render.lerpColor(star, 0xFFFFFFFF, 0.16F), ht)
                  : Render.lerpColor(dream ? 0xE0FFFFFF : Theme.CARD, dream ? 0xFFFFFFFF : Theme.CARD_HOVER, ht);
               Render.round(context, bx, by, bw, bh, Render.mulAlpha(pBg, e), Math.min(radius, 5));
               Render.roundOutline(context, bx, by, bw, bh, Render.mulAlpha(i == 0 ? 0x55FFFFFF : Render.lerpColor(rim, star, ht), e), Math.min(radius, 5));
            }
            int labelColor = (i == 0 && !liquidGlass) ? Theme.ON_ACCENT : ink;
            String text = this.textRenderer.trimToWidth(entry.label(), Math.max(10, bw - 22));
            if (centerText) {
               int totalW = this.textRenderer.getWidth(entry.icon() + " " + text);
               int sx = bx + (bw - totalW) / 2;
               context.drawText(this.textRenderer, entry.icon(), sx, by + (bh - 8) / 2, Render.mulAlpha(i == 0 && !liquidGlass ? Theme.ON_ACCENT : star, e), false);
               context.drawText(this.textRenderer, text, sx + this.textRenderer.getWidth(entry.icon() + " "), by + (bh - 8) / 2, Render.mulAlpha(labelColor, e), false);
            } else {
               context.drawText(this.textRenderer, entry.icon(), bx + 8, by + (bh - 8) / 2, Render.mulAlpha(i == 0 && !liquidGlass ? Theme.ON_ACCENT : star, e), false);
               context.drawText(this.textRenderer, text, bx + 20, by + (bh - 8) / 2, Render.mulAlpha(labelColor, e), false);
            }
         } else {
            if (dream) {
               Render.round(context, bx, by, bw, bh, Render.mulAlpha(Render.lerpColor(0xCCFFFFFF, 0xFFF8FAFF, ht), e), Math.min(radius, 5));
               Render.roundOutline(context, bx, by, bw, bh, Render.mulAlpha(Render.lerpColor(0xAAC8D6F0, star, ht), e), Math.min(radius, 5));
            } else {
               Panels.buttonSmooth(context, bx, by, bw, bh, ht, true, e);
            }
            int iconCol = i == this.entries.size() - 1
               ? Render.lerpColor(subInk, 0xFFFF6B7A, ht)
               : Render.lerpColor(subInk, star, ht);
            int textCol = Render.lerpColor(subInk, ink, Math.max(0.62F, ht));
            String text = this.textRenderer.trimToWidth(entry.label(), Math.max(10, bw - 20));
            if (centerText || i == this.entries.size() - 1) {
               int totalW = this.textRenderer.getWidth(entry.icon() + " " + text);
               int sx = bx + (bw - totalW) / 2;
               context.drawText(this.textRenderer, entry.icon(), sx, by + (bh - 8) / 2, Render.mulAlpha(iconCol, e), false);
               context.drawText(this.textRenderer, text, sx + this.textRenderer.getWidth(entry.icon() + " "), by + (bh - 8) / 2, Render.mulAlpha(textCol, e), false);
            } else {
               context.drawText(this.textRenderer, entry.icon(), bx + 7, by + (bh - 8) / 2, Render.mulAlpha(iconCol, e), false);
               context.drawText(this.textRenderer, text, bx + 18, by + (bh - 8) / 2, Render.mulAlpha(textCol, e), false);
            }
         }
      }

      if (liquidGlass && this.pillAlpha > 0.02F && this.pillW > 4) {
         Smooth.liquidGlassPill(context, this.pillX, this.pillY, this.pillW, this.pillH, Math.min(this.pillH / 2.0F, 9.0F), this.pillAlpha * e * 0.72F, star, pillMotion);
      }

      // Bottom-left info pill (shifted right in full-height sidebar mode)
      if (mode != 4) {
         String foot = "✦ Starfall " + StarfallClient.VERSION + L.t(" · Right Shift — меню в игре");
         int fw = this.textRenderer.getWidth(foot) + 14;
         if (liquidGlass) {
            Smooth.liquidGlass(context, 10, this.height - 20, fw, 14, 7.0F, e * 0.92F, star);
         } else {
            Render.round(context, 10, this.height - 20, fw, 14, Render.mulAlpha(0x990A0E18, e), 5);
            Render.roundOutline(context, 10, this.height - 20, fw, 14, Render.mulAlpha(0x35FFFFFF, e), 5);
         }
         context.drawText(this.textRenderer, foot, 17, this.height - 17, Render.mulAlpha(liquidGlass ? 0xFFFFFFFF : Theme.SUBTEXT, e), false);
      }

      // Top-right vanilla switch + quick layout cycler pill (6 layouts!)
      String vanillaText = L.t("Классическое меню");
      int vw = this.textRenderer.getWidth(vanillaText) + 14;
      int vx = this.width - 10 - vw;
      int vy = 8;
      boolean vh = Render.inside(mouseX, mouseY, vx, vy, vw, 16);
      drawTopPill(context, vx, vy, vw, 16, vanillaText, vh, liquidGlass, star, e);

      String layText = L.t(LAYOUT_PILLS[mode]);
      int lw = this.textRenderer.getWidth(layText) + 14;
      int lx = vx - 6 - lw;
      boolean lh = Render.inside(mouseX, mouseY, lx, vy, lw, 16);
      drawTopPill(context, lx, vy, lw, 16, layText, lh, liquidGlass, star, e);

      // Top-left instant Account Switcher pill + expandable nickname input box!
      int ax = this.accountPillX();
      String accLabel = "👤 " + AccountSwitcher.currentName() + "  ✎";
      int aw = this.textRenderer.getWidth(accLabel) + 14;
      boolean ah = Render.inside(mouseX, mouseY, ax, vy, aw, 16);
      drawTopPill(context, ax, vy, aw, 16, accLabel, ah || this.accountOpen, liquidGlass, star, e);

      if (this.accountOpen) {
         if (this.accountField != null) {
            this.accountField.setX(ax + 8);
            this.accountField.setVisible(true);
         }
         List<String> rec = AccountSwitcher.recent();
         int boxW = 204;
         int boxH = 54 + (AccountSwitcher.hasOriginalDifferent() ? 20 : 0) + (rec.isEmpty() ? 0 : 24) + (this.accountError.isEmpty() ? 0 : 12);
         int boxY = 28;
         if (liquidGlass) {
            Smooth.rect(context, ax, boxY, boxW, boxH, Render.mulAlpha(face, e), 10.0F);
            Smooth.liquidGlass(context, ax, boxY, boxW, boxH, 10.0F, e, star);
         } else {
            Render.shadow(context, ax, boxY, boxW, boxH, 6, e);
            Render.round(context, ax, boxY, boxW, boxH, Render.mulAlpha(face, e), 6);
            Render.roundOutline(context, ax, boxY, boxW, boxH, Render.mulAlpha(star, 0.7F * e), 6);
         }
         context.drawText(this.textRenderer, L.t("Сменить аккаунт (ник):"), ax + 8, boxY + 7, Render.mulAlpha(ink, e), false);

         // Apply button "✓" right next to nickname input
         int okX = ax + 144, okY = 48, okW = 52, okH = 16;
         boolean okHov = Render.inside(mouseX, mouseY, okX, okY, okW, okH);
         drawTopPill(context, okX, okY, okW, okH, "✓ " + L.t("Войти"), okHov, liquidGlass, star, e);

         int curY = 69;
         if (!this.accountError.isEmpty()) {
            context.drawText(this.textRenderer, this.accountError, ax + 8, curY, Render.mulAlpha(0xFFFF6B7A, e), false);
            curY += 12;
         }
         if (AccountSwitcher.hasOriginalDifferent()) {
            String back = "↩ " + AccountSwitcher.originalName();
            boolean bh = Render.inside(mouseX, mouseY, ax + 8, curY, boxW - 16, 15);
            drawTopPill(context, ax + 8, curY, boxW - 16, 15, back, bh, liquidGlass, star, e);
            curY += 19;
         }
         if (!rec.isEmpty()) {
            int rx = ax + 8;
            for (int ri = 0; ri < Math.min(3, rec.size()); ri++) {
               String rn = rec.get(ri);
               int rw = this.textRenderer.getWidth(rn) + 10;
               if (rx + rw > ax + boxW - 6) break;
               boolean rh = Render.inside(mouseX, mouseY, rx, curY, rw, 14);
               drawTopPill(context, rx, curY, rw, 14, rn, rh, liquidGlass, star, e);
               rx += rw + 4;
            }
         }
      }

      super.render(context, mouseX, mouseY, deltaTicks);
   }

   private void drawTopPill(DrawContext ctx, int x, int y, int w, int h, String label, boolean hovered, boolean liquidGlass, int star, float e) {
      if (liquidGlass) {
         Smooth.liquidGlass(ctx, x, y, w, h, 8.0F, e * (hovered ? 1.15F : 0.90F), star);
      } else {
         Render.round(ctx, x, y, w, h, Render.mulAlpha(hovered ? 0xCC182236 : 0x990A0E18, e), 5);
         Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(hovered ? star : 0x35FFFFFF, e), 5);
      }
      ctx.drawText(this.textRenderer, label, x + 7, y + 4, Render.mulAlpha(hovered ? Theme.TEXT : (liquidGlass ? 0xFFF0F7FF : Theme.SUBTEXT), e), false);
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
      int ax = this.accountPillX();
      String accLabel = "👤 " + AccountSwitcher.currentName() + "  ✎";
      int aw = this.textRenderer.getWidth(accLabel) + 14;
      if (Render.inside(click.x(), click.y(), ax, 8, aw, 16)) {
         UiSounds.click(true);
         this.openAccountBox(!this.accountOpen);
         return true;
      }

      if (this.accountOpen) {
         List<String> rec = AccountSwitcher.recent();
         int boxW = 204;
         int boxH = 54 + (AccountSwitcher.hasOriginalDifferent() ? 20 : 0) + (rec.isEmpty() ? 0 : 24) + (this.accountError.isEmpty() ? 0 : 12);
         if (Render.inside(click.x(), click.y(), ax, 28, boxW, boxH)) {
            if (Render.inside(click.x(), click.y(), ax + 144, 48, 52, 16)) {
               this.submitAccountNick();
               return true;
            }
            int curY = 69 + (this.accountError.isEmpty() ? 0 : 12);
            if (AccountSwitcher.hasOriginalDifferent()) {
               if (Render.inside(click.x(), click.y(), ax + 8, curY, boxW - 16, 15)) {
                  AccountSwitcher.restoreOriginal();
                  this.openAccountBox(false);
                  return true;
               }
               curY += 19;
            }
            if (!rec.isEmpty()) {
               int rx = ax + 8;
               for (int ri = 0; ri < Math.min(3, rec.size()); ri++) {
                  String rn = rec.get(ri);
                  int rw = this.textRenderer.getWidth(rn) + 10;
                  if (rx + rw > ax + boxW - 6) break;
                  if (Render.inside(click.x(), click.y(), rx, curY, rw, 14)) {
                     this.accountField.setText(rn);
                     this.submitAccountNick();
                     return true;
                  }
                  rx += rw + 4;
               }
            }
            return super.mouseClicked(click, doubled);
         } else {
            this.openAccountBox(false);
         }
      }

      for (int i = 0; i < this.entries.size(); i++) {
         int[] r = this.buttonRect(i);
         if (Render.inside(click.x(), click.y(), r[0], r[1], r[2], r[3])) {
            UiSounds.click(true);
            this.entries.get(i).action().run();
            return true;
         }
      }

      String vanillaText = L.t("Классическое меню");
      int vw = this.textRenderer.getWidth(vanillaText) + 14;
      int vx = this.width - 10 - vw;
      if (Render.inside(click.x(), click.y(), vx, 8, vw, 16)) {
         showVanillaOnce = true;
         this.client.setScreen(new TitleScreen());
         return true;
      }

      String layText = L.t(LAYOUT_PILLS[this.layoutMode()]);
      int lw = this.textRenderer.getWidth(layText) + 14;
      int lx = vx - 6 - lw;
      if (Render.inside(click.x(), click.y(), lx, 8, lw, 16)) {
         UiSounds.click(true);
         ModuleManager.INTERFACE.titleLayout.set((this.layoutMode() + 1) % LAYOUT_PILLS.length);
         this.pillAlpha = 0f;
         Config.save();
         return true;
      }

      return super.mouseClicked(click, doubled);
   }

   @Override
   public boolean keyPressed(KeyInput input) {
      if (this.accountOpen) {
         if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
            this.submitAccountNick();
            return true;
         }
         if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            this.openAccountBox(false);
            return true;
         }
      }
      return super.keyPressed(input);
   }

   private record Entry(String icon, String label, boolean primary, Runnable action) {
   }
}
