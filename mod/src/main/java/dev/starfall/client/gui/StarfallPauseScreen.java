package dev.starfall.client.gui;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.cosmetics.WardrobeScreen;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.OpenToLanScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.StatsScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

/**
 * Smooth custom Starfall Pause Menu (replaces vanilla Esc GameMenuScreen):
 *  - Fluid open/close scale & fade transition with optional blur and zero dark edge vignetting
 *  - Gliding Liquid Glass hover capsule smoothly morphing between buttons
 *  - Quick access to Resume, Starfall Menu, Advancements, Stats, Options, LAN/Servers, Wardrobe, Skins, Music & Disconnect
 */
public class StarfallPauseScreen extends Screen {
   public static boolean showVanillaOnce;
   private final FrameTimer timer = new FrameTimer();
   private final List<Entry> entries = new ArrayList<>();
   private final float[] hover = new float[12];
   private float open;
   private boolean closing;
   private Runnable pendingAction;
   private float pillX = -1, pillY = -1, pillW = 0, pillH = 0, pillAlpha = 0;

   public StarfallPauseScreen() {
      super(Text.literal("Starfall Pause"));
   }

   @Override
   protected void init() {
      this.entries.clear();
      boolean sp = this.client != null && this.client.isInSingleplayer();

      // 0: Primary Resume
      this.entries.add(new Entry("▶", L.t("Вернуться в игру"), Kind.PRIMARY, this::resumeGame));
      // 1: Starfall Menu
      this.entries.add(new Entry("✦", L.t("Меню Starfall"), Kind.ACCENT, () -> openNext(() -> this.client.setScreen(new StarfallScreen(this)))));
      // 2..5: 2x2 Minecraft essentials
      this.entries.add(new Entry("★", L.t("Достижения"), Kind.NORMAL, () -> {
         if (this.client.player != null) {
            this.client.setScreen(new AdvancementsScreen(this.client.player.networkHandler.getAdvancementHandler(), this));
         }
      }));
      this.entries.add(new Entry("◈", L.t("Статистика"), Kind.NORMAL, () -> {
         if (this.client.player != null) {
            this.client.setScreen(new StatsScreen(this, this.client.player.getStatHandler()));
         }
      }));
      this.entries.add(new Entry("⚙", L.t("Настройки"), Kind.NORMAL, () -> this.client.setScreen(new OptionsScreen(this, this.client.options))));
      if (sp) {
         this.entries.add(new Entry("◎", L.t("Открыть для сети"), Kind.NORMAL, () -> this.client.setScreen(new OpenToLanScreen(this))));
      } else {
         this.entries.add(new Entry("◎", L.t("Серверы"), Kind.NORMAL, () -> this.client.setScreen(new MultiplayerScreen(this))));
      }
      // 6..9: 4x1 Starfall quick studio bar
      this.entries.add(new Entry("✧", L.t("Гардероб"), Kind.CHIP, () -> this.client.setScreen(new WardrobeScreen(this))));
      this.entries.add(new Entry("⚔", L.t("Скины"), Kind.CHIP, () -> this.client.setScreen(new SkinsScreen(this))));
      this.entries.add(new Entry("⧉", L.t("Конфиги"), Kind.CHIP, () -> this.client.setScreen(new ConfigsScreen(this))));
      this.entries.add(new Entry("♫", L.t("Музыка"), Kind.CHIP, () -> this.client.setScreen(new MusicScreen(this))));
      // 10: Disconnect / Save & Quit
      this.entries.add(new Entry("⏻", sp ? L.t("Сохранить и выйти") : L.t("Отключиться"), Kind.DANGER, this::disconnect));
   }

   private void resumeGame() {
      this.close();
   }

   private void openNext(Runnable action) {
      action.run();
   }

   private void disconnect() {
      if (this.client == null) return;
      boolean sp = this.client.isInSingleplayer();
      if (this.client.world != null) {
         this.client.world.disconnect(Text.translatable(sp ? "menu.savingLevel" : "multiplayer.status.quitting"));
      }
      if (sp) {
         this.client.disconnectWithSavingScreen();
         this.client.setScreen(new TitleScreen());
      } else {
         this.client.disconnectWithProgressScreen();
         this.client.setScreen(new MultiplayerScreen(new TitleScreen()));
      }
   }

   @Override
   public void close() {
      if (this.closing) return;
      UiSounds.close();
      if (!ModuleManager.INTERFACE.animations.on()) {
         this.client.setScreen(null);
         this.client.mouse.lockCursor();
      } else {
         this.closing = true;
         this.pendingAction = () -> {
            this.client.setScreen(null);
            this.client.mouse.lockCursor();
         };
      }
   }

   @Override
   public boolean keyPressed(KeyInput input) {
      if (input.key() == 256) {
         this.close();
         return true;
      }
      return super.keyPressed(input);
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      float e = Render.easeOut(this.open);
      if ((ModuleManager.INTERFACE.blur.on() || Theme.liquidGlass) && e > 0.05F) {
         this.applyBlur(context);
      }
      // Subtle uniform dim controlled by user setting, zero harsh dark edge vignette
      int dimAlpha = (int)(ModuleManager.INTERFACE.dim.get() * 1.85 * e);
      if (dimAlpha > 0) {
         context.fill(0, 0, this.width, this.height, Render.withAlpha(0x060A12, dimAlpha));
      }
   }

   private int panelW() { return Math.min(256, this.width - 28); }
   private int panelH() { return 230; }
   private int panelX() { return (this.width - this.panelW()) / 2; }
   private int panelY() { return (this.height - this.panelH()) / 2; }

   private int[] rectFor(int i, int px, int py, int pw) {
      int pad = 14;
      int w = pw - pad * 2;
      int gap = 6;
      if (i == 0) return new int[]{px + pad, py + 44, w, 25};
      if (i == 1) return new int[]{px + pad, py + 74, w, 22};
      if (i >= 2 && i <= 5) {
         int j = i - 2;
         int hw = (w - gap) / 2;
         return new int[]{px + pad + (j % 2) * (hw + gap), py + 102 + (j / 2) * 25, hw, 20};
      }
      if (i >= 6 && i <= 9) {
         int j = i - 6;
         int qw = (w - gap * 3) / 4;
         return new int[]{px + pad + j * (qw + gap), py + 158, qw, 20};
      }
      return new int[]{px + pad, py + 194, w, 22};
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      Theme.update();
      float dt = this.timer.tick();
      float sp = ModuleManager.INTERFACE.animations.on() ? ModuleManager.INTERFACE.animSpeed.getFloat() : 100.0F;
      this.open = this.closing ? Math.max(0.0F, this.open - dt * 6.5F * sp) : Math.min(1.0F, this.open + dt * 5.0F * sp);
      if (this.closing && this.open <= 0.0F) {
         Runnable act = this.pendingAction;
         this.pendingAction = null;
         if (act != null) act.run();
         return;
      }

      float e = Render.easeOut(this.open);
      float sc = 0.93F + 0.07F * e;
      boolean liquidGlass = Theme.liquidGlass;
      int pw = this.panelW();
      int ph = this.panelH();
      int px = this.panelX();
      int py = this.panelY() + Math.round((1.0F - e) * 10.0F);
      int mx = this.closing ? -10000 : mouseX;
      int my = this.closing ? -10000 : mouseY;

      Matrix3x2fStack m = context.getMatrices();
      m.pushMatrix();
      m.translate(this.width / 2.0F, this.height / 2.0F);
      m.scale(sc, sc);
      m.translate(-this.width / 2.0F, -this.height / 2.0F);

      // Main panel
      Panels.window(context, px, py, pw, ph, e);

      // Header: ✦ STARFALL + world/server status + live FPS
      m.pushMatrix();
      m.translate(px + 14, py + 13);
      m.scale(1.45F, 1.45F);
      context.drawText(this.textRenderer, "✦", 0, 0, Render.mulAlpha(Theme.accent, e), false);
      context.drawText(this.textRenderer, "STARFALL", 9, 0, Render.mulAlpha(Theme.TEXT, e), false);
      m.popMatrix();

      String meta = this.client.getCurrentFps() + " FPS";
      if (this.client.getCurrentServerEntry() != null) {
         meta = this.client.getCurrentServerEntry().address + " · " + meta;
      } else if (this.client.isInSingleplayer()) {
         meta = L.t("Одиночная") + " · " + meta;
      }
      meta = this.textRenderer.trimToWidth(meta, Math.max(40, pw - 135));
      int mw = this.textRenderer.getWidth(meta) + 10;
      int mbx = px + pw - 14 - mw;
      if (liquidGlass) {
         Smooth.liquidGlass(context, mbx, py + 12, mw, 13, 6.5F, e * 0.9F, Theme.accent);
      } else {
         Render.round(context, mbx, py + 12, mw, 13, Render.mulAlpha(Render.withAlpha(Theme.accent, 36), e), 4);
         Render.roundOutline(context, mbx, py + 12, mw, 13, Render.mulAlpha(Render.withAlpha(Theme.accent, 100), e), 4);
      }
      context.drawText(this.textRenderer, meta, mbx + 5, py + 15, Render.mulAlpha(Theme.SUBTEXT, e), false);

      context.fill(px + 14, py + 35, px + pw - 14, py + 36, Render.mulAlpha(liquidGlass ? 0x45FFFFFF : Theme.LINE, 0.55F * e));
      // Subtle divider above quick studio bar and disconnect
      context.fill(px + 22, py + 152, px + pw - 22, py + 153, Render.mulAlpha(liquidGlass ? 0x35FFFFFF : Theme.LINE, 0.45F * e));
      context.fill(px + 22, py + 186, px + pw - 22, py + 187, Render.mulAlpha(liquidGlass ? 0x35FFFFFF : Theme.LINE, 0.45F * e));

      // Detect hovered button for gliding Liquid Glass highlight
      int hoveredIdx = -1;
      for (int i = 0; i < this.entries.size(); i++) {
         int[] r = this.rectFor(i, px, py, pw);
         if (Render.inside(mx, my, r[0], r[1], r[2], r[3])) {
            hoveredIdx = i;
            break;
         }
      }
      float pillMotion = 0f;
      if (hoveredIdx >= 0) {
         int[] hr = this.rectFor(hoveredIdx, px, py, pw);
         if (this.pillAlpha < 0.04F || this.pillX < 0) {
            this.pillX = hr[0]; this.pillY = hr[1]; this.pillW = hr[2]; this.pillH = hr[3];
         } else {
            float prevX = this.pillX, prevY = this.pillY;
            this.pillX = this.timer.approach(this.pillX, hr[0], 19.0F * sp);
            this.pillY = this.timer.approach(this.pillY, hr[1], 19.0F * sp);
            this.pillW = this.timer.approach(this.pillW, hr[2], 19.0F * sp);
            this.pillH = this.timer.approach(this.pillH, hr[3], 19.0F * sp);
            pillMotion = Math.min(1.0F, (float)Math.hypot(this.pillX - prevX, this.pillY - prevY) * 0.14F);
         }
         this.pillAlpha = this.timer.approach(this.pillAlpha, 1.0F, 16.0F * sp);
      } else {
         this.pillAlpha = this.timer.approach(this.pillAlpha, 0.0F, 14.0F * sp);
      }

      for (int i = 0; i < this.entries.size(); i++) {
         Entry entry = this.entries.get(i);
         int[] r = this.rectFor(i, px, py, pw);
         int bx = r[0], by = r[1], bw = r[2], bh = r[3];
         boolean h = (i == hoveredIdx);
         this.hover[i] = this.timer.approach(this.hover[i], h ? 1.0F : 0.0F, 16.0F * sp);
         float ht = this.hover[i];

         if (entry.kind() == Kind.PRIMARY) {
            if (Theme.glow && ht > 0.02F) Render.glow(context, bx, by, bw, bh, Theme.accent, 0.55F * ht * e);
            if (liquidGlass) {
               Smooth.rect(context, bx, by, bw, bh, Render.mulAlpha(Render.withAlpha(Theme.accent, Math.round(135 + 55 * ht)), e), bh / 2.0F);
               Smooth.liquidGlass(context, bx, by, bw, bh, bh / 2.0F, e * (0.95F + ht * 0.2F), Theme.accent);
            } else {
               int bg = Render.lerpColor(Render.withAlpha(Theme.accent, 218), Render.lerpColor(Theme.accent, 0xFFFFFFFF, 0.18F), ht);
               Render.round(context, bx, by, bw, bh, Render.mulAlpha(bg, e), Math.min(Theme.radius, 5));
               Render.roundOutline(context, bx, by, bw, bh, Render.mulAlpha(0x55FFFFFF, e), Math.min(Theme.radius, 5));
            }
            int tc = liquidGlass ? 0xFFFFFFFF : Theme.ON_ACCENT;
            String label = entry.icon() + "  " + entry.label();
            context.drawText(this.textRenderer, label, bx + (bw - this.textRenderer.getWidth(label)) / 2, by + (bh - 8) / 2, Render.mulAlpha(tc, e), false);
         } else {
            Panels.buttonSmooth(context, bx, by, bw, bh, ht, true, e);
            int iconCol = switch (entry.kind()) {
               case DANGER -> Render.lerpColor(Theme.SUBTEXT, 0xFFFF6B7A, Math.max(0.35F, ht));
               case ACCENT, CHIP -> Render.lerpColor(Theme.accent, 0xFFFFFFFF, ht * 0.45F);
               default -> Render.lerpColor(Theme.SUBTEXT, Theme.accent, ht);
            };
            int txtCol = entry.kind() == Kind.DANGER
               ? Render.lerpColor(Theme.SUBTEXT, 0xFFFF9EA8, ht)
               : Render.lerpColor(Theme.SUBTEXT, Theme.TEXT, Math.max(0.65F, ht));
            String trimmed = this.textRenderer.trimToWidth(entry.label(), Math.max(10, bw - 20));
            int totalW = this.textRenderer.getWidth(entry.icon() + " " + trimmed);
            int sx = bx + (bw - totalW) / 2;
            context.drawText(this.textRenderer, entry.icon(), sx, by + (bh - 8) / 2, Render.mulAlpha(iconCol, e), false);
            context.drawText(this.textRenderer, trimmed, sx + this.textRenderer.getWidth(entry.icon() + " "), by + (bh - 8) / 2, Render.mulAlpha(txtCol, e), false);
         }
      }

      // Gliding Liquid Glass highlight lens
      if (liquidGlass && this.pillAlpha > 0.02F && this.pillW > 4) {
         Smooth.liquidGlassPill(context, this.pillX, this.pillY, this.pillW, this.pillH, Math.min(this.pillH / 2.0F, 9.0F), this.pillAlpha * e * 0.72F, Theme.accent, pillMotion);
      }

      // Favorites side card to the right of Pause Menu (toggle favorite features anywhere!)
      List<Module> favs = this.favoriteModules();
      if (!favs.isEmpty() && px + pw + 150 < this.width) {
         int fx = px + pw + 10;
         int fw = 142;
         int shown = Math.min(8, favs.size());
         int fh = 34 + shown * 22;
         int fy = py + (ph - fh) / 2;
         Panels.window(context, fx, fy, fw, fh, e);
         context.drawText(this.textRenderer, "★ " + L.t("Избранное"), fx + 10, fy + 10, Render.mulAlpha(0xFFFFDF59, e), false);
         context.fill(fx + 10, fy + 23, fx + fw - 10, fy + 24, Render.mulAlpha(Theme.LINE, 0.5F * e));
         for (int i = 0; i < shown; i++) {
            Module fm = favs.get(i);
            int ry = fy + 28 + i * 22;
            boolean fhHov = Render.inside(mx, my, fx + 8, ry, fw - 16, 18);
            Panels.buttonSmooth(context, fx + 8, ry, fw - 16, 18, fhHov ? 1.0F : 0.0F, true, e);
            int dc = fm.isEnabled() ? Theme.accent : Theme.MUTED;
            Render.round(context, fx + 13, ry + 7, 4, 4, Render.mulAlpha(dc, e), 2);
            String lbl = this.textRenderer.trimToWidth(fm.label(), fw - 44);
            context.drawText(this.textRenderer, lbl, fx + 21, ry + 5, Render.mulAlpha(fm.isEnabled() ? Theme.TEXT : Theme.SUBTEXT, e), false);
            String st = fm.isEnabled() ? "ON" : "OFF";
            context.drawText(this.textRenderer, st, fx + fw - 12 - this.textRenderer.getWidth(st), ry + 5, Render.mulAlpha(fm.isEnabled() ? 0xFF5CE882 : Theme.MUTED, e), false);
         }
      }

      m.popMatrix();

      // Top-right button to open vanilla Pause Menu (useful for mod buttons like ModMenu)
      String van = L.t("Классическое меню");
      int vw = this.textRenderer.getWidth(van) + 14;
      int vx = this.width - 10 - vw;
      int vy = 8;
      boolean vh = Render.inside(mx, my, vx, vy, vw, 16);
      if (liquidGlass) {
         Smooth.liquidGlass(context, vx, vy, vw, 16, 8.0F, e * (vh ? 1.15F : 0.90F), Theme.accent);
      } else {
         Render.round(context, vx, vy, vw, 16, Render.mulAlpha(vh ? 0xCC182236 : 0x990A0E18, e), 5);
         Render.roundOutline(context, vx, vy, vw, 16, Render.mulAlpha(vh ? Theme.accent : 0x35FFFFFF, e), 5);
      }
      context.drawText(this.textRenderer, van, vx + 7, vy + 4, Render.mulAlpha(vh ? Theme.TEXT : Theme.SUBTEXT, e), false);

      super.render(context, mouseX, mouseY, deltaTicks);
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
      if (this.closing) return true;
      int pw = this.panelW(), px = this.panelX(), py = this.panelY();
      for (int i = 0; i < this.entries.size(); i++) {
         int[] r = this.rectFor(i, px, py, pw);
         if (Render.inside(click.x(), click.y(), r[0], r[1], r[2], r[3])) {
            UiSounds.click(true);
            this.entries.get(i).action().run();
            return true;
         }
      }

      // Click on Favorites side card
      List<Module> favs = this.favoriteModules();
      int ph = this.panelH();
      if (!favs.isEmpty() && px + pw + 150 < this.width) {
         int fx = px + pw + 10;
         int fw = 142;
         int shown = Math.min(8, favs.size());
         int fh = 34 + shown * 22;
         int fy = py + (ph - fh) / 2;
         for (int i = 0; i < shown; i++) {
            int ry = fy + 28 + i * 22;
            if (Render.inside(click.x(), click.y(), fx + 8, ry, fw - 16, 18)) {
               Module fm = favs.get(i);
               fm.toggle();
               UiSounds.click(fm.isEnabled());
               dev.starfall.client.Config.save();
               return true;
            }
         }
      }

      String van = L.t("Классическое меню");
      int vw = this.textRenderer.getWidth(van) + 14;
      int vx = this.width - 10 - vw;
      if (Render.inside(click.x(), click.y(), vx, 8, vw, 16)) {
         UiSounds.click(true);
         showVanillaOnce = true;
         this.client.setScreen(new GameMenuScreen(true));
         return true;
      }

      return super.mouseClicked(click, doubled);
   }

   private List<Module> favoriteModules() {
      List<Module> out = new ArrayList<>();
      for (Module m : ModuleManager.all()) {
         if (m.category.listed() && m.favorite) out.add(m);
      }
      return out;
   }

   private enum Kind { PRIMARY, ACCENT, NORMAL, CHIP, DANGER }

   private record Entry(String icon, String label, Kind kind, Runnable action) {
   }
}
