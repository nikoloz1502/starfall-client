package dev.starfall.client.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.MinecraftClient;

public final class L {
   private static final Map<String, String> EN = load("starfall_en.json");
   private static final Map<String, Map<String, String>> EXTRA = Map.of(
      "uk", load("starfall_uk.json"), "es", load("starfall_es.json"), "de", load("starfall_de.json"), "fr", load("starfall_fr.json"),
      "pt", load("starfall_pt.json"), "pl", load("starfall_pl.json"), "tr", load("starfall_tr.json"));

   private L() {
   }

   private static Map<String, String> load(String file) {
      Map<String, String> translations = new HashMap<>();

      try {
         label63: {
            Map var9;
            try (InputStream in = L.class.getResourceAsStream("/assets/starfall/lang/" + file)) {
               if (in != null) {
                  JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

                  for (Entry<String, JsonElement> e : o.entrySet()) {
                     translations.put(e.getKey(), e.getValue().getAsString());
                  }
                  break label63;
               }

               var9 = Map.of();
            }

            return var9;
         }
      } catch (Exception var8) {
         StarfallClient.LOG.warn("Could not load {}: {}", file, var8.toString());
      }

      return Map.copyOf(translations);
   }

   public static String code() {
      if (ModuleManager.INTERFACE == null) {
         return "ru";
      } else {
         String selected = switch (ModuleManager.INTERFACE.language.get()) {
            case 1 -> "ru";
            case 2 -> "en";
            case 3 -> "es";
            case 4 -> "uk";
            case 5 -> "de";
            case 6 -> "fr";
            case 7 -> "pt";
            case 8 -> "pl";
            case 9 -> "tr";
            default -> null;
         };
         if (selected != null) {
            return selected;
         } else {
            MinecraftClient mc = MinecraftClient.getInstance();
            String locale = mc != null && mc.options != null ? mc.options.language : "ru_ru";
            String language = locale.split("_", 2)[0];
            if (!language.equals("be") && !language.equals("kk")) {
               return !language.equals("ru") && !EXTRA.containsKey(language) ? "en" : language;
            } else {
               return "ru";
            }
         }
      }
   }

   public static String t(String ru) {
      if (ru != null && !ru.isEmpty()) {
         String code = code();
         if (code.equals("ru")) {
            return ru;
         } else {
            Map<String, String> table = EXTRA.getOrDefault(code, Map.of());
            String direct = table.get(ru);
            if (direct != null) {
               return direct;
            } else {
               String en = EN.get(ru);
               if (en != null) {
                  return table.getOrDefault(en, en);
               } else {
                  int i = ru.indexOf(": ");
                  return i > 0 ? t(ru.substring(0, i)) + ": " + t(ru.substring(i + 2)) : ru;
               }
            }
         }
      } else {
         return ru;
      }
   }
}
