package dev.starfall.client.module.hud;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.music.LocalMusic;
import dev.starfall.client.music.MusicLibrary;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

public final class MusicHudModule extends HudModule {
   private static final int WIDTH = 117;
   private static final int HEIGHT = 18;

   public MusicHudModule() {
      super("music_hud", "Мини-плеер", "Выбранная музыка и клавиша открытия списка", true, 0.77F, 0.14F);
   }

   @Override
   public int getWidth(boolean editor) {
      return 117;
   }

   @Override
   public int getHeight(boolean editor) {
      return 18;
   }

   @Override
   public void draw(DrawContext ctx, boolean editor) {
      this.drawBackground(ctx, 117, 18);
      MusicLibrary.Entry selected = MusicLibrary.selected();
      String name = selected == null ? L.t("Музыка") : selected.name();
      KeyBinding key = StarfallClient.musicKey;
      String hint = key != null && !key.isUnbound() ? key.getBoundKeyLocalizedText().getString() : "";
      int hintW = Math.min(37, font().getWidth(hint));
      int reserved = hintW == 0 ? 6 : hintW + 12;
      this.text(ctx, "♪", 5, 5, Theme.accent);
      this.text(ctx, font().trimToWidth(name, 100 - reserved), 17, 5, this.textColor(0.0F));
      if (hintW > 0) {
         this.text(ctx, font().trimToWidth(hint, hintW), 117 - hintW - 5, 5, Theme.SUBTEXT);
      }

      if (selected != null && selected.local()) {
         int end = 5 + Math.round(107.0F * LocalMusic.progress());
         if (end > 5) {
            ctx.fill(5, 16, end, 17, Render.withAlpha(Theme.accent, 190));
         }
      }
   }
}
