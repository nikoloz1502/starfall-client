package dev.starfall.client.gui;

import dev.starfall.client.emotes.EmoteScreen;
import dev.starfall.client.emotes.Emotes;
import dev.starfall.client.gui.games.GamesScreen;
import dev.starfall.client.hotkeys.Hotkeys;
import dev.starfall.client.hotkeys.HotkeysScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.game.ReplayModule;
import dev.starfall.client.replay.Replay;
import dev.starfall.client.replay.ReplayBridge;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.FriendsScreen;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

public class ToolsScreen extends StarfallWindow {
   private static final ItemStack[] ICONS = new ItemStack[]{
      new ItemStack(Items.TNT),
      new ItemStack(Items.ARMOR_STAND),
      new ItemStack(Items.PLAYER_HEAD),
      new ItemStack(Items.TRIPWIRE_HOOK),
      new ItemStack(Items.ENDER_EYE),
      new ItemStack(Items.NOTE_BLOCK)
   };
   private static final String[] NAMES = new String[]{"Мини-игры", "Эмоции", "Друзья", "Горячие клавиши", "Повторы", "Музыка"};
   private String message = "";
   private List<Path> clips = List.of();
   private int scroll;

   public ToolsScreen(@Nullable Screen parent) {
      super(parent, "Инструменты");
   }

   @Override
   protected int prefWidth() {
      return 440;
   }

   @Override
   protected int prefHeight() {
      return 300;
   }

   @Override
   protected void initContent() {
      this.clips = Replay.clips();
   }

   private int tileW() {
      return (this.contentW() - 6 * (NAMES.length - 1)) / NAMES.length;
   }

   @Override
   protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
      int x = this.contentX();
      int y = this.contentY();

      for (int i = 0; i < NAMES.length; i++) {
         int tx = x + i * (this.tileW() + 6);
         boolean h = Render.inside(mx, my, tx, y, this.tileW(), 58);
         if (Theme.glow && h) {
            Render.glow(ctx, tx, y, this.tileW(), 58, Theme.accent, 0.6F * a);
         }

         Render.roundT(ctx, tx, y, this.tileW(), 58, Render.mulAlpha(h ? Theme.CARD_HOVER : Theme.CARD, a));
         Render.roundOutline(ctx, tx, y, this.tileW(), 58, Render.mulAlpha(h ? Theme.accent : Theme.LINE, a * (h ? 0.9F : 0.65F)), Theme.radius);
         Matrix3x2fStack m = ctx.getMatrices();
         m.pushMatrix();
         m.translate(tx + this.tileW() / 2.0F - 12.0F, y + 7);
         m.scale(1.5F, 1.5F);
         if (a > 0.5F) {
            ctx.drawItem(ICONS[i], 0, 0);
         }

         m.popMatrix();
         String label = this.textRenderer.trimToWidth(L.t(NAMES[i]), this.tileW() - 4);
         ctx.drawCenteredTextWithShadow(this.textRenderer, label, tx + this.tileW() / 2, y + 36, Render.mulAlpha(Theme.TEXT, a));

         String sub = switch (i) {
            case 0 -> L.t("6 игр");
            case 1 -> Emotes.ALL.size() + L.t(" танцев");
            case 2 -> Friends.all().size() + L.t(" в списке");
            case 3 -> Hotkeys.all().size() + L.t(" назначено");
            default -> this.clips.size() + L.t(" сохранено");
            case 5 -> "SP · SC · YT";
         };
         ctx.drawCenteredTextWithShadow(this.textRenderer, sub, tx + this.tileW() / 2, y + 46, Render.mulAlpha(Theme.MUTED, a));
      }

      int ry = y + 68;
      ctx.drawText(this.textRenderer, L.t("Повторы (Replay Mod)"), x, ry, Render.mulAlpha(Theme.TEXT, a), false);
      boolean rec = ReplayBridge.recording();
      String state = !ReplayBridge.installed() ? L.t("не установлен") : (rec ? L.t("● запись ") + time(ReplayBridge.durationMs()) : L.t("запись не идёт"));
      ctx.drawText(this.textRenderer, state, x + 118, ry, Render.mulAlpha(rec ? -42130 : Theme.MUTED, a), false);
      int secs = (int)Math.round(ModuleManager.REPLAY.seconds.get());
      Panels.labeledButton(ctx, this.textRenderer, L.t("Клип ") + secs + L.t(" с"), x + this.contentW() - 186, ry - 4, 84, 16, mx, my, a);
      Panels.labeledButton(ctx, this.textRenderer, "Replay Mod", x + this.contentW() - 98, ry - 4, 98, 16, mx, my, a);
      String msg = Replay.lastMessage;
      if (!msg.isEmpty()) {
         ctx.drawText(this.textRenderer, this.textRenderer.trimToWidth(msg, this.contentW()), x, ry + 12, Render.mulAlpha(-26035, a), false);
      }

      int ly = ry + 24;
      int lh = this.contentY() + this.contentH() - ly;
      ctx.enableScissor(x, ly, x + this.contentW(), ly + lh);

      for (int i = 0; i < this.clips.size(); i++) {
         int yy = ly + i * 22 - this.scroll;
         Render.roundT(ctx, x, yy, this.contentW(), 19, Render.mulAlpha(Theme.CARD, a));
         Path clip = this.clips.get(i);
         ctx.drawText(
            this.textRenderer,
            this.textRenderer.trimToWidth(clip.getFileName().toString().replace(".mcpr", ""), this.contentW() - 112),
            x + 6,
            yy + 6,
            Render.mulAlpha(ReplayBridge.isClip(clip) ? Theme.TEXT : Theme.MUTED, a),
            false
         );
         Panels.labeledButton(ctx, this.textRenderer, L.t("Смотреть"), x + this.contentW() - 100, yy + 2, 66, 15, mx, my, a);
         if (ReplayBridge.isClip(clip)) {
            Panels.labeledButton(ctx, this.textRenderer, "×", x + this.contentW() - 30, yy + 2, 26, 15, mx, my, a);
         }
      }

      ctx.disableScissor();
      if (this.clips.isEmpty()) {
         ctx.drawText(
            this.textRenderer,
            L.t(ReplayBridge.installed() ? "Записи и клипы Replay Mod появятся здесь (клип — F8)" : "Установите Replay Mod — лаунчер Starfall ставит его сам"),
            x,
            ly + 4,
            Render.mulAlpha(Theme.MUTED, a),
            false
         );
      }
   }

   private static String time(long ms) {
      long s = ms / 1000L;
      return s >= 3600L ? String.format("%d:%02d:%02d", s / 3600L, s / 60L % 60L, s % 60L) : String.format("%d:%02d", s / 60L, s % 60L);
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
      if (super.mouseClicked(click, doubled)) {
         return true;
      } else {
         double mx = click.x();
         double my = click.y();
         int x = this.contentX();
         int y = this.contentY();

         for (int i = 0; i < NAMES.length; i++) {
            if (Render.inside(mx, my, x + i * (this.tileW() + 6), y, this.tileW(), 58)) {
               this.click();

               this.client.setScreen((Screen)(switch (i) {
                  case 0 -> new GamesScreen(this);
                  case 1 -> new EmoteScreen(this);
                  case 2 -> new FriendsScreen(this);
                  case 3 -> new HotkeysScreen(this);
                  default -> this;
                  case 5 -> new MusicScreen(this);
               }));
               return true;
            }
         }

         int ry = y + 68;
         if (Render.inside(mx, my, x + this.contentW() - 186, ry - 4, 84, 16)) {
            this.click();
            if (this.client.player == null) {
               Replay.lastMessage = L.t("Клип сохраняется во время игры — зайдите в мир");
            } else {
               Replay.saveClip(this.client);
            }

            return true;
         } else if (Render.inside(mx, my, x + this.contentW() - 98, ry - 4, 98, 16)) {
            this.click();
            ReplayModule.openViewer();
            return true;
         } else {
            int ly = ry + 24;

            for (int ix = 0; ix < this.clips.size(); ix++) {
               int yy = ly + ix * 22 - this.scroll;
               if (Render.inside(mx, my, x + this.contentW() - 100, yy + 2, 66, 15)) {
                  this.click();
                  if (this.client.world != null) {
                     Replay.lastMessage = L.t("Просмотр повторов — из главного меню (выйдите из мира)");
                     return true;
                  }

                  try {
                     ReplayBridge.watch(this.clips.get(ix));
                  } catch (Exception var14) {
                     Replay.lastMessage = L.t("Не удалось открыть повтор: ") + var14;
                  }

                  return true;
               }

               if (ReplayBridge.isClip(this.clips.get(ix)) && Render.inside(mx, my, x + this.contentW() - 30, yy + 2, 26, 15)) {
                  this.click();

                  try {
                     Files.deleteIfExists(this.clips.get(ix));
                  } catch (Exception var15) {
                  }

                  this.clips = Replay.clips();
                  return true;
               }
            }

            return false;
         }
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      this.scroll = Math.max(0, Math.min(Math.max(0, this.clips.size() * 22 - 100), this.scroll - (int)(verticalAmount * 20.0)));
      return true;
   }
}
