package dev.starfall.client.social;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Finds every Starfall player on the same server, not only friends, through a free public MQTT broker.
 * <p>
 * Each client keeps one retained message under {@code starfall/p1/<hash of the server address>/<player uuid>} with
 * {@code 1|<unix time>|<hat>,<wings>,<aura>}; subscribing to that server's topic returns everyone who is there. The
 * server address itself and player names are never sent. A will message clears the entry if the game closes.
 */
public final class Presence {
	private static final String[] BROKERS = {"broker.hivemq.com", "broker.emqx.io", "test.mosquitto.org"};
	private static final int MAX_USERS = 500;
	private static final long STALE_SECONDS = 30 * 60;
	private static final long REFRESH_MS = 5 * 60 * 1000;

	private record Entry(Cosmetics.Set set, long seen) {
	}

	private static final Map<UUID, Entry> USERS = new ConcurrentHashMap<>();
	private static final Object WRITE = new Object();

	/** Topic prefix for the server we are on, or null (single player, menus, sharing off). */
	private static volatile String wantBase;
	private static volatile String payload;
	private static volatile String skinPayload;
	private static volatile UUID me;
	private static volatile boolean publishNow;
	private static volatile boolean publishSkinNow;
	private static volatile OutputStream out;
	private static volatile Socket socket;
	private static final java.util.concurrent.ConcurrentLinkedQueue<String[]> EVENTS = new java.util.concurrent.ConcurrentLinkedQueue<>();
	private static Thread thread;
	private static String lastPayload;
	private static String lastSkinPayload;
	private static long lastPublishRequest;

	private Presence() {
	}

	// ------------------------------------------------------------------ queries (render thread)

	public static boolean usesStarfall(UUID id) {
		Entry e = id == null ? null : USERS.get(id);
		return e != null && fresh(e);
	}

	public static boolean usesStarfall(String name) {
		return usesStarfall(uuidOf(name));
	}

	public static Cosmetics.Set cosmetics(UUID id) {
		Entry e = id == null ? null : USERS.get(id);
		return e != null && fresh(e) ? e.set() : null;
	}

	private static boolean fresh(Entry e) {
		return System.currentTimeMillis() / 1000 - e.seen() < STALE_SECONDS;
	}

	private static UUID uuidOf(String name) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.getNetworkHandler() == null || name == null) return null;
		PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(name);
		return entry == null ? null : entry.getProfile().id();
	}

	// ------------------------------------------------------------------ client tick

	public static void notifyEmoteChanged() {
		lastPayload = null;
		publishNow = true;
	}

	/** Enqueues an ephemeral real-time event (3D menu, remote friend control, nuclear sync) on the server topic. */
	public static void publishEvent(String kind, String data) {
		if (wantBase == null || kind == null || data == null) return;
		if (EVENTS.size() > 64) EVENTS.poll();
		EVENTS.offer(new String[]{kind, data});
	}

	private static String normalizeAddress(String raw) {
		String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
		if (s.endsWith(":25565")) s = s.substring(0, s.length() - 6);
		while (s.endsWith(".")) s = s.substring(0, s.length() - 1);
		return s;
	}

	private static boolean isLocalAddress(String addr) {
		return addr.startsWith("localhost") || addr.startsWith("127.") || addr.startsWith("192.168.")
			|| addr.startsWith("10.") || addr.startsWith("26.") || addr.startsWith("172.")
			|| addr.contains(".local") || addr.startsWith("[::1]");
	}

	/**
	 * Computes a shared LAN room ID purely from the sorted online player names in the tab list
	 * (ZERO chat messages or /msg commands are ever sent to the server!).
	 */
	private static String computeLanRoom(MinecraftClient mc) {
		if (mc.getNetworkHandler() == null) return null;
		java.util.List<String> names = new java.util.ArrayList<>();
		for (PlayerListEntry pe : mc.getNetworkHandler().getPlayerList()) {
			if (pe.getProfile() != null && pe.getProfile().name() != null) {
				names.add(pe.getProfile().name().toLowerCase(Locale.ROOT));
			}
		}
		if (names.size() < 2) return null;
		java.util.Collections.sort(names);
		// Use the lexicographically smallest player name in the LAN session so both host & guest always match!
		return hash("lan-room:" + names.get(0) + ":" + names.get(1));
	}

	public static void tick(MinecraftClient mc) {
		var cos = ModuleManager.COSMETICS;
		var emo = ModuleManager.EMOTES;
		var m3d = ModuleManager.WORLD_MENU_3D;
		var kfx = ModuleManager.KILL_EFFECTS;
		var pet = ModuleManager.COMPANION;
		var skn = ModuleManager.SKINS;
		boolean cosOn = cos.isEnabled() && (cos.shareAll.on() || cos.showAll.on());
		boolean emoOn = emo != null && emo.isEnabled() && (emo.shareEmotes.on() || emo.showOthers.on());
		boolean m3dOn = m3d != null && (m3d.showToFriends.on() || m3d.showVanillaToFriends.on() || m3d.allowFriendControl.on());
		boolean nukeOn = kfx != null && (kfx.shareNuclear.on() || kfx.seeFriendsNuclear.on());
		boolean petOn = pet != null && (pet.sharePet.on() || pet.showOthers.on());
		boolean sknOn = skn != null && (skn.shareSkins.on() || skn.showOthers.on());
		boolean on = cosOn || emoOn || m3dOn || nukeOn || petOn || sknOn;

		boolean lanHost = mc.isInSingleplayer() && mc.getServer() != null && mc.getServer().isRemote();
		ServerInfo server = mc.getCurrentServerEntry();
		boolean inWorld = mc.getNetworkHandler() != null && mc.player != null && mc.world != null;
		boolean lanSession = lanHost || (server != null && (server.isLocal() || isLocalAddress(normalizeAddress(server.address))));

		String base = null;
		if (on && inWorld) {
			if (lanSession) {
				String lanId = computeLanRoom(mc);
				if (lanId != null) {
					base = "starfall/r1/" + lanId;
				}
			} else if (server != null && !mc.isInSingleplayer()) {
				base = "starfall/p1/" + hash(normalizeAddress(server.address));
			}
		}
		if (base == null ? wantBase != null : !base.equals(wantBase)) {
			wantBase = base;
			USERS.clear();
			dev.starfall.client.emotes.Emotes.clearRemote();
			dev.starfall.client.render.CompanionRenderer.clearRemote();
			dev.starfall.client.skins.WeaponSkins.clearRemote();
			dev.starfall.client.LauncherProfile.clearRemoteSkins();
			lastPayload = null;
			lastSkinPayload = null;
			closeSocket(); // the worker reconnects to the new topic (or stays idle)
		}
		if (base == null) return;
		me = mc.player.getUuid();
		boolean shareCos = cos.isEnabled() && cos.shareAll.on();
		boolean shareEmo = emo != null && emo.isEnabled() && emo.shareEmotes.on();
		String petStr = pet != null ? pet.encodeLocal() : "";
		String wskStr = skn != null ? skn.encodeLocal() : "";
		String now = null;
		if (shareCos || shareEmo || !petStr.isEmpty() || !wskStr.isEmpty()) {
			String cosStr = shareCos ? Cosmetics.encode(Cosmetics.mine()) : "0,0,0";
			String emoStr = shareEmo ? dev.starfall.client.emotes.Emotes.encodeLocal() : "";
			now = cosStr + "|" + emoStr + "|" + petStr + "|" + wskStr;
		}
		long t = System.currentTimeMillis();
		if (!java.util.Objects.equals(now, lastPayload) || t - lastPublishRequest > REFRESH_MS) {
			lastPayload = now;
			lastPublishRequest = t;
			payload = now;
			publishNow = true;
		}
		String nextSkin = (skn != null && skn.shareSkins.on()) ? dev.starfall.client.LauncherProfile.encodeLocalSkin() : null;
		if (!java.util.Objects.equals(nextSkin, lastSkinPayload)) {
			lastSkinPayload = nextSkin;
			skinPayload = nextSkin;
			publishSkinNow = true;
		}
		if (thread == null || !thread.isAlive()) {
			thread = new Thread(Presence::run, "Starfall presence");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private static String hash(String s) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(("starfall:" + s).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(d, 0, 10);
		} catch (Exception e) {
			return Integer.toHexString(s.hashCode());
		}
	}

	// ------------------------------------------------------------------ worker

	private static void run() {
		int broker = 0;
		long backoff = 2000;
		while (true) {
			String base = wantBase;
			if (base == null) {
				sleep(1000);
				continue;
			}
			String host = BROKERS[broker % BROKERS.length];
			try {
				session(host, base);
				backoff = 2000;
			} catch (Exception e) {
				if (wantBase != null && base.equals(wantBase)) {
					StarfallClient.LOG.debug("Starfall presence: {} unavailable ({})", host, e.toString());
					broker++;
					sleep(backoff);
					backoff = Math.min(60000, backoff * 2);
				}
			} finally {
				closeSocket();
			}
		}
	}

	private static void session(String host, String base) throws IOException {
		Socket s = new Socket();
		s.connect(new InetSocketAddress(host, 1883), 8000);
		s.setSoTimeout(1000);
		socket = s;
		out = s.getOutputStream();
		DataInputStream in = new DataInputStream(s.getInputStream());
		UUID id = me;
		String myTopic = base + "/" + id.toString().replace("-", "");

		// CONNECT: clean session, keep-alive 60 s, retained empty will message clears our entry if we vanish
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		str(body, "MQTT");
		body.write(4);
		body.write(0x02 | 0x04 | 0x20);
		body.write(0);
		body.write(60);
		str(body, "sf-" + Long.toHexString(ThreadLocalRandom.current().nextLong()));
		str(body, myTopic);
		body.write(0);
		body.write(0);
		send(0x10, body.toByteArray());
		s.setSoTimeout(8000);
		int[] header = readHeader(in);
		byte[] ack = readBody(in, header[1]);
		if (header[0] >> 4 != 2 || ack.length < 2 || ack[1] != 0) throw new IOException("connect refused");
		s.setSoTimeout(80);

		body.reset();
		body.write(0);
		body.write(1);
		str(body, base + "/+");
		body.write(0);
		str(body, base + "/ev/+");
		body.write(0);
		str(body, base + "/sk/+");
		body.write(0);
		send(0x82, body.toByteArray());

		String mySkinTopic = base + "/sk/" + id.toString().replace("-", "");
		if (skinPayload != null) publishSkinNow = true;

		long lastPing = System.currentTimeMillis();
		while (base.equals(wantBase)) {
			if (publishNow) {
				publishNow = false;
				String p = payload;
				publish(myTopic, p == null ? new byte[0] : ("1|" + System.currentTimeMillis() / 1000 + "|" + p).getBytes(StandardCharsets.UTF_8));
			}
			if (publishSkinNow) {
				publishSkinNow = false;
				String sp = skinPayload;
				publish(mySkinTopic, sp == null ? new byte[0] : sp.getBytes(StandardCharsets.UTF_8));
			}
			String[] ev;
			while ((ev = EVENTS.poll()) != null) {
				publishEphemeral(base + "/ev/" + ev[0], ev[1].getBytes(StandardCharsets.UTF_8));
			}
			if (System.currentTimeMillis() - lastPing > 30000) {
				send(0xC0, new byte[0]);
				lastPing = System.currentTimeMillis();
			}
			int[] h;
			try {
				h = readHeader(in);
			} catch (SocketTimeoutException idle) {
				continue;
			}
			byte[] data = readBody(in, h[1]);
			if (h[0] >> 4 == 3) onPublish(h[0], data, base);
		}
		// left the server: remove our entry, then say goodbye
		publish(myTopic, new byte[0]);
		publish(mySkinTopic, new byte[0]);
		send(0xE0, new byte[0]);
	}

	private static void onPublish(int flags, byte[] data, String base) {
		if (data.length < 2) return;
		int tl = ((data[0] & 255) << 8) | (data[1] & 255);
		if (2 + tl > data.length) return;
		String topic = new String(data, 2, tl, StandardCharsets.UTF_8);
		int pos = 2 + tl + (((flags >> 1) & 3) > 0 ? 2 : 0);
		if (!topic.startsWith(base + "/")) return;
		String sub = topic.substring(base.length() + 1);
		if (sub.startsWith("ev/")) {
			String kind = sub.substring(3);
			int len = data.length - pos;
			if (len > 0 && len <= 8192) {
				FriendSync.onEvent(kind, new String(data, pos, len, StandardCharsets.UTF_8));
			}
			return;
		}
		if (sub.startsWith("sk/")) {
			String hex = sub.substring(3);
			if (hex.length() != 32) return;
			try {
				UUID id = new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
				if (id.equals(me)) return;
				int len = data.length - pos;
				if (len <= 0) {
					dev.starfall.client.LauncherProfile.setRemoteSkin(id, null);
				} else if (len <= 28000) {
					dev.starfall.client.LauncherProfile.setRemoteSkin(id, new String(data, pos, len, StandardCharsets.UTF_8));
				}
			} catch (Exception ignored) {
			}
			return;
		}
		String hex = sub;
		if (hex.length() != 32) return;
		UUID id;
		try {
			id = new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
		} catch (Exception e) {
			return;
		}
		int len = data.length - pos;
		if (len <= 0) {
			USERS.remove(id);
			dev.starfall.client.emotes.Emotes.setRemote(id, null);
			dev.starfall.client.render.CompanionRenderer.setRemote(id, null);
			dev.starfall.client.skins.WeaponSkins.setRemote(id, null);
			return;
		}
		if (len > 1536) return;
		String[] parts = new String(data, pos, len, StandardCharsets.UTF_8).split("\\|", -1);
		if (parts.length < 3 || !parts[0].equals("1")) return;
		try {
			long seen = Long.parseLong(parts[1]);
			if (System.currentTimeMillis() / 1000 - seen > STALE_SECONDS) return;
			if (USERS.size() >= MAX_USERS && !USERS.containsKey(id)) return;
			USERS.put(id, new Entry(Cosmetics.decode(parts[2]), seen));
			dev.starfall.client.emotes.Emotes.setRemote(id, parts.length >= 4 ? parts[3] : null);
			dev.starfall.client.render.CompanionRenderer.setRemote(id, parts.length >= 5 ? parts[4] : null);
			dev.starfall.client.skins.WeaponSkins.setRemote(id, parts.length >= 6 ? parts[5] : null);
		} catch (NumberFormatException ignored) {
		}
	}

	// ------------------------------------------------------------------ MQTT 3.1.1 framing

	private static void publish(String topic, byte[] payload) throws IOException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		str(body, topic);
		body.write(payload);
		send(0x31, body.toByteArray()); // QoS 0, retained
	}

	private static void publishEphemeral(String topic, byte[] payload) throws IOException {
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		str(body, topic);
		body.write(payload);
		send(0x30, body.toByteArray()); // QoS 0, non-retained live event
	}

	private static void str(ByteArrayOutputStream b, String s) {
		byte[] d = s.getBytes(StandardCharsets.UTF_8);
		b.write(d.length >> 8);
		b.write(d.length & 255);
		b.write(d, 0, d.length);
	}

	private static void send(int type, byte[] body) throws IOException {
		OutputStream o = out;
		if (o == null) throw new IOException("closed");
		ByteArrayOutputStream p = new ByteArrayOutputStream();
		p.write(type);
		int len = body.length;
		do {
			int digit = len % 128;
			len /= 128;
			p.write(len > 0 ? digit | 128 : digit);
		} while (len > 0);
		p.write(body, 0, body.length);
		synchronized (WRITE) {
			o.write(p.toByteArray());
			o.flush();
		}
	}

	private static int[] readHeader(InputStream in) throws IOException {
		int type = in.read();
		if (type < 0) throw new IOException("closed");
		int len = 0, mul = 1, b;
		do {
			b = in.read();
			if (b < 0) throw new IOException("closed");
			len += (b & 127) * mul;
			mul *= 128;
			if (mul > 128 * 128 * 128) throw new IOException("bad length");
		} while ((b & 128) != 0);
		return new int[]{type, len};
	}

	private static byte[] readBody(DataInputStream in, int len) throws IOException {
		if (len > 1 << 20) throw new IOException("too large");
		byte[] d = new byte[len];
		in.readFully(d);
		return d;
	}

	private static void closeSocket() {
		Socket s = socket;
		socket = null;
		out = null;
		if (s != null) {
			try {
				s.close();
			} catch (IOException ignored) {
			}
		}
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException ignored) {
		}
	}
}
