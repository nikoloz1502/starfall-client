package dev.starfall.client.cosmetics;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CosmeticsModule;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.Presence;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

public final class Cosmetics {
   public static final String[] HATS = new String[]{
      "Нет",
      "Цилиндр",
      "Корона",
      "Нимб",
      "Кошачьи ушки",
      "Ведьмина шляпа",
      "Рожки",
      "Новогодняя шапка",
      "Стеклянный шлем (Aero)",
      "Облачко (Dreamcore)",
      "Телевизор (Weirdcore)",
      "Лагающая голова (MC Weirdcore)",
      "Оленьи рога",
      "Пульсар (Корона)",
      "Панама «Израиль»"
   };
   public static final String[] WINGS = new String[]{
      "Нет",
      "Ангельские",
      "Демонические",
      "Бабочка",
      "Драконьи",
      "Ледяные",
      "Огненные",
      "Стеклянные (Aero)",
      "Облачные (Dreamcore)",
      "Помехи (Weirdcore)",
      "Пропавшая текстура",
      "Ёлочные с гирляндой",
      "Пульсарные",
      "Крылья «Средиземноморье»"
   };
   public static final String[] AURAS = new String[]{
      "Нет",
      "Сердца",
      "Пламя",
      "Магия",
      "Снежинки",
      "Звёзды",
      "Ноты",
      "Души",
      "Вишня",
      "Пузыри (Aero)",
      "Блёстки (Dreamcore)",
      "Пепел и помехи (Weirdcore)",
      "Лаг тела (MC Weirdcore)",
      "Фейерверк",
      "Пульсар",
      "Аура «Маген Давид»"
   };
   private static final Map<String, Cosmetics.Set> REMOTE = new HashMap<>();
   private static Identifier white;
   private static int tick;

   private Cosmetics() {
   }

   public static Cosmetics.Set mine() {
      CosmeticsModule m = ModuleManager.COSMETICS;
      return available(new Cosmetics.Set(m.hat.get(), m.wings.get(), m.aura.get(), m.style.get()));
   }

   public static int visibleCount(String[] models) {
      return ModuleManager.INTERFACE.israelMode.on() ? models.length : models.length - 1;
   }

   public static Cosmetics.Set available(Cosmetics.Set set) {
      return new Cosmetics.Set(clamp(set.hat(), visibleCount(HATS)), clamp(set.wings(), visibleCount(WINGS)), clamp(set.aura(), visibleCount(AURAS)), clamp(set.style(), 2));
   }

   public static String encode(Cosmetics.Set s) {
      return s.hat() + "," + s.wings() + "," + s.aura() + "," + s.style();
   }

   public static Cosmetics.Set decode(String data) {
      try {
         String[] p = data.split(",");
         int h = Integer.parseInt(p[0]);
         int w = Integer.parseInt(p[1]);
         int a = Integer.parseInt(p[2]);
         int st = p.length >= 4 ? Integer.parseInt(p[3]) : 0;
         return new Cosmetics.Set(clamp(h, HATS.length), clamp(w, WINGS.length), clamp(a, AURAS.length), clamp(st, 2));
      } catch (Exception var5) {
         return Cosmetics.Set.NONE;
      }
   }

   private static int clamp(int v, int n) {
      return v >= 0 && v < n ? v : 0;
   }

   public static void setRemote(String name, Cosmetics.Set set) {
      REMOTE.put(name.toLowerCase(Locale.ROOT), set);
   }

   public static void clearRemote() {
      REMOTE.clear();
   }

   @Nullable
   public static Cosmetics.Set of(PlayerEntity player) {
      CosmeticsModule m = ModuleManager.COSMETICS;
      MinecraftClient mc = MinecraftClient.getInstance();
      if (player == mc.player && mc.currentScreen instanceof WardrobeScreen wardrobe) {
         return wardrobe.preview();
      } else if (!m.isEnabled()) {
         return null;
      } else if (player == mc.player) {
         return m.showOwn.on() ? mine() : null;
      } else {
         String name = player.getGameProfile().name();
         if (Friends.isFriend(name)) {
            if (!m.showFriends.on()) {
               return null;
            }

            Cosmetics.Set direct = REMOTE.get(name.toLowerCase(Locale.ROOT));
            if (direct != null) {
               return available(direct);
            }
         }

         Cosmetics.Set visible = m.showAll.on() ? Presence.cosmetics(player.getUuid()) : null;
         return visible == null ? null : available(visible);
      }
   }

   public static Identifier white() {
      if (white == null) {
         NativeImage img = new NativeImage(1, 1, false);
         img.setColorArgb(0, 0, -1);
         white = Identifier.of("starfall", "dynamic/white");
         MinecraftClient.getInstance().getTextureManager().registerTexture(white, new NativeImageBackedTexture(() -> "starfall white", img));
      }

      return white;
   }

   public static void tick(MinecraftClient mc) {
   }

   public record Set(int hat, int wings, int aura, int style) {
      public static final Cosmetics.Set NONE = new Cosmetics.Set(0, 0, 0, 0);

      public Set(int hat, int wings, int aura) {
         this(hat, wings, aura, 0);
      }
   }
}
