package dev.starfall.client.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.Config;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MusicLibrary {
   private static final URI SPOTIFY = URI.create("https://open.spotify.com/");
   private static final String KIND = "(track|album|playlist|artist|show|episode)";
   private static final String ID = "([A-Za-z0-9]{22})";
   private static final Pattern SPOTIFY_URI = Pattern.compile("^spotify:(track|album|playlist|artist|show|episode):([A-Za-z0-9]{22})$");
   private static final Pattern SPOTIFY_PATH = Pattern.compile(
      "^/(?:intl-[a-zA-Z-]+/)?(?:embed/)?(track|album|playlist|artist|show|episode)/([A-Za-z0-9]{22})/?$"
   );
   private static final int CAPACITY = 60;
   private static final List<MusicLibrary.Entry> entries = new ArrayList<>();
   private static final List<MusicLibrary.Entry> view = Collections.unmodifiableList(entries);
   private static MusicLibrary.Entry selected;

   private MusicLibrary() {
   }

   public static List<MusicLibrary.Entry> entries() {
      return view;
   }

   public static MusicLibrary.Entry selected() {
      return selected;
   }

   public static URI spotifyHome() {
      return SPOTIFY;
   }

   public static boolean saveSpotify(String name, String link) {
      URI uri = spotifyLink(link);
      if (uri == null) {
         return false;
      } else {
         String clean = name.strip();
         return save(new MusicLibrary.Entry(clean.isEmpty() ? "Spotify" : clean, uri));
      }
   }

   public static boolean saveFile(Path file) {
      if (!isWaveFile(file)) {
         return false;
      } else {
         String name = file.getFileName().toString();
         return save(new MusicLibrary.Entry(name.substring(0, name.length() - 4), file.toAbsolutePath().normalize().toUri()));
      }
   }

   private static boolean isWaveFile(Path file) {
      return file.getFileName() != null && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav");
   }

   private static boolean save(MusicLibrary.Entry value) {
      MusicLibrary.Entry old = find(value.source);
      if (old != null) {
         entries.set(entries.indexOf(old), value);
         if (selected == old) {
            selected = value;
         }
      } else {
         if (entries.size() >= 60) {
            return false;
         }

         entries.add(value);
      }

      Config.save();
      return true;
   }

   public static void select(MusicLibrary.Entry value) {
      selected = value;
      Config.save();
   }

   public static void remove(MusicLibrary.Entry value) {
      if (entries.remove(value)) {
         if (value.equals(selected)) {
            LocalMusic.stop();
            selected = null;
         }

         Config.save();
      }
   }

   private static MusicLibrary.Entry find(URI source) {
      for (MusicLibrary.Entry entry : entries) {
         if (entry.source.equals(source)) {
            return entry;
         }
      }

      return null;
   }

   public static URI spotifyLink(String raw) {
      String link = raw.strip();
      Matcher uri = SPOTIFY_URI.matcher(link);
      if (uri.matches()) {
         return SPOTIFY.resolve(uri.group(1) + "/" + uri.group(2));
      } else {
         try {
            URI url = URI.create(link);
            if ("https".equalsIgnoreCase(url.getScheme())
               && "open.spotify.com".equalsIgnoreCase(url.getHost())
               && url.getRawUserInfo() == null
               && (url.getPort() == -1 || url.getPort() == 443)) {
               Matcher path = SPOTIFY_PATH.matcher(url.getRawPath());
               return path.matches() ? SPOTIFY.resolve(path.group(1) + "/" + path.group(2)) : null;
            } else {
               return null;
            }
         } catch (IllegalArgumentException var5) {
            return null;
         }
      }
   }

   public static JsonObject toJson() {
      JsonObject result = new JsonObject();
      JsonArray all = new JsonArray();

      for (MusicLibrary.Entry entry : entries) {
         JsonObject item = new JsonObject();
         item.addProperty("name", entry.name);
         item.addProperty("source", entry.source.toString());
         all.add(item);
      }

      result.add("library", all);
      if (selected != null) {
         result.addProperty("selected", selected.source.toString());
      }

      return result;
   }

   public static void fromJson(JsonElement data) {
      entries.clear();
      selected = null;
      if (data != null && data.isJsonObject()) {
         JsonObject object = data.getAsJsonObject();
         JsonElement all = object.get("library");
         if (all != null && all.isJsonArray()) {
            for (JsonElement value : all.getAsJsonArray()) {
               if (entries.size() >= 60) {
                  break;
               }

               if (value.isJsonObject()) {
                  try {
                     JsonObject item = value.getAsJsonObject();
                     String name = item.get("name").getAsString();
                     URI uri = URI.create(item.get("source").getAsString());
                     if ("file".equals(uri.getScheme())) {
                        if (!isWaveFile(Path.of(uri))) {
                           continue;
                        }
                     } else {
                        uri = spotifyLink(uri.toString());
                     }

                     if (uri != null && find(uri) == null) {
                        entries.add(new MusicLibrary.Entry(name, uri));
                     }
                  } catch (IllegalStateException | NullPointerException | IllegalArgumentException var9) {
                  }
               }
            }
         }

         try {
            if (object.has("selected")) {
               selected = find(URI.create(object.get("selected").getAsString()));
            }
         } catch (IllegalStateException | IllegalArgumentException var8) {
         }
      }
   }

   public record Entry(String name, URI source) {
      public boolean local() {
         return "file".equals(this.source.getScheme());
      }
   }
}
