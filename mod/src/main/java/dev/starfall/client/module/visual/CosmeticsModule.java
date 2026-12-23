package dev.starfall.client.module.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.cosmetics.WardrobeScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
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
   public final ModeSetting style = this.add(new ModeSetting("style", "Вид косметики", 1, "Воксельная (Пиксели)", "Рендер (Гладкая HD)"));
   public final ModeSetting hat = this.add(new CosmeticsModule.CosmeticMode("hat", "Шляпа", Cosmetics.HATS));
   public final ModeSetting wings = this.add(new CosmeticsModule.CosmeticMode("wings", "Крылья", Cosmetics.WINGS));
   public final ModeSetting aura = this.add(new CosmeticsModule.CosmeticMode("aura", "Аура", Cosmetics.AURAS));
   public final ModeSetting auraDensity = this.add(new ModeSetting("aura_density", "Плотность ауры", 1, "Мало", "Средне", "Много"));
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
