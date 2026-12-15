package dev.starfall.client.gui;

import dev.starfall.client.music.LocalMusic;
import dev.starfall.client.music.MusicLibrary;
import dev.starfall.client.music.SystemMedia;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

public final class MusicScreen extends StarfallWindow {
   private TextFieldWidget nameField;
   private TextFieldWidget linkField;
   private int page;
   private String status = "";

   public MusicScreen(Screen parent) {
      super(parent, "Музыка");
   }

   @Override
   protected int prefWidth() {
      return 360;
   }

   @Override
   protected int prefHeight() {
      return 241;
   }

   private int pageSize() {
      return Math.max(1, (this.contentH() - 112) / 22);
   }

   private int pageCount() {
      return Math.max(1, (MusicLibrary.entries().size() + this.pageSize() - 1) / this.pageSize());
   }

   @Override
   protected void initContent() {
      String savedName = this.nameField == null ? "" : this.nameField.getText();
      String savedLink = this.linkField == null ? "" : this.linkField.getText();
      this.clearChildren();
      int x = this.contentX();
      int y = this.contentY();
      int w = this.contentW();
      int third = (w - 8) / 3;
      MusicLibrary.Entry selected = MusicLibrary.selected();
      boolean controls = SystemMedia.WINDOWS || selected != null && selected.local();
      this.control(L.t("Предыдущий"), x, y, third, () -> this.media(SystemMedia.Command.PREVIOUS)).active = controls;
      this.control(L.t("Пуск / пауза"), x + third + 4, y, third, () -> this.media(SystemMedia.Command.TOGGLE)).active = controls;
      this.control(L.t("Следующий"), x + 2 * (third + 4), y, w - 2 * (third + 4), () -> this.media(SystemMedia.Command.NEXT)).active = controls;
      int nameWidth = w / 4;
      int saveWidth = Math.min(68, w / 4);
      this.nameField = this.field("Название", x, y + 24, nameWidth, 48, savedName);
      this.linkField = this.field("Ссылка Spotify", x + nameWidth + 4, y + 24, w - nameWidth - saveWidth - 8, 320, savedLink);
      this.control(L.t("Добавить"), x + w - saveWidth, y + 24, saveWidth, this::saveSpotify);
      int half = (w - 4) / 2;
      this.control(L.t("Добавить WAV"), x, y + 48, half, this::chooseFile);
      this.control(
         L.t("Открыть Spotify"),
         x + half + 4,
         y + 48,
         w - half - 4,
         () -> this.status = SystemMedia.open(MusicLibrary.spotifyHome()) ? "" : "Не удалось открыть Spotify"
      );
      this.page = Math.min(this.page, this.pageCount() - 1);
      List<MusicLibrary.Entry> entries = MusicLibrary.entries();
      int start = this.page * this.pageSize();

      for (int i = start; i < Math.min(entries.size(), start + this.pageSize()); i++) {
         MusicLibrary.Entry entry = entries.get(i);
         int row = y + 87 + (i - start) * 22;
         String source = entry.local() ? "WAV" : "Spotify";
         String label = (entry.equals(selected) ? "♪ " : "") + entry.name() + " · " + source;
         this.control(label, x, row, w - 25, () -> this.activate(entry));
         this.control("×", x + w - 21, row, 21, () -> {
            MusicLibrary.remove(entry);
            this.status = "";
            this.initContent();
         }).setTooltip(Tooltip.of(Text.literal(L.t("Удалить"))));
      }

      if (this.pageCount() > 1) {
         int footer = y + 89 + this.pageSize() * 22;
         this.control("‹", x, footer, 23, () -> this.changePage(-1)).active = this.page > 0;
         this.control("›", x + w - 23, footer, 23, () -> this.changePage(1)).active = this.page + 1 < this.pageCount();
      }
   }

   @Override
   protected void renderContent(DrawContext ctx, int mx, int my, float delta, float alpha) {
      int x = this.contentX();
      int y = this.contentY();
      String hint = this.status.isEmpty() && LocalMusic.failed() ? L.t("Не удалось воспроизвести WAV") : L.t(this.status);
      if (hint.isEmpty()) {
         hint = MusicLibrary.entries().isEmpty() ? L.t("Добавь ссылку или выбери файл WAV") : L.t("Сохранённая музыка");
      }

      ctx.drawText(this.textRenderer, this.textRenderer.trimToWidth(hint, this.contentW()), x, y + 73, Render.mulAlpha(Theme.SUBTEXT, alpha), false);
      if (this.pageCount() > 1) {
         ctx.drawCenteredTextWithShadow(
            this.textRenderer,
            this.page + 1 + " / " + this.pageCount(),
            x + this.contentW() / 2,
            y + 95 + this.pageSize() * 22,
            Render.mulAlpha(Theme.TEXT, alpha)
         );
      }
   }

   private void changePage(int offset) {
      this.page += offset;
      this.initContent();
   }

   private ButtonWidget control(String label, int x, int y, int width, Runnable action) {
      String visible = this.textRenderer.trimToWidth(label, width - 7);
      ButtonWidget button = (ButtonWidget)this.addDrawableChild(ButtonWidget.builder(Text.literal(visible), pressed -> {
         this.click();
         action.run();
      }).dimensions(x, y, width, 20).build());
      if (!visible.equals(label)) {
         button.setTooltip(Tooltip.of(Text.literal(label)));
      }

      return button;
   }

   private TextFieldWidget field(String label, int x, int y, int width, int length, String value) {
      Text caption = Text.literal(L.t(label));
      TextFieldWidget field = new TextFieldWidget(this.textRenderer, x, y, width, 20, caption);
      field.setPlaceholder(caption);
      field.setMaxLength(length);
      field.setText(value);
      return (TextFieldWidget)this.addDrawableChild(field);
   }

   private void saveSpotify() {
      if (MusicLibrary.spotifyLink(this.linkField.getText()) == null) {
         this.status = "Вставь ссылку из меню «Поделиться» в Spotify.";
      } else if (MusicLibrary.saveSpotify(this.nameField.getText(), this.linkField.getText())) {
         this.nameField.setText("");
         this.linkField.setText("");
         this.showLastPage();
      } else {
         this.status = "Список музыки заполнен";
      }
   }

   private void chooseFile() {
      String file = TinyFileDialogs.tinyfd_openFileDialog(L.t("Добавить WAV"), "", null, "WAV", false);
      if (file != null) {
         Path path = Path.of(file);
         if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav")) {
            this.status = "Выбери файл WAV";
         } else if (MusicLibrary.saveFile(path)) {
            this.showLastPage();
         } else {
            this.status = "Список музыки заполнен";
         }
      }
   }

   private void showLastPage() {
      this.page = this.pageCount() - 1;
      this.status = "";
      this.initContent();
   }

   private void activate(MusicLibrary.Entry entry) {
      if (entry.local()) {
         LocalMusic.play(entry);
      } else {
         if (!SystemMedia.open(entry.source())) {
            this.status = "Не удалось открыть Spotify";
            return;
         }

         LocalMusic.stop();
      }

      MusicLibrary.select(entry);
      this.status = "";
      this.initContent();
   }

   private void media(SystemMedia.Command command) {
      MusicLibrary.Entry selection = MusicLibrary.selected();
      if (selection != null && selection.local()) {
         if (command == SystemMedia.Command.TOGGLE) {
            if (!LocalMusic.toggle()) {
               LocalMusic.play(selection);
            }

            this.status = "";
         } else {
            List<MusicLibrary.Entry> local = MusicLibrary.entries().stream().filter(MusicLibrary.Entry::local).toList();
            int offset = command == SystemMedia.Command.NEXT ? 1 : -1;
            int index = Math.floorMod(local.indexOf(selection) + offset, local.size());
            this.activate(local.get(index));
         }
      } else {
         this.status = SystemMedia.send(command) ? "" : "Управление плеером недоступно";
      }
   }
}
