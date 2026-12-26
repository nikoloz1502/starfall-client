package dev.starfall.client.social;

import dev.starfall.client.StarfallClient;
import net.minecraft.client.MinecraftClient;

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
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Always-on global MQTT transport for Starfall Friends & Group Chats!
 * Works ANYWHERE (Title Screen, Singleplayer, different multiplayer servers, LAN)
 * and sends ZERO /msg commands into Minecraft server chat (100% safe on all public servers).
 */
public final class GlobalChat {
	private static final String[] BROKERS = {"broker.hivemq.com", "broker.emqx.io", "test.mosquitto.org", "mqtt.eclipseprojects.io"};
	private static final long STALE_SEC = 180L;

	private record OutPacket(String topic, String payload, boolean retain) {
	}

	private static final ConcurrentLinkedQueue<OutPacket> OUTBOX = new ConcurrentLinkedQueue<>();
	private static final ConcurrentLinkedQueue<String> SUB_QUEUE = new ConcurrentLinkedQueue<>();
	private static final Set<String> SUBSCRIBED = ConcurrentHashMap.newKeySet();
	private static final Map<String, Long> ONLINE_FRIENDS = new ConcurrentHashMap<>();
	/** Where friends play: their topic → {"server"|"single"|"lan"|"menu", address}. */
	private static final Map<String, String[]> FRIEND_WHERE = new ConcurrentHashMap<>();
	private static volatile String lastWhere;
	private static long lastWhereCheckMs;
	private static final Object WRITE = new Object();

	private static volatile String activeNick = "";
	private static volatile boolean stopping;
	private static volatile boolean connected;
	private static volatile OutputStream out;
	private static volatile Socket socket;
	private static Thread thread;
	private static long lastSyncCheckMs;

	private GlobalChat() {
	}

	public static boolean isConnected() {
		return connected;
	}

	public static String myName() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc != null && mc.getSession() != null && mc.getSession().getUsername() != null && !mc.getSession().getUsername().isBlank()) {
			return mc.getSession().getUsername();
		}
		return Net.me();
	}

	public static boolean isFriendGloballyOnline(String name) {
		if (name == null || name.isBlank()) return false;
		if (name.equalsIgnoreCase(myName())) return true;
		Long ts = ONLINE_FRIENDS.get(name.toLowerCase(Locale.ROOT));
		return ts != null && (System.currentTimeMillis() / 1000L - ts) < STALE_SEC;
	}

	public static void tick(MinecraftClient mc) {
		if (stopping) return;
		String me = myName();
		if (me == null || me.isBlank()) return;
		if (!me.equalsIgnoreCase(activeNick)) {
			activeNick = me;
			SUBSCRIBED.clear();
			closeSocket();
		}
		if (thread == null || !thread.isAlive()) {
			thread = new Thread(GlobalChat::run, "Starfall GlobalChat");
			thread.setDaemon(true);
			thread.start();
		}
		long now = System.currentTimeMillis();
		if (connected && now - lastSyncCheckMs > 3000L) {
			lastSyncCheckMs = now;
			syncSubscriptions();
		}
		if (connected && now - lastWhereCheckMs > 2000L) {
			lastWhereCheckMs = now;
			String where = whereNow(mc);
			if (!where.equals(lastWhere)) {
				lastWhere = where;
				enqueue(whereTopic(me), where.isEmpty() ? "" : me + "|" + (now / 1000L) + "|" + where, true);
			}
		}
	}

	/** "server|address", "single|", "lan|", "menu|" or "" when the player hides it. */
	private static String whereNow(MinecraftClient mc) {
		if (!dev.starfall.client.module.ModuleManager.INTERFACE.shareServer.on()) return "";
		if (mc.world == null) return "menu|";
		if (mc.isInSingleplayer()) return "single|";
		net.minecraft.client.network.ServerInfo srv = mc.getCurrentServerEntry();
		if (srv == null || srv.address == null || srv.address.isBlank()) return "lan|";
		String addr = srv.address.trim().toLowerCase(Locale.ROOT);
		if (addr.endsWith(":25565")) addr = addr.substring(0, addr.length() - 6);
		boolean local = addr.startsWith("localhost") || addr.startsWith("127.") || addr.startsWith("192.168.") || addr.startsWith("10.")
			|| addr.startsWith("172.") || addr.startsWith("26.") || addr.contains(".local") || addr.startsWith("[");
		return local || !addr.matches("[a-z0-9._:-]{1,80}") ? "lan|" : "server|" + addr;
	}

	/** Short text of where an online friend plays, or null when unknown or offline. */
	public static String friendWhere(String name) {
		if (name == null || !isFriendGloballyOnline(name)) return null;
		String[] w = FRIEND_WHERE.get(whereTopic(name));
		if (w == null) return null;
		return switch (w[0]) {
			case "server" -> dev.starfall.client.util.L.t("§bиграет на ") + w[1];
			case "single" -> dev.starfall.client.util.L.t("§bв одиночной игре");
			case "lan" -> dev.starfall.client.util.L.t("§bв сетевой игре");
			case "menu" -> dev.starfall.client.util.L.t("§bв главном меню");
			default -> null;
		};
	}

	public static void syncSubscriptions() {
		if (!connected) return;
		for (String f : Friends.all()) {
			ensureSub(onlineTopic(f));
			ensureSub(whereTopic(f));
		}
		for (Friends.GroupChat g : Friends.groups()) {
			ensureSub(groupTopic(g.code));
		}
	}

	public static void subscribeGroup(String code) {
		if (code != null && !code.isBlank()) ensureSub(groupTopic(code));
	}

	public static void subscribeFriendOnline(String name) {
		if (name != null && !name.isBlank()) {
			ensureSub(onlineTopic(name));
			ensureSub(whereTopic(name));
		}
	}

	private static void ensureSub(String topic) {
		if (SUBSCRIBED.add(topic)) {
			SUB_QUEUE.offer(topic);
		}
	}

	public static void sendUserPacket(String targetNick, String type, String data) {
		if (targetNick == null || targetNick.isBlank()) return;
		String me = myName();
		if (me == null || me.isBlank()) return;
		String payload = type + "|" + me + "|" + (data == null ? "" : data);
		enqueue(userTopic(targetNick), payload, false);
		// Also store in a retained peer mailbox so friends who are offline / switching servers receive it when they connect!
		if ("DM".equals(type) || "REQ".equals(type) || "ACC".equals(type) || "GINV".equals(type)) {
			long ts = System.currentTimeMillis();
			enqueue(mailboxTopic(targetNick, me), ts + "|" + payload, true);
		}
	}

	public static void sendGroupMessage(String groupCode, String groupName, String text) {
		if (groupCode == null || groupCode.isBlank()) return;
		String me = myName();
		if (me == null || me.isBlank()) return;
		String nameB64 = b64(groupName == null ? groupCode : groupName);
		String textB64 = b64(text == null ? "" : text);
		String payload = "GMSG|" + groupCode.toUpperCase(Locale.ROOT) + "|" + me + "|" + nameB64 + "|" + textB64;
		enqueue(groupTopic(groupCode), payload, false);
	}

	public static void sendGroupInvite(String targetNick, String groupCode, String groupName) {
		if (targetNick == null || targetNick.isBlank() || groupCode == null || groupCode.isBlank()) return;
		String data = groupCode.toUpperCase(Locale.ROOT) + ":" + b64(groupName == null ? groupCode : groupName);
		sendUserPacket(targetNick, "GINV", data);
	}

	public static void stop() {
		stopping = true;
		closeSocket();
	}

	private static void enqueue(String topic, String payload, boolean retain) {
		if (OUTBOX.size() > 128) OUTBOX.poll();
		OUTBOX.offer(new OutPacket(topic, payload, retain));
	}

	private static String userTopic(String nick) {
		return "starfall/c2/u/" + hash("u:" + nick.trim().toLowerCase(Locale.ROOT));
	}

	private static String mailboxTopic(String to, String from) {
		return "starfall/c2/mb/" + hash("u:" + to.trim().toLowerCase(Locale.ROOT)) + "/" + hash("u:" + from.trim().toLowerCase(Locale.ROOT));
	}

	private static String mailboxWildcard(String me) {
		return "starfall/c2/mb/" + hash("u:" + me.trim().toLowerCase(Locale.ROOT)) + "/+";
	}

	private static String onlineTopic(String nick) {
		return "starfall/c2/on/" + hash("on:" + nick.trim().toLowerCase(Locale.ROOT));
	}

	private static String whereTopic(String nick) {
		return "starfall/c2/srv/" + hash("srv:" + nick.trim().toLowerCase(Locale.ROOT));
	}

	private static String groupTopic(String code) {
		return "starfall/c2/g/" + hash("g:" + code.trim().toUpperCase(Locale.ROOT));
	}

	private static String hash(String s) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(("starfall-chat:" + s).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(d, 0, 12);
		} catch (Exception e) {
			return Integer.toHexString(s.hashCode());
		}
	}

	public static String b64(String s) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
	}

	public static String unb64(String s) {
		try {
			return new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8);
		} catch (Exception e) {
			return "";
		}
	}

	// =========================================================================
	// MQTT 3.1.1 WORKER (Clean, zero dependencies, automatic broker failover)
	// =========================================================================

	private static void run() {
		int brokerIdx = 0;
		long backoff = 1500L;
		while (!stopping) {
			String nick = activeNick;
			if (nick == null || nick.isBlank()) {
				sleep(1000L);
				continue;
			}
			String host = BROKERS[brokerIdx % BROKERS.length];
			try {
				session(host, nick);
				backoff = 1500L;
			} catch (Exception e) {
				if (!stopping) {
					StarfallClient.LOG.debug("Starfall GlobalChat: {} unavailable ({})", host, e.toString());
					brokerIdx++;
					sleep(backoff);
					backoff = Math.min(30000L, backoff * 2L);
				}
			} finally {
				connected = false;
				closeSocket();
			}
		}
	}

	private static void session(String host, String nick) throws IOException {
		Socket s = new Socket();
		s.connect(new InetSocketAddress(host, 1883), 7000);
		s.setSoTimeout(350);
		socket = s;
		out = s.getOutputStream();
		DataInputStream in = new DataInputStream(s.getInputStream());

		String myOnTopic = onlineTopic(nick);
		String myInbox = userTopic(nick);

		// CONNECT with retained empty Will so our online status clears when we exit Minecraft
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		str(body, "MQTT");
		body.write(4);
		body.write(0x26); // clean session + will flag + will retain
		body.write(0);
		body.write(45); // keep-alive 45s
		str(body, "sfc2-" + Long.toHexString(ThreadLocalRandom.current().nextLong()));
		str(body, myOnTopic);
		str(body, "");
		send(0x10, body.toByteArray());

		int header = in.readUnsignedByte();
		int len = readVarInt(in);
		byte[] ack = in.readNBytes(len);
		if (header != 0x20 || ack.length < 2 || ack[1] != 0) {
			throw new IOException("CONNACK rejected");
		}

		connected = true;
		SUBSCRIBED.clear();
		SUB_QUEUE.clear();

		// Subscribe to personal inbox + retained offline mailbox + all friends' online topics + all joined groups!
		int pktId = 1;
		subscribeNow(pktId++, myInbox);
		SUBSCRIBED.add(myInbox);
		String myMb = mailboxWildcard(nick);
		subscribeNow(pktId++, myMb);
		SUBSCRIBED.add(myMb);
		for (String f : Friends.all()) {
			for (String t : new String[]{onlineTopic(f), whereTopic(f)}) {
				subscribeNow(pktId++, t);
				SUBSCRIBED.add(t);
			}
		}
		lastWhere = null; // tell friends again after every reconnect
		for (Friends.GroupChat g : Friends.groups()) {
			String t = groupTopic(g.code);
			subscribeNow(pktId++, t);
			SUBSCRIBED.add(t);
		}

		// Announce ourselves online right away!
		publishNow(myOnTopic, nick + "|" + (System.currentTimeMillis() / 1000L), true);
		long lastPing = System.currentTimeMillis();
		long lastHeartbeat = System.currentTimeMillis();

		while (!stopping && nick.equalsIgnoreCase(activeNick)) {
			// Process pending dynamic subscriptions
			String subTopic;
			while ((subTopic = SUB_QUEUE.poll()) != null) {
				subscribeNow(pktId++, subTopic);
			}
			// Flush outgoing messages
			OutPacket pkt;
			while ((pkt = OUTBOX.poll()) != null) {
				publishNow(pkt.topic(), pkt.payload(), pkt.retain());
			}
			long now = System.currentTimeMillis();
			if (now - lastPing > 22000L) {
				send(0xC0, new byte[0]);
				lastPing = now;
			}
			if (now - lastHeartbeat > 55000L) {
				publishNow(myOnTopic, nick + "|" + (now / 1000L), true);
				lastHeartbeat = now;
			}

			int type;
			try {
				type = in.readUnsignedByte();
			} catch (SocketTimeoutException timeout) {
				continue;
			}
			int rlen = readVarInt(in);
			byte[] data = in.readNBytes(rlen);
			if ((type & 0xF0) == 0x30) {
				handlePublish(type, data);
			}
		}
		// Cleanly clear retained online presence before disconnecting
		try {
			publishNow(myOnTopic, "", true);
			publishNow(whereTopic(nick), "", true);
		} catch (Exception ignored) {
		}
	}

	private static void handlePublish(int flags, byte[] data) {
		if (data.length < 2) return;
		int tlen = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
		int pos = 2 + tlen;
		if (pos > data.length) return;
		String topic = new String(data, 2, tlen, StandardCharsets.UTF_8);
		int qos = (flags >> 1) & 3;
		if (qos > 0) pos += 2;
		if (pos > data.length) return;
		String msg = new String(data, pos, data.length - pos, StandardCharsets.UTF_8);

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null) return;

		if (topic.startsWith("starfall/c2/srv/")) {
			String[] p = msg.split("\\|", 4);
			if (p.length == 4 && !p[0].isBlank()) FRIEND_WHERE.put(topic, new String[]{p[2], p[3]});
			else FRIEND_WHERE.remove(topic); // cleared: the friend left the game
			return;
		}
		if (topic.startsWith("starfall/c2/on/")) {
			if (msg.isEmpty()) return;
			int bar = msg.indexOf('|');
			if (bar > 0) {
				String who = msg.substring(0, bar).toLowerCase(Locale.ROOT);
				try {
					long ts = Long.parseLong(msg.substring(bar + 1));
					ONLINE_FRIENDS.put(who, ts);
				} catch (Exception ignored) {
				}
			}
			return;
		}

		if (topic.startsWith("starfall/c2/mb/")) {
			if (msg.isEmpty()) return;
			int bar = msg.indexOf('|');
			if (bar <= 0) return;
			try {
				long ts = Long.parseLong(msg.substring(0, bar));
				if (System.currentTimeMillis() - ts > 7L * 86400_000L) return;
			} catch (Exception ignored) {
			}
			msg = msg.substring(bar + 1);
			topic = "starfall/c2/u/mb";
		}

		if (topic.startsWith("starfall/c2/u/")) {
			String[] p = msg.split("\\|", 3);
			if (p.length < 3) return;
			String kind = p[0];
			String from = p[1];
			String body = p[2];
			if (from.equalsIgnoreCase(activeNick)) return;
			mc.execute(() -> {
				switch (kind) {
					case "REQ" -> Friends.onRequest(from);
					case "ACC" -> Friends.onAccept(from);
					case "DEC" -> Friends.onDecline(from);
					case "DEL" -> Friends.onRemoved(from);
					case "DM" -> Friends.onGlobalDirectMessage(from, body);
					case "GINV" -> Friends.onGroupInvite(from, body);
					case "CHESS" -> dev.starfall.client.gui.games.ChessGame.onRemotePacket(from, body);
				}
			});
			return;
		}

		if (topic.startsWith("starfall/c2/g/")) {
			String[] p = msg.split("\\|", 5);
			if (p.length < 5 || !"GMSG".equals(p[0])) return;
			String code = p[1];
			String from = p[2];
			String gName = unb64(p[3]);
			String text = unb64(p[4]);
			if (from.equalsIgnoreCase(activeNick)) return; // already added locally on send
			mc.execute(() -> Friends.onGroupMessage(code, gName, from, text));
		}
	}

	private static void subscribeNow(int pktId, String topic) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		b.write((pktId >> 8) & 0xFF);
		b.write(pktId & 0xFF);
		str(b, topic);
		b.write(0); // QoS 0
		send(0x82, b.toByteArray());
	}

	private static void publishNow(String topic, String payload, boolean retain) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		str(b, topic);
		b.write(payload.getBytes(StandardCharsets.UTF_8));
		send(retain ? 0x31 : 0x30, b.toByteArray());
	}

	private static void send(int header, byte[] body) throws IOException {
		OutputStream o = out;
		if (o == null) return;
		synchronized (WRITE) {
			o.write(header);
			int n = body.length;
			do {
				int b = n & 0x7F;
				n >>>= 7;
				if (n > 0) b |= 0x80;
				o.write(b);
			} while (n > 0);
			o.write(body);
			o.flush();
		}
	}

	private static void str(ByteArrayOutputStream b, String s) {
		byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
		b.write((bytes.length >> 8) & 0xFF);
		b.write(bytes.length & 0xFF);
		b.writeBytes(bytes);
	}

	private static int readVarInt(InputStream in) throws IOException {
		int v = 0, shift = 0, b;
		do {
			b = in.read();
			if (b < 0) throw new IOException("EOF");
			v |= (b & 0x7F) << shift;
			shift += 7;
		} while ((b & 0x80) != 0);
		return v;
	}

	private static void closeSocket() {
		Socket s = socket;
		socket = null;
		out = null;
		if (s != null) {
			try {
				s.close();
			} catch (Exception ignored) {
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
