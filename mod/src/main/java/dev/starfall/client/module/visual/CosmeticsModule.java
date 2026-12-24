package dev.starfall.client.module.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.cosmetics.WardrobeScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.social.Friends;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;

public class CosmeticsModule extends Module {
   private final ActionSetting wardrobe = this.add(
      new ActionSetting(
         "wardrobe",
         "Примерочная с предпросмотром",
         "Открыть",
         () -> MinecraftClient.getInstance().setScreen(new WardrobeScreen(MinecraftClient.getInstance().currentScreen))
      )
   );
   public final ModeSetting hat = this.add(new CosmeticsModule.CosmeticMode("hat", "Шляпа", Cosmetics.HATS));
   public final ModeSetting wings = this.add(new CosmeticsModule.CosmeticMode("wings", "Крылья", Cosmetics.WINGS));
   public final ModeSetting aura = this.add(new CosmeticsModule.CosmeticMode("aura", "Аура", Cosmetics.AURAS));
   public final ModeSetting auraDensity = this.add(new ModeSetting("aura_density", "Плотность ауры", 1, "Мало", "Средне", "Много"));
   public final BoolSetting tintEnabled = this.add(new BoolSetting("tint_enabled", "Свой оттенок косметики", false));
   public final ColorSetting tintColor = this.add(new ColorSetting("tint_color", "Цвет оттенка косметики", 0xFF7AA8FF))
      .visibleWhen(() -> this.tintEnabled.on());
   public final SliderSetting tintStrength = this.add(new SliderSetting("tint_strength", "Сила оттенка косметики", 10.0, 100.0, 5.0, 70.0, "%"))
      .visibleWhen(() -> this.tintEnabled.on());
   public final BoolSetting showOwn = this.add(new BoolSetting("show_own", "Показывать свою косметику", true));
   public final BoolSetting showFriends = this.add(new BoolSetting("show_friends", "Показывать косметику друзей", true));
   public final BoolSetting showAll = this.add(new BoolSetting("show_all", "Показывать косметику всех игроков Starfall", true));
   public final BoolSetting shareAll = this.add(new BoolSetting("share_all", "Моя косметика и значок ✦ видны всем игрокам Starfall", true));
   private final CosmeticsModule.Outfit[] outfits = new CosmeticsModule.Outfit[]{
      this.add(new CosmeticsModule.Outfit("outfit_1")), this.add(new CosmeticsModule.Outfit("outfit_2")), this.add(new CosmeticsModule.Outfit("outfit_3"))
   };
   private Cosmetics.Set lastSent;
   private Cosmetics.Set lastSeen;
   private int stableTicks;

   public boolean hasOutfit(int slot) {
      return !this.outfits[slot].get().isEmpty();
   }

   public Cosmetics.Set outfit(int slot) {
      return Cosmetics.decode(this.outfits[slot].get());
   }

   public void saveOutfit(int slot, Cosmetics.Set set) {
      this.outfits[slot].set(Cosmetics.encode(set));
   }

   public void wear(Cosmetics.Set set) {
      this.hat.set(set.hat());
      this.wings.set(set.wings());
      this.aura.set(set.aura());
   }

   public int applyTint(int argb) {
      if (!this.tintEnabled.on()) return argb;
      float k = this.tintStrength.getFloat() / 100.0F;
      int tc = this.tintColor.argb();
      int a = argb >>> 24;
      int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
      int tr = tc >> 16 & 0xFF, tg = tc >> 8 & 0xFF, tb = tc & 0xFF;
      float lum = (0.299F * r + 0.587F * g + 0.114F * b) / 255.0F;
      float boost = 0.35F + lum * 0.95F;
      int nr = Math.min(255, Math.round(r + (tr * boost - r) * k));
      int ng = Math.min(255, Math.round(g + (tg * boost - g) * k));
      int nb = Math.min(255, Math.round(b + (tb * boost - b) * k));
      return (a << 24) | (nr << 16) | (ng << 8) | nb;
   }

   public CosmeticsModule() {
      super("cosmetics", "Косметика", "Шляпы, крылья и ауры — видны всем игрокам со Starfall", Category.VISUAL, true);
   }

   @Override
   public void onTick(MinecraftClient mc) {
      Cosmetics.Set now = Cosmetics.mine();
      if (this.lastSent == null) {
         this.lastSent = now;
      }

      if (!now.equals(this.lastSeen)) {
         this.lastSeen = now;
         this.stableTicks = 0;
      } else if (++this.stableTicks == 40 && !now.equals(this.lastSent)) {
         this.lastSent = now;
         Friends.broadcastCosmetics();
      }
   }

   private static final class CosmeticMode extends ModeSetting {
      CosmeticMode(String id, String name, String[] options) {
         super(id, name, 0, options);
      }

      private int effectiveIndex() {
         return this.value < Cosmetics.visibleCount(this.modes) ? this.value : 0;
      }

      @Override
      public String mode() {
         return L.t(this.modes[this.effectiveIndex()]);
      }

      @Override
      public void cycle(int dir) {
         this.set(Math.floorMod(this.effectiveIndex() + dir, Cosmetics.visibleCount(this.modes)));
      }
   }

   private static final class Outfit extends Setting<String> {
      Outfit(String id) {
         super(id, id, "");
         this.visibleWhen(() -> false);
      }

      @Override
      public JsonElement toJson() {
         return new JsonPrimitive(this.value);
      }

      @Override
      public void fromJson(JsonElement element) {
         this.set(element.isJsonPrimitive() ? element.getAsString() : "");
      }
   }
}
