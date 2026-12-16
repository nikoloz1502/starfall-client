package dev.starfall.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Named configuration profiles stored under config/starfall/configs/*.json.
 * Lets players create, switch, update, duplicate, delete, and share configs in one click.
 */
public final class ConfigProfiles {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("configs");
   private static final Path ACTIVE_FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("active-config.txt");
   private static String activeName = "По умолчанию";

   private ConfigProfiles() {
   }

   public static void init() {
      try {
         Files.createDirectories(DIR);
         if (Files.exists(ACTIVE_FILE)) {
            String saved = Files.readString(ACTIVE_FILE, StandardCharsets.UTF_8).trim();
            if (!saved.isEmpty()) activeName = saved;
         }
         List<String> existing = list();
         if (existing.isEmpty()) {
            // Seed starter profiles: user's current setup + 3 ready-made presets
            saveCurrent("По умолчанию");
            seedPresetPvp();
            seedPresetCinematic();
            seedPresetFps();
            setActive("По умолчанию");
         } else if (!existing.contains(activeName)) {
            setActive(existing.get(0));
         }
      } catch (Exception e) {
         StarfallClient.LOG.warn("Starfall: could not initialize config profiles: {}", e.toString());
      }
   }

   public static String active() {
      return activeName;
   }

   public static List<String> list() {
      List<String> names = new ArrayList<>();
      try {
         Files.createDirectories(DIR);
         try (Stream<Path> s = Files.list(DIR)) {
            s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
             .forEach(p -> {
                String fn = p.getFileName().toString();
                names.add(fn.substring(0, fn.length() - 5));
             });
         }
      } catch (Exception ignored) {
      }
      names.sort(Comparator.comparing((String n) -> !n.equals(activeName))
         .thenComparing(n -> !n.equals("По умолчанию"))
         .thenComparing(String.CASE_INSENSITIVE_ORDER));
      return names;
   }

   public static String sanitize(String raw) {
      if (raw == null) return "";
      String s = raw.trim().replaceAll("[\\\\/:*?\"<>|]+", " ").replaceAll("\\s+", " ").trim();
      if (s.length() > 32) s = s.substring(0, 32).trim();
      return s;
   }

   public static String create(String rawName) {
      String base = sanitize(rawName);
      if (base.isEmpty()) base = "Конфиг " + (list().size() + 1);
      String name = uniqueName(base);
      saveCurrent(name);
      setActive(name);
      Toasts.push(L.t("Конфиги"), L.t("Создан: ") + name);
      return name;
   }

   public static boolean saveCurrent(String name) {
      String clean = sanitize(name);
      if (clean.isEmpty()) return false;
      try {
         Files.createDirectories(DIR);
         JsonObject json = Config.exportProfileJson();
         try (Writer w = Files.newBufferedWriter(fileOf(clean), StandardCharsets.UTF_8)) {
            GSON.toJson(json, w);
         }
         return true;
      } catch (Exception e) {
         StarfallClient.LOG.warn("Starfall: failed to save config '{}': {}", clean, e.toString());
         return false;
      }
   }

   public static boolean load(String name) {
      Path f = fileOf(name);
      if (!Files.exists(f)) return false;
      try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
         JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
         Config.importProfileJson(root);
         Config.save();
         setActive(name);
         Toasts.push(L.t("Конфиги"), L.t("Загружен: ") + name);
         return true;
      } catch (Exception e) {
         StarfallClient.LOG.warn("Starfall: failed to load config '{}': {}", name, e.toString());
         Toasts.push(L.t("Ошибка"), L.t("Не удалось загрузить конфиг"));
         return false;
      }
   }

   public static String duplicate(String name) {
      Path src = fileOf(name);
      if (!Files.exists(src)) return null;
      String copy = uniqueName(name + " (копия)");
      try {
         Files.copy(src, fileOf(copy));
         Toasts.push(L.t("Конфиги"), L.t("Создана копия: ") + copy);
         return copy;
      } catch (Exception e) {
         return null;
      }
   }

   public static boolean delete(String name) {
      List<String> all = list();
      if (all.size() <= 1) {
         Toasts.push(L.t("Конфиги"), L.t("Нельзя удалить последний конфиг"));
         return false;
      }
      try {
         Files.deleteIfExists(fileOf(name));
         if (name.equals(activeName)) {
            List<String> rem = list();
            if (!rem.isEmpty()) setActive(rem.get(0));
         }
         Toasts.push(L.t("Конфиги"), L.t("Удалён: ") + name);
         return true;
      } catch (Exception e) {
         return false;
      }
   }

   public static String exportToString() {
      return GSON.toJson(Config.exportProfileJson());
   }

   public static String importFromString(String rawName, String jsonText) {
      try {
         JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
         if (!root.has("modules") && !root.has("interface")) {
            Toasts.push(L.t("Импорт"), L.t("В буфере не конфиг Starfall"));
            return null;
         }
         String base = sanitize(rawName);
         if (base.isEmpty()) base = "Импорт " + (list().size() + 1);
         String name = uniqueName(base);
         Files.createDirectories(DIR);
         try (Writer w = Files.newBufferedWriter(fileOf(name), StandardCharsets.UTF_8)) {
            GSON.toJson(root, w);
         }
         Config.importProfileJson(root);
         Config.save();
         setActive(name);
         Toasts.push(L.t("Импорт"), L.t("Загружен конфиг: ") + name);
         return name;
      } catch (Exception e) {
         Toasts.push(L.t("Импорт"), L.t("Неверный JSON в буфере обмена"));
         return null;
      }
   }

   private static void setActive(String name) {
      activeName = name;
      try {
         Files.createDirectories(ACTIVE_FILE.getParent());
         Files.writeString(ACTIVE_FILE, name, StandardCharsets.UTF_8);
      } catch (Exception ignored) {
      }
   }

   private static String uniqueName(String base) {
      String candidate = base;
      int n = 2;
      while (Files.exists(fileOf(candidate))) {
         candidate = base + " " + n++;
      }
      return candidate;
   }

   private static Path fileOf(String name) {
      return DIR.resolve(name + ".json");
   }

   private static void writePreset(String name, java.util.function.Consumer<JsonObject> tweak) {
      JsonObject base = Config.exportProfileJson();
      tweak.accept(base);
      try (Writer w = Files.newBufferedWriter(fileOf(name), StandardCharsets.UTF_8)) {
         GSON.toJson(base, w);
      } catch (Exception ignored) {
      }
   }

   private static void enableMod(JsonObject root, String id, boolean on) {
      JsonObject mods = root.getAsJsonObject("modules");
      if (mods != null && mods.has(id) && mods.get(id).isJsonObject()) {
         mods.getAsJsonObject(id).addProperty("enabled", on);
      }
   }

   private static void seedPresetPvp() {
      writePreset("PvP", root -> {
         enableMod(root, ModuleManager.FPS.id, true);
         enableMod(root, ModuleManager.CPS.id, true);
         enableMod(root, ModuleManager.PING.id, true);
         enableMod(root, ModuleManager.KEYSTROKES.id, true);
         enableMod(root, ModuleManager.TARGET_HUD.id, true);
         enableMod(root, ModuleManager.ARMOR.id, true);
         enableMod(root, ModuleManager.POTIONS.id, true);
         enableMod(root, ModuleManager.SPRINT.id, true);
         enableMod(root, ModuleManager.HITBOX.id, true);
         enableMod(root, ModuleManager.HITMARKERS.id, true);
         enableMod(root, ModuleManager.FULLBRIGHT.id, true);
         enableMod(root, ModuleManager.BLOCK_OUTLINE.id, true);
      });
   }

   private static void seedPresetCinematic() {
      writePreset("Красивая графика", root -> {
         enableMod(root, ModuleManager.SKY.id, true);
         enableMod(root, ModuleManager.COSMETICS.id, true);
         enableMod(root, ModuleManager.COMPANION.id, true);
         enableMod(root, ModuleManager.GLINT.id, true);
         enableMod(root, ModuleManager.BLOCK_OUTLINE.id, true);
         enableMod(root, ModuleManager.COLOR_GRADE.id, true);
         enableMod(root, ModuleManager.HITBOX.id, false);
         enableMod(root, ModuleManager.KEYSTROKES.id, false);
      });
   }

   private static void seedPresetFps() {
      writePreset("FPS Буст", root -> {
         enableMod(root, ModuleManager.FPS.id, true);
         enableMod(root, ModuleManager.OPTIMIZE.id, true);
         enableMod(root, ModuleManager.COMPANION.id, false);
         enableMod(root, ModuleManager.SKY.id, false);
         enableMod(root, ModuleManager.COLOR_GRADE.id, false);
         enableMod(root, ModuleManager.CAMERA_SHAKE.id, false);
      });
   }
}
