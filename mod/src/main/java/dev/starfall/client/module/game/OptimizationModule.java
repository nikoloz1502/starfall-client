package dev.starfall.client.module.game;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.starfall.client.Config;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class OptimizationModule extends Module {
   private static final Gson GSON = new Gson();
   private final SliderSetting entityDistance = this.add(new SliderSetting("entity_dist", "Дальность мобов и сущностей", 16.0, 256.0, 8.0, 96.0, " бл."));
   private final BoolSetting keepPlayers = this.add(new BoolSetting("keep_players", "Всегда показывать игроков", true));
   private final SliderSetting itemDistance = this.add(new SliderSetting("item_dist", "Дальность предметов на земле", 8.0, 128.0, 4.0, 32.0, " бл."));
   private final SliderSetting blockEntityDistance = this.add(
      new SliderSetting("be_dist", "Дальность сундуков, табличек и т.п.", 16.0, 128.0, 4.0, 48.0, " бл.")
   );
   private final ModeSetting particles = this.add(new ModeSetting("particles", "Частицы", 1, "Все", "Половина", "Четверть", "Нет"));
   public final BoolSetting hideExplosions = this.add(new BoolSetting("opt_no_explosions", "Убрать эффекты взрывов", false));
   public final BoolSetting hideSmokeFire = this.add(new BoolSetting("opt_no_smoke_fire", "Убрать дым, огонь и лаву", false));
   public final BoolSetting hidePotionParticles = this.add(new BoolSetting("opt_no_potions", "Убрать частицы зелий и эффектов", false));
   public final BoolSetting hideBlockParticles = this.add(new BoolSetting("opt_no_blocks", "Убрать частицы ломания блоков", false));
   public final BoolSetting hideRainSplash = this.add(new BoolSetting("opt_no_rain_splash", "Убрать брызги дождя и воды", false));
   public final BoolSetting hideCombatParticles = this.add(new BoolSetting("opt_no_combat_fx", "Убрать частицы критов и ударов", false));
   public final BoolSetting hidePortalEnchant = this.add(new BoolSetting("opt_no_portal_ench", "Убрать частицы порталов и чар", false));
   public final BoolSetting hideAmbientParticles = this.add(new BoolSetting("opt_no_ambient", "Убрать пыль, споры и пепел биомов", false));
   public final BoolSetting disableFog = this.add(new BoolSetting("opt_no_fog", "Отключить туман вдали", false));
   private final SliderSetting backgroundFps = this.add(new SliderSetting("background_fps", "Лимит FPS вне фокуса (0 = выкл.)", 0.0, 60.0, 5.0, 25.0, " FPS"));
   private final SliderSetting cosmeticsDistance = this.add(
      new SliderSetting("cosmetics_dist", "Дальность косметики других игроков", 8.0, 128.0, 4.0, 36.0, " бл.")
   );
   private final ModeSetting presetMode = this.add(new ModeSetting("preset_mode", "Профиль производительности", 0, "Сбалансированный", "Максимум FPS"));
   private final ActionSetting preset = this.add(new ActionSetting("preset", "Применить профиль графики", "Применить", this::applyPreset));
   private final ActionSetting restore = this.add(new ActionSetting("restore", "Вернуть игровые настройки", "Вернуть", this::restorePreset));
   private OptimizationModule.Saved saved;
   private int seenParticles;
   private int spawnedParticles;

   public OptimizationModule() {
      super("optimize", "Оптимизация", "Лимиты отрисовки, фоновые FPS и два профиля графики с восстановлением настроек", Category.PERFORMANCE, true);
   }

   public boolean cullEntity(Entity entity, double camX, double camY, double camZ) {
      if (!this.isEnabled()) {
         return false;
      } else {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (entity != mc.player && entity != mc.getCameraEntity() && !entity.isGlowing() && (mc.player == null || !entity.hasPassenger(mc.player))) {
            if (entity instanceof PlayerEntity && this.keepPlayers.on()) {
               return false;
            } else {
               double limit = entity instanceof ItemEntity ? this.itemDistance.get() : this.entityDistance.get();
               return limit >= 256.0 ? false : entity.squaredDistanceTo(camX, camY, camZ) > limit * limit;
            }
         } else {
            return false;
         }
      }
   }

   public boolean blockEntityVisible(BlockEntity blockEntity, Vec3d camera) {
      if (!this.isEnabled()) {
         return true;
      } else {
         double limit = this.blockEntityDistance.get();
         BlockPos pos = blockEntity.getPos();
         return camera.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= limit * limit;
      }
   }

   public boolean hideCosmetics(MinecraftClient client, PlayerEntity player) {
      if (this.isEnabled() && player != client.player) {
         Entity camera = client.getCameraEntity();
         double limit = this.cosmeticsDistance.get();
         return camera != null && camera.squaredDistanceTo(player) > limit * limit;
      } else {
         return false;
      }
   }

   public int frameLimit(int vanillaLimit, boolean focused) {
      int limit = this.backgroundFps.get().intValue();
      return this.isEnabled() && !focused && limit > 0 ? Math.min(vanillaLimit, limit) : vanillaLimit;
   }

   @Override
   public void onTick(MinecraftClient client) {
      this.spawnedParticles = 0;
   }

   public boolean dropEffect(net.minecraft.particle.ParticleEffect effect) {
      if (!this.isEnabled() || effect == null) return false;
      net.minecraft.util.Identifier id = net.minecraft.registry.Registries.PARTICLE_TYPE.getId(effect.getType());
      if (id == null) return false;
      String p = id.getPath();
      if (this.hideExplosions.on() && (p.contains("explosion") || p.contains("gust") || p.contains("flash") || p.contains("sonic_boom"))) return true;
      if (this.hideSmokeFire.on() && (p.contains("smoke") || p.contains("flame") || p.contains("lava") || p.contains("ash") || p.contains("campfire") || p.contains("ember"))) return true;
      if (this.hidePotionParticles.on() && (p.contains("effect") || p.contains("entity_effect") || p.contains("witch") || p.contains("ominous"))) return true;
      if (this.hideBlockParticles.on() && (p.contains("block") || p.contains("dust") || p.contains("falling_") || p.contains("scrape"))) return true;
      if (this.hideRainSplash.on() && (p.contains("rain") || p.contains("splash") || p.contains("bubble") || p.contains("drip") || p.contains("snowflake"))) return true;
      if (this.hideCombatParticles.on() && (p.contains("crit") || p.contains("damage") || p.contains("sweep"))) return true;
      if (this.hidePortalEnchant.on() && (p.contains("portal") || p.contains("enchant") || p.contains("end_rod") || p.contains("reverse_portal"))) return true;
      if (this.hideAmbientParticles.on() && (p.contains("spore") || p.contains("warped") || p.contains("crimson") || p.contains("cherry") || p.contains("mycelium") || p.contains("white_ash") || p.contains("firefly"))) return true;
      return false;
   }

   public boolean dropParticle() {
      int mode = this.particles.get();
      if (this.isEnabled() && mode != 0) {
         if (mode != 3 && (++this.seenParticles & (1 << mode) - 1) == 0) {
            int budget = mode == 1 ? 192 : 80;
            if (this.spawnedParticles >= budget) {
               return true;
            } else {
               this.spawnedParticles++;
               return false;
            }
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   private void applyPreset() {
      GameOptions o = MinecraftClient.getInstance().options;
      if (this.saved == null) {
         this.saved = new OptimizationModule.Saved(
            (CloudRenderMode)o.getCloudRenderMode().getValue(),
            (ParticlesMode)o.getParticles().getValue(),
            (Boolean)o.getEntityShadows().getValue(),
            (Integer)o.getBiomeBlendRadius().getValue(),
            (Boolean)o.getCutoutLeaves().getValue(),
            (Boolean)o.getImprovedTransparency().getValue(),
            (Double)o.getEntityDistanceScaling().getValue(),
            (Integer)o.getWeatherRadius().getValue(),
            (Integer)o.getViewDistance().getValue(),
            (Integer)o.getSimulationDistance().getValue(),
            this.isEnabled()
         );
      }

      boolean maximum = this.presetMode.is(1);
      o.getCloudRenderMode().setValue(CloudRenderMode.OFF);
      o.getParticles().setValue(maximum ? ParticlesMode.MINIMAL : ParticlesMode.DECREASED);
      o.getEntityShadows().setValue(false);
      o.getBiomeBlendRadius().setValue(Math.min(this.saved.biomeBlend(), maximum ? 0 : 1));
      o.getCutoutLeaves().setValue(!maximum && this.saved.cutoutLeaves());
      o.getImprovedTransparency().setValue(!maximum && this.saved.improvedTransparency());
      o.getEntityDistanceScaling().setValue(Math.min(this.saved.entityScale(), maximum ? 0.6 : 0.85));
      o.getWeatherRadius().setValue(Math.min(this.saved.weatherRadius(), maximum ? 3 : 6));
      o.getViewDistance().setValue(Math.min(this.saved.viewDistance(), maximum ? 8 : 12));
      o.getSimulationDistance().setValue(Math.min(this.saved.simulationDistance(), maximum ? 5 : 8));
      this.setEnabled(true);
      Config.save();
      o.write();
   }

   private void restorePreset() {
      if (this.saved != null) {
         GameOptions o = MinecraftClient.getInstance().options;
         o.getCloudRenderMode().setValue(this.saved.clouds());
         o.getParticles().setValue(this.saved.particles());
         o.getEntityShadows().setValue(this.saved.shadows());
         o.getBiomeBlendRadius().setValue(this.saved.biomeBlend());
         o.getCutoutLeaves().setValue(this.saved.cutoutLeaves());
         o.getImprovedTransparency().setValue(this.saved.improvedTransparency());
         o.getEntityDistanceScaling().setValue(this.saved.entityScale());
         o.getWeatherRadius().setValue(this.saved.weatherRadius());
         o.getViewDistance().setValue(this.saved.viewDistance());
         o.getSimulationDistance().setValue(this.saved.simulationDistance());
         this.setEnabled(this.saved.moduleEnabled());
         o.write();
         this.saved = null;
         Config.save();
      }
   }

   @Override
   public JsonObject toJson() {
      JsonObject json = super.toJson();
      if (this.saved != null) {
         json.add("presetBefore", GSON.toJsonTree(this.saved));
      }

      return json;
   }

   @Override
   public void fromJson(JsonObject json) {
      super.fromJson(json);
      this.saved = json.has("presetBefore") ? (OptimizationModule.Saved)GSON.fromJson(json.get("presetBefore"), OptimizationModule.Saved.class) : null;
   }

   private record Saved(
      CloudRenderMode clouds,
      ParticlesMode particles,
      boolean shadows,
      int biomeBlend,
      boolean cutoutLeaves,
      boolean improvedTransparency,
      double entityScale,
      int weatherRadius,
      int viewDistance,
      int simulationDistance,
      boolean moduleEnabled
   ) {
   }
}
