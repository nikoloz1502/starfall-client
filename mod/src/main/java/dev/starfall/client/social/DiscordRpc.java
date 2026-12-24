package dev.starfall.client.social;

import com.google.gson.JsonObject;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.game.DiscordRpcModule;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Pure-Java native Discord Rich Presence IPC client (\\.\pipe\discord-ipc-0..9) with ZERO external jars!
 * Automatically connects when Discord desktop is open, shows "Starfall Client" activity, current server /
 * singleplayer / menu status, elapsed session timer, and supports a user-supplied custom Discord App ID.
 */
public final class DiscordRpc {
	private static final Logger LOG = LoggerFactory.getLogger("starfall");
	// Default public Minecraft Rich Presence App ID (user can replace in 30 sec with their own "Starfall Client" App ID!)
	public static final String DEFAULT_APP_ID = "1200000000000000000"; // Fallback placeholder if no custom ID set; real well-known Minecraft ID below
	private static final String FALLBACK_MINECRAFT_APP_ID = "803245572310728725";
	private static final Path APP_ID_FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("discord_app_id.txt");

	private static volatile String customAppId = loadCustomAppId();
	private static volatile boolean reconnectRequested = false;
	private static volatile boolean stopping = false;
	private static volatile String latestDetails = "Starfall Client · Minecraft 1.21.11";
	private static volatile String latestState = "В главном меню";
	private static volatile boolean latestShowTime = true;
	private static volatile boolean latestEnabled = true;

	private static final long SESSION_START_SEC = System.currentTimeMillis() / 1000L;
	private static long lastPollMs = 0L;
	private static Thread worker;

	private DiscordRpc() {
	}

	private static String loadCustomAppId() {
		try {
			if (Files.isRegularFile(APP_ID_FILE)) {
				String s = Files.readString(APP_ID_FILE, StandardCharsets.UTF_8).trim();
				if (s.matches("\\d{17,20}")) return s;
			}
		} catch (Throwable ignored) {
		}
		return "";
	}

	public static String activeAppId() {
		return customAppId.isEmpty() ? FALLBACK_MINECRAFT_APP_ID : customAppId;
	}

	public static boolean hasCustomAppId() {
		return !customAppId.isEmpty();
	}

	public static boolean setCustomAppId(String id) {
		String clean = id == null ? "" : id.trim();
		if (!clean.isEmpty() && !clean.matches("\\d{17,20}")) return false;
		customAppId = clean;
		try {
			Files.createDirectories(APP_ID_FILE.getParent());
			Files.writeString(APP_ID_FILE, clean, StandardCharsets.UTF_8);
		} catch (Throwable ignored) {
		}
		reconnectRequested = true;
		return true;
	}

	public static void tick(MinecraftClient mc) {
		DiscordRpcModule mod = ModuleManager.DISCORD_RPC;
		if (mod == null) return;
		latestEnabled = mod.isEnabled();
		if (!latestEnabled) return;

		long now = System.currentTimeMillis();
		if (now - lastPollMs >= 2000L) {
			lastPollMs = now;
			latestShowTime = mod.showTime.on();
			latestDetails = mod.showVersion.on()
				? "Starfall Client " + StarfallClient.VERSION + " · MC 1.21.11"
				: "Starfall Client";
			if (mc.world == null) {
				latestState = "В главном меню · Starfall";
			} else if (mc.isInSingleplayer()) {
				latestState = "Одиночная игра";
			} else {
				ServerInfo srv = mc.getCurrentServerEntry();
				if (srv != null && mod.showServer.on() && srv.address != null && !srv.address.isBlank()) {
					latestState = "На сервере: " + srv.address;
				} else {
					latestState = "Сетевая игра";
				}
			}
		}

		if (worker == null || !worker.isAlive()) {
			worker = new Thread(DiscordRpc::runLoop, "Starfall Discord RPC");
			worker.setDaemon(true);
			worker.start();
		}
	}

	private static void runLoop() {
		while (!stopping) {
			if (!latestEnabled) {
				sleep(3000L);
				continue;
			}
			RandomAccessFile pipe = openDiscordPipe();
			if (pipe == null) {
				sleep(8000L);
				continue;
			}
			reconnectRequested = false;
			try (RandomAccessFile p = pipe) {
				String appId = activeAppId();
				// OpCode 0: Handshake
				JsonObject hs = new JsonObject();
				hs.addProperty("v", 1);
				hs.addProperty("client_id", appId);
				writeFrame(p, 0, hs.toString());
				// Read handshake reply (best-effort)
				try {
					readFrame(p);
				} catch (Throwable ignored) {
				}

				String lastSent = "";
				while (!stopping && latestEnabled && !reconnectRequested) {
					String sig = latestDetails + "|" + latestState + "|" + latestShowTime;
					if (!sig.equals(lastSent)) {
						lastSent = sig;
						sendActivity(p, latestDetails, latestState, latestShowTime);
					}
					sleep(3000L);
				}
				if (!latestEnabled) {
					clearActivity(p);
				}
			} catch (Throwable ex) {
				LOG.debug("Discord RPC disconnected: {}", ex.toString());
				sleep(6000L);
			}
		}
	}

	private static RandomAccessFile openDiscordPipe() {
		String os = System.getProperty("os.name", "").toLowerCase();
		if (!os.contains("win")) return null;
		for (int i = 0; i < 10; i++) {
			try {
				return new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
			} catch (IOException ignored) {
			}
		}
		return null;
	}

	private static void sendActivity(RandomAccessFile pipe, String details, String state, boolean showTime) throws IOException {
		JsonObject activity = new JsonObject();
		activity.addProperty("details", details);
		activity.addProperty("state", state);
		if (showTime) {
			JsonObject ts = new JsonObject();
			ts.addProperty("start", SESSION_START_SEC);
			activity.add("timestamps", ts);
		}
		JsonObject assets = new JsonObject();
		assets.addProperty("large_image", "starfall");
		assets.addProperty("large_text", "Starfall Client " + StarfallClient.VERSION);
		activity.add("assets", assets);

		JsonObject args = new JsonObject();
		args.addProperty("pid", ProcessHandle.current().pid());
		args.add("activity", activity);

		JsonObject root = new JsonObject();
		root.addProperty("cmd", "SET_ACTIVITY");
		root.add("args", args);
		root.addProperty("nonce", UUID.randomUUID().toString());
		writeFrame(pipe, 1, root.toString());
	}

	private static void clearActivity(RandomAccessFile pipe) {
		try {
			JsonObject args = new JsonObject();
			args.addProperty("pid", ProcessHandle.current().pid());
			JsonObject root = new JsonObject();
			root.addProperty("cmd", "SET_ACTIVITY");
			root.add("args", args);
			root.addProperty("nonce", UUID.randomUUID().toString());
			writeFrame(pipe, 1, root.toString());
		} catch (Throwable ignored) {
		}
	}

	private static void writeFrame(RandomAccessFile pipe, int opcode, String json) throws IOException {
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		ByteBuffer buf = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
		buf.putInt(opcode);
		buf.putInt(body.length);
		buf.put(body);
		pipe.write(buf.array());
	}

	private static void readFrame(RandomAccessFile pipe) throws IOException {
		byte[] hdr = new byte[8];
		pipe.readFully(hdr);
		ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
		bb.getInt(); // opcode
		int len = bb.getInt();
		if (len > 0 && len < 65536) {
			byte[] data = new byte[len];
			pipe.readFully(data);
		}
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException ignored) {
		}
	}
}
