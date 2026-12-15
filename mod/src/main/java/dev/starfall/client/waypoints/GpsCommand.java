package dev.starfall.client.waypoints;

import dev.starfall.client.util.L;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * GPS from chat: ".gps X Y Z name" (or ".gps X Z name", Y is then your height) puts a waypoint there and leads you to it.
 * "~" means your own coordinate. ".gps off" turns the GPS off. The message never reaches the server.
 */
public final class GpsCommand {
	private GpsCommand() {
	}

	public static void register() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			String s = message.strip();
			String low = s.toLowerCase(java.util.Locale.ROOT);
			if (!(low.equals(".gps") || low.startsWith(".gps ") || low.equals(".гпс") || low.startsWith(".гпс "))) return true;
			MinecraftClient mc = MinecraftClient.getInstance();
			mc.execute(() -> run(mc, s.substring(4).strip()));
			return false;
		});
	}

	private static void run(MinecraftClient mc, String args) {
		if (mc.player == null) return;
		String[] t = args.isEmpty() ? new String[0] : args.split("\\s+");
		if (t.length == 1 && (t[0].equalsIgnoreCase("off") || t[0].equalsIgnoreCase("выкл"))) {
			Waypoints.setGps(null);
			say(mc, L.t("GPS выключен"), Formatting.GRAY);
			return;
		}
		int n = 0;
		int[] c = new int[3];
		double[] own = {mc.player.getX(), mc.player.getY(), mc.player.getZ()};
		while (n < 3 && n < t.length) {
			Integer v = number(t[n], own[n == 1 && countNumbers(t) == 2 ? 2 : n]);
			if (v == null) break;
			c[n++] = v;
		}
		if (n < 2) {
			say(mc, L.t("Напиши так: .gps X Y Z название (или .gps X Z название)"), Formatting.YELLOW);
			return;
		}
		int x, y, z;
		if (n == 3) { x = c[0]; y = c[1]; z = c[2]; }
		else { x = c[0]; y = (int)Math.floor(own[1]); z = c[1]; }
		StringBuilder name = new StringBuilder();
		for (int i = n; i < t.length; i++) name.append(i > n ? " " : "").append(t[i]);
		Waypoints.Waypoint w = Waypoints.add(name.toString(), x, y, z, false, true);
		say(mc, L.t("GPS ведёт к") + " «" + w.name + "»: " + x + " " + y + " " + z, Formatting.AQUA);
	}

	/** How many of the first three words are coordinates. */
	private static int countNumbers(String[] t) {
		int n = 0;
		while (n < 3 && n < t.length && number(t[n], 0) != null) n++;
		return n;
	}

	private static Integer number(String s, double own) {
		try {
			if (s.startsWith("~")) return (int)Math.floor(own + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0));
			return (int)Math.floor(Double.parseDouble(s.replace(',', '.')));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void say(MinecraftClient mc, String text, Formatting color) {
		mc.inGameHud.getChatHud().addMessage(Text.literal("[Starfall] ").formatted(Formatting.DARK_AQUA).append(Text.literal(text).formatted(color)));
	}
}
