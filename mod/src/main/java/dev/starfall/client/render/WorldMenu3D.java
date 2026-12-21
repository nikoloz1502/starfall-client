package dev.starfall.client.render;

import dev.starfall.client.Config;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.gui.RemoteMenuControlScreen;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.WorldMenu3DModule;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.social.FriendSync;
import dev.starfall.client.social.Friends;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive 3D World Menu styled like the 2D StarfallScreen:
 *  - Anchored in world space where opened (stays in place while you walk around it)
 *  - Correct non-inverted ray-plane aiming (up x normal == local +X of panel!)
 *  - Extending 3D player arm (using your own Minecraft skin + 2nd sleeve layer) reaches toward the hovered control (no laser!)
 *  - Full module cards (ON/OFF pill, ★ favorite, ⚙ settings) + full in-3D module settings editor (bools, modes, sliders, colors, actions)
 *  - Auto-dissolves with a crisp click sound when walking > 2-3 blocks away
 *  - Friends see your 3D menu AND vanilla Minecraft menus; while open, they can either edit your modules & settings directly in 3D
 *    OR click "Зайти" to open the full 2D remote menu window (which auto-closes the instant you close your menu!)
 */
public final class WorldMenu3D {
	private static final int FULL_BRIGHT = 15728880;
	private static final float BASE_W = 1.94f;
	private static final float BASE_H = 1.18f;
	private static final int VW = 380;
	private static final int VH = 232;
	private static final int SIDE_W = 92;
	private static final Category[] CATS = {Category.HUD, Category.COMBAT, Category.GAMEPLAY, Category.VISUAL, Category.PERFORMANCE};
	private static final String[] TAB_NAMES = {"★ Избранное", "Все", "HUD", "Бой", "Игра", "Визуал", "Производ."};

	// Local 3D menu state
	private static boolean open;
	private static boolean dissolving;
	private static float anim; // 0..1
	private static Vec3d anchorPos = Vec3d.ZERO;
	private static float anchorYaw;
	private static int tab = 1; // 0 = Favorites, 1 = All, 2..6 = CATS
	private static int page = 0;
	private static String openModId = "";
	private static int setPage = 0;
	private static float cursorU = -1f, cursorV = -1f;
	private static boolean cursorInside;
	private static float clickU = 0.5f, clickV = 0.5f;
	private static long lastClickMs;
	private static long armPokeMs;
	private static String lastClickLabel = "";
	private static long lastSyncMs;
	private static long lastSnapMs;
	private static long lastFrameNs = System.nanoTime();

	// Vanilla / 2D screen projection broadcast state
	private static Vec3d vanillaAnchor;
	private static float vanillaYaw;
	private static String lastScreenName = "";
	private static float vanillaCursorU = 0.5f, vanillaCursorV = 0.5f;
	private static long vanillaClickMs;
	private static String vanillaClickText = "";
	private static boolean wasVanillaOpen;

	/** Remote 3D menus of friends (either their Starfall 3D menu OR their Minecraft 2D menu projection). */
	public static final class RemoteMenu {
		public final UUID owner;
		public String ownerName = "";
		public boolean isStarfall;
		public Vec3d pos = Vec3d.ZERO;
		public float yaw;
		public float scale = 1.0f;
		public int tab = 1;
		public int page = 0;
		public String openModId = "";
		public int setPage = 0;
		public float cursorU = 0.5f, cursorV = 0.5f;
		public String title = "";
		public String clickLabel = "";
		public long clickMs;
		public long updatedMs;
		public float alpha = 0f;
		public boolean closing;

		// Real synced module & setting states of this friend!
		public volatile boolean hasSnapshot;
		public final Set<String> enabledMods = ConcurrentHashMap.newKeySet();
		public final Set<String> favMods = ConcurrentHashMap.newKeySet();
		public final Map<String, Map<String, String>> modSettings = new ConcurrentHashMap<>();
		public long lastSnapReqMs;

		public RemoteMenu(UUID owner) {
			this.owner = owner;
		}
	}

	private static final Map<UUID, RemoteMenu> REMOTE = new ConcurrentHashMap<>();

	@Nullable
	private static RemoteMenu hoveredRemote;
	private static float remoteCursorU = -1f, remoteCursorV = -1f;

	private WorldMenu3D() {
	}

	public static boolean isOpen() {
		return open && !dissolving;
	}

	public static String openModuleId() {
		return openModId == null ? "" : openModId;
	}

	@Nullable
	public static RemoteMenu getRemote(UUID owner) {
		if (owner == null) return null;
		RemoteMenu rm = REMOTE.get(owner);
		if (rm == null || rm.closing || System.currentTimeMillis() - rm.updatedMs > 4500L) return null;
		return rm;
	}

	public static boolean isHandPointing(UUID playerId) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.getUuid().equals(playerId)) {
			boolean local = open && !dissolving;
			boolean remoteHover = hoveredRemote != null;
			return (local || remoteHover) && ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on();
		}
		RemoteMenu rm = REMOTE.get(playerId);
		return rm != null && !rm.closing && (System.currentTimeMillis() - rm.updatedMs < 3000L);
	}

	public static float[] handAimUV(UUID playerId) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.getUuid().equals(playerId)) {
			if (open && !dissolving && cursorInside) return new float[]{cursorU, cursorV};
			if (hoveredRemote != null && remoteCursorU >= 0f) return new float[]{remoteCursorU, remoteCursorV};
			return new float[]{0.5f, 0.5f};
		}
		RemoteMenu rm = REMOTE.get(playerId);
		if (rm != null) return new float[]{rm.cursorU, rm.cursorV};
		return new float[]{0.5f, 0.5f};
	}

	public static void setTab(int t) {
		tab = Math.max(0, Math.min(TAB_NAMES.length - 1, t));
		page = 0;
		openModId = "";
		setPage = 0;
	}

	public static void setPage(int p) {
		page = Math.max(0, p);
	}

	public static void setOpenModule(String modId) {
		openModId = modId == null ? "" : modId;
		setPage = 0;
	}

	public static void forceBroadcastNow() {
		if (open && !dissolving) {
			broadcastLocalState(true, true);
		}
	}

	public static void toggle(MinecraftClient mc) {
		if (open && !dissolving) {
			dissolveWithClick();
		} else {
			open(mc);
		}
	}

	public static void open(MinecraftClient mc) {
		if (mc.player == null || mc.world == null) return;
		Vec3d eye = mc.player.getEyePos();
		float yawRad = (float) Math.toRadians(mc.player.getYaw());
		Vec3d flatFwd = new Vec3d(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
		anchorPos = eye.add(flatFwd.multiply(1.95)).add(0.0, -0.06, 0.0);
		anchorYaw = mc.player.getYaw() + 180.0f;
		open = true;
		dissolving = false;
		anim = 0.01f;
		page = 0;
		openModId = "";
		setPage = 0;
		playSnapSound(1.35f);
		UiSounds.open();
		broadcastLocalState(true, true);
		FriendSync.broadcastSnapshot("", null);
	}

	public static void dissolveWithClick() {
		if (!open || dissolving) return;
		dissolving = true;
		playSnapSound(0.78f);
		UiSounds.click(false);
		broadcastClose();
	}

	public static void closeImmediate() {
		boolean was = open;
		open = false;
		dissolving = false;
		anim = 0f;
		cursorInside = false;
		if (was) broadcastClose();
	}

	private static void playSnapSound(float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc != null) {
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_LEVER_CLICK, pitch, 0.72f));
		}
	}

	/** Called by MouseMixin whenever a button is clicked inside any 2D Minecraft Screen. */
	public static void onVanillaScreenClick(Screen screen, double mx, double my) {
		if (screen == null || screen instanceof RemoteMenuControlScreen) return;
		vanillaCursorU = (float) Math.max(0.0, Math.min(1.0, mx / Math.max(1.0, screen.width)));
		vanillaCursorV = (float) Math.max(0.0, Math.min(1.0, my / Math.max(1.0, screen.height)));
		vanillaClickMs = System.currentTimeMillis();
		vanillaClickText = findHoveredWidgetLabel(screen, mx, my);
		broadcastVanillaState(screen, true, false);
	}

	private static String findHoveredWidgetLabel(Screen screen, double mx, double my) {
		try {
			for (var child : screen.children()) {
				if (child instanceof net.minecraft.client.gui.widget.ClickableWidget w && w.visible) {
					if (mx >= w.getX() && mx <= w.getX() + w.getWidth() && my >= w.getY() && my <= w.getY() + w.getHeight()) {
						String msg = w.getMessage().getString().trim();
						if (!msg.isEmpty()) return msg.length() > 26 ? msg.substring(0, 26) : msg;
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return L.t("Клик");
	}

	public static void tick(MinecraftClient mc) {
		if (mc.player == null || mc.world == null) {
			open = false;
			dissolving = false;
			REMOTE.clear();
			wasVanillaOpen = false;
			return;
		}

		WorldMenu3DModule mod = ModuleManager.WORLD_MENU_3D;
		if (open) {
			if (mc.currentScreen != null) {
				closeImmediate();
			} else if (!dissolving) {
				double dist = mc.player.getEyePos().distanceTo(anchorPos);
				double limit = mod != null ? mod.closeDistance.get() : 2.8;
				if (dist > limit) {
					dissolveWithClick();
				}
			}
		}

		long now = System.currentTimeMillis();
		if (open && !dissolving && mod != null && mod.showToFriends.on()) {
			if (now - lastSyncMs > 110L) {
				lastSyncMs = now;
				broadcastLocalState(false, false);
			}
			if (now - lastSnapMs > 1400L) {
				lastSnapMs = now;
				FriendSync.broadcastSnapshot(openModId, null);
			}
		} else if (!open && mc.currentScreen != null && !(mc.currentScreen instanceof RemoteMenuControlScreen)
			&& mod != null && mod.showVanillaToFriends.on()) {
			Screen scr = mc.currentScreen;
			String sName = screenDisplayTitle(scr);
			boolean justOpened = false;
			if (!wasVanillaOpen || !sName.equals(lastScreenName)) {
				wasVanillaOpen = true;
				lastScreenName = sName;
				justOpened = true;
				Vec3d eye = mc.player.getEyePos();
				float yr = (float) Math.toRadians(mc.player.getYaw());
				Vec3d fwd = new Vec3d(-Math.sin(yr), 0.0, Math.cos(yr)).normalize();
				vanillaAnchor = eye.add(fwd.multiply(1.55)).add(0.0, -0.05, 0.0);
				vanillaYaw = mc.player.getYaw() + 180.0f;
			}
			double sw = Math.max(1.0, mc.getWindow().getWidth());
			double sh = Math.max(1.0, mc.getWindow().getHeight());
			vanillaCursorU = (float) Math.max(0.0, Math.min(1.0, mc.mouse.getX() / sw));
			vanillaCursorV = (float) Math.max(0.0, Math.min(1.0, mc.mouse.getY() / sh));
			if (justOpened || now - lastSyncMs > 140L) {
				lastSyncMs = now;
				broadcastVanillaState(scr, false, justOpened);
			}
			if (scr instanceof StarfallScreen && (justOpened || now - lastSnapMs > 1600L)) {
				lastSnapMs = now;
				FriendSync.broadcastSnapshot("", null);
			}
		} else if (wasVanillaOpen && (mc.currentScreen == null || mc.currentScreen instanceof RemoteMenuControlScreen)) {
			wasVanillaOpen = false;
			lastScreenName = "";
			broadcastClose();
		}

		// Expire stale remote menus
		Iterator<Map.Entry<UUID, RemoteMenu>> it = REMOTE.entrySet().iterator();
		while (it.hasNext()) {
			RemoteMenu rm = it.next().getValue();
			if (now - rm.updatedMs > 4200L) rm.closing = true;
			if (rm.closing && rm.alpha <= 0.01f) it.remove();
		}
	}

	private static String screenDisplayTitle(Screen scr) {
		if (scr instanceof StarfallScreen) return "Starfall 2D";
		String t = scr.getTitle().getString().trim();
		if (t.isEmpty()) t = scr.getClass().getSimpleName();
		return t.length() > 28 ? t.substring(0, 28) : t;
	}

	private static void broadcastLocalState(boolean forceClick, boolean netFallback) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		WorldMenu3DModule mod = ModuleManager.WORLD_MENU_3D;
		if (mod == null || !mod.showToFriends.on()) return;
		float sc = mod.menuScale.getFloat();
		String clickStr = (forceClick || System.currentTimeMillis() - lastClickMs < 450L) ? sanitize(lastClickLabel) : "";
		String data = String.format(Locale.ROOT, "1|%s|%s|SF|%.2f|%.2f|%.2f|%.1f|%.2f|%d|%.3f|%.3f|%s|%s|%d|%s",
			mc.player.getUuid(), sanitize(mc.getSession().getUsername()),
			anchorPos.x, anchorPos.y, anchorPos.z, anchorYaw, sc, tab,
			cursorInside ? cursorU : 0.5f, cursorInside ? cursorV : 0.5f,
			"Starfall 3D", clickStr, page, sanitize(openModId));
		FriendSync.broadcastMenu3D(data, netFallback);
	}

	private static void broadcastVanillaState(Screen scr, boolean clicked, boolean netFallback) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || vanillaAnchor == null) return;
		WorldMenu3DModule mod = ModuleManager.WORLD_MENU_3D;
		if (mod == null || !mod.showVanillaToFriends.on()) return;
		String kind = (scr instanceof StarfallScreen) ? "SF2" : "MC";
		String clickStr = (clicked || System.currentTimeMillis() - vanillaClickMs < 550L) ? sanitize(vanillaClickText) : "";
		String data = String.format(Locale.ROOT, "1|%s|%s|%s|%.2f|%.2f|%.2f|%.1f|%.2f|1|%.3f|%.3f|%s|%s|0|",
			mc.player.getUuid(), sanitize(mc.getSession().getUsername()), kind,
			vanillaAnchor.x, vanillaAnchor.y, vanillaAnchor.z, vanillaYaw, 0.90f,
			vanillaCursorU, vanillaCursorV, sanitize(screenDisplayTitle(scr)), clickStr);
		FriendSync.broadcastMenu3D(data, netFallback);
	}

	private static void broadcastClose() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		FriendSync.broadcastMenu3D("0|" + mc.player.getUuid(), true);
	}

	private static String sanitize(String s) {
		if (s == null) return "";
		return s.replace("|", " ").replace("\n", " ").trim();
	}

	/** Receives remote 3D menu or Minecraft menu state from friends via FriendSync (MQTT or Net). */
	public static void onRemoteMenuPacket(String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) return;
		String[] p = data.split("\\|", -1);
		if (p.length < 2) return;
		try {
			UUID owner = UUID.fromString(p[1]);
			if (owner.equals(mc.player.getUuid())) return;
			if ("0".equals(p[0])) {
				RemoteMenu rm = REMOTE.get(owner);
				if (rm != null) rm.closing = true;
				return;
			}
			if (p.length < 14) return;
			String ownerName = p[2];
			var cfg = ModuleManager.WORLD_MENU_3D;
			if (cfg != null && cfg.friendsOnlyControl.on() && !Friends.isFriend(ownerName)) return;

			RemoteMenu rm = REMOTE.computeIfAbsent(owner, k -> {
				RemoteMenu n = new RemoteMenu(owner);
				n.alpha = 0.05f;
				return n;
			});
			rm.ownerName = ownerName;
			rm.isStarfall = "SF".equals(p[3]) || "SF2".equals(p[3]);
			rm.pos = new Vec3d(Double.parseDouble(p[4]), Double.parseDouble(p[5]), Double.parseDouble(p[6]));
			rm.yaw = Float.parseFloat(p[7]);
			rm.scale = Math.max(0.4f, Math.min(2.5f, Float.parseFloat(p[8])));
			rm.tab = Math.max(0, Math.min(TAB_NAMES.length - 1, Integer.parseInt(p[9])));
			rm.cursorU = Float.parseFloat(p[10]);
			rm.cursorV = Float.parseFloat(p[11]);
			rm.title = p[12];
			if (!p[13].isEmpty()) {
				rm.clickLabel = p[13];
				rm.clickMs = System.currentTimeMillis();
			}
			if (p.length >= 15 && !p[14].isEmpty()) {
				rm.page = Math.max(0, Integer.parseInt(p[14]));
			}
			if (p.length >= 16) {
				String newMod = p[15];
				if (!newMod.equals(rm.openModId)) {
					rm.openModId = newMod;
					rm.setPage = 0;
				}
			}
			rm.closing = false;
			rm.updatedMs = System.currentTimeMillis();

			// Request real module/settings snapshot if we don't have one yet
			if (rm.isStarfall && !rm.hasSnapshot && System.currentTimeMillis() - rm.lastSnapReqMs > 2000L) {
				rm.lastSnapReqMs = System.currentTimeMillis();
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "REQSNAP", rm.openModId);
			}
		} catch (Exception ignored) {
		}
	}

	/** Receives a friend's REAL enabled modules, favorites, and module setting values! */
	public static void onRemoteSnapshotPacket(String data) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.player == null) return;
		String[] p = data.split("\\|", -1);
		if (p.length < 5) return;
		try {
			UUID owner = UUID.fromString(p[0]);
			if (owner.equals(mc.player.getUuid())) return;
			RemoteMenu rm = REMOTE.get(owner);
			if (rm == null) return;

			if (!"*".equals(p[1])) {
				Set<String> en = new HashSet<>();
				if (!p[1].isEmpty()) {
					for (String s : p[1].split(",")) if (!s.isEmpty()) en.add(s);
				}
				rm.enabledMods.clear();
				rm.enabledMods.addAll(en);

				Set<String> fv = new HashSet<>();
				if (!p[2].isEmpty()) {
					for (String s : p[2].split(",")) if (!s.isEmpty()) fv.add(s);
				}
				rm.favMods.clear();
				rm.favMods.addAll(fv);
			} else if (!p[3].isEmpty()) {
				if (p[2].equals(p[3])) rm.enabledMods.add(p[3]);
				else rm.enabledMods.remove(p[3]);
			}

			String modId = p[3];
			String sets = p[4];
			if (!modId.isEmpty() && !sets.isEmpty()) {
				Map<String, String> map = rm.modSettings.computeIfAbsent(modId, k -> new ConcurrentHashMap<>());
				for (String pair : sets.split(";")) {
					int eq = pair.indexOf('=');
					if (eq > 0) {
						map.put(pair.substring(0, eq), pair.substring(eq + 1));
					}
				}
			}
			rm.hasSnapshot = true;
		} catch (Exception ignored) {
		}
	}

	// =========================================================================
	// EXACT NON-INVERTED PANEL GEOMETRY (up x normal == local +X of panel!)
	// =========================================================================

	private static Vec3d panelNormal(float panelYawDeg) {
		double rad = Math.toRadians(panelYawDeg);
		return new Vec3d(-Math.sin(rad), 0.0, Math.cos(rad)).normalize();
	}

	private static Vec3d panelRight(float panelYawDeg) {
		Vec3d normal = panelNormal(panelYawDeg);
		// IMPORTANT: up x normal = (+cos(yaw), 0, +sin(yaw)) — EXACTLY matches rotateY(-yawDeg) local +X!
		return new Vec3d(0.0, 1.0, 0.0).crossProduct(normal).normalize();
	}

	private static Vec3d panelPointWorld(Vec3d panelPos, float panelYawDeg, float scale, float u, float v) {
		Vec3d right = panelRight(panelYawDeg);
		Vec3d up = new Vec3d(0.0, 1.0, 0.0);
		return panelPos
			.add(right.multiply((u - 0.5) * BASE_W * scale))
			.add(up.multiply((0.5 - v) * BASE_H * scale));
	}

	/** Ray-plane intersection returning [u, v] in [0..1] (strictly non-inverted!). */
	@Nullable
	private static float[] raycastPanel(Vec3d eye, Vec3d dir, Vec3d panelPos, float panelYawDeg, float scale) {
		Vec3d normal = panelNormal(panelYawDeg);
		double denom = dir.dotProduct(normal);
		if (Math.abs(denom) < 0.05) return null;
		double t = panelPos.subtract(eye).dotProduct(normal) / denom;
		if (t < 0.15 || t > 5.8) return null;

		Vec3d hit = eye.add(dir.multiply(t));
		Vec3d rel = hit.subtract(panelPos);
		Vec3d up = new Vec3d(0.0, 1.0, 0.0);
		Vec3d right = panelRight(panelYawDeg);

		float w = BASE_W * scale;
		float h = BASE_H * scale;
		float u = (float) (rel.dotProduct(right) / w + 0.5);
		float v = (float) (0.5 - rel.dotProduct(up) / h);
		if (u >= 0f && u <= 1f && v >= 0f && v <= 1f) {
			return new float[]{u, v};
		}
		return null;
	}

	private static List<Module> currentModules(int tabIndex, @Nullable RemoteMenu remote) {
		List<Module> out = new ArrayList<>();
		for (Module m : ModuleManager.all()) {
			if (!m.category.listed()) continue;
			boolean isFav = remote != null && remote.hasSnapshot ? remote.favMods.contains(m.id) : m.favorite;
			if (tabIndex == 0 && !isFav) continue;
			if (tabIndex >= 2 && tabIndex - 2 < CATS.length && m.category != CATS[tabIndex - 2]) continue;
			out.add(m);
		}
		if (tabIndex == 1) {
			out.sort((a, b) -> {
				boolean fa = remote != null && remote.hasSnapshot ? remote.favMods.contains(a.id) : a.favorite;
				boolean fb = remote != null && remote.hasSnapshot ? remote.favMods.contains(b.id) : b.favorite;
				return Boolean.compare(fb, fa);
			});
		}
		return out;
	}

	private static List<Setting<?>> visibleSettings(Module m) {
		List<Setting<?>> out = new ArrayList<>();
		for (Setting<?> s : m.settings) {
			if (s.isVisible()) out.add(s);
		}
		return out;
	}

	// =========================================================================
	// MOUSE CLICKS & SCROLL
	// =========================================================================

	public static boolean handleMouseClick(int button) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null || mc.currentScreen != null) return false;
		if (button != 0 && button != 1) return false;

		// 1. Local 3D menu click
		if (open && !dissolving && cursorInside) {
			armPokeMs = System.currentTimeMillis();
			if (ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on()) {
				mc.player.swingHand(Hand.MAIN_HAND);
			}
			clickU = cursorU;
			clickV = cursorV;
			lastClickMs = System.currentTimeMillis();
			dispatchLocalClick(mc, cursorU * VW, cursorV * VH, button);
			broadcastLocalState(true, false);
			return true;
		}

		// 2. Direct interaction with a friend's OPEN 3D menu in the world!
		if (hoveredRemote != null && !hoveredRemote.closing && remoteCursorU >= 0f && remoteCursorV >= 0f) {
			armPokeMs = System.currentTimeMillis();
			mc.player.swingHand(Hand.MAIN_HAND);
			dispatchRemoteClick(mc, hoveredRemote, remoteCursorU * VW, remoteCursorV * VH, button);
			UiSounds.click(true);
			return true;
		}
		return false;
	}

	public static boolean handleMouseScroll(double vertical) {
		if (vertical == 0) return false;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (open && !dissolving && cursorInside) {
			if (mc.player != null && mc.player.isSneaking()) {
				adjustScale(vertical > 0 ? 0.1 : -0.1);
				return true;
			}
			if (!openModId.isEmpty()) {
				Module m = FriendSync.findModule(openModId);
				if (m != null) {
					int maxP = Math.max(0, (visibleSettings(m).size() - 1) / 6);
					setPage = Math.max(0, Math.min(maxP, setPage + (vertical < 0 ? 1 : -1)));
				}
			} else {
				List<Module> list = currentModules(tab, null);
				int maxPage = Math.max(0, (list.size() - 1) / 8);
				page = Math.max(0, Math.min(maxPage, page + (vertical < 0 ? 1 : -1)));
			}
			UiSounds.click(true);
			broadcastLocalState(false, false);
			return true;
		}
		if (hoveredRemote != null && hoveredRemote.isStarfall && !hoveredRemote.closing) {
			if (!hoveredRemote.openModId.isEmpty()) {
				Module m = FriendSync.findModule(hoveredRemote.openModId);
				if (m != null) {
					int maxP = Math.max(0, (visibleSettings(m).size() - 1) / 6);
					hoveredRemote.setPage = Math.max(0, Math.min(maxP, hoveredRemote.setPage + (vertical < 0 ? 1 : -1)));
				}
			} else {
				List<Module> list = currentModules(hoveredRemote.tab, hoveredRemote);
				int maxPage = Math.max(0, (list.size() - 1) / 8);
				int np = Math.max(0, Math.min(maxPage, hoveredRemote.page + (vertical < 0 ? 1 : -1)));
				hoveredRemote.page = np;
				FriendSync.sendMenuControl(hoveredRemote.owner, hoveredRemote.ownerName, "PAGE", String.valueOf(np));
			}
			UiSounds.click(true);
			return true;
		}
		return false;
	}

	private static void adjustScale(double delta) {
		WorldMenu3DModule m = ModuleManager.WORLD_MENU_3D;
		if (m == null) return;
		m.menuScale.set(Math.max(0.5, Math.min(2.2, m.menuScale.get() + delta)));
		Config.save();
		UiSounds.click(true);
	}

	private static void dispatchLocalClick(MinecraftClient mc, float vx, float vy, int button) {
		// Top-right header buttons: -, +, 2D, X
		if (vy >= 6 && vy <= 22) {
			if (vx >= 278 && vx <= 296) {
				adjustScale(-0.15);
				lastClickLabel = "Размер −";
				return;
			}
			if (vx >= 299 && vx <= 317) {
				adjustScale(0.15);
				lastClickLabel = "Размер +";
				return;
			}
			if (vx >= 320 && vx <= 350) {
				closeImmediate();
				mc.setScreen(new StarfallScreen(null, FriendSync.findModule(openModId)));
				return;
			}
			if (vx >= 353 && vx <= 372) {
				dissolveWithClick();
				return;
			}
		}

		// Left sidebar tabs (x: 6..86, y: 34..186) + Interface button at bottom
		if (vx >= 6 && vx <= 86) {
			if (vy >= 34 && vy < 34 + TAB_NAMES.length * 20) {
				int idx = (int) ((vy - 34) / 20f);
				if (idx >= 0 && idx < TAB_NAMES.length) {
					tab = idx;
					page = 0;
					openModId = "";
					setPage = 0;
					lastClickLabel = L.t(TAB_NAMES[idx]);
					UiSounds.click(true);
					return;
				}
			}
			if (vy >= 190 && vy <= 208) {
				openModId = ModuleManager.INTERFACE.id;
				setPage = 0;
				lastClickLabel = ModuleManager.INTERFACE.label();
				UiSounds.click(true);
				return;
			}
		}

		// Content area (x: 98..372)
		if (!openModId.isEmpty()) {
			Module mod = FriendSync.findModule(openModId);
			if (mod == null) {
				openModId = "";
				return;
			}
			// Back button in header
			if (vx >= 98 && vx <= 156 && vy >= 6 && vy <= 22) {
				openModId = "";
				setPage = 0;
				lastClickLabel = "← Назад";
				UiSounds.click(true);
				return;
			}
			// Toggle & Star in module settings header (y: 28..44)
			if (vy >= 28 && vy <= 46) {
				if (vx >= 326 && vx <= 370 && mod.isToggleable()) {
					mod.toggle();
					lastClickLabel = mod.label() + (mod.isEnabled() ? " ON" : " OFF");
					UiSounds.click(mod.isEnabled());
					Config.save();
					Theme.update();
					FriendSync.broadcastSnapshot(mod.id, null);
					return;
				}
				if (vx >= 306 && vx <= 322 && mod.category.listed()) {
					mod.favorite = !mod.favorite;
					lastClickLabel = "★ " + mod.label();
					UiSounds.click(mod.favorite);
					Config.save();
					FriendSync.broadcastSnapshot(mod.id, null);
					return;
				}
			}
			// Setting rows (6 per page, y: 50..202, rowH = 24)
			List<Setting<?>> sets = visibleSettings(mod);
			int start = setPage * 6;
			for (int i = 0; i < 6 && start + i < sets.size(); i++) {
				float ry = 50 + i * 25;
				if (vx >= 98 && vx <= 372 && vy >= ry && vy <= ry + 22) {
					Setting<?> s = sets.get(start + i);
					if (s instanceof BoolSetting b) {
						b.toggle();
						lastClickLabel = s.label() + ": " + (b.on() ? "ON" : "OFF");
						UiSounds.click(b.on());
					} else if (s instanceof ModeSetting ms) {
						int dir = (vx >= 250 && vx <= 270) ? -1 : 1;
						ms.cycle(dir);
						lastClickLabel = s.label() + ": " + ms.mode();
						UiSounds.click(true);
					} else if (s instanceof SliderSetting sl) {
						if (vx >= 224 && vx <= 240) {
							sl.set(sl.get() - sl.step);
						} else if (vx >= 354 && vx <= 370) {
							sl.set(sl.get() + sl.step);
						} else if (vx >= 242 && vx <= 352) {
							double frac = (vx - 242.0) / 110.0;
							sl.setFraction(frac);
						} else {
							sl.set(sl.get() + (button == 1 ? -sl.step : sl.step));
						}
						lastClickLabel = s.label() + ": " + sl.display();
						UiSounds.click(true);
					} else if (s instanceof ColorSetting cs) {
						int cur = cs.argb();
						int next = 0;
						for (int ci = 0; ci < cs.palette.length; ci++) {
							if ((cs.palette[ci] | 0xFF000000) == cur) {
								next = (ci + 1) % cs.palette.length;
								break;
							}
						}
						cs.set(cs.palette[next]);
						lastClickLabel = s.label();
						UiSounds.click(true);
					} else if (s instanceof ActionSetting as) {
						as.run();
						lastClickLabel = s.label();
						UiSounds.click(true);
					}
					Config.save();
					Theme.update();
					FriendSync.broadcastSnapshot(mod.id, null);
					return;
				}
			}
			// Settings pagination footer
			int maxP = Math.max(0, (sets.size() - 1) / 6);
			if (vy >= 206 && vy <= 224) {
				if (vx >= 98 && vx <= 128 && setPage > 0) {
					setPage--;
					UiSounds.click(true);
				} else if (vx >= 342 && vx <= 372 && setPage < maxP) {
					setPage++;
					UiSounds.click(true);
				}
			}
			return;
		}

		// Module cards 2x4 grid (x: 98..372, y: 32..202)
		List<Module> list = currentModules(tab, null);
		int start = page * 8;
		int colW = 134, rowH = 39;
		for (int i = 0; i < 8 && start + i < list.size(); i++) {
			int cx = 98 + (i % 2) * (colW + 6);
			int cy = 32 + (i / 2) * (rowH + 4);
			if (vx >= cx && vx <= cx + colW && vy >= cy && vy <= cy + rowH) {
				Module m = list.get(start + i);
				boolean starHit = vx >= cx + colW - 18 && vy <= cy + 16;
				boolean gearHit = (!m.settings.isEmpty() && ((vx >= cx + colW - 34 && vx < cx + colW - 18 && vy <= cy + 16) || button == 1));
				if (starHit) {
					m.favorite = !m.favorite;
					lastClickLabel = "★ " + m.label();
					UiSounds.click(m.favorite);
					Config.save();
					FriendSync.broadcastSnapshot("", null);
				} else if (gearHit) {
					openModId = m.id;
					setPage = 0;
					lastClickLabel = "⚙ " + m.label();
					UiSounds.click(true);
					FriendSync.broadcastSnapshot(m.id, null);
				} else if (m.isToggleable()) {
					m.toggle();
					lastClickLabel = m.label() + (m.isEnabled() ? " ON" : " OFF");
					UiSounds.click(m.isEnabled());
					Config.save();
					Theme.update();
					FriendSync.broadcastSnapshot("", null);
				}
				return;
			}
		}

		// Footer pagination
		int maxPage = Math.max(0, (list.size() - 1) / 8);
		if (vy >= 206 && vy <= 224) {
			if (vx >= 98 && vx <= 128 && page > 0) {
				page--;
				lastClickLabel = "‹ Пред.";
				UiSounds.click(true);
			} else if (vx >= 342 && vx <= 372 && page < maxPage) {
				page++;
				lastClickLabel = "След. ›";
				UiSounds.click(true);
			}
		}
	}

	/** Clicking on a friend's OPEN 3D menu edits their modules/settings directly in 3D OR enters full 2D editor! */
	private static void dispatchRemoteClick(MinecraftClient mc, RemoteMenu rm, float vx, float vy, int button) {
		// Right-click anywhere on friend's 3D menu OR clicking "Зайти" header button enters full 2D editor (auto-closes if friend closes menu!)
		if (button == 1 && rm.isStarfall && (vy < 30 || rm.openModId.isEmpty())) {
			// Check if right-clicking a specific module card -> open its settings in 3D instead of 2D if card hit
			if (vy >= 32 && vy <= 202 && vx >= 98 && vx <= 372 && rm.openModId.isEmpty()) {
				List<Module> list = currentModules(rm.tab, rm);
				int start = rm.page * 8;
				int colW = 134, rowH = 39;
				for (int i = 0; i < 8 && start + i < list.size(); i++) {
					int cx = 98 + (i % 2) * (colW + 6);
					int cy = 32 + (i / 2) * (rowH + 4);
					if (vx >= cx && vx <= cx + colW && vy >= cy && vy <= cy + rowH) {
						Module m = list.get(start + i);
						if (!m.settings.isEmpty()) {
							rm.openModId = m.id;
							rm.setPage = 0;
							FriendSync.sendMenuControl(rm.owner, rm.ownerName, "OPENMOD", m.id);
							return;
						}
					}
				}
			}
			FriendSync.sendMenuControl(rm.owner, rm.ownerName, "REQSNAP", rm.openModId);
			mc.setScreen(new RemoteMenuControlScreen(null, rm.ownerName, rm.owner));
			return;
		}

		if (!rm.isStarfall) {
			// Friend has a vanilla Minecraft menu open -> click "Зайти" or quick MC actions
			if (button == 1 || (vy >= 6 && vy <= 24 && vx >= 290)) {
				mc.setScreen(new RemoteMenuControlScreen(null, rm.ownerName, rm.owner));
				return;
			}
			if (vy < 75) FriendSync.sendMenuControl(rm.owner, rm.ownerName, "MCCLICK", "RESUME");
			else if (vy < 145) FriendSync.sendMenuControl(rm.owner, rm.ownerName, "MCCLICK", "OPTIONS");
			else FriendSync.sendMenuControl(rm.owner, rm.ownerName, "MCCLICK", "INVENTORY");
			return;
		}

		// Header buttons: -, +, Зайти (2D), X
		if (vy >= 6 && vy <= 22) {
			if (vx >= 278 && vx <= 296) {
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SCALE", String.format(Locale.ROOT, "%.2f", Math.max(0.5f, rm.scale - 0.15f)));
				return;
			}
			if (vx >= 299 && vx <= 317) {
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SCALE", String.format(Locale.ROOT, "%.2f", Math.min(2.2f, rm.scale + 0.15f)));
				return;
			}
			if (vx >= 320 && vx <= 350) {
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "REQSNAP", rm.openModId);
				mc.setScreen(new RemoteMenuControlScreen(null, rm.ownerName, rm.owner));
				return;
			}
			if (vx >= 353 && vx <= 372) {
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "CLOSE3D", "");
				return;
			}
		}

		// Sidebar tabs + Interface
		if (vx >= 6 && vx <= 86) {
			if (vy >= 34 && vy < 34 + TAB_NAMES.length * 20) {
				int idx = (int) ((vy - 34) / 20f);
				if (idx >= 0 && idx < TAB_NAMES.length) {
					rm.tab = idx;
					rm.page = 0;
					rm.openModId = "";
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "TAB", String.valueOf(idx));
					return;
				}
			}
			if (vy >= 190 && vy <= 208) {
				rm.openModId = ModuleManager.INTERFACE.id;
				rm.setPage = 0;
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "OPENMOD", ModuleManager.INTERFACE.id);
				return;
			}
		}

		// Friend's module settings page directly in 3D!
		if (!rm.openModId.isEmpty()) {
			Module mod = FriendSync.findModule(rm.openModId);
			if (mod == null) {
				rm.openModId = "";
				return;
			}
			if (vx >= 98 && vx <= 156 && vy >= 6 && vy <= 22) {
				rm.openModId = "";
				rm.setPage = 0;
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "OPENMOD", "");
				return;
			}
			if (vy >= 28 && vy <= 46) {
				if (vx >= 326 && vx <= 370 && mod.isToggleable()) {
					if (rm.enabledMods.contains(mod.id)) rm.enabledMods.remove(mod.id); else rm.enabledMods.add(mod.id);
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "TOGGLE", mod.id);
					return;
				}
				if (vx >= 306 && vx <= 322 && mod.category.listed()) {
					if (rm.favMods.contains(mod.id)) rm.favMods.remove(mod.id); else rm.favMods.add(mod.id);
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "FAV", mod.id);
					return;
				}
			}
			List<Setting<?>> sets = visibleSettings(mod);
			int start = rm.setPage * 6;
			Map<String, String> vals = rm.modSettings.computeIfAbsent(mod.id, k -> new ConcurrentHashMap<>());
			for (int i = 0; i < 6 && start + i < sets.size(); i++) {
				float ry = 50 + i * 25;
				if (vx >= 98 && vx <= 372 && vy >= ry && vy <= ry + 22) {
					Setting<?> s = sets.get(start + i);
					if (s instanceof BoolSetting) {
						boolean cur = remoteBool(vals, (BoolSetting) s);
						vals.put(s.id, cur ? "0" : "1");
						FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SET", mod.id + "|" + s.id + "|" + (cur ? "0" : "1"));
					} else if (s instanceof ModeSetting ms) {
						int dir = (vx >= 250 && vx <= 270) ? -1 : 1;
						int next = Math.floorMod(remoteMode(vals, ms) + dir, ms.modes.length);
						vals.put(s.id, String.valueOf(next));
						FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SET", mod.id + "|" + s.id + "|" + next);
					} else if (s instanceof SliderSetting sl) {
						double cur = remoteSlider(vals, sl);
						double next;
						if (vx >= 224 && vx <= 240) next = cur - sl.step;
						else if (vx >= 354 && vx <= 370) next = cur + sl.step;
						else if (vx >= 242 && vx <= 352) next = sl.min + (sl.max - sl.min) * Math.max(0.0, Math.min(1.0, (vx - 242.0) / 110.0));
						else next = cur + sl.step;
						next = Math.max(sl.min, Math.min(sl.max, Math.round((next - sl.min) / sl.step) * sl.step + sl.min));
						String sv = String.format(Locale.ROOT, "%.3f", next);
						vals.put(s.id, sv);
						FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SET", mod.id + "|" + s.id + "|" + sv);
					} else if (s instanceof ColorSetting) {
						FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SET", mod.id + "|" + s.id + "|+1");
					} else if (s instanceof ActionSetting) {
						FriendSync.sendMenuControl(rm.owner, rm.ownerName, "SET", mod.id + "|" + s.id + "|RUN");
					}
					return;
				}
			}
			int maxP = Math.max(0, (sets.size() - 1) / 6);
			if (vy >= 206 && vy <= 224) {
				if (vx >= 98 && vx <= 128 && rm.setPage > 0) rm.setPage--;
				else if (vx >= 342 && vx <= 372 && rm.setPage < maxP) rm.setPage++;
			}
			return;
		}

		// Friend's module cards 2x4 grid
		List<Module> list = currentModules(rm.tab, rm);
		int start = rm.page * 8;
		int colW = 134, rowH = 39;
		for (int i = 0; i < 8 && start + i < list.size(); i++) {
			int cx = 98 + (i % 2) * (colW + 6);
			int cy = 32 + (i / 2) * (rowH + 4);
			if (vx >= cx && vx <= cx + colW && vy >= cy && vy <= cy + rowH) {
				Module m = list.get(start + i);
				boolean starHit = vx >= cx + colW - 18 && vy <= cy + 16;
				boolean gearHit = !m.settings.isEmpty() && (vx >= cx + colW - 34 && vx < cx + colW - 18 && vy <= cy + 16);
				if (starHit) {
					if (rm.favMods.contains(m.id)) rm.favMods.remove(m.id); else rm.favMods.add(m.id);
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "FAV", m.id);
				} else if (gearHit) {
					rm.openModId = m.id;
					rm.setPage = 0;
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "OPENMOD", m.id);
				} else if (m.isToggleable()) {
					if (rm.enabledMods.contains(m.id)) rm.enabledMods.remove(m.id); else rm.enabledMods.add(m.id);
					FriendSync.sendMenuControl(rm.owner, rm.ownerName, "TOGGLE", m.id);
				}
				return;
			}
		}

		int maxPage = Math.max(0, (list.size() - 1) / 8);
		if (vy >= 206 && vy <= 224) {
			if (vx >= 98 && vx <= 128 && rm.page > 0) {
				rm.page--;
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "PAGE", String.valueOf(rm.page));
			} else if (vx >= 342 && vx <= 372 && rm.page < maxPage) {
				rm.page++;
				FriendSync.sendMenuControl(rm.owner, rm.ownerName, "PAGE", String.valueOf(rm.page));
			}
		}
	}

	// =========================================================================
	// 3D WORLD RENDERING + EXTENDING 3D PLAYER ARM (NO LASER!)
	// =========================================================================

	public static void render(WorldRenderContext context) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null) return;

		long nowNs = System.nanoTime();
		float dt = Math.min(0.05f, Math.max(0.001f, (nowNs - lastFrameNs) / 1e9f));
		lastFrameNs = nowNs;

		if (open) {
			if (dissolving) {
				anim = Math.max(0f, anim - dt * 2.8f);
				if (anim <= 0.001f) {
					open = false;
					dissolving = false;
				}
			} else {
				anim = Math.min(1f, anim + dt * 5.2f);
			}
		}

		Vec3d camPos = context.worldState().cameraRenderState.pos;
		float partial = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d eye = mc.player.getCameraPosVec(partial);
		Vec3d look = mc.player.getRotationVec(partial).normalize();
		boolean handOn = ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on();

		// 1. Render local 3D Starfall Menu (styled like 2D StarfallScreen!)
		if (open && anim > 0.01f) {
			float scale = ModuleManager.WORLD_MENU_3D != null ? ModuleManager.WORLD_MENU_3D.menuScale.getFloat() : 1.0f;
			float[] hit = !dissolving ? raycastPanel(eye, look, anchorPos, anchorYaw, scale) : null;
			cursorInside = hit != null;
			if (hit != null) {
				cursorU = hit[0];
				cursorV = hit[1];
			}
			float ease = Render.easeOut(anim);
			float visScale = scale * (dissolving ? (1f + (1f - anim) * 0.14f) : (0.86f + 0.14f * ease));
			renderStarfallPanel3D(context, mc, camPos, anchorPos, anchorYaw, visScale, anim,
				tab, page, openModId, setPage,
				cursorInside ? cursorU : -1f, cursorInside ? cursorV : -1f,
				clickU, clickV, lastClickMs, null);

			// Extending 3D player arm (skin + sleeve) reaching toward the hovered point — NO laser!
			if (!dissolving && cursorInside && handOn) {
				Vec3d targetPt = panelPointWorld(anchorPos, anchorYaw, visScale, cursorU, cursorV);
				renderExtendingArm3D(context, mc.player, camPos, partial, targetPt, anim);
			}
		} else {
			cursorInside = false;
		}

		// 2. Render friends' OPEN 3D menus (Starfall 3D & Minecraft 2D projections)
		hoveredRemote = null;
		remoteCursorU = -1f;
		remoteCursorV = -1f;
		for (RemoteMenu rm : REMOTE.values()) {
			rm.alpha = rm.closing ? Math.max(0f, rm.alpha - dt * 3.0f) : Math.min(1f, rm.alpha + dt * 4.5f);
			if (rm.alpha <= 0.01f) continue;

			float[] rHit = (mc.currentScreen == null && !open && !rm.closing)
				? raycastPanel(eye, look, rm.pos, rm.yaw, rm.scale) : null;
			if (rHit != null) {
				hoveredRemote = rm;
				remoteCursorU = rHit[0];
				remoteCursorV = rHit[1];
			}

			if (rm.isStarfall) {
				float showU = (hoveredRemote == rm) ? remoteCursorU : rm.cursorU;
				float showV = (hoveredRemote == rm) ? remoteCursorV : rm.cursorV;
				renderStarfallPanel3D(context, mc, camPos, rm.pos, rm.yaw, rm.scale, rm.alpha,
					rm.tab, rm.page, rm.openModId, rm.setPage,
					showU, showV, rm.cursorU, rm.cursorV, rm.clickMs, rm);
			} else {
				renderVanillaProjection3D(context, mc, camPos, rm, hoveredRemote == rm);
			}

			// Extending 3D arm when pointing at friend's open 3D menu too!
			if (hoveredRemote == rm && handOn) {
				Vec3d targetPt = panelPointWorld(rm.pos, rm.yaw, rm.scale, remoteCursorU, remoteCursorV);
				renderExtendingArm3D(context, mc.player, camPos, partial, targetPt, rm.alpha);
			}
		}
	}

	/**
	 * Renders the player's actual 3D right arm (wearing their real Minecraft skin + 2nd sleeve layer)
	 * extending smoothly from their right shoulder toward the exact cursor point on the 3D menu (no laser!).
	 */
	private static void renderExtendingArm3D(WorldRenderContext ctx, ClientPlayerEntity player, Vec3d cam, float partial, Vec3d targetWorld, float alpha) {
		var skin = player.getSkin();
		Identifier texId = skin.body().texturePath();
		boolean slim = skin.model() == PlayerSkinType.SLIM;

		float yawRad = (float) Math.toRadians(player.getYaw(partial));
		Vec3d pFwd = new Vec3d(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
		Vec3d pRight = new Vec3d(-Math.cos(yawRad), 0.0, -Math.sin(yawRad)).normalize();
		Vec3d shoulder = player.getCameraPosVec(partial)
			.add(pRight.multiply(0.35))
			.add(pFwd.multiply(0.08))
			.add(0.0, -0.30, 0.0);

		Vec3d toTarget = targetWorld.subtract(shoulder);
		double dist = toTarget.length();
		if (dist < 0.12) return;
		Vec3d dir = toTarget.multiply(1.0 / dist);

		// Short forward poke animation when clicking a button!
		long pokeAge = System.currentTimeMillis() - armPokeMs;
		float poke = (pokeAge >= 0 && pokeAge < 160L) ? (float) Math.sin((pokeAge / 160.0) * Math.PI) * 0.12f : 0f;

		// Extend arm naturally toward the panel (stops just in front of the hovered button!)
		float reach = (float) Math.min(Math.max(0.55, dist - 0.10), 1.65) + poke;
		float armW = slim ? 0.145f : 0.185f;
		float armD = 0.185f;
		float armUvW = slim ? 3f : 4f;

		// Align local +Z along dir (arm stretches from z=0 at shoulder to z=reach at fingertips)
		float yaw = (float) Math.atan2(dir.x, dir.z);
		double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		float pitch = (float) -Math.atan2(dir.y, horiz);

		MatrixStack ms = ctx.matrices();
		VertexConsumer base = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(texId));
		VertexConsumer over = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(texId));

		ms.push();
		try {
			Vec3d rel = shoulder.subtract(cam);
			ms.translate(rel.x, rel.y, rel.z);
			ms.multiply(new Quaternionf().rotateY(yaw).rotateX(pitch));
			// Rotate local -Y (arm downward axis) to +Z (forward pointing axis)
			ms.multiply(new Quaternionf().rotateX((float) (Math.PI * 0.5)));

			// Draw full right arm with real player skin + outer sleeve layer stretched cleanly along -Y
			skinBox(base, ms.peek(), -armW * 0.5f, -reach, -armD * 0.5f, armW, reach, armD, 40, 16, armUvW, 12, 4, FULL_BRIGHT);
			skinBox(over, ms.peek(), -armW * 0.54f, -reach - 0.012f, -armD * 0.54f, armW * 1.08f, reach + 0.024f, armD * 1.08f, 40, 32, armUvW, 12, 4, FULL_BRIGHT);
		} finally {
			ms.pop();
		}
	}

	private static void renderStarfallPanel3D(WorldRenderContext ctx, MinecraftClient mc, Vec3d cam,
	                                          Vec3d worldPos, float yawDeg, float scale, float alpha,
	                                          int activeTab, int activePage, String activeModId, int activeSetPage,
	                                          float cu, float cv, float clkU, float clkV, long clkMs,
	                                          @Nullable RemoteMenu remote) {
		MatrixStack ms = ctx.matrices();
		VertexConsumerProvider consumers = ctx.consumers();
		VertexConsumer vc = consumers.getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		TextRenderer tr = mc.textRenderer;

		float w = BASE_W * scale;
		float h = BASE_H * scale;
		float pxScale = w / VW;

		// Mode 0: True 2D-look 3D menu (smooth anti-aliased Liquid Glass rounded cards rendered to a crisp 2x GPU texture!)
		if (ModuleManager.WORLD_MENU_3D == null || ModuleManager.WORLD_MENU_3D.menuStyle.is(0)) {
			List<Module> list = currentModules(activeTab, remote);
			Module activeMod = activeModId.isEmpty() ? null : FriendSync.findModule(activeModId);
			List<Setting<?>> sets = activeMod != null ? visibleSettings(activeMod) : List.of();
			Identifier texId = WorldMenu2DRaster.renderToTexture(
				mc, TAB_NAMES, activeTab, activePage, activeModId, activeSetPage, scale,
				cu, cv, clkU, clkV, clkMs, list, sets, remote
			);
			VertexConsumer texVc = consumers.getBuffer(RenderLayers.entityTranslucent(texId));
			ms.push();
			try {
				ms.translate(worldPos.x - cam.x, worldPos.y - cam.y, worldPos.z - cam.z);
				ms.multiply(new Quaternionf().rotateY((float) Math.toRadians(-yawDeg)));
				ms.translate(-w * 0.5f, h * 0.5f, 0.0f);
				ms.scale(pxScale, -pxScale, pxScale);
				Entry e = ms.peek();
				rect(texVc, e, 0, 0, VW, VH, 0.0f, Render.mulAlpha(0xFFFFFFFF, alpha));
			} finally {
				ms.pop();
			}
			return;
		}

		ms.push();
		try {
			ms.translate(worldPos.x - cam.x, worldPos.y - cam.y, worldPos.z - cam.z);
			ms.multiply(new Quaternionf().rotateY((float) Math.toRadians(-yawDeg)));
			ms.translate(-w * 0.5f, h * 0.5f, 0.0f);
			ms.scale(pxScale, -pxScale, pxScale);

			Entry e = ms.peek();
			Matrix4f mat = e.getPositionMatrix();

			// Match the real 2D StarfallScreen Theme palette & Liquid Glass feel!
			int bgCol = Render.mulAlpha(Render.withAlpha(Theme.BACKDROP, Theme.liquidGlass ? 210 : 235), alpha);
			int sideCol = Render.mulAlpha(Render.withAlpha(Theme.SIDEBAR, Theme.liquidGlass ? 218 : 242), alpha);
			int accent = Render.mulAlpha(Theme.accent, alpha);
			int lineCol = Render.mulAlpha(Render.withAlpha(Theme.LINE, 180), alpha);
			int textCol = Render.mulAlpha(Theme.TEXT, alpha);
			int subCol = Render.mulAlpha(Theme.SUBTEXT, alpha);
			int mutedCol = Render.mulAlpha(Theme.MUTED, alpha);

			// Main window + sidebar + subtle Liquid Glass top specular sheen
			rect(vc, e, 0, 0, VW, VH, 0.0f, bgCol);
			rect(vc, e, 0, 0, SIDE_W, VH, 0.12f, sideCol);
			rect(vc, e, SIDE_W, 0, 1.0f, VH, 0.2f, lineCol);
			if (Theme.liquidGlass) {
				rect(vc, e, 2, 1.5f, VW - 4, 8f, 0.16f, Render.mulAlpha(0x22FFFFFF, alpha));
			}
			// Crisp glowing border frame
			rect(vc, e, -1.5f, -1.5f, VW + 3f, 2f, 0.25f, accent);
			rect(vc, e, -1.5f, VH - 0.5f, VW + 3f, 2f, 0.25f, accent);
			rect(vc, e, -1.5f, 0, 2f, VH, 0.25f, accent);
			rect(vc, e, VW - 0.5f, 0, 2f, VH, 0.25f, accent);

			// Sidebar header (matching 2D StarfallScreen)
			String brand = remote == null ? "✦ STARFALL" : ("✦ " + tr.trimToWidth(remote.ownerName, 64));
			drawText3D(tr, brand, 8, 8, textCol, mat, consumers);
			String subBrand = remote == null ? ("v" + StarfallClient.VERSION) : L.t("3D-меню друга");
			drawText3D(tr, subBrand, 8, 19, mutedCol, mat, consumers);
			rect(vc, e, 8, 29, SIDE_W - 16, 1f, 0.25f, lineCol);

			float mx = cu * VW, my = cv * VH;

			// Sidebar tabs with 2D-style active left accent pill
			for (int i = 0; i < TAB_NAMES.length; i++) {
				float ty = 34 + i * 20;
				boolean sel = activeModId.isEmpty() && (i == activeTab);
				boolean hov = cu >= 0 && inside(mx, my, 6, ty, SIDE_W - 12, 17);
				int tb = sel
					? Render.mulAlpha(Render.withAlpha(Theme.accent, 68), alpha)
					: (hov ? Render.mulAlpha(Render.withAlpha(Theme.CARD_HOVER, 190), alpha) : Render.mulAlpha(Render.withAlpha(Theme.CARD, 90), alpha));
				rect(vc, e, 6, ty, SIDE_W - 12, 17, 0.28f, tb);
				if (sel) {
					rect(vc, e, 6, ty + 3, 2.5f, 11, 0.42f, accent);
				}
				int tc = i == 0 ? Render.mulAlpha(0xFFFFDF59, alpha) : (sel ? textCol : subCol);
				drawText3D(tr, tr.trimToWidth(L.t(TAB_NAMES[i]), SIDE_W - 22), 12, ty + 4.5f, tc, mat, consumers);
			}

			// Sidebar bottom: Interface button + scale indicator
			rect(vc, e, 8, 184, SIDE_W - 16, 1f, 0.25f, lineCol);
			boolean uiSel = ModuleManager.INTERFACE.id.equals(activeModId);
			boolean uiHov = cu >= 0 && inside(mx, my, 6, 190, SIDE_W - 12, 18);
			drawBtn3D(vc, tr, e, mat, consumers, 6, 190, SIDE_W - 12, 18, L.t("Интерфейс"), uiHov || uiSel, alpha);
			drawText3D(tr, Math.round(scale * 100) + "%", 10, 214, mutedCol, mat, consumers);

			// Top content header bar (y: 6..24)
			rect(vc, e, 98, 26, VW - 104, 1f, 0.25f, lineCol);
			drawBtn3D(vc, tr, e, mat, consumers, 278, 6, 18, 16, "−", cu >= 0 && inside(mx, my, 278, 6, 18, 16), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 299, 6, 18, 16, "+", cu >= 0 && inside(mx, my, 299, 6, 18, 16), alpha);
			String midBtn = remote == null ? "2D" : L.t("Зайти");
			drawBtn3D(vc, tr, e, mat, consumers, 320, 6, 30, 16, midBtn, cu >= 0 && inside(mx, my, 320, 6, 30, 16), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 353, 6, 19, 16, "×", cu >= 0 && inside(mx, my, 353, 6, 19, 16), alpha);

			if (!activeModId.isEmpty()) {
				// ====== MODULE SETTINGS VIEW (EXACTLY LIKE 2D StarfallScreen!) ======
				Module mod = FriendSync.findModule(activeModId);
				if (mod != null) {
					boolean backHov = cu >= 0 && inside(mx, my, 98, 6, 58, 16);
					drawBtn3D(vc, tr, e, mat, consumers, 98, 6, 58, 16, "← " + L.t("Назад"), backHov, alpha);
					drawText3D(tr, tr.trimToWidth(mod.label(), 112), 162, 10, textCol, mat, consumers);

					boolean modOn = remote != null && remote.hasSnapshot ? remote.enabledMods.contains(mod.id) : mod.isEnabled();
					boolean modFav = remote != null && remote.hasSnapshot ? remote.favMods.contains(mod.id) : mod.favorite;

					// Sub-header: description + star + ON/OFF toggle pill
					drawText3D(tr, tr.trimToWidth(mod.info(), 196), 100, 33, subCol, mat, consumers);
					if (mod.category.listed()) {
						drawText3D(tr, modFav ? "★" : "☆", 310, 33, Render.mulAlpha(modFav ? 0xFFFFDF59 : Theme.MUTED, alpha), mat, consumers);
					}
					if (mod.isToggleable()) {
						drawTogglePill3D(vc, e, 332, 31, 36, 13, modOn, alpha);
					}

					List<Setting<?>> sets = visibleSettings(mod);
					Map<String, String> remoteVals = remote != null ? remote.modSettings.get(mod.id) : null;
					int start = activeSetPage * 6;
					for (int i = 0; i < 6 && start + i < sets.size(); i++) {
						Setting<?> s = sets.get(start + i);
						float ry = 50 + i * 25;
						boolean rHov = cu >= 0 && inside(mx, my, 98, ry, 274, 22);
						int rBg = Render.mulAlpha(Render.withAlpha(rHov ? Theme.CARD_HOVER : Theme.CARD, 200), alpha);
						rect(vc, e, 98, ry, 274, 22, 0.28f, rBg);
						drawText3D(tr, tr.trimToWidth(s.label(), 124), 104, ry + 7, textCol, mat, consumers);

						if (s instanceof BoolSetting bs) {
							boolean val = remote != null ? remoteBool(remoteVals, bs) : bs.on();
							drawTogglePill3D(vc, e, 338, ry + 5, 28, 12, val, alpha);
						} else if (s instanceof ModeSetting msSet) {
							int idx = remote != null ? remoteMode(remoteVals, msSet) : msSet.get();
							String mTxt = tr.trimToWidth(L.t(msSet.modes[idx]), 78);
							drawBtn3D(vc, tr, e, mat, consumers, 250, ry + 3, 16, 16, "‹", cu >= 0 && inside(mx, my, 250, ry + 3, 16, 16), alpha);
							drawBtn3D(vc, tr, e, mat, consumers, 352, ry + 3, 16, 16, "›", cu >= 0 && inside(mx, my, 352, ry + 3, 16, 16), alpha);
							int tw = tr.getWidth(mTxt);
							drawText3D(tr, mTxt, 309 - tw * 0.5f, ry + 7, accent, mat, consumers);
						} else if (s instanceof SliderSetting sl) {
							double val = remote != null ? remoteSlider(remoteVals, sl) : sl.get();
							double frac = Math.max(0.0, Math.min(1.0, (val - sl.min) / Math.max(1e-6, sl.max - sl.min)));
							drawBtn3D(vc, tr, e, mat, consumers, 224, ry + 4, 15, 14, "−", cu >= 0 && inside(mx, my, 224, ry + 4, 15, 14), alpha);
							drawBtn3D(vc, tr, e, mat, consumers, 354, ry + 4, 15, 14, "+", cu >= 0 && inside(mx, my, 354, ry + 4, 15, 14), alpha);
							// Slider track & fill
							rect(vc, e, 243, ry + 13, 108, 4, 0.36f, Render.mulAlpha(Theme.LINE, alpha));
							rect(vc, e, 243, ry + 13, (float) (108 * frac), 4, 0.42f, accent);
							rect(vc, e, 241 + (float) (108 * frac), ry + 10.5f, 4, 9, 0.52f, Render.mulAlpha(0xFFFFFFFF, alpha));
							String valStr = formatSlider(sl, val);
							drawText3D(tr, valStr, 297 - tr.getWidth(valStr) * 0.5f, ry + 2.5f, subCol, mat, consumers);
						} else if (s instanceof ColorSetting cs) {
							int col = remote != null ? remoteColor(remoteVals, cs) : cs.argb();
							rect(vc, e, 314, ry + 4, 24, 14, 0.42f, Render.mulAlpha(col, alpha));
							drawBtn3D(vc, tr, e, mat, consumers, 342, ry + 4, 26, 14, "↻", cu >= 0 && inside(mx, my, 342, ry + 4, 26, 14), alpha);
						} else if (s instanceof ActionSetting as) {
							drawBtn3D(vc, tr, e, mat, consumers, 286, ry + 3, 82, 16, tr.trimToWidth(as.buttonLabel(), 72), rHov, alpha);
						}
					}

					int maxP = Math.max(0, (sets.size() - 1) / 6);
					drawBtn3D(vc, tr, e, mat, consumers, 98, 206, 30, 18, "‹", cu >= 0 && inside(mx, my, 98, 206, 30, 18), alpha);
					drawBtn3D(vc, tr, e, mat, consumers, 342, 206, 30, 18, "›", cu >= 0 && inside(mx, my, 342, 206, 30, 18), alpha);
					String foot = L.t("Настройки") + " · " + (activeSetPage + 1) + "/" + (maxP + 1);
					drawText3D(tr, foot, 235 - tr.getWidth(foot) * 0.5f, 211, mutedCol, mat, consumers);
				}
			} else {
				// ====== MODULE CARDS GRID (2x4, EXACTLY LIKE 2D StarfallScreen!) ======
				drawText3D(tr, L.t(TAB_NAMES[activeTab]), 100, 10, textCol, mat, consumers);

				List<Module> list = currentModules(activeTab, remote);
				int start = activePage * 8;
				int colW = 134, rowH = 39;
				for (int i = 0; i < 8 && start + i < list.size(); i++) {
					Module m = list.get(start + i);
					boolean mOn = remote != null && remote.hasSnapshot ? remote.enabledMods.contains(m.id) : m.isEnabled();
					boolean mFav = remote != null && remote.hasSnapshot ? remote.favMods.contains(m.id) : m.favorite;

					float cx = 98 + (i % 2) * (colW + 6);
					float cy = 32 + (i / 2) * (rowH + 4);
					boolean hov = cu >= 0 && inside(mx, my, cx, cy, colW, rowH);
					int baseCard = mOn ? Theme.CARD_ON : (hov ? Theme.CARD_HOVER : Theme.CARD);
					rect(vc, e, cx, cy, colW, rowH, 0.28f, Render.mulAlpha(Render.withAlpha(baseCard, 215), alpha));
					if (mOn) {
						rect(vc, e, cx, cy, 2.5f, rowH, 0.42f, accent);
					}

					drawText3D(tr, tr.trimToWidth(m.label(), colW - 40), cx + 7, cy + 5, textCol, mat, consumers);
					drawText3D(tr, tr.trimToWidth(m.info(), colW - 44), cx + 7, cy + 16, mutedCol, mat, consumers);

					// Top-right icons: ⚙ settings + ★ favorite
					if (!m.settings.isEmpty()) {
						boolean gHov = cu >= 0 && inside(mx, my, cx + colW - 34, cy, 16, 16);
						drawText3D(tr, "⚙", cx + colW - 30, cy + 5, Render.mulAlpha(gHov ? Theme.accent : Theme.SUBTEXT, alpha), mat, consumers);
					}
					drawText3D(tr, mFav ? "★" : "☆", cx + colW - 14, cy + 5, Render.mulAlpha(mFav ? 0xFFFFDF59 : Theme.MUTED, alpha), mat, consumers);

					// Bottom-right 2D-style toggle pill
					drawTogglePill3D(vc, e, cx + colW - 32, cy + rowH - 14, 25, 10, mOn, alpha);
					drawText3D(tr, mOn ? "ON" : "OFF", cx + 7, cy + rowH - 12, Render.mulAlpha(mOn ? 0xFF66F290 : Theme.MUTED, alpha), mat, consumers);
				}

				// Footer pagination
				int maxPage = Math.max(0, (list.size() - 1) / 8);
				drawBtn3D(vc, tr, e, mat, consumers, 98, 206, 30, 18, "‹", cu >= 0 && inside(mx, my, 98, 206, 30, 18), alpha);
				drawBtn3D(vc, tr, e, mat, consumers, 342, 206, 30, 18, "›", cu >= 0 && inside(mx, my, 342, 206, 30, 18), alpha);
				String foot = (activePage + 1) + " / " + (maxPage + 1) + (remote != null ? ("  ·  " + L.t("ПКМ: зайти в 2D")) : "");
				drawText3D(tr, foot, 235 - tr.getWidth(foot) * 0.5f, 211, mutedCol, mat, consumers);
			}

			// Crisp cursor indicator on panel
			if (cu >= 0f && cv >= 0f && cu <= 1f && cv <= 1f) {
				float gx = cu * VW, gy = cv * VH;
				rect(vc, e, gx - 5.5f, gy - 5.5f, 11f, 11f, 0.82f, Render.mulAlpha(Render.withAlpha(Theme.accent, 150), alpha));
				rect(vc, e, gx - 3f, gy - 3f, 6f, 6f, 0.92f, Render.mulAlpha(0xFFFFFFFF, alpha));
			}

			// Click ripple flash visible to you & friends
			long sinceClk = System.currentTimeMillis() - clkMs;
			if (sinceClk >= 0 && sinceClk < 450L) {
				float f = 1f - sinceClk / 450f;
				float rx = clkU * VW, ry = clkV * VH;
				float sz = 7f + (1f - f) * 16f;
				rect(vc, e, rx - sz * 0.5f, ry - sz * 0.5f, sz, sz, 0.96f, Render.mulAlpha(Render.withAlpha(0xFFFFDF59, Math.round(175 * f)), alpha));
			}
		} finally {
			ms.pop();
		}
	}

	private static void drawTogglePill3D(VertexConsumer vc, Entry e, float x, float y, float w, float h, boolean on, float alpha) {
		int track = on ? Render.mulAlpha(Theme.accent, alpha) : Render.mulAlpha(Theme.LINE, alpha);
		rect(vc, e, x, y, w, h, 0.44f, track);
		float knob = h - 2.5f;
		float kx = on ? (x + w - knob - 1.5f) : (x + 1.5f);
		rect(vc, e, kx, y + 1.25f, knob, knob, 0.56f, Render.mulAlpha(0xFFFFFFFF, alpha));
	}

	private static void renderVanillaProjection3D(WorldRenderContext ctx, MinecraftClient mc, Vec3d cam, RemoteMenu rm, boolean hovered) {
		MatrixStack ms = ctx.matrices();
		VertexConsumerProvider consumers = ctx.consumers();
		VertexConsumer vc = consumers.getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		TextRenderer tr = mc.textRenderer;

		float w = BASE_W * rm.scale;
		float h = BASE_H * rm.scale;
		float pxScale = w / VW;

		ms.push();
		try {
			ms.translate(rm.pos.x - cam.x, rm.pos.y - cam.y, rm.pos.z - cam.z);
			ms.multiply(new Quaternionf().rotateY((float) Math.toRadians(-rm.yaw)));
			ms.translate(-w * 0.5f, h * 0.5f, 0.0f);
			ms.scale(pxScale, -pxScale, pxScale);

			Entry e = ms.peek();
			Matrix4f mat = e.getPositionMatrix();
			float a = rm.alpha;

			rect(vc, e, 0, 0, VW, VH, 0.0f, Render.mulAlpha(Render.withAlpha(Theme.BACKDROP, 215), a));
			int border = Render.mulAlpha(hovered ? Theme.accent : 0xFF66C8FF, a);
			rect(vc, e, -1.5f, -1.5f, VW + 3f, 2f, 0.25f, border);
			rect(vc, e, -1.5f, VH - 0.5f, VW + 3f, 2f, 0.25f, border);
			rect(vc, e, -1.5f, 0, 2f, VH, 0.25f, border);
			rect(vc, e, VW - 0.5f, 0, 2f, VH, 0.25f, border);

			drawText3D(tr, "◈ " + rm.ownerName + " · " + rm.title, 10, 9, Render.mulAlpha(Theme.TEXT, a), mat, consumers);
			drawBtn3D(vc, tr, e, mat, consumers, 294, 6, 76, 16, L.t("Зайти (2D)"), hovered, a);
			rect(vc, e, 8, 26, VW - 16, 1f, 0.25f, Render.mulAlpha(Theme.LINE, a));

			// Interactive MC menu layout preview
			drawBtn3D(vc, tr, e, mat, consumers, 84, 52, 212, 26, L.t("Вернуться к игре"), false, a);
			drawBtn3D(vc, tr, e, mat, consumers, 84, 88, 212, 26, L.t("Настройки Minecraft"), false, a);
			drawBtn3D(vc, tr, e, mat, consumers, 84, 124, 212, 26, L.t("Инвентарь"), false, a);

			if (!rm.clickLabel.isEmpty() && System.currentTimeMillis() - rm.clickMs < 2400L) {
				String badge = L.t("Нажал: ") + rm.clickLabel;
				drawText3D(tr, badge, 190 - tr.getWidth(badge) * 0.5f, 174, Render.mulAlpha(0xFFFFDF59, a), mat, consumers);
			}

			float cx = rm.cursorU * VW, cy = rm.cursorV * VH;
			rect(vc, e, cx - 4f, cy - 4f, 8f, 8f, 0.85f, Render.mulAlpha(0xFF66E2FF, a));
			rect(vc, e, cx - 2f, cy - 2f, 4f, 4f, 0.95f, Render.mulAlpha(0xFFFFFFFF, a));
		} finally {
			ms.pop();
		}
	}

	// =========================================================================
	// REMOTE VALUE PARSERS & PRIMITIVE RENDERERS
	// =========================================================================

	public static boolean remoteBool(@Nullable Map<String, String> vals, BoolSetting s) {
		if (vals == null || !vals.containsKey(s.id)) return s.defaultValue;
		return "1".equals(vals.get(s.id));
	}

	public static int remoteMode(@Nullable Map<String, String> vals, ModeSetting s) {
		if (vals == null || !vals.containsKey(s.id)) return s.defaultValue;
		try {
			int v = Integer.parseInt(vals.get(s.id));
			return v >= 0 && v < s.modes.length ? v : s.defaultValue;
		} catch (Exception e) {
			return s.defaultValue;
		}
	}

	public static double remoteSlider(@Nullable Map<String, String> vals, SliderSetting s) {
		if (vals == null || !vals.containsKey(s.id)) return s.defaultValue;
		try {
			return Math.max(s.min, Math.min(s.max, Double.parseDouble(vals.get(s.id))));
		} catch (Exception e) {
			return s.defaultValue;
		}
	}

	public static int remoteColor(@Nullable Map<String, String> vals, ColorSetting s) {
		if (vals == null || !vals.containsKey(s.id)) return s.defaultValue | 0xFF000000;
		try {
			return (int) Long.parseLong(vals.get(s.id), 16) | 0xFF000000;
		} catch (Exception e) {
			return s.defaultValue | 0xFF000000;
		}
	}

	public static String formatSlider(SliderSetting sl, double value) {
		String num = sl.step >= 1 ? String.valueOf((long) Math.round(value))
			: String.format(Locale.ROOT, sl.step >= 0.1 ? "%.1f" : "%.2f", value);
		return num;
	}

	private static void drawBtn3D(VertexConsumer vc, TextRenderer tr, Entry e, Matrix4f mat, VertexConsumerProvider consumers,
	                              float x, float y, float w, float h, String label, boolean hov, float alpha) {
		int col = hov
			? Render.mulAlpha(Render.withAlpha(Theme.accent, 195), alpha)
			: Render.mulAlpha(Render.withAlpha(Theme.CARD_HOVER, 190), alpha);
		rect(vc, e, x, y, w, h, 0.35f, col);
		int tw = tr.getWidth(label);
		drawText3D(tr, label, x + (w - tw) * 0.5f, y + (h - 8f) * 0.5f, Render.mulAlpha(Theme.TEXT, alpha), mat, consumers);
	}

	private static void drawText3D(TextRenderer tr, String text, float x, float y, int color, Matrix4f mat, VertexConsumerProvider consumers) {
		Matrix4f tm = new Matrix4f(mat);
		tm.translate(0.0f, 0.0f, 0.72f);
		tr.draw(text, x, y, color, false, tm, consumers, TextRenderer.TextLayerType.NORMAL, 0, FULL_BRIGHT);
	}

	private static boolean inside(float x, float y, float rx, float ry, float rw, float rh) {
		return x >= rx && x <= rx + rw && y >= ry && y <= ry + rh;
	}

	private static void rect(VertexConsumer vc, Entry e, float x, float y, float w, float h, float z, int argb) {
		int a = (argb >>> 24) & 255;
		int r = (argb >>> 16) & 255;
		int g = (argb >>> 8) & 255;
		int b = argb & 255;
		vc.vertex(e, x, y, z).color(r, g, b, a).texture(0f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x, y + h, z).color(r, g, b, a).texture(0f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x + w, y + h, z).color(r, g, b, a).texture(1f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x + w, y, z).color(r, g, b, a).texture(1f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		// Back face so panel is readable from behind too
		vc.vertex(e, x, y, z - 0.05f).color(r, g, b, a).texture(0f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x + w, y, z - 0.05f).color(r, g, b, a).texture(1f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x + w, y + h, z - 0.05f).color(r, g, b, a).texture(1f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x, y + h, z - 0.05f).color(r, g, b, a).texture(0f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
	}

	/** Draws a textured Minecraft player skin box (64x64 UV map) for the extending 3D player arm! */
	private static void skinBox(VertexConsumer vc, Entry e, float x, float y, float z, float w, float h, float d,
	                            float u, float v, float uw, float uh, float ud, int light) {
		float x1 = x + w, y1 = y + h, z1 = z + d;
		float tw = 64f, th = 64f;
		// Front (+Z)
		uvQuad(vc, e, x, y1, z1, x, y, z1, x1, y, z1, x1, y1, z1, (u + ud) / tw, (v + ud) / th, (u + ud + uw) / tw, (v + ud + uh) / th, 0, 0, 1, light);
		// Back (-Z)
		uvQuad(vc, e, x1, y1, z, x1, y, z, x, y, z, x, y1, z, (u + ud + uw + ud) / tw, (v + ud) / th, (u + ud + uw + ud + uw) / tw, (v + ud + uh) / th, 0, 0, -1, light);
		// Left (-X)
		uvQuad(vc, e, x, y1, z, x, y, z, x, y, z1, x, y1, z1, u / tw, (v + ud) / th, (u + ud) / tw, (v + ud + uh) / th, -1, 0, 0, light);
		// Right (+X)
		uvQuad(vc, e, x1, y1, z1, x1, y, z1, x1, y, z, x1, y1, z, (u + ud + uw) / tw, (v + ud) / th, (u + ud + uw + ud) / tw, (v + ud + uh) / th, 1, 0, 0, light);
		// Top (+Y)
		uvQuad(vc, e, x, y1, z, x, y1, z1, x1, y1, z1, x1, y1, z, (u + ud) / tw, v / th, (u + ud + uw) / tw, (v + ud) / th, 0, 1, 0, light);
		// Bottom (-Y)
		uvQuad(vc, e, x, y, z1, x, y, z, x1, y, z, x1, y, z1, (u + ud + uw) / tw, v / th, (u + ud + uw + uw) / tw, (v + ud) / th, 0, -1, 0, light);
	}

	private static void uvQuad(VertexConsumer vc, Entry e,
	                           float x0, float y0, float z0, float x1, float y1, float z1,
	                           float x2, float y2, float z2, float x3, float y3, float z3,
	                           float u0, float v0, float u1, float v1,
	                           float nx, float ny, float nz, int light) {
		vc.vertex(e, x0, y0, z0).color(255, 255, 255, 255).texture(u0, v0).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		vc.vertex(e, x1, y1, z1).color(255, 255, 255, 255).texture(u0, v1).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		vc.vertex(e, x2, y2, z2).color(255, 255, 255, 255).texture(u1, v1).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		vc.vertex(e, x3, y3, z3).color(255, 255, 255, 255).texture(u1, v0).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
	}
}
