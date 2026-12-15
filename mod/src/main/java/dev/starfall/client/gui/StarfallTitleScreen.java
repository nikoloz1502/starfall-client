package dev.starfall.client.gui;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.gui.games.GamesScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.FriendsScreen;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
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

   public StarfallTitleScreen() {
      super(Text.literal("Starfall"));
   }

   protected void init() {
      this.entries = List.of(
         new StarfallTitleScreen.Entry(L.t("Одиночная игра"), () -> this.client.setScreen(new SelectWorldScreen(this))),
         new StarfallTitleScreen.Entry(L.t("Сетевая игра"), () -> this.client.setScreen(new MultiplayerScreen(this))),
         new StarfallTitleScreen.Entry(L.t("Мини-игры"), () -> this.client.setScreen(new GamesScreen(this))),
         new StarfallTitleScreen.Entry(L.t("Друзья"), () -> this.client.setScreen(new FriendsScreen(this))),
         new StarfallTitleScreen.Entry(L.t("Меню Starfall"), () -> this.client.setScreen(new StarfallScreen(this))),
         new StarfallTitleScreen.Entry(L.t("Настройки игры"), () -> this.client.setScreen(new OptionsScreen(this, this.client.options))),
         new StarfallTitleScreen.Entry(L.t("Выход"), () -> this.client.scheduleStop())
      );
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      this.renderPanoramaBackground(context, deltaTicks);
   }

   private int panelWidth() {
      return Math.min(238, this.width - 32);
   }

   private int panelX() {
      return Math.max(12, this.width / 32);
   }

   private int panelY() {
      return Math.max(16, this.height - 141);
   }

   private int buttonWidth() {
      return (this.panelWidth() - 27) / 2;
   }

   private int buttonX(int i) {
      return this.panelX() + 10 + i % 2 * (this.buttonWidth() + 7);
   }

   private int buttonY(int i) {
      return this.panelY() + 30 + i / 2 * 20;
   }

   public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
      Theme.update();
      int theme = ModuleManager.INTERFACE.selectedTheme();
      boolean legacy = ModuleManager.INTERFACE.legacyThemeLook();
      boolean dream = !legacy && theme == 7;
      int radius = theme != 8 && theme != 9 ? Theme.radius : 0;

      int face = switch (theme) {
         case 5 -> -1289801654;
         case 6 -> -334079871;
         case 7 -> -252316932;
         case 8 -> -232445919;
         case 9 -> -265276372;
         case 10 -> -283625172;
         default -> Render.lerpColor(-351464933, -352321536 | Theme.BACKDROP & 16777215, 0.5F);
         case 15 -> -233687458;
      };

      int rim = switch (theme) {
         case 6 -> -1737963019;
         case 7 -> -385875969;
         case 8 -> -1332899201;
         case 9 -> -1063279222;
         case 10 -> -1462325902;
         default -> 1174405119;
         case 15 -> -744829953;
      };
      int ink = dream ? -14075560 : Theme.TEXT;

      int star = switch (theme) {
         case 6 -> -5444097;
         case 7 -> -9023346;
         case 8 -> -22880;
         case 9 -> -2495076;
         case 10 -> -9846;
         default -> Theme.accent;
      };
      if (legacy) {
         Render.round(context, this.panelX(), this.panelY(), this.panelWidth(), 112, Render.mulAlpha(Theme.BACKDROP, 0.86F), Theme.radius);
         Render.roundOutline(context, this.panelX(), this.panelY(), this.panelWidth(), 112, Theme.LINE, Theme.radius);
      } else {
         Render.round(context, this.panelX(), this.panelY(), this.panelWidth(), 112, face, radius);
         Render.roundOutline(context, this.panelX(), this.panelY(), this.panelWidth(), 112, rim, radius);
      }

      if (!legacy && (theme == 6 || dream)) {
         context.fillGradient(this.panelX() + 4, this.panelY() + 2, this.panelX() + this.panelWidth() - 4, this.panelY() + 23, 671088639, 16777215);
      }

      Matrix3x2fStack m = context.getMatrices();
      m.pushMatrix();
      m.translate(this.panelX() + 10, this.panelY() + 10);
      m.scale(1.55F, 1.55F);
      context.drawText(this.textRenderer, "✦", 0, 0, legacy ? Theme.accent : star, false);
      context.drawText(this.textRenderer, "STARFALL", 10, 0, ink, false);
      m.popMatrix();
      if (theme == 15) {
         int badgeX = this.panelX() + this.panelWidth() - 25;
         int badgeY = this.panelY() + 9;
         Render.round(context, badgeX, badgeY, 16, 15, -787713, radius);
         String emblem = "✡";
         context.drawText(this.textRenderer, emblem, badgeX + (16 - this.textRenderer.getWidth(emblem)) / 2, badgeY + 4, -14525523, false);
      }

      for (int i = 0; i < this.entries.size(); i++) {
         int bx = this.buttonX(i);
         int by = this.buttonY(i);
         boolean h = Render.inside(mouseX, mouseY, bx, by, this.buttonWidth(), 17);
         if (dream) {
            Render.round(context, bx, by, this.buttonWidth(), 17, h ? -662793 : -1281, radius);
            Render.roundOutline(context, bx, by, this.buttonWidth(), 17, h ? -7179602 : -2636575, radius);
         } else {
            Panels.button(context, bx, by, this.buttonWidth(), 17, h, true, 1.0F);
         }

         String label = this.textRenderer.trimToWidth(this.entries.get(i).label(), Math.max(5, this.buttonWidth() - 12));
         context.drawText(this.textRenderer, label, bx + 7, by + 5, ink, false);
      }

      context.drawText(this.textRenderer, "Starfall " + StarfallClient.VERSION + L.t(" · Right Shift — меню в игре"), 6, this.height - 12, Theme.SUBTEXT, true);
      boolean vh = Render.inside(
         mouseX, mouseY, this.width - 6 - this.textRenderer.getWidth(L.t("Классическое меню")), 6, this.textRenderer.getWidth(L.t("Классическое меню")), 10
      );
      context.drawText(
         this.textRenderer,
         L.t("Классическое меню"),
         this.width - 6 - this.textRenderer.getWidth(L.t("Классическое меню")),
         6,
         vh ? Theme.accent : Theme.SUBTEXT,
         true
      );
      super.render(context, mouseX, mouseY, deltaTicks);
   }

   public boolean mouseClicked(Click click, boolean doubled) {
      for (int i = 0; i < this.entries.size(); i++) {
         if (Render.inside(click.x(), click.y(), this.buttonX(i), this.buttonY(i), this.buttonWidth(), 17)) {
            UiSounds.click(true);
            this.entries.get(i).action().run();
            return true;
         }
      }

      int vw = this.textRenderer.getWidth(L.t("Классическое меню"));
      if (Render.inside(click.x(), click.y(), this.width - 6 - vw, 6, vw, 10)) {
         showVanillaOnce = true;
         this.client.setScreen(new TitleScreen());
         return true;
      } else {
         return super.mouseClicked(click, doubled);
      }
   }

   private record Entry(String label, Runnable action) {
   }
}
