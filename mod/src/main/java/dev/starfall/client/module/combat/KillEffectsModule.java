package dev.starfall.client.module.combat;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.CustomEffectsRenderer;
import dev.starfall.client.render.DroneKillFlight;
import dev.starfall.client.render.IsraelDropKillFlight;
import dev.starfall.client.render.KillFxAudio;
import dev.starfall.client.render.NuclearExplosion3D;
import dev.starfall.client.render.ShahedKillFlight;
import dev.starfall.client.social.FriendSync;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

public class KillEffectsModule extends Module {
   private static final String[] HIT_TYPES = new String[]{
      "Нет",
      "Криты",
      "Магия",
      "Сердца",
      "Пламя души",
      "Искры",
      "Кровь",
      "Электричество",
      "Снежинки",
      "Ноты",
      "Вишня",
      "Портал",
      "Злость",
      "Конфетти",
      "Звёзды",
      "Ведьмины",
      "В цвет акцента",
      "Орбита",
      "Кристальный удар",
      "Лепестки сакуры",
      "Импульс"
   };
   private static final String[] HIT_3D_TYPES = new String[]{
      "Нет",
      "Энерго-разрез 3D",
      "Ударная волна 3D",
      "Кристальный всплеск 3D",
      "Удар Пульсара 3D",
      "Плазменный разряд 3D",
      "Разрыв Дракона 3D"
   };
   private static final String[] KILL_TYPES = new String[]{
      "Тотем",
      "Души",
      "Фейерверк",
      "Сердца",
      "Молния (только у вас)",
      "Взрыв",
      "Кровавый всплеск",
      "Эндер-телепорт",
      "Звуковая волна",
      "Конфетти",
      "Снежный взрыв",
      "Вишнёвый вихрь",
      "Звёздный столб",
      "Ведьмин круг",
      "Порыв ветра",
      "Чернила",
      "Огненное кольцо",
      "Случайный",
      "Нет",
      "Северное сияние",
      "Сверхновая",
      "Кольца Сатурна",
      "Цветение сакуры",
      "Налёт дрона 3D",
      "Орбитальный удар 3D",
      "Сингулярность 3D",
      "Молния Зевса 3D",
      "Раскол кристалла 3D",
      "Вихрь сакуры 3D",
      "Клинок с небес 3D",
      "Удар Шахеда 3D",
      "Ядерный удар 3D",
      "Израильский десант 3D"
   };
   private static final String[] HIT_SOUNDS = new String[]{"Нет", "Опыт", "Колокол", "Аметист", "Колокольчик", "Пинг", "Крит", "Стекло"};
   private final ModeSetting hitEffect3D = this.add(new ModeSetting("hit_3d", "3D-эффект удара (свой)", 1, HIT_3D_TYPES));
   private final SliderSetting hit3dScale = this.add(new SliderSetting("hit_3d_scale", "Размер 3D-удара", 0.5, 2.5, 0.1, 1.0, "x"))
      .visibleWhen(() -> !this.hitEffect3D.is(0));
   private final ModeSetting hitParticles = this.add(new ModeSetting("hit", "Частицы при ударе (ваниль)", 0, HIT_TYPES));
   private final SliderSetting hitAmount = this.add(new SliderSetting("hit_amount", "Количество при ударе", 2.0, 40.0, 1.0, 12.0));
   private final SliderSetting effectVolume = this.add(new SliderSetting("effect_volume", "Громкость эффектов", 0.0, 100.0, 5.0, 40.0, "%"));
   private final SliderSetting particleBudget = this.add(new SliderSetting("particle_budget", "Лимит частиц за тик", 40.0, 400.0, 20.0, 200.0));
   private final BoolSetting hitSweep = this.add(new BoolSetting("hit_sweep", "Взмах-след при ударе", false));
   private final ModeSetting hitSound = this.add(new ModeSetting("hit_sound", "Звук попадания", 0, HIT_SOUNDS));
   private final ModeSetting killEffect = this.add(new ModeSetting("kill", "Эффект убийства", 23, KILL_TYPES));
   private final SliderSetting killScale = this.add(new SliderSetting("kill_scale", "Сила эффекта убийства", 0.5, 3.0, 0.25, 1.0, "x"));
   private final BoolSetting onlyPlayers = this.add(new BoolSetting("only_players", "Эффект убийства только для игроков", false));
   private final BoolSetting killSound = this.add(new BoolSetting("kill_sound", "Звук убийства", true));
   private final BoolSetting killBanner = this.add(new BoolSetting("banner", "Надпись «Убийство» и серия", true));
   public final BoolSetting shareNuclear = this.add(new BoolSetting("share_nuclear", "Показывать мои ядерные взрывы друзьям", true));
   public final BoolSetting seeFriendsNuclear = this.add(new BoolSetting("see_friends_nuclear", "Видеть ядерные взрывы друзей", true));
   public final BoolSetting israelAutoDrop = this.add(new BoolSetting("israel_auto_drop", "Израильский десант в режиме Израиля", true))
      .visibleWhen(() -> ModuleManager.INTERFACE.israelMode.on());
   private static int particlesThisTick;
   private static int maxParticles = 200;
   private final ArrayDeque<DroneKillFlight> flights = new ArrayDeque<>();
   private final ArrayDeque<ShahedKillFlight> shahedFlights = new ArrayDeque<>();
   private final ArrayDeque<IsraelDropKillFlight> israelFlights = new ArrayDeque<>();
   private ClientWorld effectWorld;
   private long bannerTime;
   private String bannerText = "";

   public KillEffectsModule() {
      super("killfx", "Эффекты и частицы", "Частицы и звуки при ударе, много эффектов при убийстве моба или игрока", Category.COMBAT, true);
   }

   private static ThreadLocalRandom rnd() {
      return ThreadLocalRandom.current();
   }

   private static ParticleEffect hitType(int mode) {
      return (ParticleEffect)(switch (mode) {
         case 2 -> ParticleTypes.ENCHANTED_HIT;
         case 3 -> ParticleTypes.HEART;
         case 4 -> ParticleTypes.SOUL_FIRE_FLAME;
         case 5 -> ParticleTypes.FIREWORK;
         case 6 -> new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState());
         case 7 -> ParticleTypes.ELECTRIC_SPARK;
         case 8 -> ParticleTypes.SNOWFLAKE;
         case 9 -> ParticleTypes.NOTE;
         case 10 -> ParticleTypes.CHERRY_LEAVES;
         case 11 -> ParticleTypes.PORTAL;
         case 12 -> ParticleTypes.ANGRY_VILLAGER;
         case 13 -> new DustParticleEffect(Render.hsv(rnd().nextFloat(), 0.8F, 1.0F) & 16777215, 1.2F);
         case 14 -> ParticleTypes.END_ROD;
         case 15 -> ParticleTypes.WITCH;
         case 16 -> new DustParticleEffect(Theme.accent & 16777215, 1.3F);
         default -> ParticleTypes.CRIT;
      });
   }

   private static SoundEvent hitSoundEvent(int mode) {
      return switch (mode) {
         case 1 -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
         case 2 -> SoundEvents.BLOCK_BELL_USE;
         case 3 -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
         case 4 -> (SoundEvent)SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
         case 5 -> (SoundEvent)SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
         case 6 -> SoundEvents.ENTITY_PLAYER_ATTACK_CRIT;
         case 7 -> SoundEvents.BLOCK_GLASS_BREAK;
         default -> null;
      };
   }

   public void onHit(LivingEntity target) {
      if (this.isEnabled()) {
         if (!this.hitEffect3D.is(0)) {
            CustomEffectsRenderer.spawnHit(
               this.hitEffect3D.get(),
               new Vec3d(target.getX(), target.getBodyY(0.55), target.getZ()),
               this.hit3dScale.getFloat()
            );
         }

         int mode = this.hitParticles.get();
         maxParticles = this.particleBudget.getInt();
         if (mode != 0) {
            int n = this.hitAmount.getInt();
            if (mode == 17) {
               ring(target, new DustParticleEffect(Theme.accent & 16777215, 1.0F), n, Math.max(0.4, target.getWidth() * 0.8), 0.55);
            } else if (mode == 18) {
               sphere(target, ParticleTypes.END_ROD, n, 0.16);
               ring(target, ParticleTypes.ELECTRIC_SPARK, n / 2, 0.5, 0.55);
            } else if (mode == 19) {
               burst(target, ParticleTypes.CHERRY_LEAVES, n, 0.12);
            } else if (mode == 20) {
               ring(target, ParticleTypes.ELECTRIC_SPARK, n, 0.65, 0.45);
            } else if (mode == 13) {
               for (int i = 0; i < n; i++) {
                  burst(target, hitType(13), 1, 0.25);
               }
            } else {
               burst(target, hitType(mode), n, mode == 11 ? 0.6 : 0.25);
            }
         }

         if (this.hitSweep.on()) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world != null) {
               spawn(mc.world, ParticleTypes.SWEEP_ATTACK, target.getX(), target.getBodyY(0.5), target.getZ(), 0.0, 0.0, 0.0);
            }
         }

         SoundEvent s = hitSoundEvent(this.hitSound.get());
         if (s != null) {
            MinecraftClient.getInstance()
               .getSoundManager()
               .play(PositionedSoundInstance.ui(s, 1.2F + rnd().nextFloat() * 0.3F, this.effectVolume.getFloat() / 100.0F));
         }
      }
   }

   public void onKill(LivingEntity target) {
      if (this.isEnabled()) {
         if (!this.onlyPlayers.on() || target instanceof PlayerEntity) {
            maxParticles = this.particleBudget.getInt();
            if (this.killBanner.on()) {
               this.bannerTime = System.currentTimeMillis();
               this.bannerText = (target instanceof PlayerEntity ? L.t("Убийство: ") : L.t("Убит: "))
                  + target.getDisplayName().getString()
                  + (CombatTracker.streak > 1 ? "  ×" + CombatTracker.streak : "");
            }

            int effect = this.killEffect.get();
            if (ModuleManager.INTERFACE.israelMode.on() && this.israelAutoDrop.on() && effect != 18) {
               effect = 32;
            } else if (effect == 17) {
               int pool = KILL_TYPES.length - (ModuleManager.INTERFACE.israelMode.on() ? 2 : 3);
               effect = rnd().nextInt(Math.max(1, pool));
               if (effect >= 17) {
                  effect += 2;
               }
            }

            this.playKill(effect, target);
         }
      }
   }

   private void playKill(int effect, LivingEntity target) {
      MinecraftClient mc = MinecraftClient.getInstance();
      ClientWorld world = mc.world;
      if (world != null) {
         float k = this.killScale.getFloat();
         Vec3d pos = target.getEntityPos();
         switch (effect) {
            case 0:
               burst(target, ParticleTypes.TOTEM_OF_UNDYING, n(80, k), 0.35);
               this.sound(pos, SoundEvents.ITEM_TOTEM_USE, 0.5F, 1.3F);
               break;
            case 1:
               spiral(target, ParticleTypes.SOUL, k);
               burst(target, ParticleTypes.SOUL_FIRE_FLAME, n(25, k), 0.05);
               this.sound(pos, (SoundEvent)SoundEvents.PARTICLE_SOUL_ESCAPE.value(), 1.0F, 1.0F);
               break;
            case 2:
               sphere(target, ParticleTypes.FIREWORK, n(70, k), 0.35);
               this.sound(pos, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.0F, 1.0F);
               break;
            case 3:
               ring(target, ParticleTypes.HEART, n(14, k), 0.8 * k, 0.6);
               this.sound(pos, SoundEvents.ENTITY_PLAYER_LEVELUP, 0.4F, 1.8F);
               break;
            case 4:
               LightningEntity bolt = new LightningEntity(EntityType.LIGHTNING_BOLT, world);
               bolt.setId(-1000000 - rnd().nextInt(1000000));
               bolt.refreshPositionAfterTeleport(pos);
               bolt.setCosmetic(true);
               world.addEntity(bolt);
               break;
            case 5:
               spawn(world, ParticleTypes.EXPLOSION, pos.x, pos.y + 0.5, pos.z, 0.0, 0.0, 0.0);
               sphere(target, ParticleTypes.LARGE_SMOKE, n(25, k), 0.15);
               this.sound(pos, (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.6F, 1.1F);
               break;
            case 6:
               sphere(target, new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState()), n(80, k), 0.3);

               for (int i = 0; i < n(30, k); i++) {
                  burst(target, new DustParticleEffect(9044739, 1.6F), 1, 0.2);
               }

               this.sound(pos, SoundEvents.BLOCK_POWDER_SNOW_BREAK, 1.0F, 0.6F);
               break;
            case 7:
               column(target, ParticleTypes.PORTAL, n(80, k), 2.2 * k);
               burst(target, ParticleTypes.REVERSE_PORTAL, n(40, k), 0.3);
               this.sound(pos, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
               break;
            case 8:
               spawn(world, ParticleTypes.SONIC_BOOM, pos.x, pos.y + target.getHeight() / 2.0F, pos.z, 0.0, 0.0, 0.0);
               ring(target, ParticleTypes.SCULK_SOUL, n(18, k), 1.2 * k, 0.4);
               this.sound(pos, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.5F, 1.4F);
               break;
            case 9:
               for (int i = 0; i < n(90, k); i++) {
                  ParticleEffect p = new DustParticleEffect(Render.hsv(rnd().nextFloat(), 0.85F, 1.0F) & 16777215, 1.5F);
                  spawn(
                     world,
                     p,
                     target.getX(),
                     target.getBodyY(0.8),
                     target.getZ(),
                     (rnd().nextDouble() - 0.5) * 0.8,
                     rnd().nextDouble() * 0.6,
                     (rnd().nextDouble() - 0.5) * 0.8
                  );
               }

               this.sound(pos, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 0.7F, 1.6F);
               break;
            case 10:
               sphere(target, ParticleTypes.SNOWFLAKE, n(70, k), 0.25);
               sphere(target, ParticleTypes.ITEM_SNOWBALL, n(30, k), 0.2);
               this.sound(pos, SoundEvents.BLOCK_POWDER_SNOW_BREAK, 1.0F, 1.0F);
               break;
            case 11:
               spiral(target, ParticleTypes.CHERRY_LEAVES, k);
               this.sound(pos, SoundEvents.BLOCK_CHERRY_LEAVES_BREAK, 1.0F, 1.0F);
               break;
            case 12:
               column(target, ParticleTypes.END_ROD, n(60, k), 3.5 * k);
               this.sound(pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 0.8F);
               break;
            case 13:
               ring(target, ParticleTypes.WITCH, n(36, k), 1.1 * k, 0.05);
               burst(target, ParticleTypes.WITCH, n(30, k), 0.2);
               this.sound(pos, SoundEvents.ENTITY_WITCH_CELEBRATE, 0.6F, 1.2F);
               break;
            case 14:
               spawn(world, ParticleTypes.GUST, pos.x, pos.y + 0.6, pos.z, 0.0, 0.0, 0.0);
               ring(target, ParticleTypes.SMALL_GUST, n(10, k), 1.0 * k, 0.4);
               this.sound(pos, SoundEvents.ENTITY_BLAZE_SHOOT, 0.5F, 1.6F);
               break;
            case 15:
               sphere(target, ParticleTypes.SQUID_INK, n(50, k), 0.15);
               sphere(target, ParticleTypes.GLOW_SQUID_INK, n(20, k), 0.15);
               this.sound(pos, SoundEvents.BLOCK_GLASS_BREAK, 0.6F, 0.6F);
               break;
            case 16:
               ring(target, ParticleTypes.FLAME, n(40, k), 1.2 * k, 0.1);
               ring(target, ParticleTypes.SOUL_FIRE_FLAME, n(28, k), 0.7 * k, 0.6);
               this.sound(pos, SoundEvents.ENTITY_BLAZE_SHOOT, 0.7F, 0.9F);
            case 17:
            case 18:
            default:
               break;
            case 19:
               spiral(target, new DustParticleEffect(7726276, 1.3F), k);
               ring(target, new DustParticleEffect(11967743, 1.2F), n(36, k), 1.1, 0.15);
               this.sound(pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.7F, 0.8F);
               break;
            case 20:
               sphere(target, ParticleTypes.END_ROD, n(65, k), 0.3);
               ring(target, new DustParticleEffect(Theme.accent & 16777215, 1.4F), n(45, k), 1.4, 0.5);
               this.sound(pos, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 0.6F, 1.5F);
               break;
            case 21:
               for (int i = 0; i < 3; i++) {
                  ring(target, new DustParticleEffect(Theme.accent & 16777215, 1.2F), n(30, k), 0.6 + i * 0.4, 0.2 + i * 0.35);
               }

               column(target, ParticleTypes.END_ROD, n(24, k), 2.5);
               this.sound(pos, (SoundEvent)SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 0.6F, 1.4F);
               break;
            case 22:
               spiral(target, ParticleTypes.CHERRY_LEAVES, k);
               ring(target, new DustParticleEffect(16099278, 1.2F), n(36, k), 1.2, 0.1);
               this.sound(pos, SoundEvents.BLOCK_CHERRY_LEAVES_BREAK, 0.7F, 1.2F);
               break;
            case 23:
               if (this.flights.size() == 8) {
                  this.flights.removeFirst();
               }

               this.flights.addLast(new DroneKillFlight(target, mc.player, k, rnd().nextBoolean()));
               this.sound(pos, SoundEvents.ENTITY_PHANTOM_FLAP, 0.45F, 1.45F);
               break;
            case 24:
               CustomEffectsRenderer.spawnCustomKill(0, pos, k);
               this.sound(pos, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 0.55F, 1.35F);
               break;
            case 25:
               CustomEffectsRenderer.spawnCustomKill(1, pos, k);
               this.sound(pos, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 0.78F, 0.72F);
               break;
            case 26:
               CustomEffectsRenderer.spawnCustomKill(2, pos, k);
               this.sound(pos, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5F, 1.25F);
               break;
            case 27:
               CustomEffectsRenderer.spawnCustomKill(3, pos, k);
               this.sound(pos, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 0.92F, 1.08F);
               break;
            case 28:
               CustomEffectsRenderer.spawnCustomKill(4, pos, k);
               this.sound(pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.85F, 1.32F);
               break;
            case 29:
               CustomEffectsRenderer.spawnCustomKill(5, pos, k);
               this.sound(pos, SoundEvents.ITEM_MACE_SMASH_GROUND_HEAVY, 0.75F, 0.95F);
               break;
            case 30:
               if (this.shahedFlights.size() == 8) {
                  this.shahedFlights.removeFirst();
               }

               this.shahedFlights.addLast(new ShahedKillFlight(target, mc.player, k, rnd().nextBoolean()));
               if (this.killSound.on()) {
                  KillFxAudio.play("shahed_dive", this.effectVolume.getFloat() / 100.0F, 1.45F);
               }
               break;
            case 31:
               NuclearExplosion3D.spawn(pos, k * 1.15F);
               if (this.killSound.on()) {
                  KillFxAudio.play("nuke_boom", this.effectVolume.getFloat() / 100.0F, 1.75F);
               }
               this.sound(pos, (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.8F, 0.55F);
               FriendSync.broadcastNuclear(pos, k * 1.15F, false);
               break;
            case 32:
               if (this.israelFlights.size() == 6) {
                  this.israelFlights.removeFirst();
               }

               this.israelFlights.addLast(new IsraelDropKillFlight(target, pos, mc.player, k * 1.15F, rnd().nextBoolean()));
               this.sound(pos, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.85F, 0.72F);
               FriendSync.broadcastNuclear(pos, k * 1.15F, true);
               break;
         }
      }
   }

   public void playRemoteNuclear(Vec3d pos, float scale, boolean israelDrop) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.world == null || !this.seeFriendsNuclear.on()) {
         return;
      }
      this.effectWorld = mc.world;
      if (israelDrop) {
         if (this.israelFlights.size() >= 6) {
            this.israelFlights.removeFirst();
         }
         this.israelFlights.addLast(new IsraelDropKillFlight(null, pos, mc.player, scale, rnd().nextBoolean()));
         this.sound(pos, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.85F, 0.72F);
      } else {
         NuclearExplosion3D.spawn(pos, scale);
         if (this.killSound.on()) {
            KillFxAudio.play("nuke_boom", this.effectVolume.getFloat() / 100.0F, 1.65F);
         }
         this.sound(pos, (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.6F, 0.55F);
      }
   }

   private static int n(int base, float k) {
      return Math.max(1, Math.round(base * k));
   }

   private void sound(Vec3d pos, SoundEvent sound, float volume, float pitch) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (this.killSound.on() && world != null) {
         world.playSoundClient(pos.x, pos.y, pos.z, sound, SoundCategory.PLAYERS, volume * this.effectVolume.getFloat() / 100.0F, pitch, false);
      }
   }

   private static void spawn(ClientWorld world, ParticleEffect type, double x, double y, double z, double vx, double vy, double vz) {
      if (particlesThisTick++ < maxParticles) {
         world.addParticleClient(type, x, y, z, vx, vy, vz);
      }
   }

   private static void burst(LivingEntity target, ParticleEffect type, int count, double speed) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         ThreadLocalRandom r = rnd();
         double cx = target.getX();
         double cy = target.getY() + target.getHeight() * 0.6;
         double cz = target.getZ();

         for (int i = 0; i < count; i++) {
            spawn(
               world,
               type,
               cx + (r.nextDouble() - 0.5) * target.getWidth(),
               cy + (r.nextDouble() - 0.5) * target.getHeight() * 0.6,
               cz + (r.nextDouble() - 0.5) * target.getWidth(),
               (r.nextDouble() - 0.5) * 2.0 * speed,
               r.nextDouble() * speed * 1.4,
               (r.nextDouble() - 0.5) * 2.0 * speed
            );
         }
      }
   }

   private static void sphere(LivingEntity target, ParticleEffect type, int count, double speed) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         double cy = target.getBodyY(0.5);

         for (int i = 0; i < count; i++) {
            double u = rnd().nextDouble() * 2.0 - 1.0;
            double th = rnd().nextDouble() * Math.PI * 2.0;
            double rr = Math.sqrt(1.0 - u * u);
            double dx = rr * Math.cos(th);
            double dz = rr * Math.sin(th);
            spawn(world, type, target.getX(), cy, target.getZ(), dx * speed, u * speed, dz * speed);
         }
      }
   }

   private static void ring(LivingEntity target, ParticleEffect type, int count, double radius, double heightFrac) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         double y = target.getBodyY(heightFrac);

         for (int i = 0; i < count; i++) {
            double a = (Math.PI * 2) * i / count;
            double dx = Math.cos(a);
            double dz = Math.sin(a);
            spawn(world, type, target.getX() + dx * radius, y, target.getZ() + dz * radius, dx * 0.05, 0.02, dz * 0.05);
         }
      }
   }

   private static void column(LivingEntity target, ParticleEffect type, int count, double height) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         for (int i = 0; i < count; i++) {
            double h = rnd().nextDouble() * height;
            double a = rnd().nextDouble() * Math.PI * 2.0;
            double r = 0.25 + rnd().nextDouble() * 0.2;
            spawn(world, type, target.getX() + Math.cos(a) * r, target.getY() + h, target.getZ() + Math.sin(a) * r, 0.0, 0.05, 0.0);
         }
      }
   }

   private static void spiral(LivingEntity target, ParticleEffect type, float k) {
      ClientWorld world = MinecraftClient.getInstance().world;
      if (world != null) {
         int count = n(48, k);
         double height = Math.max(1.5, target.getHeight() * 1.4);

         for (int i = 0; i < count; i++) {
            double t = (double)i / count;

            for (int s = 0; s < 2; s++) {
               double a = t * Math.PI * 6.0 + s * Math.PI;
               double r = 0.7 * (1.0 - t * 0.5);
               spawn(world, type, target.getX() + Math.cos(a) * r, target.getY() + t * height, target.getZ() + Math.sin(a) * r, 0.0, 0.03, 0.0);
            }
         }
      }
   }

   @Override
   public void onTick(MinecraftClient mc) {
      particlesThisTick = 0;
      maxParticles = this.particleBudget.getInt();
      if (mc.world != this.effectWorld || mc.world == null) {
         this.flights.clear();
         this.shahedFlights.clear();
         this.israelFlights.clear();
         CustomEffectsRenderer.clear();
         NuclearExplosion3D.clear();
         this.bannerTime = 0L;
      }

      this.effectWorld = mc.world;
      Iterator<DroneKillFlight> iter = this.flights.iterator();

      while (iter.hasNext()) {
         DroneKillFlight flight = iter.next();
         if (flight.tick()) {
            CustomEffectsRenderer.spawnDroneExplosion(flight.impact(), flight.strength());
            this.sound(flight.impact(), (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.78F, 1.15F);
         } else if (flight.justLaunched()) {
            this.sound(flight.impact(), SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.55F, 1.5F);
         }
         if (flight.isDone()) {
            iter.remove();
         }
      }

      Iterator<ShahedKillFlight> sIter = this.shahedFlights.iterator();
      while (sIter.hasNext()) {
         ShahedKillFlight sf = sIter.next();
         if (sf.tick()) {
            CustomEffectsRenderer.spawnDroneExplosion(sf.impact(), sf.strength() * 1.45F);
            if (this.killSound.on()) {
               KillFxAudio.play("shahed_boom", this.effectVolume.getFloat() / 100.0F, 1.65F);
            }
            this.sound(sf.impact(), (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.6F, 0.78F);
         }
         if (sf.isDone()) {
            sIter.remove();
         }
      }

      Iterator<IsraelDropKillFlight> iIter = this.israelFlights.iterator();
      while (iIter.hasNext()) {
         IsraelDropKillFlight inf = iIter.next();
         if (inf.tick()) {
            NuclearExplosion3D.spawn(inf.impact(), inf.strength());
            if (this.killSound.on()) {
               KillFxAudio.play("nuke_boom", this.effectVolume.getFloat() / 100.0F, 1.75F);
            }
            this.sound(inf.impact(), (SoundEvent)SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.8F, 0.52F);
         }
         if (inf.isDone()) {
            iIter.remove();
         }
      }
   }

   @Override
   protected void onDisable() {
      this.flights.clear();
      this.shahedFlights.clear();
      this.israelFlights.clear();
      CustomEffectsRenderer.clear();
      NuclearExplosion3D.clear();
   }

   public void renderFlights(WorldRenderContext context) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if ((!this.flights.isEmpty() || !this.shahedFlights.isEmpty() || !this.israelFlights.isEmpty()) && mc.world == this.effectWorld) {
         float partial = mc.getRenderTickCounter().getTickProgress(false);

         for (DroneKillFlight flight : this.flights) {
            flight.render(context, partial);
         }
         for (ShahedKillFlight sf : this.shahedFlights) {
            sf.render(context, partial);
         }
         for (IsraelDropKillFlight inf : this.israelFlights) {
            inf.render(context, partial);
         }
      }
   }

   public void render(DrawContext ctx) {
      if (this.isEnabled() && this.killBanner.on()) {
         long since = System.currentTimeMillis() - this.bannerTime;
         if (since <= 2200L) {
            float in = Render.easeOut((float)since / 180.0F);
            float out = since > 1700L ? 1.0F - (float)(since - 1700L) / 500.0F : 1.0F;
            float a = Math.max(0.0F, Math.min(in, out));
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            int w = tr.getWidth(this.bannerText) + 16;
            int x = (ctx.getScaledWindowWidth() - w) / 2;
            int y = ctx.getScaledWindowHeight() / 2 + 22 + Math.round((1.0F - in) * 6.0F);
            Render.round(ctx, x, y, w, 16, Render.mulAlpha(-1610612736, a), 3);
            Render.round(ctx, x, y + 15, w, 1, Render.mulAlpha(Theme.accent, a), 0);
            ctx.drawText(tr, this.bannerText, x + 8, y + 4, Render.mulAlpha(Theme.TEXT, a), true);
         }
      }
   }
}
