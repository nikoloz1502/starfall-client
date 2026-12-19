package dev.starfall.client.social;

import dev.starfall.client.StarfallClient;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Starfall-to-Starfall messages without any server-side mod: they travel as private messages
 * ({@code /msg nick sf1:from:TYPE:data}) between two players on the same server, and are hidden from chat on arrival.
 */
public final class Net {
	private static final Pattern PAYLOAD = Pattern.compile("sf1:([A-Za-z0-9_]{1,16}):([A-Z_]{2,12}):([A-Za-z0-9_,.\\-]*)");

	private Net() {
	}

	public static String me() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.getSession() != null ? mc.getSession().getUsername() : "player";
	}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> handle(message));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || handle(message));
	}

	/** @return false to hide the message (it was a Starfall payload). */
	private static boolean handle(Text message) {
		String s = message.getString();
		if (!s.contains("sf1:")) return true;
		Matcher m = PAYLOAD.matcher(s);
		if (!m.find()) return false;
		String from = m.group(1), type = m.group(2), data = m.group(3);
		if (from.equalsIgnoreCase(me())) return false; // echo of our own whisper
		try {
			dispatch(from, type, data);
		} catch (Exception e) {
			StarfallClient.LOG.warn("Bad Starfall message from {}: {}", from, s);
		}
		return false;
	}

	private static void dispatch(String from, String type, String data) {
		switch (type) {
			case "REQ" -> Friends.onRequest(from);
			case "ACC" -> Friends.onAccept(from);
			case "DEC" -> Friends.onDecline(from);
			case "DEL" -> Friends.onRemoved(from);
			case "HI" -> Friends.onHello(from, data);
			case "MSG" -> Friends.onMessage(from, data);
			case "PING" -> dev.starfall.client.markers.Markers.onRemote(from, data);
			case "BS_INV" -> Friends.onInvite(from);
			case "ROOM" -> Presence.onRoomHint(from, data);
			case "NUKE" -> FriendSync.onNetNuclear(from, data);
			case "MCTRL" -> FriendSync.onNetControl(from, data);
			case "MSNAP" -> FriendSync.onNetSnapshot(from, data);
			case "M3D" -> FriendSync.onNetMenu3D(from, data);
			default -> {
				if (type.startsWith("BS_")) BattleNet.onMessage(from, type, data);
			}
		}
	}

	public static void send(String to, String type, String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.getNetworkHandler() == null) return;
		mc.getNetworkHandler().sendChatCommand("msg " + to + " sf1:" + me() + ":" + type.toUpperCase(Locale.ROOT) + ":" + data);
	}

	public static void notify(String text) {
		MinecraftClient mc = MinecraftClient.getInstance();
		mc.execute(() -> mc.inGameHud.getChatHud().addMessage(Text.literal(text)));
	}
}
