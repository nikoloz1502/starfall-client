package dev.starfall.client.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.Config;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Friends & Group Chats powered by always-on GlobalChat (MQTT).
 * Works ANYTIME — in the Title Screen, Singleplayer, or across completely different servers,
 * with ZERO automatic /msg commands sent to Minecraft server chat!
 */
public final class Friends {
	public record Message(boolean mine, String text, long time) {
	}

	public record GroupMessage(String sender, boolean mine, String text, long time) {
	}

	public static final class GroupChat {
		public final String code; // e.g. SF-K7M2
		public String name;
		public final Set<String> members = new LinkedHashSet<>();
		public final List<GroupMessage> messages = new ArrayList<>();
		public int unread;

		public GroupChat(String code, String name) {
			this.code = code.toUpperCase(Locale.ROOT);
			this.name = name == null || name.isBlank() ? this.code : name;
		}
	}

	public record GroupInvite(String code, String name, String from) {
	}

	private static final List<String> FRIENDS = new ArrayList<>();
	private static final Set<String> OUTGOING = new LinkedHashSet<>();
	private static final Set<String> INCOMING = new LinkedHashSet<>();
	private static final Set<String> INVITES = new LinkedHashSet<>();
	private static final Map<String, List<Message>> CHATS = new HashMap<>();
	private static final Map<String, Integer> UNREAD = new HashMap<>();
	private static final Map<String, GroupChat> GROUPS = new LinkedHashMap<>();
	private static final Map<String, GroupInvite> GROUP_INVITES = new LinkedHashMap<>();
	private static final Set<String> STARFALL_ONLINE = new HashSet<>();
	public static final int MAX_MESSAGE_BYTES = 240;
	public static boolean lastRequestOk;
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

	public static List<GroupChat> groups() {
		return new ArrayList<>(GROUPS.values());
	}

	@Nullable
	public static GroupChat group(String code) {
		return code == null ? null : GROUPS.get(code.trim().toUpperCase(Locale.ROOT));
	}

	public static List<GroupInvite> groupInvites() {
		return new ArrayList<>(GROUP_INVITES.values());
	}

	public static boolean isFriend(String name) {
		for (String f : FRIENDS) if (f.equalsIgnoreCase(name)) return true;
		return false;
	}

	/** True for friends seen online with Starfall (server OR global MQTT chat), and for yourself. */
	public static boolean usesStarfall(String name) {
		return name.equalsIgnoreCase(GlobalChat.myName())
			|| STARFALL_ONLINE.contains(key(name))
			|| Presence.usesStarfall(name)
			|| GlobalChat.isFriendGloballyOnline(name);
	}

	private static void removeIgnoreCase(java.util.Collection<String> c, String name) {
		c.removeIf(n -> n.equalsIgnoreCase(name));
	}

	// =========================================================================
	// FRIEND REQUESTS (Global MQTT — works everywhere, zero /msg!)
	// =========================================================================

	public static String request(String rawName) {
		lastRequestOk = false;
		final String name = rawName.trim();
		if (!name.matches("[A-Za-z0-9_]{3,16}")) return L.t("Ник: 3–16 символов, латиница, цифры и _");
		if (name.equalsIgnoreCase(GlobalChat.myName())) return L.t("Нельзя добавить себя");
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
		GlobalChat.sendUserPacket(name, "REQ", "");
		return L.t("Заявка отправлена игроку ") + name;
	}

	public static void cancel(String name) {
		removeIgnoreCase(OUTGOING, name);
		Config.save();
	}

	public static void accept(String name) {
		removeIgnoreCase(INCOMING, name);
		removeIgnoreCase(OUTGOING, name);
		if (!isFriend(name)) FRIENDS.add(name);
		GlobalChat.sendUserPacket(name, "ACC", "");
		GlobalChat.subscribeFriendOnline(name);
		Config.save();
	}

	public static void decline(String name) {
		removeIgnoreCase(INCOMING, name);
		GlobalChat.sendUserPacket(name, "DEC", "");
	}

	public static void remove(String name) {
		removeIgnoreCase(FRIENDS, name);
		STARFALL_ONLINE.remove(key(name));
		GlobalChat.sendUserPacket(name, "DEL", "");
		Config.save();
	}

	static void onRequest(String from) {
		if (isFriend(from)) {
			GlobalChat.sendUserPacket(from, "ACC", "");
			return;
		}
		for (String n : OUTGOING) {
			if (n.equalsIgnoreCase(from)) {
				accept(n);
				Toasts.push(L.t("Друзья"), from + L.t(" теперь ваш друг"));
				return;
			}
		}
		if (INCOMING.stream().noneMatch(n -> n.equalsIgnoreCase(from))) {
			INCOMING.add(from);
			Toasts.push(L.t("Заявка в друзья"), from + L.t(" хочет добавить вас — Starfall → Друзья"));
		}
	}

	static void onAccept(String from) {
		boolean wasPending = OUTGOING.stream().anyMatch(n -> n.equalsIgnoreCase(from));
		if (!wasPending && !isFriend(from)) return;
		removeIgnoreCase(OUTGOING, from);
		if (!isFriend(from)) FRIENDS.add(from);
		GlobalChat.subscribeFriendOnline(from);
		Config.save();
		if (wasPending) Toasts.push(L.t("Друзья"), from + L.t(" принял(а) вашу заявку"));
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

	// Legacy no-op / passive callbacks kept for compatibility (zero automatic /msg commands!)
	public static void greet(String name) {
	}

	static void onHello(String from, String data) {
		if (!isFriend(from)) return;
		STARFALL_ONLINE.add(key(from));
		Cosmetics.setRemote(from, Cosmetics.decode(data));
	}

	public static void broadcastCosmetics() {
		Presence.notifyEmoteChanged();
	}

	public static void tick(MinecraftClient mc) {
		if (mc.world != lastWorld) {
			lastWorld = mc.world;
			STARFALL_ONLINE.clear();
			Cosmetics.clearRemote();
		}
		GlobalChat.tick(mc);
	}

	// =========================================================================
	// DIRECT CHAT (WORKS ANYTIME OVER GLOBAL MQTT!)
	// =========================================================================

	public static List<Message> chat(String name) {
		return CHATS.computeIfAbsent(key(name), k -> new ArrayList<>());
	}

	public static int unread(String name) {
		return UNREAD.getOrDefault(key(name), 0);
	}

	public static void markRead(String name) {
		UNREAD.remove(key(name));
	}

	public static int totalFriendsUnread() {
		int n = 0;
		for (int v : UNREAD.values()) n += v;
		return n;
	}

	public static int totalGroupsUnread() {
		int n = 0;
		for (GroupChat g : GROUPS.values()) n += g.unread;
		return n;
	}

	public static int totalUnread() {
		return totalFriendsUnread() + totalGroupsUnread();
	}

	/** Sends a direct message anytime (Title Screen, Singleplayer, or any server!). */
	@Nullable
	public static String send(String name, String text) {
		text = text.strip();
		if (text.isEmpty()) return null;
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_MESSAGE_BYTES) return L.t("Слишком длинное сообщение");
		GlobalChat.sendUserPacket(name, "DM", Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
		add(name, new Message(true, text, System.currentTimeMillis()));
		return null;
	}

	static void onMessage(String from, String data) {
		onGlobalDirectMessage(from, data);
	}

	static void onGlobalDirectMessage(String from, String data) {
		if (!isFriend(from)) {
			// Auto-accept if we had an outgoing request to them
			if (OUTGOING.stream().anyMatch(n -> n.equalsIgnoreCase(from))) {
				onAccept(from);
			} else {
				return;
			}
		}
		String text = GlobalChat.unb64(data);
		if (text.isEmpty()) return;
		List<Message> existing = chat(from);
		if (!existing.isEmpty()) {
			Message last = existing.get(existing.size() - 1);
			if (!last.mine() && text.equals(last.text()) && Math.abs(System.currentTimeMillis() - last.time()) < 60_000L) {
				return;
			}
		}
		add(from, new Message(false, text, System.currentTimeMillis()));
		boolean openNow = MinecraftClient.getInstance().currentScreen instanceof FriendsScreen fs && fs.isChatOpenWith(from);
		if (!openNow) {
			UNREAD.merge(key(from), 1, Integer::sum);
			Toasts.push(L.t("Сообщение от ") + from, text);
		}
	}

	private static void add(String name, Message m) {
		List<Message> list = chat(name);
		list.add(m);
		while (list.size() > 80) list.remove(0);
		Config.save();
	}

	// =========================================================================
	// GROUP CHATS (CREATE, JOIN BY CODE, INVITE FRIENDS, CHAT ANYTIME!)
	// =========================================================================

	public static GroupChat createGroup(String rawName) {
		String name = rawName == null || rawName.isBlank() ? L.t("Моя группа") : rawName.trim();
		if (name.length() > 26) name = name.substring(0, 26);
		String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
		StringBuilder sb = new StringBuilder("SF-");
		for (int i = 0; i < 4; i++) {
			sb.append(alphabet.charAt(ThreadLocalRandom.current().nextInt(alphabet.length())));
		}
		String code = sb.toString();
		GroupChat g = new GroupChat(code, name);
		String me = GlobalChat.myName();
		if (!me.isBlank()) g.members.add(me);
		GROUPS.put(code, g);
		GlobalChat.subscribeGroup(code);
		Config.save();
		return g;
	}

	@Nullable
	public static GroupChat joinGroupByCode(String rawCode, @Nullable String optionalName) {
		if (rawCode == null) return null;
		String code = rawCode.trim().toUpperCase(Locale.ROOT);
		if (!code.startsWith("SF-") && code.matches("[A-Z0-9]{4,8}")) {
			code = "SF-" + code;
		}
		if (!code.matches("SF-[A-Z0-9]{3,10}")) return null;
		GROUP_INVITES.remove(code);
		GroupChat g = GROUPS.get(code);
		if (g == null) {
			g = new GroupChat(code, (optionalName != null && !optionalName.isBlank()) ? optionalName : (L.t("Группа ") + code));
			GROUPS.put(code, g);
		} else if (optionalName != null && !optionalName.isBlank()) {
			g.name = optionalName;
		}
		String me = GlobalChat.myName();
		if (!me.isBlank()) g.members.add(me);
		GlobalChat.subscribeGroup(code);
		Config.save();
		return g;
	}

	public static void leaveGroup(String code) {
		if (code == null) return;
		GROUPS.remove(code.trim().toUpperCase(Locale.ROOT));
		Config.save();
	}

	public static void declineGroupInvite(String code) {
		if (code != null) GROUP_INVITES.remove(code.trim().toUpperCase(Locale.ROOT));
	}

	public static void inviteFriendToGroup(String friendName, String groupCode) {
		GroupChat g = group(groupCode);
		if (g == null || friendName == null || friendName.isBlank()) return;
		g.members.add(friendName);
		GlobalChat.sendGroupInvite(friendName, g.code, g.name);
		Config.save();
	}

	@Nullable
	public static String sendGroup(String groupCode, String text) {
		GroupChat g = group(groupCode);
		if (g == null) return L.t("Группа не найдена");
		text = text.strip();
		if (text.isEmpty()) return null;
		if (text.getBytes(StandardCharsets.UTF_8).length > MAX_MESSAGE_BYTES) {
			return L.t("Слишком длинное сообщение");
		}
		String me = GlobalChat.myName();
		g.members.add(me);
		g.messages.add(new GroupMessage(me, true, text, System.currentTimeMillis()));
		while (g.messages.size() > 100) g.messages.remove(0);
		GlobalChat.sendGroupMessage(g.code, g.name, text);
		Config.save();
		return null;
	}

	static void onGroupMessage(String rawCode, String groupName, String from, String text) {
		if (rawCode == null || text == null || text.isEmpty()) return;
		String code = rawCode.trim().toUpperCase(Locale.ROOT);
		GroupChat g = GROUPS.get(code);
		if (g == null) return;
		if (groupName != null && !groupName.isBlank() && g.name.startsWith(L.t("Группа "))) {
			g.name = groupName;
		}
		g.members.add(from);
		g.messages.add(new GroupMessage(from, false, text, System.currentTimeMillis()));
		while (g.messages.size() > 100) g.messages.remove(0);
		boolean openNow = MinecraftClient.getInstance().currentScreen instanceof FriendsScreen fs && fs.isGroupOpen(code);
		if (!openNow) {
			g.unread++;
			Toasts.push("[" + g.name + "] " + from, text);
		}
		Config.save();
	}

	static void onGroupInvite(String from, String body) {
		if (body == null) return;
		int col = body.indexOf(':');
		String code = (col > 0 ? body.substring(0, col) : body).trim().toUpperCase(Locale.ROOT);
		String name = col > 0 ? GlobalChat.unb64(body.substring(col + 1)) : code;
		if (code.isEmpty() || GROUPS.containsKey(code)) return;
		GROUP_INVITES.put(code, new GroupInvite(code, name.isBlank() ? code : name, from));
		Toasts.push(L.t("Приглашение в группу"), from + " → " + (name.isBlank() ? code : name));
	}

	// =========================================================================
	// ONLINE / STORAGE
	// =========================================================================

	/** Online on the SAME Minecraft server (tab list). */
	public static boolean isOnline(String name) {
		return entry(name) != null;
	}

	/** Online either on the same server OR anywhere in Starfall Client (Title Screen / Singleplayer / other server)! */
	public static boolean isGloballyOnline(String name) {
		return isOnline(name) || GlobalChat.isFriendGloballyOnline(name);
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

		JsonArray groupsArr = new JsonArray();
		for (GroupChat g : GROUPS.values()) {
			JsonObject go = new JsonObject();
			go.addProperty("code", g.code);
			go.addProperty("name", g.name);
			JsonArray mems = new JsonArray();
			g.members.forEach(mems::add);
			go.add("members", mems);
			JsonArray msgs = new JsonArray();
			for (GroupMessage gm : g.messages) {
				JsonObject mo = new JsonObject();
				mo.addProperty("s", gm.sender());
				mo.addProperty("m", gm.mine());
				mo.addProperty("t", gm.text());
				mo.addProperty("at", gm.time());
				msgs.add(mo);
			}
			go.add("messages", msgs);
			groupsArr.add(go);
		}
		o.add("groups", groupsArr);
		return o;
	}

	public static void fromJson(JsonElement e) {
		FRIENDS.clear();
		OUTGOING.clear();
		CHATS.clear();
		GROUPS.clear();
		if (e == null) return;
		if (e.isJsonArray()) {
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
		if (o.has("groups")) {
			for (JsonElement el : o.getAsJsonArray("groups")) {
				JsonObject go = el.getAsJsonObject();
				String code = go.get("code").getAsString();
				String name = go.has("name") ? go.get("name").getAsString() : code;
				GroupChat g = new GroupChat(code, name);
				if (go.has("members")) for (JsonElement m : go.getAsJsonArray("members")) g.members.add(m.getAsString());
				if (go.has("messages")) {
					for (JsonElement m : go.getAsJsonArray("messages")) {
						JsonObject mo = m.getAsJsonObject();
						g.messages.add(new GroupMessage(
							mo.has("s") ? mo.get("s").getAsString() : "?",
							mo.has("m") && mo.get("m").getAsBoolean(),
							mo.get("t").getAsString(),
							mo.get("at").getAsLong()
						));
					}
				}
				GROUPS.put(g.code, g);
			}
		}
		GlobalChat.syncSubscriptions();
	}
}
