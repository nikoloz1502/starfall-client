package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.StarfallClient;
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
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

public class StarfallTitleScreen extends Screen {
   public static boolean showVanillaOnce;
   private List<StarfallTitleScreen.Entry> entries;
   private final FrameTimer timer = new FrameTimer();
   private float open;
   private final float[] hover = new float[8];
   // Fluid gliding Liquid Glass highlight pill across hovered buttons
   private float pillX = -1, pillY = -1, pillW = 0, pillH = 0, pillAlpha = 0;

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
   }

   @Override
   public boolean shouldCloseOnEsc() {
      return false;
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      // Clean full-bleed animated wallpaper with zero dark edge vignetting
      this.renderPanoramaBackground(context, deltaTicks);
   }

   private boolean verticalLayout() {
      return ModuleManager.INTERFACE.titleLayout.is(1);
   }

   private int panelWidth() {
      return this.verticalLayout() ? Math.min(238, this.width - 28) : Math.min(290, this.width - 28);
   }

   private int panelHeight() {
      return this.verticalLayout() ? 236 : 158;
   }

   private int panelX() {
      return this.verticalLayout() ? (this.width - this.panelWidth()) / 2 : Math.max(18, this.width / 22);
   }

   private int panelY() {
      return this.verticalLayout()
         ? Math.max(20, (this.height - this.panelHeight()) / 2)
         : Math.max(20, this.height - this.panelHeight() - 28);
   }

   private int[] buttonRect(int i) {
      int px = this.panelX();
      int py = this.panelY();
      int pw = this.panelWidth();
      int pad = 13;
      int innerW = pw - pad * 2;
      if (this.verticalLayout()) {
         int bh = i == 0 ? 24 : 21;
         int y = py + 45 + (i == 0 ? 0 : 28 + (i - 1) * 25);
         return new int[]{px + pad, y, innerW, bh};
      }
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

      int px = this.panelX();
      int py = this.panelY() + Math.round((1.0F - e) * 14.0F);
      int pw = this.panelWidth();
      int ph = this.panelHeight();

      if (liquidGlass) {
         Smooth.rect(context, px, py, pw, ph, Render.mulAlpha(face, e), 13.0F);
         Smooth.liquidGlass(context, px, py, pw, ph, 13.0F, e, star);
         if (Theme.glow) {
            Smooth.glow(context, px, py, pw, ph, star, 0.28F * e, 13.0F);
         }
      } else {
         Render.shadow(context, px, py, pw, ph, radius, e);
         if (Theme.glow) {
            Render.glow(context, px, py, pw, ph, star, 0.38F * e);
         }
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

      // Header: ✦ STARFALL + version badge
      Matrix3x2fStack m = context.getMatrices();
      m.pushMatrix();
      m.translate(px + 13, py + 13);
      m.scale(1.6F, 1.6F);
      context.drawText(this.textRenderer, "✦", 0, 0, Render.mulAlpha(legacy ? Theme.accent : star, e), false);
      context.drawText(this.textRenderer, "STARFALL", 10, 0, Render.mulAlpha(ink, e), false);
      m.popMatrix();

      String ver = "v" + StarfallClient.VERSION;
      int vwBadge = this.textRenderer.getWidth(ver) + 10;
      int vbx = px + pw - 13 - vwBadge;
      int vby = py + 13;
      if (liquidGlass) {
         Smooth.liquidGlass(context, vbx, vby, vwBadge, 13, 6.5F, e * 0.92F, star);
      } else {
         Render.round(context, vbx, vby, vwBadge, 13, Render.mulAlpha(Render.withAlpha(star, 44), e), 4);
         Render.roundOutline(context, vbx, vby, vwBadge, 13, Render.mulAlpha(Render.withAlpha(star, 120), e), 4);
      }
      context.drawText(this.textRenderer, ver, vbx + 5, vby + 3, Render.mulAlpha(liquidGlass ? 0xFFFFFFFF : star, e), false);

      context.fill(px + 13, py + 36, px + pw - 13, py + 37, Render.mulAlpha(liquidGlass ? 0x45FFFFFF : rim, 0.55F * e));

      // Detect hovered entry for fluid sliding Liquid Glass capsule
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
            pillMotion = Math.min(1.0F, (float)Math.hypot(this.pillX - prevX, this.pillY - prevY) * 0.14F);
         }
         this.pillAlpha = this.timer.approach(this.pillAlpha, 1.0F, 16.0F * sp);
      } else {
         this.pillAlpha = this.timer.approach(this.pillAlpha, 0.0F, 14.0F * sp);
      }

      boolean vert = this.verticalLayout();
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

         if (i == 0 || (!vert && entry.primary())) {
            if (Theme.glow && ht > 0.02F) {
               Render.glow(context, bx, by, bw, bh, star, 0.50F * ht * e);
            }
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
               Render.roundOutline(
                  context, bx, by, bw, bh,
                  Render.mulAlpha(i == 0 ? 0x55FFFFFF : Render.lerpColor(rim, star, ht), e),
                  Math.min(radius, 5)
               );
            }
            int labelColor = (i == 0 && !liquidGlass) ? Theme.ON_ACCENT : ink;
            String text = this.textRenderer.trimToWidth(entry.label(), Math.max(10, bw - 24));
            if (vert) {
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
            String text = this.textRenderer.trimToWidth(entry.label(), Math.max(10, bw - 22));
            if (vert || i == this.entries.size() - 1) {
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

      // Fluid gliding Liquid Glass highlight ring gliding seamlessly across buttons
      if (liquidGlass && this.pillAlpha > 0.02F && this.pillW > 4) {
         Smooth.liquidGlassPill(context, this.pillX, this.pillY, this.pillW, this.pillH, Math.min(this.pillH / 2.0F, 9.0F), this.pillAlpha * e * 0.72F, star, pillMotion);
      }

      // Bottom-left pill badge
      String foot = "✦ Starfall " + StarfallClient.VERSION + L.t(" · Right Shift — меню в игре");
      int fw = this.textRenderer.getWidth(foot) + 14;
      if (liquidGlass) {
         Smooth.liquidGlass(context, 10, this.height - 20, fw, 14, 7.0F, e * 0.92F, star);
      } else {
         Render.round(context, 10, this.height - 20, fw, 14, Render.mulAlpha(0x990A0E18, e), 5);
         Render.roundOutline(context, 10, this.height - 20, fw, 14, Render.mulAlpha(0x35FFFFFF, e), 5);
      }
      context.drawText(this.textRenderer, foot, 17, this.height - 17, Render.mulAlpha(liquidGlass ? 0xFFFFFFFF : Theme.SUBTEXT, e), false);

      // Top-right vanilla switch pill + quick layout toggle pill
      String vanillaText = L.t("Классическое меню");
      int vw = this.textRenderer.getWidth(vanillaText) + 14;
      int vx = this.width - 10 - vw;
      int vy = 8;
      boolean vh = Render.inside(mouseX, mouseY, vx, vy, vw, 16);
      if (liquidGlass) {
         Smooth.liquidGlass(context, vx, vy, vw, 16, 8.0F, e * (vh ? 1.15F : 0.90F), star);
      } else {
         Render.round(context, vx, vy, vw, 16, Render.mulAlpha(vh ? 0xCC182236 : 0x990A0E18, e), 5);
         Render.roundOutline(context, vx, vy, vw, 16, Render.mulAlpha(vh ? star : 0x35FFFFFF, e), 5);
      }
      context.drawText(this.textRenderer, vanillaText, vx + 7, vy + 4, Render.mulAlpha(vh ? Theme.TEXT : (liquidGlass ? 0xFFF0F7FF : Theme.SUBTEXT), e), false);

      String layText = vert ? L.t("◧ Сбоку") : L.t("☰ Вертикально");
      int lw = this.textRenderer.getWidth(layText) + 14;
      int lx = vx - 6 - lw;
      boolean lh = Render.inside(mouseX, mouseY, lx, vy, lw, 16);
      if (liquidGlass) {
         Smooth.liquidGlass(context, lx, vy, lw, 16, 8.0F, e * (lh ? 1.15F : 0.90F), star);
      } else {
         Render.round(context, lx, vy, lw, 16, Render.mulAlpha(lh ? 0xCC182236 : 0x990A0E18, e), 5);
         Render.roundOutline(context, lx, vy, lw, 16, Render.mulAlpha(lh ? star : 0x35FFFFFF, e), 5);
      }
      context.drawText(this.textRenderer, layText, lx + 7, vy + 4, Render.mulAlpha(lh ? Theme.TEXT : (liquidGlass ? 0xFFF0F7FF : Theme.SUBTEXT), e), false);

      super.render(context, mouseX, mouseY, deltaTicks);
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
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

      String layText = this.verticalLayout() ? L.t("◧ Сбоку") : L.t("☰ Вертикально");
      int lw = this.textRenderer.getWidth(layText) + 14;
      int lx = vx - 6 - lw;
      if (Render.inside(click.x(), click.y(), lx, 8, lw, 16)) {
         UiSounds.click(true);
         ModuleManager.INTERFACE.titleLayout.set(this.verticalLayout() ? 0 : 1);
         Config.save();
         return true;
      }

      return super.mouseClicked(click, doubled);
   }

   private record Entry(String icon, String label, boolean primary, Runnable action) {
   }
}
