package dev.starfall.client.social;

import dev.starfall.client.Config;
import dev.starfall.client.gui.StarfallPauseScreen;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.WorldMenu3D;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.StatsScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.math.Vec3d;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dual-transport real-time multiplayer sync (Presence MQTT + direct Net /msg fallback with eventId deduplication):
 *  - Works reliably on public servers AND LAN / Radmin / Hamachi worlds!
 *  - 3D World Menu & Vanilla Minecraft Menu projection visible to friends
 *  - Remote editing of modules & EVERY module setting ONLY WHILE the owner's menu is currently open
 *  - Synchronized 3D Nuclear Explosion & Israel Airplane-Drop kill effects visible to friends
 */
public final class FriendSync {
	private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() & 0x7FFF));
	private static final Set<String> SEEN = Collections.newSetFromMap(new LinkedHashMap<String, Boolean>(128, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
			return size() > 160;
		}
	});

	private FriendSync() {
	}

	private static String nextEventId() {
		return Integer.toHexString(SEQ.incrementAndGet() & 0xFFFFF);
	}

	private static boolean markSeen(String key) {
		synchronized (SEEN) {
			return SEEN.add(key);
		}
	}

	private static String b64Enc(String raw) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	private static String b64Dec(String encoded) {
		try {
			return new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
		} catch (Exception e) {
			return "";
		}
	}

	private static boolean isAllowedController(String senderName) {
		var m = ModuleManager.WORLD_MENU_3D;
		if (m == null || !m.allowFriendControl.on()) return false;
		if (m.friendsOnlyControl.on() && !Friends.isFriend(senderName)) return false;
		return true;
	}

	public static boolean isOwnerMenuCurrentlyOpen(MinecraftClient mc) {
		return WorldMenu3D.isOpen() || mc.currentScreen != null;
	}

	// =========================================================================
	// OUTBOUND: 3D MENU, SNAPSHOT, CONTROL, NUCLEAR
	// =========================================================================

	public static void broadcastMenu3D(String payload, boolean importantNetFallback) {
		Presence.publishEvent("m3d", payload);
		if (importantNetFallback) {
			String enc = b64Enc(payload);
			if (enc.length() <= 185) {
				sendToNearbyOnline("M3D", enc, 6);
			}
		}
	}

	/** Broadcasts our REAL enabled modules, favorites, and settings of the requested/open module to viewers! */
	public static void broadcastSnapshot(String focusModId, String directTargetName) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;

		StringBuilder en = new StringBuilder();
		StringBuilder fv = new StringBuilder();
		for (Module m : ModuleManager.all()) {
			if (!m.category.listed() && m != ModuleManager.INTERFACE) continue;
			if (m.isEnabled()) {
				if (en.length() > 0) en.append(',');
				en.append(m.id);
			}
			if (m.favorite) {
				if (fv.length() > 0) fv.append(',');
				fv.append(m.id);
			}
		}

		String modId = focusModId == null ? "" : focusModId;
		StringBuilder sets = new StringBuilder();
		if (!modId.isEmpty()) {
			Module targetMod = findModule(modId);
			if (targetMod != null) {
				for (Setting<?> s : targetMod.settings) {
					if (sets.length() > 0) sets.append(';');
					sets.append(s.id).append('=').append(encodeSettingValue(s));
				}
			}
		}

		String payload = mc.player.getUuid() + "|" + en + "|" + fv + "|" + modId + "|" + sets;
		Presence.publishEvent("msnap", payload);

		// Also send compact focus-module settings via Net if a specific friend requested it (works on LAN even without MQTT!)
		if (directTargetName != null && !directTargetName.isEmpty()) {
			String compact = mc.player.getUuid() + "|" + en + "|" + fv + "|" + modId + "|" + sets;
			String enc = b64Enc(compact);
			if (enc.length() <= 185) {
				Net.send(directTargetName, "MSNAP", enc);
			} else if (!modId.isEmpty()) {
				// Split: send just the requested module's settings via Net if full list is long
				String modOnly = mc.player.getUuid() + "|*|" + (findModule(modId) != null && findModule(modId).isEnabled() ? modId : "") + "|" + modId + "|" + sets;
				String enc2 = b64Enc(modOnly);
				if (enc2.length() <= 185) {
					Net.send(directTargetName, "MSNAP", enc2);
				}
			}
		}
	}

	/** Sends a control action to a friend's OPEN menu via BOTH MQTT and Net (/msg) for 100% delivery! */
	public static void sendMenuControl(UUID targetUuid, String targetName, String action, String arg) {
		if (targetUuid == null) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		String evId = nextEventId();
		String safeArg = arg == null ? "" : arg.replace("\n", "").replace("\r", "");
		String msg = evId + "|" + targetUuid + "|" + mc.player.getUuid() + "|" + Net.me() + "|" + action + "|" + safeArg;
		Presence.publishEvent("mctrl", msg);
		if (targetName != null && !targetName.isEmpty()) {
			String enc = b64Enc(msg);
			if (enc.length() <= 185) {
				Net.send(targetName, "MCTRL", enc);
			}
		}
	}

	/** Broadcasts 3D Nuclear Strike or Israel Airplane Drop via BOTH MQTT and Net (/msg) so friends ALWAYS see it! */
	public static void broadcastNuclear(Vec3d pos, float scale, boolean israelDrop) {
		if (!ModuleManager.KILL_EFFECTS.shareNuclear.on()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		String evId = nextEventId();
		String payload = String.format(Locale.ROOT, "%s|%s|%.2f|%.2f|%.2f|%.2f|%d",
			evId, mc.player.getUuid().toString(), pos.x, pos.y, pos.z, scale, israelDrop ? 1 : 0);
		Presence.publishEvent("nuke", payload);

		// Compact Net (/msg) delivery: guarantees 100% visibility on LAN, Radmin, Hamachi & servers with different IPs!
		String netData = String.format(Locale.ROOT, "%s,%.1f,%.1f,%.1f,%.2f,%d",
			evId, pos.x, pos.y, pos.z, scale, israelDrop ? 1 : 0);
		sendToNearbyOnline("NUKE", netData, 8);
	}

	private static void sendToNearbyOnline(String type, String data, int maxTargets) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.getNetworkHandler() == null || mc.player == null) return;
		String me = Net.me();
		int sent = 0;
		// Prioritize confirmed friends first
		for (String friend : Friends.all()) {
			if (Friends.isOnline(friend) && !friend.equalsIgnoreCase(me)) {
				Net.send(friend, type, data);
				if (++sent >= maxTargets) return;
			}
		}
		// Then any other online player on the server/LAN (so it works even if not added to Starfall Friends!)
		boolean friendsOnly = ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.friendsOnlyControl.on();
		if (!friendsOnly || "NUKE".equals(type)) {
			for (PlayerListEntry pe : mc.getNetworkHandler().getPlayerList()) {
				if (pe.getProfile() == null) continue;
				String name = pe.getProfile().name();
				if (name == null || name.equalsIgnoreCase(me) || Friends.isFriend(name)) continue;
				Net.send(name, type, data);
				if (++sent >= maxTargets) return;
			}
		}
	}

	// =========================================================================
	// INBOUND: MQTT + NET HANDLERS
	// =========================================================================

	public static void onEvent(String kind, String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		switch (kind) {
			case "m3d" -> WorldMenu3D.onRemoteMenuPacket(data);
			case "msnap" -> WorldMenu3D.onRemoteSnapshotPacket(data);
			case "mctrl" -> handleControlPacket(mc, data);
			case "nuke" -> handleNuclearPacket(mc, data);
		}
	}

	public static void onNetMenu3D(String from, String encoded) {
		String dec = b64Dec(encoded);
		if (!dec.isEmpty()) WorldMenu3D.onRemoteMenuPacket(dec);
	}

	public static void onNetSnapshot(String from, String encoded) {
		String dec = b64Dec(encoded);
		if (!dec.isEmpty()) WorldMenu3D.onRemoteSnapshotPacket(dec);
	}

	public static void onNetControl(String from, String encoded) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		String dec = b64Dec(encoded);
		if (!dec.isEmpty()) handleControlPacket(mc, dec);
	}

	public static void onNetNuclear(String from, String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null || mc.world == null) return;
		if (!ModuleManager.KILL_EFFECTS.seeFriendsNuclear.on()) return;
		String[] p = data.split(",");
		if (p.length < 6) return;
		try {
			String evId = p[0];
			if (!markSeen("nuke:" + evId)) return;
			double x = Double.parseDouble(p[1]);
			double y = Double.parseDouble(p[2]);
			double z = Double.parseDouble(p[3]);
			float scale = Math.max(0.5f, Math.min(3.5f, Float.parseFloat(p[4])));
			boolean israel = "1".equals(p[5]);
			mc.execute(() -> ModuleManager.KILL_EFFECTS.playRemoteNuclear(new Vec3d(x, y, z), scale, israel));
		} catch (Exception ignored) {
		}
	}

	private static void handleNuclearPacket(MinecraftClient mc, String data) {
		if (!ModuleManager.KILL_EFFECTS.seeFriendsNuclear.on()) return;
		String[] p = data.split("\\|");
		if (p.length < 7) return;
		try {
			String evId = p[0];
			UUID sender = UUID.fromString(p[1]);
			if (mc.player != null && sender.equals(mc.player.getUuid())) return;
			if (!markSeen("nuke:" + evId)) return;
			double x = Double.parseDouble(p[2]);
			double y = Double.parseDouble(p[3]);
			double z = Double.parseDouble(p[4]);
			float scale = Math.max(0.5f, Math.min(3.5f, Float.parseFloat(p[5])));
			boolean israel = "1".equals(p[6]);
			mc.execute(() -> ModuleManager.KILL_EFFECTS.playRemoteNuclear(new Vec3d(x, y, z), scale, israel));
		} catch (Exception ignored) {
		}
	}

	private static void handleControlPacket(MinecraftClient mc, String data) {
		String[] p = data.split("\\|", 6);
		if (p.length < 6) return;
		try {
			String evId = p[0];
			UUID target = UUID.fromString(p[1]);
			if (mc.player == null || !target.equals(mc.player.getUuid())) return;
			String senderName = p[3];
			if (!isAllowedController(senderName)) return;
			if (!markSeen("ctrl:" + evId)) return;
			String action = p[4];
			String arg = p[5];

			mc.execute(() -> {
				// CRITICAL RULE: Friends can ONLY interact with your menu WHILE your menu is currently open!
				if (!isOwnerMenuCurrentlyOpen(mc)) return;

				switch (action) {
					case "REQSNAP" -> broadcastSnapshot(arg, senderName);
					case "CLOSE3D" -> {
						WorldMenu3D.dissolveWithClick();
						Toasts.push(L.t("Меню 3D"), senderName + L.t(" закрыл ваше 3D-меню"));
					}
					case "SCALE" -> {
						try {
							double s = Math.max(0.5, Math.min(2.2, Double.parseDouble(arg)));
							ModuleManager.WORLD_MENU_3D.menuScale.set(s);
							Config.save();
							UiSounds.click(true);
							WorldMenu3D.forceBroadcastNow();
						} catch (NumberFormatException ignored) {
						}
					}
					case "TAB" -> {
						try {
							WorldMenu3D.setTab(Integer.parseInt(arg));
							UiSounds.click(true);
							WorldMenu3D.forceBroadcastNow();
						} catch (NumberFormatException ignored) {
						}
					}
					case "PAGE" -> {
						try {
							WorldMenu3D.setPage(Integer.parseInt(arg));
							UiSounds.click(true);
							WorldMenu3D.forceBroadcastNow();
						} catch (NumberFormatException ignored) {
						}
					}
					case "OPENMOD" -> {
						WorldMenu3D.setOpenModule(arg);
						UiSounds.click(true);
						WorldMenu3D.forceBroadcastNow();
						broadcastSnapshot(arg, senderName);
					}
					case "TOGGLE" -> {
						Module m = findModule(arg);
						if (m != null && m.isToggleable()) {
							m.toggle();
							UiSounds.click(m.isEnabled());
							Config.save();
							Theme.update();
							Toasts.push(senderName, m.label() + ": " + (m.isEnabled() ? "ON" : "OFF"));
							broadcastSnapshot(WorldMenu3D.openModuleId(), senderName);
						}
					}
					case "FAV" -> {
						Module m = findModule(arg);
						if (m != null && m.category.listed()) {
							m.favorite = !m.favorite;
							UiSounds.click(m.favorite);
							Config.save();
							broadcastSnapshot(WorldMenu3D.openModuleId(), senderName);
						}
					}
					case "SET" -> {
						String[] sp = arg.split("\\|", 3);
						if (sp.length == 3) {
							Module m = findModule(sp[0]);
							if (m != null) {
								Setting<?> s = findSetting(m, sp[1]);
								if (s != null && applySettingValue(s, sp[2])) {
									UiSounds.click(true);
									Config.save();
									Theme.update();
									Toasts.push(senderName, m.label() + " · " + s.label());
									broadcastSnapshot(m.id, senderName);
								}
							}
						}
					}
					case "MCCLICK" -> {
						switch (arg) {
							case "PAUSE" -> mc.setScreen(ModuleManager.INTERFACE.customPause.on() ? new StarfallPauseScreen() : new GameMenuScreen(true));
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
						Toasts.push(senderName, L.t("Нажал в вашем меню: ") + arg);
					}
				}
			});
		} catch (Exception ignored) {
		}
	}

	// =========================================================================
	// SETTING CODEC HELPERS
	// =========================================================================

	public static Module findModule(String id) {
		if (id == null || id.isEmpty()) return null;
		for (Module m : ModuleManager.all()) {
			if (m.id.equals(id)) return m;
		}
		return null;
	}

	public static Setting<?> findSetting(Module m, String sid) {
		if (m == null || sid == null) return null;
		for (Setting<?> s : m.settings) {
			if (s.id.equals(sid)) return s;
		}
		return null;
	}

	public static String encodeSettingValue(Setting<?> s) {
		if (s instanceof BoolSetting b) return b.on() ? "1" : "0";
		if (s instanceof ModeSetting ms) return String.valueOf(ms.get());
		if (s instanceof SliderSetting sl) return String.format(Locale.ROOT, "%.3f", sl.get());
		if (s instanceof ColorSetting cs) return Integer.toHexString(cs.argb());
		return "";
	}

	private static boolean applySettingValue(Setting<?> s, String val) {
		try {
			if (s instanceof BoolSetting b) {
				if ("T".equals(val)) b.toggle();
				else b.set("1".equals(val) || "true".equalsIgnoreCase(val));
				return true;
			}
			if (s instanceof ModeSetting ms) {
				if ("+1".equals(val)) ms.cycle(1);
				else if ("-1".equals(val)) ms.cycle(-1);
				else {
					int idx = Integer.parseInt(val);
					if (idx >= 0 && idx < ms.modes.length) ms.set(idx);
				}
				return true;
			}
			if (s instanceof SliderSetting sl) {
				if (val.startsWith("D")) {
					sl.set(sl.get() + Double.parseDouble(val.substring(1)));
				} else {
					sl.set(Double.parseDouble(val));
				}
				return true;
			}
			if (s instanceof ColorSetting cs) {
				if ("+1".equals(val)) {
					int cur = cs.argb();
					int next = 0;
					for (int i = 0; i < cs.palette.length; i++) {
						if ((cs.palette[i] | 0xFF000000) == cur) {
							next = (i + 1) % cs.palette.length;
							break;
						}
					}
					cs.set(cs.palette[next]);
				} else {
					cs.set((int) Long.parseLong(val, 16));
				}
				return true;
			}
			if (s instanceof ActionSetting as) {
				if ("RUN".equals(val)) {
					as.run();
					return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}
}
