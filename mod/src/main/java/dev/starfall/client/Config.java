package dev.starfall.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.gui.games.GameScreen;
import dev.starfall.client.hotkeys.Hotkeys;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.music.MusicLibrary;
import dev.starfall.client.social.Friends;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall.json");
   private static final Path LEGACY = FabricLoader.getInstance().getConfigDir().resolve("novaclient.json");

   private Config() {
   }

   public static JsonObject exportProfileJson() {
      JsonObject root = new JsonObject();
      JsonObject modules = new JsonObject();
      for (Module m : ModuleManager.all()) {
         modules.add(m.id, m.toJson());
      }
      root.add("modules", modules);
      root.add("hotkeys", Hotkeys.toJson());
      return root;
   }

   public static void importProfileJson(JsonObject root) {
      if (root == null) return;
      JsonObject modules = root.has("modules") && root.get("modules").isJsonObject() ? root.getAsJsonObject("modules") : root;
      for (Module m : ModuleManager.all()) {
         if (modules.has(m.id) && modules.get(m.id).isJsonObject()) {
            m.fromJson(modules.getAsJsonObject(m.id));
         }
      }
      if (root.has("hotkeys")) {
         Hotkeys.fromJson(root.get("hotkeys"));
      }
      dev.starfall.client.util.Theme.update();
   }

   public static void load() {
      Path source = Files.exists(FILE) ? FILE : (Files.exists(LEGACY) ? LEGACY : null);
      if (source != null) {
         try (Reader r = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : new JsonObject();

            for (Module m : ModuleManager.all()) {
               if (modules.has(m.id)) {
                  m.fromJson(modules.getAsJsonObject(m.id));
               }
            }

            if (!modules.has(ModuleManager.INTERFACE.id) && root.has("accent")) {
               ModuleManager.INTERFACE.accent.set(root.get("accent").getAsInt() | 0xFF000000);
            }

            Hotkeys.fromJson(root.get("hotkeys"));
            Friends.fromJson(root.get("friends"));
            GameScreen.loadScores(root.get("scores"));
            MusicLibrary.fromJson(root.get("music"));
            if (source == LEGACY) {
               StarfallClient.LOG.info("Imported settings from {}", LEGACY.getFileName());
            }
         } catch (Exception var8) {
            StarfallClient.LOG.warn("Could not read {}: {}", source, var8.toString());
         }
      }
   }

   public static void save() {
      JsonObject root = new JsonObject();
      JsonObject modules = new JsonObject();

      for (Module m : ModuleManager.all()) {
         modules.add(m.id, m.toJson());
      }

      root.add("modules", modules);
      root.add("hotkeys", Hotkeys.toJson());
      root.add("friends", Friends.toJson());
      root.add("scores", GameScreen.scoresJson());
      root.add("music", MusicLibrary.toJson());

      try {
         Files.createDirectories(FILE.getParent());

         try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
            GSON.toJson(root, w);
         }
      } catch (Exception var7) {
         StarfallClient.LOG.warn("Could not save {}: {}", FILE, var7.toString());
      }
   }
}
