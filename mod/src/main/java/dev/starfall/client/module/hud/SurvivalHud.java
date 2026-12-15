package dev.starfall.client.module.hud;

import dev.starfall.client.module.HudModule;
import dev.starfall.client.module.TextHudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public final class SurvivalHud {
   private SurvivalHud() {
   }

   public static final class Days extends TextHudModule {
      public Days() {
         super("day_counter", "День мира", "Показывает текущий день Minecraft и время в мире", false, 0.8F, 0.15F, 85);
      }

      @Override
      protected String text(boolean editor) {
         long time = mc().world == null ? 6000L : mc().world.getTimeOfDay();
         long day = Math.floorDiv(time, 24000L) + 1L;
         long minutes = (Math.floorMod(time, 24000L) * 60L / 1000L + 360L) % 1440L;
         return L.t("День") + " " + day + "  ·  " + String.format(Locale.ROOT, "%02d:%02d", minutes / 60L, minutes % 60L);
      }
   }

   public static final class Direction extends TextHudModule {
      private static final String[] CARDINALS = new String[]{"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

      public Direction() {
         super("direction_hud", "Компас HUD", "Сторона света и азимут под взглядом игрока", false, 0.46F, 0.025F, 67);
      }

      @Override
      protected String text(boolean editor) {
         float yaw = mc().player == null ? 0.0F : mc().player.getYaw();
         int degrees = Math.floorMod(Math.round(yaw), 360);
         return CARDINALS[Math.round(degrees / 45.0F) % 8] + "   " + (degrees + 180) % 360 + "°";
      }
   }

   public static final class Inventory extends HudModule {
      private final BoolSetting grid = this.add(new BoolSetting("grid", "Сетка инвентаря", true));
      private final BoolSetting hideEmpty = this.add(new BoolSetting("hide_empty", "Скрывать пустой инвентарь", true));
      private final ItemStack[] preview = new ItemStack[]{new ItemStack(Items.TORCH, 32), new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.ARROW, 16)};

      public Inventory() {
         super("inventory_hud", "Инвентарь на экране", "Три ряда инвентаря без панели быстрого доступа", false, 0.01F, 0.65F);
      }

      @Override
      public boolean shouldRender() {
         if (mc().player == null) {
            return false;
         } else if (!this.hideEmpty.on()) {
            return true;
         } else {
            for (int i = 9; i < 36; i++) {
               if (!mc().player.getInventory().getStack(i).isEmpty()) {
                  return true;
               }
            }

            return false;
         }
      }

      @Override
      public int getWidth(boolean editor) {
         return 166;
      }

      @Override
      public int getHeight(boolean editor) {
         return 58;
      }

      @Override
      public void draw(DrawContext ctx, boolean editor) {
         this.drawBackground(ctx, 166, 58);

         for (int i = 0; i < 27; i++) {
            int x = 2 + i % 9 * 18;
            int y = 2 + i / 9 * 18;
            if (this.grid.on()) {
               Render.roundOutline(ctx, x, y, 18, 18, Theme.LINE, 0);
            }

            ItemStack stack = mc().player != null ? mc().player.getInventory().getStack(i + 9) : ItemStack.EMPTY;
            if (stack.isEmpty() && editor && i < this.preview.length) {
               stack = this.preview[i];
            }

            if (!stack.isEmpty()) {
               ctx.drawItem(stack, x + 1, y + 1);
               ctx.drawStackOverlay(font(), stack, x + 1, y + 1);
            }
         }
      }
   }

   public static final class Supplies extends TextHudModule {
      private final ModeSetting target = this.add(
         new ModeSetting("target", "Что считать", 0, "Предмет в руке", "Стрелы", "Тотемы", "Золотые яблоки", "Жемчуг Края", "Факелы")
      );

      public Supplies() {
         super("item_counter", "Счётчик предметов", "Количество выбранного предмета во всём инвентаре", false, 0.77F, 0.7F, 85);
      }

      @Override
      protected String text(boolean editor) {
         ClientPlayerEntity player = mc().player;

         Item item = switch (this.target.get()) {
            case 1 -> Items.ARROW;
            case 2 -> Items.TOTEM_OF_UNDYING;
            case 3 -> Items.GOLDEN_APPLE;
            case 4 -> Items.ENDER_PEARL;
            case 5 -> Items.TORCH;
            default -> player == null ? Items.TORCH : player.getMainHandStack().getItem();
         };
         int count = 0;
         if (player != null) {
            PlayerInventory inventory = player.getInventory();

            for (int i = 0; i < 36; i++) {
               ItemStack stack = inventory.getStack(i);
               if (stack.isOf(item)) {
                  count += stack.getCount();
               }
            }

            if (player.getOffHandStack().isOf(item)) {
               count += player.getOffHandStack().getCount();
            }
         }

         return item == Items.AIR ? L.t("Счётчик предметов") + "  —" : item.getName().getString() + "  ×" + (editor && count == 0 ? 16 : count);
      }
   }
}
