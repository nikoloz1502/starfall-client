package dev.starfall.client.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.Config;
import dev.starfall.client.util.Theme;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Multi-platform Music Library supporting Spotify, SoundCloud, YouTube Music, and local WAV files.
 */
public final class MusicLibrary {
	public enum Service {
		SPOTIFY("Spotify", "SP", 0xFF1DB954),
		SOUNDCLOUD("SoundCloud", "SC", 0xFFFF5500),
		YOUTUBE_MUSIC("YT Music", "YT", 0xFFFF2244),
		LOCAL("WAV", "WAV", 0);

		public final String title;
		public final String tag;
		private final int fixedColor;

		Service(String title, String tag, int fixedColor) {
			this.title = title;
			this.tag = tag;
			this.fixedColor = fixedColor;
		}

		public int color() {
			return fixedColor == 0 ? Theme.accent : fixedColor;
		}
	}

	private static final URI SPOTIFY = URI.create("https://open.spotify.com/");
	private static final URI SOUNDCLOUD = URI.create("https://soundcloud.com/");
	private static final URI YOUTUBE_MUSIC = URI.create("https://music.youtube.com/");

	private static final Pattern SPOTIFY_URI = Pattern.compile("^spotify:(track|album|playlist|artist|show|episode):([A-Za-z0-9]{22})$");
	private static final Pattern SPOTIFY_PATH = Pattern.compile("^/(?:intl-[a-zA-Z-]+/)?(?:embed/)?(track|album|playlist|artist|show|episode)/([A-Za-z0-9]{22})/?$");
	private static final int CAPACITY = 80;

	private static final List<Entry> entries = new ArrayList<>();
	private static final List<Entry> view = Collections.unmodifiableList(entries);
	private static Entry selected;

	private MusicLibrary() {
	}

	public static List<Entry> entries() {
		return view;
	}

	public static Entry selected() {
		return selected;
	}

	public static URI spotifyHome() {
		return SPOTIFY;
	}

	public static URI soundCloudHome() {
		return SOUNDCLOUD;
	}

	public static URI youtubeMusicHome() {
		return YOUTUBE_MUSIC;
	}

	public static boolean saveSpotify(String name, String link) {
		return saveLink(name, link);
	}

	/** Saves any supported Spotify, SoundCloud, or YouTube Music URL. */
	public static boolean saveLink(String name, String link) {
		URI uri = parseLink(link);
		if (uri == null) return false;
		Service svc = detectService(uri);
		String clean = name == null ? "" : name.strip();
		if (clean.isEmpty()) clean = inferTitle(uri, svc);
		return save(new Entry(clean, uri));
	}

	public static boolean saveFile(Path file) {
		if (!isWaveFile(file)) return false;
		String name = file.getFileName().toString();
		return save(new Entry(name.substring(0, name.length() - 4), file.toAbsolutePath().normalize().toUri()));
	}

	private static boolean isWaveFile(Path file) {
		return file.getFileName() != null && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav");
	}

	private static boolean save(Entry value) {
		Entry old = find(value.source);
		if (old != null) {
			entries.set(entries.indexOf(old), value);
			if (selected == old) selected = value;
		} else {
			if (entries.size() >= CAPACITY) return false;
			entries.add(value);
		}
		Config.save();
		return true;
	}

	public static void select(Entry value) {
		selected = value;
		Config.save();
	}

	public static void remove(Entry value) {
		if (entries.remove(value)) {
			if (value.equals(selected)) {
				LocalMusic.stop();
				selected = null;
			}
			Config.save();
		}
	}

	private static Entry find(URI source) {
		for (Entry entry : entries) {
			if (entry.source.equals(source)) return entry;
		}
		return null;
	}

	public static Service detectService(URI uri) {
		if (uri == null) return Service.LOCAL;
		if ("file".equalsIgnoreCase(uri.getScheme())) return Service.LOCAL;
		String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
		if (host.endsWith("soundcloud.com")) return Service.SOUNDCLOUD;
		if (host.endsWith("youtube.com") || host.equals("youtu.be")) return Service.YOUTUBE_MUSIC;
		return Service.SPOTIFY;
	}

	private static String inferTitle(URI uri, Service svc) {
		String path = uri.getPath();
		if (svc == Service.SOUNDCLOUD && path != null && path.length() > 1) {
			String[] parts = path.split("/");
			String last = parts[parts.length - 1].replace('-', ' ').trim();
			if (!last.isEmpty()) return last;
		}
		return svc.title;
	}

	public static URI spotifyLink(String raw) {
		return parseLink(raw);
	}

	/** Validates and normalizes Spotify, SoundCloud, and YouTube / YouTube Music links. */
	public static URI parseLink(String raw) {
		if (raw == null) return null;
		String link = raw.strip();
		if (link.isEmpty()) return null;

		Matcher sp = SPOTIFY_URI.matcher(link);
		if (sp.matches()) {
			return SPOTIFY.resolve(sp.group(1) + "/" + sp.group(2));
		}
		try {
			URI url = URI.create(link);
			if (!"https".equalsIgnoreCase(url.getScheme()) && !"http".equalsIgnoreCase(url.getScheme())) return null;
			if (url.getRawUserInfo() != null) return null;
			String host = url.getHost();
			if (host == null) return null;
			String h = host.toLowerCase(Locale.ROOT);

			// 1. Spotify
			if (h.equals("open.spotify.com")) {
				Matcher path = SPOTIFY_PATH.matcher(url.getRawPath() == null ? "" : url.getRawPath());
				return path.matches() ? SPOTIFY.resolve(path.group(1) + "/" + path.group(2)) : null;
			}
			// 2. SoundCloud (soundcloud.com, m.soundcloud.com, on.soundcloud.com)
			if (h.equals("soundcloud.com") || h.equals("www.soundcloud.com") || h.equals("m.soundcloud.com") || h.equals("on.soundcloud.com")) {
				String p = url.getRawPath();
				return (p != null && p.length() > 1) ? URI.create("https://" + h + p) : null;
			}
			// 3. YouTube Music & YouTube (music.youtube.com, youtube.com, www.youtube.com, youtu.be)
			if (h.equals("music.youtube.com") || h.equals("youtube.com") || h.equals("www.youtube.com") || h.equals("m.youtube.com")) {
				String p = url.getRawPath() == null ? "" : url.getRawPath();
				String q = url.getRawQuery();
				if ((p.equals("/watch") || p.equals("/playlist") || p.startsWith("/channel/") || p.startsWith("/browse/"))
					&& (q != null || p.length() > 8)) {
					return URI.create("https://music.youtube.com" + p + (q != null ? "?" + q : ""));
				}
				return null;
			}
			if (h.equals("youtu.be")) {
				String p = url.getRawPath();
				if (p != null && p.length() > 2) {
					return URI.create("https://music.youtube.com/watch?v=" + p.substring(1));
				}
				return null;
			}
			return null;
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static JsonObject toJson() {
		JsonObject result = new JsonObject();
		JsonArray all = new JsonArray();
		for (Entry entry : entries) {
			JsonObject item = new JsonObject();
			item.addProperty("name", entry.name);
			item.addProperty("source", entry.source.toString());
			all.add(item);
		}
		result.add("library", all);
		if (selected != null) result.addProperty("selected", selected.source.toString());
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
					if (entries.size() >= CAPACITY) break;
					if (value.isJsonObject()) {
						try {
							JsonObject item = value.getAsJsonObject();
							String name = item.get("name").getAsString();
							URI uri = URI.create(item.get("source").getAsString());
							if ("file".equals(uri.getScheme())) {
								if (!isWaveFile(Path.of(uri))) continue;
							} else {
								uri = parseLink(uri.toString());
							}
							if (uri != null && find(uri) == null) {
								entries.add(new Entry(name, uri));
							}
						} catch (IllegalStateException | NullPointerException | IllegalArgumentException ignored) {
						}
					}
				}
			}
			try {
				if (object.has("selected")) {
					selected = find(URI.create(object.get("selected").getAsString()));
				}
			} catch (IllegalStateException | IllegalArgumentException ignored) {
			}
		}
	}

	public record Entry(String name, URI source) {
		public boolean local() {
			return "file".equals(this.source.getScheme());
		}

		public Service service() {
			return detectService(this.source);
		}
	}
}
