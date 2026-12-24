package dev.starfall.client;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.cosmetics.CosmeticsFeature;
import dev.starfall.client.gui.HotbarTheme;
import dev.starfall.client.gui.HudEditorScreen;
import dev.starfall.client.gui.MusicScreen;
import dev.starfall.client.gui.ResourcePackCatalogScreen;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.hotkeys.Hotkeys;
import dev.starfall.client.markers.Markers;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.music.LocalMusic;
import dev.starfall.client.render.WorldOverlays;
import dev.starfall.client.replay.Replay;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.Net;
import dev.starfall.client.social.Presence;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.Theme;
import dev.starfall.client.voice.VoiceState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.KeyBinding.Category;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil.Type;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StarfallClient implements ClientModInitializer {
   public static final String MOD_ID = "starfall";
   public static final Logger LOG = LoggerFactory.getLogger("Starfall");
   public static KeyBinding menuKey;
   public static KeyBinding musicKey;
   public static KeyBinding emoteKey;
   public static final String VERSION = FabricLoader.getInstance()
      .getModContainer("starfall")
      .map(c -> c.getMetadata().getVersion().getFriendlyString())
      .orElse("?");

   public void onInitializeClient() {
      Category category = Category.create(Identifier.of("starfall", "main"));
      menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.menu", Type.KEYSYM, 344, category));
      musicKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.music", Type.KEYSYM, 296, category));
      emoteKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.emotes", Type.KEYSYM, 66, category));
      ModuleManager.ZOOM.keyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.zoom", Type.KEYSYM, 67, category));
      Markers.key = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.marker", Type.MOUSE, 2, category));
      ModuleManager.MARKERS.keyBinding = Markers.key;
      dev.starfall.client.waypoints.Waypoints.key = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.waypoint", Type.KEYSYM, -1, category));
      ModuleManager.FREELOOK.keyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.freelook", Type.KEYSYM, 342, category));
      ModuleManager.REPLAY.keyBinding = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.starfall.replay_clip", Type.KEYSYM, 297, category));
      Config.load();
      ConfigProfiles.init();
      dev.starfall.client.render.VanillaShaderPackInstaller.ensureInstalledQuietly();
      CombatTracker.register();
      WorldOverlays.register();
      HotbarTheme.register();
      dev.starfall.client.module.hud.SaturationModule.registerTooltips();
      Net.register();
      dev.starfall.client.waypoints.GpsCommand.register();
      ClientTickEvents.START_CLIENT_TICK.register(Markers::startTick);
      ClientTickEvents.END_CLIENT_TICK.register(dev.starfall.client.waypoints.Waypoints::tick);
      ClientTickEvents.END_CLIENT_TICK.register(dev.starfall.client.skins.SkinEffects::tick);
      ClientTickEvents.END_CLIENT_TICK.register(dev.starfall.client.skins.TotemSkin::tick);
      ClientTickEvents.END_CLIENT_TICK.register(dev.starfall.client.skins.CustomShieldSkin::tick);
      ClientTickEvents.END_CLIENT_TICK.register(dev.starfall.client.render.CompanionRenderer::tick);
      LivingEntityFeatureRendererRegistrationCallback.EVENT.register((LivingEntityFeatureRendererRegistrationCallback)(type, renderer, helper, ctx) -> {
         if (renderer instanceof PlayerEntityRenderer<?> pr) {
            CosmeticsFeature feature = new CosmeticsFeature(pr);
            helper.register(feature);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         while (menuKey.wasPressed()) {
            if (mc.currentScreen == null) {
               if (mc.world != null && ModuleManager.INTERFACE.menu3dEnabled.on() && ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.isEnabled()) {
                  dev.starfall.client.render.WorldMenu3D.toggle(mc);
               } else {
                  mc.setScreen(new StarfallScreen(null));
               }
            }
         }

         while (musicKey.wasPressed()) {
            if (mc.currentScreen == null) {
               mc.setScreen(new MusicScreen(null));
            }
         }

         while (emoteKey.wasPressed()) {
            if (mc.currentScreen == null) {
               mc.setScreen(new dev.starfall.client.emotes.EmoteScreen(null));
            }
         }

         for (Module m : ModuleManager.all()) {
            m.onTick(mc);
         }

         CombatTracker.tick(mc);
         Hotkeys.tick(mc);
         Replay.tick(mc);
         Friends.tick(mc);
         Presence.tick(mc);
         dev.starfall.client.render.WorldMenu3D.tick(mc);
         Cosmetics.tick(mc);
         LauncherProfile.tick(mc);
         VoiceState.tick(mc);
         dev.starfall.client.social.DiscordRpc.tick(mc);
         Theme.update();
      });
      HudElementRegistry.addLast(Identifier.of("starfall", "hud"), StarfallClient::renderHud);
      HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (ctx, tick) -> {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (ModuleManager.CROSSHAIR.isEnabled()) {
            if (ModuleManager.CROSSHAIR.shouldDraw(mc)) {
               ModuleManager.CROSSHAIR.render(ctx);
            }
         } else {
            vanilla.render(ctx, tick);
         }
      });
      HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, vanilla -> (ctx, tick) -> {
         if (!ModuleManager.POTIONS.hideVanillaIcons()) {
            vanilla.render(ctx, tick);
         }
      });
      ScreenEvents.AFTER_INIT
         .register(
            (AfterInit)(client, screen, width, height) -> {
               if ((screen instanceof TitleScreen || screen instanceof GameMenuScreen) && ModuleManager.INTERFACE.titleButton.on()) {
                  Screens.getButtons(screen)
                     .add(ButtonWidget.builder(Text.literal("✦ Starfall"), b -> client.setScreen(new StarfallScreen(screen))).dimensions(4, 4, 74, 20).build());
               }
               if (screen instanceof TitleScreen) {
                  String accTxt = "👤 " + dev.starfall.client.account.AccountSwitcher.currentName();
                  int accW = Math.max(88, Math.min(156, client.textRenderer.getWidth(accTxt) + 18));
                  Screens.getButtons(screen)
                     .add(
                        ButtonWidget.builder(
                              Text.literal(accTxt),
                              b -> client.setScreen(new dev.starfall.client.gui.AccountSwitchScreen(screen))
                           )
                           .dimensions(82, 4, accW, 20)
                           .build()
                     );
                  int unr = Friends.totalUnread();
                  String chatTxt = "💬 " + dev.starfall.client.util.L.t("Чат") + (unr > 0 ? " (" + unr + ")" : "");
                  int chatW = Math.max(66, client.textRenderer.getWidth(chatTxt) + 16);
                  Screens.getButtons(screen)
                     .add(
                        ButtonWidget.builder(
                              Text.literal(chatTxt),
                              b -> client.setScreen(new dev.starfall.client.social.FriendsScreen(screen))
                           )
                           .dimensions(86 + accW, 4, chatW, 20)
                           .build()
                     );
               }
               if (screen instanceof PackScreen) {
                  Screens.getButtons(screen)
                     .add(
                        ButtonWidget.builder(
                              Text.literal("✦ " + dev.starfall.client.util.L.t("Каталог (MR / CF)")),
                              b -> client.setScreen(new ResourcePackCatalogScreen(screen))
                           )
                           .dimensions(width - 148, 6, 142, 20)
                           .build()
                     );
               }
               ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> dev.starfall.client.render.ScreenPetRenderer.render(ctx, true));
            }
         );
      ClientLifecycleEvents.CLIENT_STARTED.register(LauncherProfile::init);
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)client -> {
         LocalMusic.stop();
         dev.starfall.client.render.CompanionAnthemAudio.stop();
         dev.starfall.client.social.GlobalChat.stop();
         Config.save();
      });
      DevSelfTest.register();
      LOG.info("Starfall " + VERSION + " loaded: {} modules, menu on Right Shift", ModuleManager.all().size());
   }

   private static void renderHud(DrawContext ctx, RenderTickCounter tick) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (!mc.options.hudHidden && !(mc.currentScreen instanceof HudEditorScreen)) {
         HudModule islandWidget = ModuleManager.DYNAMIC_ISLAND.render(ctx);

         for (HudModule m : ModuleManager.hud()) {
            if (m != islandWidget && m.isEnabled() && m.shouldRender()) {
               m.renderAt(ctx, false);
            }
         }
         if (mc.currentScreen == null) {
            dev.starfall.client.render.ScreenPetRenderer.render(ctx, false);
         }

         ModuleManager.SATURATION.renderOverlay(ctx);
         ModuleManager.HITMARKERS.render(ctx);
         ModuleManager.KILL_EFFECTS.render(ctx);
         ModuleManager.DAMAGE_NUMBERS.render(ctx);
         dev.starfall.client.waypoints.Waypoints.render(ctx);
         Markers.render(ctx);
         Toasts.render(ctx);
      }
   }
}
