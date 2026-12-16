package dev.starfall.client.gui;

import dev.starfall.client.ConfigProfiles;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

/**
 * One-click Configuration Profiles manager inside Starfall Client.
 * Create new configs, switch instantly, overwrite/save active config, duplicate, delete, or share via clipboard.
 */
public class ConfigsScreen extends StarfallWindow {
   private TextFieldWidget nameField;
   private List<String> profiles = List.of();
   private float scroll;
   private float scrollTarget;
   private float maxScroll;

   public ConfigsScreen(@Nullable Screen parent) {
      super(parent, L.t("Конфигурации"));
   }

   @Override
   protected int prefWidth() {
      return 436;
   }

   @Override
   protected int prefHeight() {
      return 298;
   }

   @Override
   protected void initContent() {
      this.profiles = ConfigProfiles.list();
      int x = this.contentX();
      int y = this.contentY();
      int w = this.contentW();
      int fieldW = w - 166;
      String prev = this.nameField != null ? this.nameField.getText() : "";
      this.nameField = new TextFieldWidget(this.textRenderer, x + 7, y + 6, Math.max(80, fieldW - 14), 12, Text.literal(L.t("Название конфига")));
      this.nameField.setDrawsBackground(false);
      this.nameField.setMaxLength(32);
      this.nameField.setPlaceholder(Text.literal(L.t("Название нового конфига…")).withColor(0x90A8C8));
      this.nameField.setText(prev);
      this.addDrawableChild(this.nameField);
   }

   private void reloadList() {
      this.profiles = ConfigProfiles.list();
   }

   @Override
   protected void renderContent(DrawContext ctx, int mx, int my, float deltaTicks, float alpha) {
      this.scroll = this.timer.approach(this.scroll, this.scrollTarget, 16.0F);
      int x = this.contentX();
      int y = this.contentY();
      int w = this.contentW();
      int h = this.contentH();

      // Top creation & clipboard bar
      int fieldW = w - 166;
      Panels.button(ctx, x, y, fieldW, 22, this.nameField.isFocused(), true, alpha);

      int createX = x + fieldW + 6;
      int createW = 72;
      boolean hCreate = Render.inside(mx, my, createX, y, createW, 22);
      drawAccentBtn(ctx, createX, y, createW, 22, "+ " + L.t("Создать"), hCreate, alpha);

      int impX = createX + createW + 5;
      int impW = 40;
      boolean hImp = Render.inside(mx, my, impX, y, impW, 22);
      Panels.button(ctx, impX, y, impW, 22, hImp, true, alpha);
      ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Импорт"), impX + impW / 2, y + 7, Render.mulAlpha(Theme.TEXT, alpha));

      int expX = impX + impW + 5;
      int expW = x + w - expX;
      boolean hExp = Render.inside(mx, my, expX, y, expW, 22);
      Panels.button(ctx, expX, y, expW, 22, hExp, true, alpha);
      ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Копир."), expX + expW / 2, y + 7, Render.mulAlpha(Theme.TEXT, alpha));

      // Active status bar
      String activeText = L.t("Активный конфиг: ") + ConfigProfiles.active();
      ctx.drawText(this.textRenderer, activeText, x + 2, y + 29, Render.mulAlpha(Theme.accent, alpha), false);
      String hint = L.t("Клик по конфигу — мгновенное переключение");
      ctx.drawText(this.textRenderer, hint, x + w - this.textRenderer.getWidth(hint) - 2, y + 29, Render.mulAlpha(Theme.MUTED, alpha), false);

      // Scrollable config cards list
      int listY = y + 43;
      int listH = h - 43;
      int rowH = 30;
      int gap = 6;
      this.maxScroll = Math.max(0, this.profiles.size() * (rowH + gap) - gap - listH);
      this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget));

      ctx.enableScissor(x - 2, listY, x + w + 2, listY + listH);
      boolean inList = Render.inside(mx, my, x, listY, w, listH);
      String active = ConfigProfiles.active();

      for (int i = 0; i < this.profiles.size(); i++) {
         String name = this.profiles.get(i);
         boolean isActive = name.equals(active);
         int ry = listY + i * (rowH + gap) - Math.round(this.scroll);
         if (ry + rowH < listY || ry > listY + listH) continue;

         int delW = 22, dupW = 42, saveW = 62;
         int delX = x + w - delW - 5;
         int dupX = delX - dupW - 4;
         int saveX = dupX - saveW - 4;
         int mainW = saveX - x - 4;

         boolean rowHover = inList && Render.inside(mx, my, x, ry, w, rowH);
         if (Theme.liquidGlass) {
            float r = 7.0F;
            if (isActive) {
               Smooth.liquidGlassPill(ctx, x, ry, w, rowH, r, alpha, Theme.accent, 0.0F);
            } else {
               if (!Theme.glass) Smooth.rect(ctx, x, ry, w, rowH, Render.mulAlpha(rowHover ? Theme.CARD_HOVER : Theme.CARD, alpha * 0.72F), r);
               Smooth.liquidGlass(ctx, x, ry, w, rowH, r, alpha * (rowHover ? 1.08F : 0.86F), Theme.accent);
            }
         } else {
            int bg = isActive ? Render.lerpColor(Theme.CARD_ON, Theme.accent, 0.16F) : (rowHover ? Theme.CARD_HOVER : Theme.CARD);
            Render.roundT(ctx, x, ry, w, rowH, Render.mulAlpha(bg, alpha));
            Render.roundOutline(ctx, x, ry, w, rowH, Render.mulAlpha(isActive ? Theme.accent : (rowHover ? Theme.accent : Theme.LINE), alpha), Theme.radius);
         }

         // Active indicator dot + name
         int dotCol = isActive ? Theme.accent : Theme.MUTED;
         Render.round(ctx, x + 9, ry + 12, 5, 5, Render.mulAlpha(dotCol, alpha), 3);
         String shown = this.textRenderer.trimToWidth(name, Math.max(40, mainW - 24));
         ctx.drawText(this.textRenderer, shown, x + 19, ry + (isActive ? 6 : 11), Render.mulAlpha(Theme.TEXT, alpha), false);
         if (isActive) {
            ctx.drawText(this.textRenderer, L.t("Активен"), x + 19, ry + 17, Render.mulAlpha(Theme.accent, alpha), false);
         }

         // Action buttons on right: Save / Copy / Delete
         boolean hSave = inList && Render.inside(mx, my, saveX, ry + 5, saveW, 20);
         boolean hDup = inList && Render.inside(mx, my, dupX, ry + 5, dupW, 20);
         boolean hDel = inList && Render.inside(mx, my, delX, ry + 5, delW, 20);

         Panels.button(ctx, saveX, ry + 5, saveW, 20, hSave, true, alpha);
         ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Сохранить"), saveX + saveW / 2, ry + 11, Render.mulAlpha(hSave ? Theme.accent : Theme.TEXT, alpha));

         Panels.button(ctx, dupX, ry + 5, dupW, 20, hDup, true, alpha);
         ctx.drawCenteredTextWithShadow(this.textRenderer, L.t("Копия"), dupX + dupW / 2, ry + 11, Render.mulAlpha(Theme.TEXT, alpha));

         Panels.button(ctx, delX, ry + 5, delW, 20, hDel, this.profiles.size() > 1, alpha);
         ctx.drawCenteredTextWithShadow(this.textRenderer, "✕", delX + delW / 2, ry + 11, Render.mulAlpha(hDel ? 0xFFFF6B7A : Theme.SUBTEXT, alpha));
      }

      ctx.disableScissor();
   }

   private void drawAccentBtn(DrawContext ctx, int x, int y, int w, int h, String label, boolean hovered, float alpha) {
      if (Theme.liquidGlass) {
         Smooth.rect(ctx, x, y, w, h, Render.mulAlpha(Render.withAlpha(Theme.accent, hovered ? 195 : 145), alpha), h / 2.0F);
         Smooth.liquidGlass(ctx, x, y, w, h, h / 2.0F, alpha, Theme.accent);
         ctx.drawCenteredTextWithShadow(this.textRenderer, label, x + w / 2, y + (h - 8) / 2, Render.mulAlpha(0xFFFFFFFF, alpha));
      } else {
         Render.round(ctx, x, y, w, h, Render.mulAlpha(hovered ? Render.lerpColor(Theme.accent, 0xFFFFFFFF, 0.15F) : Theme.accent, alpha), Theme.radius);
         ctx.drawCenteredTextWithShadow(this.textRenderer, label, x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.ON_ACCENT, alpha));
      }
   }

   @Override
   public boolean mouseClicked(Click click, boolean doubled) {
      if (super.mouseClicked(click, doubled)) return true;
      double mx = click.x(), my = click.y();
      int x = this.contentX();
      int y = this.contentY();
      int w = this.contentW();
      int h = this.contentH();
      int fieldW = w - 166;
      int createX = x + fieldW + 6, createW = 72;
      int impX = createX + createW + 5, impW = 40;
      int expX = impX + impW + 5, expW = x + w - expX;

      if (Render.inside(mx, my, createX, y, createW, 22)) {
         this.click();
         ConfigProfiles.create(this.nameField.getText());
         this.nameField.setText("");
         this.reloadList();
         return true;
      }
      if (Render.inside(mx, my, impX, y, impW, 22)) {
         this.click();
         String clip = this.client.keyboard.getClipboard();
         if (ConfigProfiles.importFromString(this.nameField.getText(), clip) != null) {
            this.nameField.setText("");
            this.reloadList();
         }
         return true;
      }
      if (Render.inside(mx, my, expX, y, expW, 22)) {
         this.click();
         this.client.keyboard.setClipboard(ConfigProfiles.exportToString());
         Toasts.push(L.t("Экспорт"), L.t("Конфиг скопирован в буфер обмена"));
         return true;
      }

      int listY = y + 43;
      int listH = h - 43;
      int rowH = 30, gap = 6;
      if (Render.inside(mx, my, x, listY, w, listH)) {
         for (int i = 0; i < this.profiles.size(); i++) {
            String name = this.profiles.get(i);
            int ry = listY + i * (rowH + gap) - Math.round(this.scroll);
            if (!Render.inside(mx, my, x, ry, w, rowH)) continue;

            int delW = 22, dupW = 42, saveW = 62;
            int delX = x + w - delW - 5;
            int dupX = delX - dupW - 4;
            int saveX = dupX - saveW - 4;

            if (Render.inside(mx, my, delX, ry + 5, delW, 20)) {
               this.click();
               if (ConfigProfiles.delete(name)) this.reloadList();
               return true;
            }
            if (Render.inside(mx, my, dupX, ry + 5, dupW, 20)) {
               this.click();
               if (ConfigProfiles.duplicate(name) != null) this.reloadList();
               return true;
            }
            if (Render.inside(mx, my, saveX, ry + 5, saveW, 20)) {
               this.click();
               ConfigProfiles.saveCurrent(name);
               Toasts.push(L.t("Конфиги"), L.t("Сохранено в: ") + name);
               return true;
            }
            // Clicking anywhere else on the card loads the config immediately!
            this.click();
            ConfigProfiles.load(name);
            this.reloadList();
            return true;
         }
      }
      return false;
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget - (float) verticalAmount * 24.0F));
      return true;
   }

   @Override
   public boolean keyPressed(KeyInput input) {
      if (this.nameField.isFocused() && (input.key() == 257 || input.key() == 335)) {
         this.click();
         ConfigProfiles.create(this.nameField.getText());
         this.nameField.setText("");
         this.reloadList();
         return true;
      }
      return super.keyPressed(input);
   }
}
