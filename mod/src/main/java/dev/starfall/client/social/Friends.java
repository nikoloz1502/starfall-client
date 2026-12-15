package dev.starfall.client.social;

import dev.starfall.client.util.L;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.Config;
import dev.starfall.client.cosmetics.Cosmetics;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Friends by nickname: requests you send (pending until accepted), requests you receive (accept / decline),
 * private chat, and "who is online with Starfall". Everything travels through {@link Net}.
 */
public final class Friends {
	public record Message(boolean mine, String text, long time) {
	}

	private static final List<String> FRIENDS = new ArrayList<>();
	private static final Set<String> OUTGOING = new LinkedHashSet<>();
	private static final Set<String> INCOMING = new LinkedHashSet<>();
	private static final Set<String> INVITES = new LinkedHashSet<>();
	private static final Map<String, List<Message>> CHATS = new HashMap<>();
	private static final Map<String, Integer> UNREAD = new HashMap<>();
	/** Friends that greeted us this session (they run Starfall and are on the same server). */
	private static final Set<String> STARFALL_ONLINE = new HashSet<>();
	/** Who we already greeted / re-sent requests to on this server. */
	private static final Set<String> GREETED = new HashSet<>();
	private static final Set<String> REQUEST_SENT = new HashSet<>();
	public static final int MAX_MESSAGE_BYTES = 150;
	/** Whether the last {@link #request} succeeded (for colouring the message). */
	public static boolean lastRequestOk;
	private static int tick;
	private static Object lastWorld;

	private Friends() {
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	public static List<String> all() {
		return FRIENDS;
	}

	public static Set<String> outgoing() {
		return OUTGOING;
	}

	public static Set<String> incoming() {
		return INCOMING;
	}

	public static Set<String> invites() {
		return INVITES;
	}

	public static boolean isFriend(String name) {
		for (String f : FRIENDS) if (f.equalsIgnoreCase(name)) return true;
		return false;
	}

	/** True for friends seen online with Starfall this session, and for yourself. */
	public static boolean usesStarfall(String name) {
		return name.equalsIgnoreCase(Net.me()) || STARFALL_ONLINE.contains(key(name)) || Presence.usesStarfall(name);
	}

	private static void removeIgnoreCase(java.util.Collection<String> c, String name) {
		c.removeIf(n -> n.equalsIgnoreCase(name));
	}

	// ---------------------------------------------------------------- requests

	/** Sends a friend request; the player becomes a friend once they accept. */
	public static String request(String rawName) {
		lastRequestOk = false;
		final String name = rawName.trim();
		if (!name.matches("[A-Za-z0-9_]{3,16}")) return L.t("Ник: 3–16 символов, латиница, цифры и _");
		if (name.equalsIgnoreCase(Net.me())) return L.t("Нельзя добавить себя");
		if (isFriend(name)) return name + L.t(" уже в друзьях");
		for (String n : INCOMING) {
			if (n.equalsIgnoreCase(name)) {
				accept(n);
				lastRequestOk = true;
				return L.t("Заявка от ") + n + L.t(" принята");
			}
		}
		OUTGOING.add(name);
		lastRequestOk = true;
		Config.save();
		if (isOnline(name)) {
			Net.send(name, "REQ", "");
			REQUEST_SENT.add(key(name));
			return L.t("Заявка отправлена игроку ") + name;
		}
		return L.t("Заявка уйдёт, когда ") + name + L.t(" будет на том же сервере");
	}

	public static void cancel(String name) {
		removeIgnoreCase(OUTGOING, name);
		Config.save();
	}

	public static void accept(String name) {
		removeIgnoreCase(INCOMING, name);
		removeIgnoreCase(OUTGOING, name);
		if (!isFriend(name)) FRIENDS.add(name);
		Net.send(name, "ACC", "");
		Config.save();
		greet(name);
	}

	public static void decline(String name) {
		removeIgnoreCase(INCOMING, name);
		Net.send(name, "DEC", "");
	}

	public static void remove(String name) {
		removeIgnoreCase(FRIENDS, name);
		STARFALL_ONLINE.remove(key(name));
		if (isOnline(name)) Net.send(name, "DEL", "");
		Config.save();
	}

	static void onRequest(String from) {
		if (isFriend(from)) {
			Net.send(from, "ACC", "");
			return;
		}
		for (String n : OUTGOING) {
			if (n.equalsIgnoreCase(from)) { // both sent a request: become friends at once
				accept(n);
				Toasts.push(L.t("Друзья"), from + L.t(" теперь ваш друг"));
				return;
			}
		}
		INCOMING.add(from);
		Toasts.push(L.t("Заявка в друзья"), from + L.t(" хочет добавить вас — Starfall → Друзья"));
	}

	static void onAccept(String from) {
		boolean wasPending = OUTGOING.stream().anyMatch(n -> n.equalsIgnoreCase(from));
		if (!wasPending && !isFriend(from)) return; // ignore accepts we never asked for
		removeIgnoreCase(OUTGOING, from);
		if (!isFriend(from)) FRIENDS.add(from);
		Config.save();
		if (wasPending) Toasts.push(L.t("Друзья"), from + L.t(" принял(а) вашу заявку"));
		greet(from);
	}

	static void onDecline(String from) {
		if (OUTGOING.stream().anyMatch(n -> n.equalsIgnoreCase(from))) {
			removeIgnoreCase(OUTGOING, from);
			Config.save();
			Toasts.push(L.t("Друзья"), from + L.t(" отклонил(а) заявку"));
		}
	}

	static void onRemoved(String from) {
		if (isFriend(from)) {
			removeIgnoreCase(FRIENDS, from);
			STARFALL_ONLINE.remove(key(from));
			Config.save();
		}
	}

	static void onInvite(String from) {
		if (!isFriend(from)) return;
		INVITES.add(from);
		Toasts.push(L.t("Морской бой"), from + L.t(" зовёт вас сыграть — Starfall → Друзья"));
	}

	// ---------------------------------------------------------------- presence

	/** Tell a friend we run Starfall (with our cosmetics); they answer once with theirs. */
	public static void greet(String name) {
		if (!isOnline(name)) return;
		GREETED.add(key(name));
		Net.send(name, "HI", Cosmetics.encode(Cosmetics.mine()));
	}

	static void onHello(String from, String data) {
		if (!isFriend(from)) return;
		boolean firstTime = STARFALL_ONLINE.add(key(from));
		Cosmetics.setRemote(from, Cosmetics.decode(data));
		if (!GREETED.contains(key(from)) || firstTime) {
			if (!GREETED.contains(key(from))) greet(from);
		}
	}

	/** Re-send our cosmetics to every friend online with Starfall (after you change them). */
	public static void broadcastCosmetics() {
		for (String f : FRIENDS) if (STARFALL_ONLINE.contains(key(f)) && isOnline(f)) Net.send(f, "HI", Cosmetics.encode(Cosmetics.mine()));
	}

	/** Called every client tick: greets friends that came online, re-sends pending requests. */
	public static void tick(MinecraftClient mc) {
		if (mc.world != lastWorld) {
			lastWorld = mc.world;
			GREETED.clear();
			REQUEST_SENT.clear();
			STARFALL_ONLINE.clear();
			Cosmetics.clearRemote();
		}
		if (mc.getNetworkHandler() == null || ++tick % 60 != 0) return;
		int budget = 2; // at most two messages per 3 seconds, to stay below anti-spam limits
		for (String f : FRIENDS) {
			if (budget <= 0) break;
			if (!GREETED.contains(key(f)) && isOnline(f)) {
				greet(f);
				budget--;
			}
		}
		for (String o : OUTGOING) {
			if (budget <= 0) break;
			if (!REQUEST_SENT.contains(key(o)) && isOnline(o)) {
				Net.send(o, "REQ", "");
				REQUEST_SENT.add(key(o));
				budget--;
			}
		}
	}

	// ---------------------------------------------------------------- chat

	public static List<Message> chat(String name) {
		return CHATS.computeIfAbsent(key(name), k -> new ArrayList<>());
	}

	public static int unread(String name) {
		return UNREAD.getOrDefault(key(name), 0);
	}

	public static void markRead(String name) {
		UNREAD.remove(key(name));
	}

	public static int totalUnread() {
		int n = 0;
		for (int v : UNREAD.values()) n += v;
		return n;
	}

	/** @return an error to show, or null when sent. */
	@Nullable
	public static String send(String name, String text) {
		text = text.strip();
		if (text.isEmpty()) return null;
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_MESSAGE_BYTES) return L.t("Слишком длинное сообщение");
		if (!isOnline(name)) return name + L.t(" не в сети на этом сервере");
		Net.send(name, "MSG", Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
		add(name, new Message(true, text, System.currentTimeMillis()));
		return null;
	}

	static void onMessage(String from, String data) {
		if (!isFriend(from)) return;
		String text = new String(Base64.getUrlDecoder().decode(data), StandardCharsets.UTF_8);
		add(from, new Message(false, text, System.currentTimeMillis()));
		UNREAD.merge(key(from), 1, Integer::sum);
		if (!(MinecraftClient.getInstance().currentScreen instanceof FriendsScreen fs && fs.isChatOpenWith(from))) {
			Toasts.push(L.t("Сообщение от ") + from, text);
		}
	}

	private static void add(String name, Message m) {
		List<Message> list = chat(name);
		list.add(m);
		while (list.size() > 60) list.remove(0);
		Config.save();
	}

	// ---------------------------------------------------------------- online / storage

	/** Online means: listed in the tab list of the server you are on. */
	public static boolean isOnline(String name) {
		return entry(name) != null;
	}

	@Nullable
	public static PlayerListEntry entry(String name) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.getNetworkHandler() == null) return null;
		for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
			if (e.getProfile().name().equalsIgnoreCase(name)) return e;
		}
		return null;
	}

	public static JsonObject toJson() {
		JsonObject o = new JsonObject();
		JsonArray f = new JsonArray();
		FRIENDS.forEach(f::add);
		o.add("friends", f);
		JsonArray out = new JsonArray();
		OUTGOING.forEach(out::add);
		o.add("outgoing", out);
		JsonObject chats = new JsonObject();
		CHATS.forEach((k, list) -> {
			JsonArray arr = new JsonArray();
			for (Message m : list) {
				JsonObject mo = new JsonObject();
				mo.addProperty("m", m.mine());
				mo.addProperty("t", m.text());
				mo.addProperty("at", m.time());
				arr.add(mo);
			}
			chats.add(k, arr);
		});
		o.add("chats", chats);
		return o;
	}

	public static void fromJson(JsonElement e) {
		FRIENDS.clear();
		OUTGOING.clear();
		CHATS.clear();
		if (e == null) return;
		if (e.isJsonArray()) { // config from before 1.0.5: just a list of names
			for (JsonElement el : e.getAsJsonArray()) FRIENDS.add(el.getAsString());
			return;
		}
		JsonObject o = e.getAsJsonObject();
		if (o.has("friends")) for (JsonElement el : o.getAsJsonArray("friends")) FRIENDS.add(el.getAsString());
		if (o.has("outgoing")) for (JsonElement el : o.getAsJsonArray("outgoing")) OUTGOING.add(el.getAsString());
		if (o.has("chats")) {
			for (var entry : o.getAsJsonObject("chats").entrySet()) {
				List<Message> list = new ArrayList<>();
				for (JsonElement el : entry.getValue().getAsJsonArray()) {
					JsonObject mo = el.getAsJsonObject();
					list.add(new Message(mo.get("m").getAsBoolean(), mo.get("t").getAsString(), mo.get("at").getAsLong()));
				}
				CHATS.put(entry.getKey(), list);
			}
		}
	}
}
