package dev.starfall.client.waypoints;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.gui.WaypointEditScreen;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtString;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Waypoints and GPS, kept per server (or per singleplayer world) in config/starfall-waypoints.json.
 * A waypoint is drawn on screen with its name and distance; the GPS one also gets an arrow under the crosshair.
 * Coordinates in chat messages become clickable: a click puts the GPS there and names it after the event.
 */
public final class Waypoints {
	public static final class Waypoint {
		public String name;
		public int x, y, z;
		public String dim;
		public int color;
		public boolean visible = true;
		/** Made from a chat click: removed once you get there. */
		public boolean temp;

		public Vec3d top() {
			return new Vec3d(x + 0.5, y + 1.2, z + 0.5);
		}
	}

	public static final Identifier CLICK_ID = Identifier.of("starfall", "gps");
	public static final int[] COLORS = {0xFF4FC3F7, 0xFFFF5B6E, 0xFF7CE38B, 0xFFFFC857, 0xFFB388FF, 0xFFFF8A3D, 0xFF4DD0B5, 0xFFF06292};
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall-waypoints.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static KeyBinding key;
	private static JsonObject file;
	private static String worldKey;
	private static final List<Waypoint> LIST = new ArrayList<>();
	private static Waypoint gps;

	private Waypoints() {
	}

	// ------------------------------------------------------------ storage

	private static String keyFor(MinecraftClient mc) {
		ServerInfo server = mc.getCurrentServerEntry();
		if (server != null) return server.address.toLowerCase(Locale.ROOT);
		if (mc.getServer() != null) return "sp:" + mc.getServer().getSaveProperties().getLevelName();
		return "unknown";
	}

	public static String dim(MinecraftClient mc) {
		return mc.world == null ? "minecraft:overworld" : mc.world.getRegistryKey().getValue().toString();
	}

	/** Loads the list of the world you are in (once per world). */
	private static void ensure() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null) return;
		String k = keyFor(mc);
		if (k.equals(worldKey)) return;
		worldKey = k;
		LIST.clear();
		gps = null;
		if (file == null) {
			file = new JsonObject();
			try {
				if (Files.exists(FILE)) file = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (Exception e) {
				StarfallClient.LOG.warn("Could not read waypoints: {}", e.toString());
			}
		}
		if (!(file.get(k) instanceof JsonObject o)) return;
		JsonArray arr = o.getAsJsonArray("points");
		if (arr != null) for (JsonElement e : arr) {
			try {
				JsonObject j = e.getAsJsonObject();
				Waypoint w = new Waypoint();
				w.name = j.get("name").getAsString();
				w.x = j.get("x").getAsInt();
				w.y = j.get("y").getAsInt();
				w.z = j.get("z").getAsInt();
				w.dim = j.has("dim") ? j.get("dim").getAsString() : "minecraft:overworld";
				w.color = j.has("color") ? j.get("color").getAsInt() : COLORS[LIST.size() % COLORS.length];
				w.visible = !j.has("visible") || j.get("visible").getAsBoolean();
				w.temp = j.has("temp") && j.get("temp").getAsBoolean();
				LIST.add(w);
			} catch (RuntimeException ignored) {
			}
		}
		int g = o.has("gps") ? o.get("gps").getAsInt() : -1;
		if (g >= 0 && g < LIST.size()) gps = LIST.get(g);
	}

	public static void save() {
		if (worldKey == null || file == null) return;
		JsonObject o = new JsonObject();
		JsonArray arr = new JsonArray();
		for (Waypoint w : LIST) {
			JsonObject j = new JsonObject();
			j.addProperty("name", w.name);
			j.addProperty("x", w.x);
			j.addProperty("y", w.y);
			j.addProperty("z", w.z);
			j.addProperty("dim", w.dim);
			j.addProperty("color", w.color);
			j.addProperty("visible", w.visible);
			if (w.temp) j.addProperty("temp", true);
			arr.add(j);
		}
		o.add("points", arr);
		o.addProperty("gps", gps == null ? -1 : LIST.indexOf(gps));
		if (arr.isEmpty()) file.remove(worldKey);
		else file.add(worldKey, o);
		try {
			Files.writeString(FILE, GSON.toJson(file), StandardCharsets.UTF_8);
		} catch (Exception e) {
			StarfallClient.LOG.warn("Could not save waypoints: {}", e.toString());
		}
	}

	// ------------------------------------------------------------ list

	public static List<Waypoint> list() {
		ensure();
		return LIST;
	}

	public static Waypoint gps() {
		ensure();
		return gps;
	}

	public static void setGps(Waypoint w) {
		ensure();
		if (gps != null && gps != w && gps.temp) LIST.remove(gps);
		gps = w;
		save();
	}

	public static void remove(Waypoint w) {
		ensure();
		LIST.remove(w);
		if (gps == w) gps = null;
		save();
	}

	public static String defaultName() {
		return L.t("Точка") + " " + (list().size() + 1);
	}

	/** Adds a waypoint in the current dimension; the same spot is reused instead of being added twice. */
	public static Waypoint add(String name, int x, int y, int z, boolean temp, boolean navigate) {
		ensure();
		MinecraftClient mc = MinecraftClient.getInstance();
		String d = dim(mc);
		Waypoint w = null;
		for (Waypoint o : LIST) if (o.x == x && o.y == y && o.z == z && o.dim.equals(d)) w = o;
		if (w == null) {
			w = new Waypoint();
			w.x = x;
			w.y = y;
			w.z = z;
			w.dim = d;
			w.color = COLORS[LIST.size() % COLORS.length];
			w.temp = temp;
			LIST.add(w);
		} else if (!temp) w.temp = false;
		w.name = name == null || name.isBlank() ? defaultName() : name.strip();
		w.visible = true;
		if (navigate) {
			if (gps != null && gps != w && gps.temp) LIST.remove(gps);
			gps = w;
		}
		save();
		return w;
	}

	// ------------------------------------------------------------ tick

	public static void tick(MinecraftClient mc) {
		if (key != null) while (key.wasPressed())
			if (mc.currentScreen == null && mc.player != null && ModuleManager.WAYPOINTS.isEnabled()) mc.setScreen(new WaypointEditScreen(null, null));
		if (mc.player == null || mc.world == null || !ModuleManager.WAYPOINTS.isEnabled()) return;
		Waypoint g = gps();
		if (g == null || !ModuleManager.WAYPOINTS.arrive.on() || !g.dim.equals(dim(mc))) return;
		double dx = mc.player.getX() - (g.x + 0.5), dz = mc.player.getZ() - (g.z + 0.5), dy = mc.player.getY() - g.y;
		if (dx * dx + dz * dz < 16 && Math.abs(dy) < 8) {
			Toasts.push("GPS", L.t("Ты на месте: ") + g.name);
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.2f, 0.6f));
			if (g.temp) LIST.remove(g);
			gps = null;
			save();
		}
	}

	// ------------------------------------------------------------ drawing

	public static void render(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null || !ModuleManager.WAYPOINTS.isEnabled()) return;
		List<Waypoint> list = list();
		if (list.isEmpty()) return;
		String d = dim(mc);
		Camera camera = mc.gameRenderer.getCamera();
		Vec3d camPos = camera.getCameraPos();
		Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
		var tr = mc.textRenderer;
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		for (Waypoint w : list) {
			if (!w.dim.equals(d) || !(w.visible || w == gps)) continue;
			Vec3d p = w.top();
			Vec3d rel = p.subtract(camPos);
			double dist = rel.length();
			if (dist < 1e-3 || rel.dotProduct(look) / dist < 0.15) continue; // behind or far to the side
			Vec3d ndc = mc.gameRenderer.project(p);
			float sx = (float) ((ndc.x + 1) / 2 * sw), sy = (float) ((1 - ndc.y) / 2 * sh);
			if (sx < -20 || sx > sw + 20 || sy < -20 || sy > sh + 20) continue;
			boolean near = Math.abs(sx - sw / 2f) < 40 && Math.abs(sy - sh / 2f) < 40;
			float a = w == gps || near || dist < 48 ? 1f : 0.6f;
			var mat = ctx.getMatrices();
			mat.pushMatrix();
			mat.translate(sx, sy);
			mat.rotate((float) Math.toRadians(45));
			Render.round(ctx, -5, -5, 10, 10, Render.mulAlpha(0xC0000000, a), 2);
			Render.round(ctx, -4, -4, 8, 8, Render.mulAlpha(w.color, a), 2);
			mat.popMatrix();
			String label = (w == gps ? "GPS · " : "") + w.name + " · " + String.format(Locale.ROOT, L.t("%.0f м"), dist);
			int lw = tr.getWidth(label) + 8;
			Render.round(ctx, Math.round(sx - lw / 2f), Math.round(sy - 22), lw, 12, Render.mulAlpha(0xA0000000, a), 3);
			ctx.drawCenteredTextWithShadow(tr, label, Math.round(sx), Math.round(sy - 20), Render.mulAlpha(w.color, a));
		}
		if (gps != null && gps.dim.equals(d) && ModuleManager.WAYPOINTS.arrow.on() && mc.currentScreen == null) arrow(ctx, mc, camera, sw, sh);
	}

	/** GPS arrow under the crosshair: points where to go, with the distance and the height difference. */
	private static void arrow(DrawContext ctx, MinecraftClient mc, Camera camera, int sw, int sh) {
		Waypoint g = gps;
		double dx = g.x + 0.5 - mc.player.getX(), dz = g.z + 0.5 - mc.player.getZ();
		int dy = g.y - mc.player.getBlockY();
		float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float delta = MathHelper.wrapDegrees(target - camera.getYaw());
		int cx = sw / 2, cy = sh / 2 + 24;
		var mat = ctx.getMatrices();
		mat.pushMatrix();
		mat.translate(cx, cy);
		mat.rotate((float) Math.toRadians(delta));
		Render.round(ctx, -7, -7, 14, 14, 0x90000000, 7);
		ctx.drawCenteredTextWithShadow(mc.textRenderer, "▲", 0, -4, g.color);
		mat.popMatrix();
		String dist = String.format(Locale.ROOT, L.t("%.0f м"), Math.sqrt(dx * dx + dz * dz));
		String h = Math.abs(dy) >= 3 ? (dy > 0 ? "  ↑" : "  ↓") + Math.abs(dy) : "";
		String text = g.name + " · " + dist + h;
		int w = mc.textRenderer.getWidth(text) + 8;
		Render.round(ctx, cx - w / 2, cy + 10, w, 12, 0x90000000, 3);
		ctx.drawCenteredTextWithShadow(mc.textRenderer, text, cx, cy + 12, 0xFFFFFFFF);
	}

	/** Waypoints that get a beam in the world (see WorldOverlays). */
	public static List<Waypoint> beams() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<Waypoint> out = new ArrayList<>();
		if (mc.world == null || !ModuleManager.WAYPOINTS.isEnabled() || !ModuleManager.WAYPOINTS.beam.on()) return out;
		String d = dim(mc);
		for (Waypoint w : list()) if (w.dim.equals(d) && (w.visible || w == gps)) out.add(w);
		return out;
	}

	// ------------------------------------------------------------ chat

	private static final String N = "(-?\\d{1,7})(?:\\.\\d+)?";
	private static final String SEP = "[\\s,;/|]+";
	private static final Pattern XYZ = Pattern.compile(
		"(?<![\\w.\\-])((?:[XxХх]\\s*[:=]?\\s*)?)" + N + SEP + "((?:[YyУу]\\s*[:=]?\\s*)?)" + N + SEP + "((?:[Zz]\\s*[:=]?\\s*)?)" + N + "(?![\\w.])",
		Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern XZ = Pattern.compile(
		"(?<![\\w.\\-])[XxХх]\\s*[:=]\\s*" + N + SEP + "[Zz]\\s*[:=]\\s*" + N + "(?![\\w.])", Pattern.UNICODE_CHARACTER_CLASS);

	/** Keyword in a message → waypoint name. More specific words first. */
	private static final String[][] EVENTS = {
		{"мистическ", "Мистический сундук"}, {"маяк", "Маяк"}, {"beacon", "Маяк"}, {"аирдроп", "Аирдроп"}, {"аир дроп", "Аирдроп"},
		{"airdrop", "Аирдроп"}, {"метеор", "Метеорит"}, {"meteor", "Метеорит"}, {"вулкан", "Вулкан"}, {"volcano", "Вулкан"},
		{"босс", "Босс"}, {"boss", "Босс"}, {"данж", "Данж"}, {"dungeon", "Данж"}, {"портал", "Портал"}, {"portal", "Портал"},
		{"тайник", "Тайник"}, {"клад", "Клад"}, {"сокровищ", "Клад"}, {"treasure", "Клад"}, {"сундук", "Сундук"}, {"chest", "Сундук"},
		{"ивент", "Ивент"}, {"событи", "Ивент"}, {"event", "Ивент"},
	};

	private record Hit(int start, int end, String x, String y, String z) {
	}

	private static List<Hit> find(String plain) {
		List<Hit> hits = new ArrayList<>();
		Matcher m = XYZ.matcher(plain);
		while (m.find()) {
			boolean labelled = !m.group(1).isEmpty() || !m.group(3).isEmpty() || !m.group(5).isEmpty();
			int x = Integer.parseInt(m.group(2)), y = Integer.parseInt(m.group(4)), z = Integer.parseInt(m.group(6));
			if (y < -64 || y > 400) continue;
			if (!labelled) {
				if (Math.abs(x) < 16 && Math.abs(z) < 16) continue; // "1 2 3", small numbers
				if (m.group(4).matches("0\\d+") || m.group(6).matches("0\\d+")) continue; // "100 000 000" is a price
			}
			hits.add(new Hit(m.start(), m.end(), m.group(2), m.group(4), m.group(6)));
		}
		Matcher m2 = XZ.matcher(plain);
		while (m2.find()) {
			int s = m2.start(), e = m2.end();
			if (hits.stream().anyMatch(h -> s < h.end() && e > h.start())) continue;
			hits.add(new Hit(s, e, m2.group(1), "~", m2.group(2)));
		}
		hits.sort((a, b) -> Integer.compare(a.start(), b.start()));
		return hits;
	}

	private static String nameFor(String plain, int start) {
		String lower = plain.toLowerCase(Locale.ROOT);
		for (String[] e : EVENTS) if (lower.contains(e[0])) return L.t(e[1]);
		String before = plain.substring(0, start)
			.replaceAll("\\[[^\\]]*]", " ").replaceAll("[<>«»\"]", " ")
			.replaceAll("(?iu)\\b(на|в|по|at|координат\\w*|coords?|coordinates?|точк\\w*)\\s*[:\\-–]*\\s*$", " ")
			.replaceAll("[\\s:\\-–|>»,.!]+$", "").strip();
		String[] words = before.isEmpty() ? new String[0] : before.split("\\s+");
		StringBuilder sb = new StringBuilder();
		for (int i = Math.max(0, words.length - 3); i < words.length; i++) sb.append(sb.length() > 0 ? " " : "").append(words[i]);
		String n = sb.toString().strip();
		if (n.length() > 24) n = n.substring(0, 24).strip();
		return n.isEmpty() ? L.t("Точка") : n;
	}

	/** Makes coordinates in a chat message clickable. Returns the message itself when there is nothing to change. */
	public static Text linkify(Text message) {
		if (message == null || !ModuleManager.WAYPOINTS.isEnabled() || !ModuleManager.WAYPOINTS.chatLinks.on()) return message;
		List<String> parts = new ArrayList<>();
		List<Style> styles = new ArrayList<>();
		message.visit((style, s) -> {
			parts.add(s);
			styles.add(style);
			return Optional.empty();
		}, Style.EMPTY);
		String plain = String.join("", parts);
		if (plain.length() > 600) return message;
		List<Hit> hits = find(plain);
		if (hits.isEmpty()) return message;
		String name = nameFor(plain, hits.get(0).start());
		MutableText out = Text.empty();
		int pos = 0;
		for (int i = 0; i < parts.size(); i++) {
			String s = parts.get(i);
			Style st = styles.get(i);
			int from = pos, to = pos + s.length();
			int cur = from;
			while (cur < to) {
				Hit in = null;
				int nextBoundary = to;
				for (Hit h : hits) {
					if (h.start() <= cur && cur < h.end()) { in = h; nextBoundary = Math.min(to, h.end()); break; }
					if (h.start() > cur) nextBoundary = Math.min(nextBoundary, h.start());
				}
				String piece = plain.substring(cur, nextBoundary);
				Style ps = st;
				if (in != null && st.getClickEvent() == null) {
					String payload = in.x() + " " + in.y() + " " + in.z() + "\n" + name;
					ps = st.withUnderline(true)
						.withClickEvent(new ClickEvent.Custom(CLICK_ID, Optional.of(NbtString.of(payload))))
						.withHoverEvent(new HoverEvent.ShowText(Text.literal(L.t("Нажми, чтобы поставить GPS") + ": " + name)));
				}
				out.append(Text.literal(piece).setStyle(ps));
				cur = nextBoundary;
			}
			pos = to;
		}
		return out;
	}

	/** A click on coordinates in chat. */
	public static void onChatClick(Optional<NbtElement> payload) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (payload.isEmpty() || mc.player == null) return;
		String data = payload.get().asString().orElse("");
		String[] lines = data.split("\n", 2);
		String[] c = lines[0].trim().split(" ");
		if (c.length < 3) return;
		try {
			int x = Integer.parseInt(c[0]), z = Integer.parseInt(c[2]);
			int y = c[1].equals("~") ? mc.player.getBlockY() : Integer.parseInt(c[1]);
			Waypoint w = add(lines.length > 1 ? lines[1] : null, x, y, z, true, true);
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 1.8f, 0.5f));
			Toasts.push("GPS", w.name + " · " + x + " " + y + " " + z);
		} catch (NumberFormatException ignored) {
		}
	}
}
