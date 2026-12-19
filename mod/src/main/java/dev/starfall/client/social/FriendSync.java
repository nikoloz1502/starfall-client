package dev.starfall.client.social;

import dev.starfall.client.Config;
import dev.starfall.client.gui.StarfallPauseScreen;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.WorldMenu3D;
import dev.starfall.client.util.L;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.StatsScreen;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;
import java.util.UUID;

/**
 * Real-time multiplayer sync over Presence MQTT ephemeral events (ev/*) for:
 *  - 3D World Menu & Vanilla Minecraft Menu projection visible to friends (with live cursor & click ripples)
 *  - Remote friend control of your Starfall menu & Minecraft menu at any time (when allowed)
 *  - Synchronized 3D Nuclear Explosion & Israel Strike kill effects visible to friends (toggleable)
 */
public final class FriendSync {
	private FriendSync() {
	}

	public static void broadcastMenu3D(String payload) {
		Presence.publishEvent("m3d", payload);
	}

	public static void sendMenuControl(UUID targetUuid, String action, String arg) {
		if (targetUuid == null) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		String safeArg = arg == null ? "" : arg.replace("|", "_").replace("\n", "");
		String msg = targetUuid.toString() + "|" + mc.player.getUuid().toString() + "|" + Net.me() + "|" + action + "|" + safeArg;
		Presence.publishEvent("mctrl", msg);
	}

	public static void broadcastNuclear(Vec3d pos, float scale, boolean israelDrop) {
		if (!ModuleManager.KILL_EFFECTS.shareNuclear.on()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		String payload = String.format(Locale.ROOT, "%s|%.2f|%.2f|%.2f|%.2f|%d",
			mc.player.getUuid().toString(), pos.x, pos.y, pos.z, scale, israelDrop ? 1 : 0);
		Presence.publishEvent("nuke", payload);
	}

	/** Called on MQTT worker thread whenever a Starfall event arrives on the current server. */
	public static void onEvent(String kind, String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		switch (kind) {
			case "m3d" -> WorldMenu3D.onRemoteMenuPacket(data);
			case "mctrl" -> handleControlPacket(mc, data);
			case "nuke" -> handleNuclearPacket(mc, data);
		}
	}

	private static void handleNuclearPacket(MinecraftClient mc, String data) {
		if (!ModuleManager.KILL_EFFECTS.seeFriendsNuclear.on()) return;
		String[] p = data.split("\\|");
		if (p.length < 6) return;
		try {
			UUID sender = UUID.fromString(p[0]);
			if (mc.player != null && sender.equals(mc.player.getUuid())) return;
			// Show if sender is a friend OR uses Starfall on the same server (friends always prioritized)
			double x = Double.parseDouble(p[1]);
			double y = Double.parseDouble(p[2]);
			double z = Double.parseDouble(p[3]);
			float scale = Math.max(0.5f, Math.min(3.5f, Float.parseFloat(p[4])));
			boolean israel = "1".equals(p[5]);
			mc.execute(() -> ModuleManager.KILL_EFFECTS.playRemoteNuclear(new Vec3d(x, y, z), scale, israel));
		} catch (Exception ignored) {
		}
	}

	private static void handleControlPacket(MinecraftClient mc, String data) {
		if (ModuleManager.WORLD_MENU_3D == null || !ModuleManager.WORLD_MENU_3D.allowFriendControl.on()) return;
		String[] p = data.split("\\|", 5);
		if (p.length < 5) return;
		try {
			UUID target = UUID.fromString(p[0]);
			if (mc.player == null || !target.equals(mc.player.getUuid())) return;
			String senderName = p[2];
			if (!Friends.isFriend(senderName)) return; // Only confirmed friends can control your menu!
			String action = p[3];
			String arg = p[4];

			mc.execute(() -> {
				switch (action) {
					case "OPEN3D" -> {
						mc.setScreen(null);
						WorldMenu3D.open(mc);
						Toasts.push(L.t("Меню 3D"), senderName + L.t(" открыл ваше 3D-меню"));
					}
					case "CLOSE3D" -> {
						WorldMenu3D.dissolveWithClick();
						Toasts.push(L.t("Меню 3D"), senderName + L.t(" закрыл ваше 3D-меню"));
					}
					case "OPEN2D" -> {
						WorldMenu3D.closeImmediate();
						mc.setScreen(new StarfallScreen(null));
						Toasts.push("Starfall", senderName + L.t(" открыл меню клиента"));
					}
					case "SCALE" -> {
						try {
							double s = Math.max(0.5, Math.min(2.2, Double.parseDouble(arg)));
							ModuleManager.WORLD_MENU_3D.menuScale.set(s);
							Config.save();
							UiSounds.click(true);
						} catch (NumberFormatException ignored) {
						}
					}
					case "TAB" -> {
						try {
							WorldMenu3D.setTab(Integer.parseInt(arg));
							UiSounds.click(true);
						} catch (NumberFormatException ignored) {
						}
					}
					case "TOGGLE" -> {
						for (Module m : ModuleManager.all()) {
							if (m.id.equals(arg) && m.isToggleable()) {
								m.toggle();
								UiSounds.click(m.isEnabled());
								Config.save();
								Toasts.push(senderName, m.label() + ": " + (m.isEnabled() ? "ON" : "OFF"));
								break;
							}
						}
					}
					case "FAV" -> {
						for (Module m : ModuleManager.all()) {
							if (m.id.equals(arg) && m.category.listed()) {
								m.favorite = !m.favorite;
								UiSounds.click(m.favorite);
								Config.save();
								break;
							}
						}
					}
					case "MCCLICK" -> {
						switch (arg) {
							case "PAUSE" -> mc.setScreen(ModuleManager.INTERFACE.customPause.on() ? new StarfallPauseScreen() : new net.minecraft.client.gui.screen.GameMenuScreen(true));
							case "OPTIONS" -> mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options));
							case "INVENTORY" -> {
								if (mc.player != null) mc.setScreen(new InventoryScreen(mc.player));
							}
							case "ADVANCEMENTS" -> {
								if (mc.player != null) mc.setScreen(new AdvancementsScreen(mc.player.networkHandler.getAdvancementHandler(), mc.currentScreen));
							}
							case "STATS" -> {
								if (mc.player != null) mc.setScreen(new StatsScreen(mc.currentScreen, mc.player.getStatHandler()));
							}
							case "RESUME" -> {
								mc.setScreen(null);
								mc.mouse.lockCursor();
							}
						}
						UiSounds.click(true);
						Toasts.push(senderName, L.t("Управляет вашим меню: ") + arg);
					}
				}
			});
		} catch (Exception ignored) {
		}
	}
}
