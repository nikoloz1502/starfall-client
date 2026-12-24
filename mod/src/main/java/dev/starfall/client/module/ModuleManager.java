package dev.starfall.client.module;

import dev.starfall.client.module.client.InterfaceModule;
import dev.starfall.client.module.combat.DamageNumbersModule;
import dev.starfall.client.module.combat.HitColorModule;
import dev.starfall.client.module.combat.HitboxModule;
import dev.starfall.client.module.combat.HitmarkerModule;
import dev.starfall.client.module.combat.KillEffectsModule;
import dev.starfall.client.module.combat.TargetHudModule;
import dev.starfall.client.module.game.CrosshairModule;
import dev.starfall.client.module.game.FreelookModule;
import dev.starfall.client.module.game.FullbrightModule;
import dev.starfall.client.module.game.HandModule;
import dev.starfall.client.module.game.MarkersModule;
import dev.starfall.client.module.game.OptimizationModule;
import dev.starfall.client.module.game.ReplayModule;
import dev.starfall.client.module.game.SkyModule;
import dev.starfall.client.module.game.ToggleSprintModule;
import dev.starfall.client.module.game.VoiceModule;
import dev.starfall.client.module.game.ZoomModule;
import dev.starfall.client.module.hud.ArmorModule;
import dev.starfall.client.module.hud.ClockModule;
import dev.starfall.client.module.hud.CoordinatesModule;
import dev.starfall.client.module.hud.CpsModule;
import dev.starfall.client.module.hud.DynamicIslandModule;
import dev.starfall.client.module.hud.FpsModule;
import dev.starfall.client.module.hud.KeystrokesModule;
import dev.starfall.client.module.hud.MusicHudModule;
import dev.starfall.client.module.hud.PingModule;
import dev.starfall.client.module.hud.PotionsModule;
import dev.starfall.client.module.hud.SaturationModule;
import dev.starfall.client.module.hud.SpeedModule;
import dev.starfall.client.module.hud.SurvivalHud;
import dev.starfall.client.module.visual.BlockOutlineModule;
import dev.starfall.client.module.visual.CameraShakeModule;
import dev.starfall.client.module.visual.ColorGradeModule;
import dev.starfall.client.module.visual.CosmeticsModule;
import dev.starfall.client.module.visual.NametagsModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ModuleManager {
   private static final List<Module> MODULES = new ArrayList<>();
   private static final List<HudModule> HUD = new ArrayList<>();
   public static final FpsModule FPS = add(new FpsModule());
   public static final CpsModule CPS = add(new CpsModule());
   public static final PingModule PING = add(new PingModule());
   public static final ClockModule CLOCK = add(new ClockModule());
   public static final SpeedModule SPEED = add(new SpeedModule());
   public static final CoordinatesModule COORDS = add(new CoordinatesModule());
   public static final ArmorModule ARMOR = add(new ArmorModule());
   public static final PotionsModule POTIONS = add(new PotionsModule());
   public static final KeystrokesModule KEYSTROKES = add(new KeystrokesModule());
   public static final SaturationModule SATURATION = add(new SaturationModule());
   public static final SurvivalHud.Inventory INVENTORY_HUD = add(new SurvivalHud.Inventory());
   public static final SurvivalHud.Direction DIRECTION_HUD = add(new SurvivalHud.Direction());
   public static final SurvivalHud.Days DAY_COUNTER = add(new SurvivalHud.Days());
   public static final SurvivalHud.Supplies ITEM_COUNTER = add(new SurvivalHud.Supplies());
   public static final TargetHudModule TARGET_HUD = add(new TargetHudModule());
   public static final MusicHudModule MUSIC_HUD = add(new MusicHudModule());
   public static final DynamicIslandModule DYNAMIC_ISLAND = add(new DynamicIslandModule(HUD));
   public static final HitmarkerModule HITMARKERS = add(new HitmarkerModule());
   public static final KillEffectsModule KILL_EFFECTS = add(new KillEffectsModule());
   public static final DamageNumbersModule DAMAGE_NUMBERS = add(new DamageNumbersModule());
   public static final HitColorModule HIT_COLOR = add(new HitColorModule());
   public static final HitboxModule HITBOX = add(new HitboxModule());
   public static final dev.starfall.client.module.combat.PvpLayoutModule PVP_LAYOUT = add(new dev.starfall.client.module.combat.PvpLayoutModule());
   public static final ToggleSprintModule SPRINT = add(new ToggleSprintModule());
   public static final ZoomModule ZOOM = add(new ZoomModule());
   public static final FreelookModule FREELOOK = add(new FreelookModule());
   public static final ReplayModule REPLAY = add(new ReplayModule());
   public static final MarkersModule MARKERS = add(new MarkersModule());
   public static final dev.starfall.client.module.game.WaypointsModule WAYPOINTS = add(new dev.starfall.client.module.game.WaypointsModule());
   public static final VoiceModule VOICE = add(new VoiceModule());
   public static final FullbrightModule FULLBRIGHT = add(new FullbrightModule());
   public static final CrosshairModule CROSSHAIR = add(new CrosshairModule());
   public static final HandModule HANDS = add(new HandModule());
   public static final SkyModule SKY = add(new SkyModule());
   public static final dev.starfall.client.module.visual.VanillaShaderModule VANILLA_SHADER = add(new dev.starfall.client.module.visual.VanillaShaderModule());
   public static final BlockOutlineModule BLOCK_OUTLINE = add(new BlockOutlineModule());
   public static final ColorGradeModule COLOR_GRADE = add(new ColorGradeModule());
   public static final dev.starfall.client.module.visual.MotionBlurModule MOTION_BLUR = add(new dev.starfall.client.module.visual.MotionBlurModule());
   public static final CameraShakeModule CAMERA_SHAKE = add(new CameraShakeModule());
   public static final CosmeticsModule COSMETICS = add(new CosmeticsModule());
   public static final dev.starfall.client.module.visual.EmotesModule EMOTES = add(new dev.starfall.client.module.visual.EmotesModule());
   public static final dev.starfall.client.module.visual.SkinsModule SKINS = add(new dev.starfall.client.module.visual.SkinsModule());
   public static final dev.starfall.client.module.visual.GlintModule GLINT = add(new dev.starfall.client.module.visual.GlintModule());
   public static final dev.starfall.client.module.visual.CompanionModule COMPANION = add(new dev.starfall.client.module.visual.CompanionModule());
   public static final dev.starfall.client.module.visual.ScreenPetModule SCREEN_PET = add(new dev.starfall.client.module.visual.ScreenPetModule());
   public static final dev.starfall.client.module.visual.ItemPhysicsModule ITEM_PHYSICS = add(new dev.starfall.client.module.visual.ItemPhysicsModule());
   public static final dev.starfall.client.module.visual.WorldMenu3DModule WORLD_MENU_3D = add(new dev.starfall.client.module.visual.WorldMenu3DModule());
   public static final NametagsModule NAMETAGS = add(new NametagsModule());
   public static final OptimizationModule OPTIMIZE = add(new OptimizationModule());
   public static final dev.starfall.client.module.game.DiscordRpcModule DISCORD_RPC = add(new dev.starfall.client.module.game.DiscordRpcModule());
   public static final InterfaceModule INTERFACE = add(new InterfaceModule());

   private ModuleManager() {
   }

   private static <M extends Module> M add(M module) {
      MODULES.add(module);
      if (module instanceof HudModule hud) {
         HUD.add(hud);
      }

      return module;
   }

   public static List<Module> all() {
      return Collections.unmodifiableList(MODULES);
   }

   public static List<HudModule> hud() {
      return Collections.unmodifiableList(HUD);
   }
}
