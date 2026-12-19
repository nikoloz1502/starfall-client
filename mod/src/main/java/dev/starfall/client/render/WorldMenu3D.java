package dev.starfall.client.render;

import dev.starfall.client.Config;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.gui.StarfallScreen;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.WorldMenu3DModule;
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
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive Holographic 3D World Menu (Starfall 3D + Vanilla Minecraft 3D projection for friends):
 *  - Anchored in world space where opened (stays in place while you walk around it!)
 *  - Right-hand ray pointer control (raises your player's right arm in 3D, visible to friends!)
 *  - Auto-dissolves with a crisp click sound when walking > 2-3 blocks away
 *  - Resizable live via - / + buttons or slider
 *  - Broadcasts live cursor & clicks of BOTH Starfall 3D menu AND vanilla Minecraft menus to friends
 *  - Friends can click directly on your 3D menu in the world (or via FriendsScreen) to control it!
 */
public final class WorldMenu3D {
	private static final int FULL_BRIGHT = 15728880;
	private static final float BASE_W = 1.66f;
	private static final float BASE_H = 1.08f;
	private static final int VW = 260;
	private static final int VH = 168;
	private static final Category[] CATS = {Category.HUD, Category.COMBAT, Category.GAMEPLAY, Category.VISUAL, Category.PERFORMANCE};
	private static final String[] TAB_NAMES = {"★ Избр.", "Все", "HUD", "Бой", "Игра", "Визуал", "Произв."};

	// Local 3D menu state
	private static boolean open;
	private static boolean dissolving;
	private static float anim; // 0..1
	private static Vec3d anchorPos = Vec3d.ZERO;
	private static float anchorYaw;
	private static int tab = 1; // 0 = Favorites, 1 = All, 2..6 = CATS
	private static int page = 0;
	private static float cursorU = -1f, cursorV = -1f;
	private static boolean cursorInside;
	private static float clickU = 0.5f, clickV = 0.5f;
	private static long lastClickMs;
	private static String lastClickLabel = "";
	private static long lastSyncMs;
	private static long lastFrameNs = System.nanoTime();

	// Vanilla / 2D screen projection broadcast state (so friends see what you click in Minecraft menus!)
	private static Vec3d vanillaAnchor;
	private static float vanillaYaw;
	private static String lastScreenName = "";
	private static float vanillaCursorU = 0.5f, vanillaCursorV = 0.5f;
	private static long vanillaClickMs;
	private static String vanillaClickText = "";
	private static boolean wasVanillaOpen;

	/** Remote 3D menus of friends (either their Starfall 3D menu OR their Minecraft 2D menu projection!). */
	public static final class RemoteMenu {
		public final UUID owner;
		public String ownerName = "";
		public boolean isStarfall;

		public RemoteMenu(UUID owner) {
			this.owner = owner;
		}
		public Vec3d pos = Vec3d.ZERO;
		public float yaw;
		public float scale = 1.0f;
		public int tab = 1;
		public float cursorU = 0.5f, cursorV = 0.5f;
		public String title = "";
		public String clickLabel = "";
		public long clickMs;
		public long updatedMs;
		public float alpha = 0f;
		public boolean closing;
	}

	private static final Map<UUID, RemoteMenu> REMOTE = new ConcurrentHashMap<>();

	// Hovered remote menu (for direct in-world clicking by friend!)
	@Nullable
	private static RemoteMenu hoveredRemote;
	private static float remoteCursorU = -1f, remoteCursorV = -1f;

	private WorldMenu3D() {
	}

	public static boolean isOpen() {
		return open && !dissolving;
	}

	public static boolean isHandPointing(UUID playerId) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.getUuid().equals(playerId)) {
			return open && !dissolving && ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on();
		}
		RemoteMenu rm = REMOTE.get(playerId);
		return rm != null && !rm.closing && (System.currentTimeMillis() - rm.updatedMs < 2500L);
	}

	/** Returns normalized [u, v] cursor for local or remote player so PlayerEntityModelMixin aims their right arm! */
	public static float[] handAimUV(UUID playerId) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.getUuid().equals(playerId)) {
			return new float[]{cursorInside ? cursorU : 0.5f, cursorInside ? cursorV : 0.5f};
		}
		RemoteMenu rm = REMOTE.get(playerId);
		if (rm != null) return new float[]{rm.cursorU, rm.cursorV};
		return new float[]{0.5f, 0.5f};
	}

	public static void setTab(int t) {
		tab = Math.max(0, Math.min(TAB_NAMES.length - 1, t));
		page = 0;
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
		anchorPos = eye.add(flatFwd.multiply(1.85)).add(0.0, -0.08, 0.0);
		anchorYaw = mc.player.getYaw() + 180.0f;
		open = true;
		dissolving = false;
		anim = 0.01f;
		page = 0;
		playSnapSound(1.35f);
		UiSounds.open();
		broadcastLocalState(true);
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

	/** Called by MouseMixin whenever a button is clicked inside any 2D Minecraft Screen (so friends see clicks!). */
	public static void onVanillaScreenClick(Screen screen, double mx, double my) {
		if (screen == null) return;
		vanillaCursorU = (float) Math.max(0.0, Math.min(1.0, mx / Math.max(1.0, screen.width)));
		vanillaCursorV = (float) Math.max(0.0, Math.min(1.0, my / Math.max(1.0, screen.height)));
		vanillaClickMs = System.currentTimeMillis();
		vanillaClickText = findHoveredWidgetLabel(screen, mx, my);
		broadcastVanillaState(screen, true);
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
				// Opening a 2D screen cleanly closes the 3D hologram
				closeImmediate();
			} else if (!dissolving) {
				double dist = mc.player.getEyePos().distanceTo(anchorPos);
				double limit = mod != null ? mod.closeDistance.get() : 2.8;
				if (dist > limit) {
					dissolveWithClick();
				}
			}
		}

		// Broadcast local 3D menu state OR open Minecraft 2D menu state to friends
		long now = System.currentTimeMillis();
		if (open && !dissolving && mod != null && mod.showToFriends.on()) {
			if (now - lastSyncMs > 110L) {
				lastSyncMs = now;
				broadcastLocalState(false);
			}
		} else if (!open && mc.currentScreen != null && mod != null && mod.showVanillaToFriends.on()) {
			Screen scr = mc.currentScreen;
			String sName = screenDisplayTitle(scr);
			if (!wasVanillaOpen || !sName.equals(lastScreenName)) {
				wasVanillaOpen = true;
				lastScreenName = sName;
				Vec3d eye = mc.player.getEyePos();
				float yr = (float) Math.toRadians(mc.player.getYaw());
				Vec3d fwd = new Vec3d(-Math.sin(yr), 0.0, Math.cos(yr)).normalize();
				vanillaAnchor = eye.add(fwd.multiply(1.45)).add(0.0, -0.05, 0.0);
				vanillaYaw = mc.player.getYaw() + 180.0f;
			}
			// Track live 2D mouse cursor normalized to [0..1]
			double sw = Math.max(1.0, mc.getWindow().getWidth());
			double sh = Math.max(1.0, mc.getWindow().getHeight());
			vanillaCursorU = (float) Math.max(0.0, Math.min(1.0, mc.mouse.getX() / sw));
			vanillaCursorV = (float) Math.max(0.0, Math.min(1.0, mc.mouse.getY() / sh));
			if (now - lastSyncMs > 130L) {
				lastSyncMs = now;
				broadcastVanillaState(scr, false);
			}
		} else if (wasVanillaOpen && mc.currentScreen == null) {
			wasVanillaOpen = false;
			lastScreenName = "";
			broadcastClose();
		}

		// Expire stale remote menus
		Iterator<Map.Entry<UUID, RemoteMenu>> it = REMOTE.entrySet().iterator();
		while (it.hasNext()) {
			RemoteMenu rm = it.next().getValue();
			if (now - rm.updatedMs > 3500L) rm.closing = true;
			if (rm.closing && rm.alpha <= 0.01f) it.remove();
		}
	}

	private static String screenDisplayTitle(Screen scr) {
		if (scr instanceof StarfallScreen) return "Starfall 2D";
		String t = scr.getTitle().getString().trim();
		if (t.isEmpty()) t = scr.getClass().getSimpleName();
		return t.length() > 28 ? t.substring(0, 28) : t;
	}

	private static void broadcastLocalState(boolean forceClick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		WorldMenu3DModule mod = ModuleManager.WORLD_MENU_3D;
		if (mod == null || !mod.showToFriends.on()) return;
		float sc = mod.menuScale.getFloat();
		String clickStr = (forceClick || System.currentTimeMillis() - lastClickMs < 450L) ? sanitize(lastClickLabel) : "";
		String data = String.format(Locale.ROOT, "1|%s|%s|SF|%.2f|%.2f|%.2f|%.1f|%.2f|%d|%.3f|%.3f|%s|%s",
			mc.player.getUuid(), sanitize(mc.getSession().getUsername()),
			anchorPos.x, anchorPos.y, anchorPos.z, anchorYaw, sc, tab,
			cursorInside ? cursorU : 0.5f, cursorInside ? cursorV : 0.5f,
			"Starfall 3D", clickStr);
		FriendSync.broadcastMenu3D(data);
	}

	private static void broadcastVanillaState(Screen scr, boolean clicked) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || vanillaAnchor == null) return;
		WorldMenu3DModule mod = ModuleManager.WORLD_MENU_3D;
		if (mod == null || !mod.showVanillaToFriends.on()) return;
		String clickStr = (clicked || System.currentTimeMillis() - vanillaClickMs < 550L) ? sanitize(vanillaClickText) : "";
		String data = String.format(Locale.ROOT, "1|%s|%s|MC|%.2f|%.2f|%.2f|%.1f|%.2f|0|%.3f|%.3f|%s|%s",
			mc.player.getUuid(), sanitize(mc.getSession().getUsername()),
			vanillaAnchor.x, vanillaAnchor.y, vanillaAnchor.z, vanillaYaw, 0.85f,
			vanillaCursorU, vanillaCursorV, sanitize(screenDisplayTitle(scr)), clickStr);
		FriendSync.broadcastMenu3D(data);
	}

	private static void broadcastClose() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) return;
		FriendSync.broadcastMenu3D("0|" + mc.player.getUuid());
	}

	private static String sanitize(String s) {
		if (s == null) return "";
		return s.replace("|", " ").replace("\n", " ").trim();
	}

	/** Receives remote 3D menu or Minecraft menu state from friends via FriendSync. */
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
			// Show menus for friends (and any Starfall player on server if friends list allows)
			if (!Friends.isFriend(ownerName) && !Friends.all().isEmpty()) return;

			RemoteMenu rm = REMOTE.computeIfAbsent(owner, k -> {
				RemoteMenu n = new RemoteMenu(owner);
				n.alpha = 0.05f;
				return n;
			});
			rm.ownerName = ownerName;
			rm.isStarfall = "SF".equals(p[3]);
			rm.pos = new Vec3d(Double.parseDouble(p[4]), Double.parseDouble(p[5]), Double.parseDouble(p[6]));
			rm.yaw = Float.parseFloat(p[7]);
			rm.scale = Math.max(0.4f, Math.min(2.5f, Float.parseFloat(p[8])));
			rm.tab = Integer.parseInt(p[9]);
			rm.cursorU = Float.parseFloat(p[10]);
			rm.cursorV = Float.parseFloat(p[11]);
			rm.title = p[12];
			if (!p[13].isEmpty()) {
				rm.clickLabel = p[13];
				rm.clickMs = System.currentTimeMillis();
			}
			rm.closing = false;
			rm.updatedMs = System.currentTimeMillis();
		} catch (Exception ignored) {
		}
	}

	/** Ray-plane intersection returning [u, v] in [0..1] or null if ray misses the 3D panel. */
	@Nullable
	private static float[] raycastPanel(Vec3d eye, Vec3d dir, Vec3d panelPos, float panelYawDeg, float scale) {
		double rad = Math.toRadians(panelYawDeg);
		Vec3d normal = new Vec3d(-Math.sin(rad), 0.0, Math.cos(rad)).normalize();
		double denom = dir.dotProduct(normal);
		if (Math.abs(denom) < 0.05) return null;
		double t = panelPos.subtract(eye).dotProduct(normal) / denom;
		if (t < 0.15 || t > 5.5) return null;

		Vec3d hit = eye.add(dir.multiply(t));
		Vec3d rel = hit.subtract(panelPos);
		Vec3d up = new Vec3d(0.0, 1.0, 0.0);
		// Right vector in panel screen space (facing player along +normal)
		Vec3d right = normal.crossProduct(up).normalize();

		float w = BASE_W * scale;
		float h = BASE_H * scale;
		float u = (float) (rel.dotProduct(right) / w + 0.5);
		float v = (float) (0.5 - rel.dotProduct(up) / h);
		if (u >= 0f && u <= 1f && v >= 0f && v <= 1f) {
			return new float[]{u, v};
		}
		return null;
	}

	private static List<Module> currentModules(int tabIndex) {
		List<Module> out = new ArrayList<>();
		for (Module m : ModuleManager.all()) {
			if (!m.category.listed()) continue;
			if (tabIndex == 0 && !m.favorite) continue;
			if (tabIndex >= 2 && tabIndex - 2 < CATS.length && m.category != CATS[tabIndex - 2]) continue;
			out.add(m);
		}
		if (tabIndex == 1) out.sort((a, b) -> Boolean.compare(b.favorite, a.favorite));
		return out;
	}

	/** Intercepts mouse clicks in MouseMixin when aiming at your own 3D menu or a friend's 3D menu! */
	public static boolean handleMouseClick(int button) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null || mc.currentScreen != null) return false;
		if (button != 0 && button != 1) return false;

		// 1. Local 3D menu click
		if (open && !dissolving && cursorInside) {
			if (ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on()) {
				mc.player.swingHand(Hand.MAIN_HAND);
			}
			clickU = cursorU;
			clickV = cursorV;
			lastClickMs = System.currentTimeMillis();
			dispatchLocalClick(mc, cursorU * VW, cursorV * VH);
			broadcastLocalState(true);
			return true;
		}

		// 2. Direct click on a friend's 3D menu in the world!
		if (hoveredRemote != null && remoteCursorU >= 0f && remoteCursorV >= 0f) {
			mc.player.swingHand(Hand.MAIN_HAND);
			dispatchRemoteClick(hoveredRemote, remoteCursorU * VW, remoteCursorV * VH);
			UiSounds.click(true);
			return true;
		}
		return false;
	}

	/** Intercepts mouse scroll when aiming at the 3D menu (scrolls pages, or with Shift resizes 3D menu). */
	public static boolean handleMouseScroll(double vertical) {
		if (!open || dissolving || !cursorInside || vertical == 0) return false;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.player.isSneaking()) {
			adjustScale(vertical > 0 ? 0.1 : -0.1);
			return true;
		}
		List<Module> list = currentModules(tab);
		int maxPage = Math.max(0, (list.size() - 1) / 8);
		page = Math.max(0, Math.min(maxPage, page + (vertical < 0 ? 1 : -1)));
		UiSounds.click(true);
		return true;
	}

	private static void adjustScale(double delta) {
		WorldMenu3DModule m = ModuleManager.WORLD_MENU_3D;
		if (m == null) return;
		m.menuScale.set(Math.max(0.5, Math.min(2.2, m.menuScale.get() + delta)));
		Config.save();
		UiSounds.click(true);
	}

	private static void dispatchLocalClick(MinecraftClient mc, float vx, float vy) {
		// Top-bar buttons: - , + , 2D , X
		if (vy >= 4 && vy <= 18) {
			if (vx >= 174 && vx <= 190) {
				adjustScale(-0.15);
				lastClickLabel = "Размер −";
				return;
			}
			if (vx >= 193 && vx <= 209) {
				adjustScale(0.15);
				lastClickLabel = "Размер +";
				return;
			}
			if (vx >= 213 && vx <= 235) {
				lastClickLabel = "2D Меню";
				closeImmediate();
				mc.execute(() -> mc.setScreen(new StarfallScreen(null)));
				return;
			}
			if (vx >= 238 && vx <= 254) {
				lastClickLabel = "Закрыть";
				dissolveWithClick();
				return;
			}
		}

		// Left tab column (x: 6..62, y: 26..150)
		if (vx >= 6 && vx <= 62 && vy >= 26 && vy <= 152) {
			int idx = (int) ((vy - 26) / 18f);
			if (idx >= 0 && idx < TAB_NAMES.length) {
				tab = idx;
				page = 0;
				lastClickLabel = L.t(TAB_NAMES[idx]);
				UiSounds.click(true);
				return;
			}
		}

		// Module cards 2x4 grid (x: 68..254, y: 26..146)
		List<Module> list = currentModules(tab);
		int start = page * 8;
		int colW = 90, rowH = 27;
		for (int i = 0; i < 8 && start + i < list.size(); i++) {
			int cx = 68 + (i % 2) * (colW + 6);
			int cy = 26 + (i / 2) * (rowH + 4);
			if (vx >= cx && vx <= cx + colW && vy >= cy && vy <= cy + rowH) {
				Module m = list.get(start + i);
				if (vx >= cx + colW - 16 && vy <= cy + 14) {
					m.favorite = !m.favorite;
					lastClickLabel = "★ " + m.label();
					UiSounds.click(m.favorite);
				} else {
					m.toggle();
					lastClickLabel = m.label() + (m.isEnabled() ? " ON" : " OFF");
					UiSounds.click(m.isEnabled());
				}
				Config.save();
				return;
			}
		}

		// Footer page buttons
		int maxPage = Math.max(0, (list.size() - 1) / 8);
		if (vy >= 150 && vy <= 165) {
			if (vx >= 68 && vx <= 92 && page > 0) {
				page--;
				lastClickLabel = "‹ Пред.";
				UiSounds.click(true);
			} else if (vx >= 230 && vx <= 254 && page < maxPage) {
				page++;
				lastClickLabel = "След. ›";
				UiSounds.click(true);
			}
		}
	}

	/** Clicking directly on a friend's 3D menu in the world sends live control commands! */
	private static void dispatchRemoteClick(RemoteMenu rm, float vx, float vy) {
		if (!rm.isStarfall) {
			// Click on friend's 3D Minecraft menu -> send quick MC menu action
			if (vy < 45) FriendSync.sendMenuControl(rm.owner, "MCCLICK", "RESUME");
			else if (vy < 95) FriendSync.sendMenuControl(rm.owner, "MCCLICK", "OPTIONS");
			else FriendSync.sendMenuControl(rm.owner, "OPEN3D", "");
			return;
		}
		if (vy >= 4 && vy <= 18) {
			if (vx >= 174 && vx <= 190) {
				FriendSync.sendMenuControl(rm.owner, "SCALE", String.format(Locale.ROOT, "%.2f", Math.max(0.5f, rm.scale - 0.15f)));
				return;
			}
			if (vx >= 193 && vx <= 209) {
				FriendSync.sendMenuControl(rm.owner, "SCALE", String.format(Locale.ROOT, "%.2f", Math.min(2.2f, rm.scale + 0.15f)));
				return;
			}
			if (vx >= 238 && vx <= 254) {
				FriendSync.sendMenuControl(rm.owner, "CLOSE3D", "");
				return;
			}
		}
		if (vx >= 6 && vx <= 62 && vy >= 26 && vy <= 152) {
			int idx = (int) ((vy - 26) / 18f);
			if (idx >= 0 && idx < TAB_NAMES.length) {
				FriendSync.sendMenuControl(rm.owner, "TAB", String.valueOf(idx));
				return;
			}
		}
		List<Module> list = currentModules(rm.tab);
		int colW = 90, rowH = 27;
		for (int i = 0; i < Math.min(8, list.size()); i++) {
			int cx = 68 + (i % 2) * (colW + 6);
			int cy = 26 + (i / 2) * (rowH + 4);
			if (vx >= cx && vx <= cx + colW && vy >= cy && vy <= cy + rowH) {
				Module m = list.get(i);
				if (vx >= cx + colW - 16 && vy <= cy + 14) {
					FriendSync.sendMenuControl(rm.owner, "FAV", m.id);
				} else {
					FriendSync.sendMenuControl(rm.owner, "TOGGLE", m.id);
				}
				return;
			}
		}
	}

	// =========================================================================
	// 3D WORLD RENDERING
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
				anim = Math.min(1f, anim + dt * 5.0f);
			}
		}

		Vec3d camPos = context.worldState().cameraRenderState.pos;
		float partial = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d eye = mc.player.getCameraPosVec(partial);
		Vec3d look = mc.player.getRotationVec(partial).normalize();

		// 1. Render local 3D Starfall Menu anchored in world
		if (open && anim > 0.01f) {
			float scale = ModuleManager.WORLD_MENU_3D != null ? ModuleManager.WORLD_MENU_3D.menuScale.getFloat() : 1.0f;
			float[] hit = !dissolving ? raycastPanel(eye, look, anchorPos, anchorYaw, scale) : null;
			cursorInside = hit != null;
			if (hit != null) {
				cursorU = hit[0];
				cursorV = hit[1];
			}
			float ease = Render.easeOut(anim);
			float visScale = scale * (dissolving ? (1f + (1f - anim) * 0.16f) : (0.85f + 0.15f * ease));
			renderStarfallPanel3D(context, mc, camPos, anchorPos, anchorYaw, visScale, anim, tab, page,
				cursorInside ? cursorU : -1f, cursorInside ? cursorV : -1f, clickU, clickV, lastClickMs, null);

			// Right-hand holographic laser pointer ray from player's right hand to cursor!
			if (!dissolving && cursorInside && ModuleManager.WORLD_MENU_3D != null && ModuleManager.WORLD_MENU_3D.handControl.on()) {
				renderHandBeam(context, mc, camPos, partial, anchorPos, anchorYaw, scale, cursorU, cursorV, anim);
			}
		} else {
			cursorInside = false;
		}

		// 2. Render friends' 3D menus (Starfall 3D & Minecraft 2D menu projections!)
		hoveredRemote = null;
		remoteCursorU = -1f;
		remoteCursorV = -1f;
		for (RemoteMenu rm : REMOTE.values()) {
			rm.alpha = rm.closing ? Math.max(0f, rm.alpha - dt * 3.0f) : Math.min(1f, rm.alpha + dt * 4.5f);
			if (rm.alpha <= 0.01f) continue;

			float[] rHit = (mc.currentScreen == null && !open) ? raycastPanel(eye, look, rm.pos, rm.yaw, rm.scale) : null;
			if (rHit != null) {
				hoveredRemote = rm;
				remoteCursorU = rHit[0];
				remoteCursorV = rHit[1];
			}

			if (rm.isStarfall) {
				renderStarfallPanel3D(context, mc, camPos, rm.pos, rm.yaw, rm.scale, rm.alpha, rm.tab, 0,
					rm.cursorU, rm.cursorV, rm.cursorU, rm.cursorV, rm.clickMs, rm.ownerName);
			} else {
				renderVanillaProjection3D(context, mc, camPos, rm);
			}
		}
	}

	private static void renderHandBeam(WorldRenderContext ctx, MinecraftClient mc, Vec3d cam, float partial,
	                                   Vec3d panelPos, float panelYaw, float scale, float u, float v, float alpha) {
		double rad = Math.toRadians(panelYaw);
		Vec3d normal = new Vec3d(-Math.sin(rad), 0.0, Math.cos(rad)).normalize();
		Vec3d up = new Vec3d(0.0, 1.0, 0.0);
		Vec3d right = normal.crossProduct(up).normalize();
		Vec3d target = panelPos
			.add(right.multiply((u - 0.5) * BASE_W * scale))
			.add(up.multiply((0.5 - v) * BASE_H * scale));

		float pYaw = (float) Math.toRadians(mc.player.getYaw(partial));
		Vec3d pRight = new Vec3d(-Math.cos(pYaw), 0.0, -Math.sin(pYaw));
		Vec3d pFwd = new Vec3d(-Math.sin(pYaw), 0.0, Math.cos(pYaw));
		Vec3d handOrigin = mc.player.getCameraPosVec(partial)
			.add(pRight.multiply(0.32))
			.add(pFwd.multiply(0.38))
			.add(0.0, -0.26, 0.0);

		VertexConsumer trans = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		Entry e = ctx.matrices().peek();
		Vec3d a = handOrigin.subtract(cam);
		Vec3d b = target.subtract(cam);
		int col = Render.mulAlpha(Render.withAlpha(Theme.accent, 175), alpha);
		beam(trans, e, (float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z, 0.008f, col);
	}

	private static void renderStarfallPanel3D(WorldRenderContext ctx, MinecraftClient mc, Vec3d cam,
	                                          Vec3d worldPos, float yawDeg, float scale, float alpha,
	                                          int activeTab, int activePage,
	                                          float cu, float cv, float clkU, float clkV, long clkMs,
	                                          @Nullable String remoteOwner) {
		MatrixStack ms = ctx.matrices();
		VertexConsumerProvider consumers = ctx.consumers();
		VertexConsumer vc = consumers.getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		TextRenderer tr = mc.textRenderer;

		float w = BASE_W * scale;
		float h = BASE_H * scale;
		float pxScale = w / VW;

		ms.push();
		try {
			ms.translate(worldPos.x - cam.x, worldPos.y - cam.y, worldPos.z - cam.z);
			ms.multiply(new Quaternionf().rotateY((float) Math.toRadians(-yawDeg)));

			// Map virtual [0..VW, 0..VH] (top-left origin, +Y down) onto panel plane facing +Z
			ms.translate(-w * 0.5f, h * 0.5f, 0.0f);
			ms.scale(pxScale, -pxScale, pxScale);

			Entry e = ms.peek();
			Matrix4f mat = e.getPositionMatrix();

			// Glass backdrop + outer neon/accent frame
			int bg = Render.mulAlpha(0xC80D1320, alpha);
			int sideBg = Render.mulAlpha(0xD80A0F1A, alpha);
			int accent = Render.mulAlpha(Theme.accent, alpha);
			int line = Render.mulAlpha(0x70FFFFFF, alpha);

			rect(vc, e, 0, 0, VW, VH, 0.0f, bg);
			rect(vc, e, 0, 0, 64, VH, 0.12f, sideBg);
			// Crisp glowing border
			rect(vc, e, -1.5f, -1.5f, VW + 3f, 2f, 0.25f, accent);
			rect(vc, e, -1.5f, VH - 0.5f, VW + 3f, 2f, 0.25f, accent);
			rect(vc, e, -1.5f, 0, 2f, VH, 0.25f, accent);
			rect(vc, e, VW - 0.5f, 0, 2f, VH, 0.25f, accent);
			// Header divider
			rect(vc, e, 4, 21, VW - 8, 1f, 0.25f, line);

			// Top bar buttons (-, +, 2D, X)
			float mx = cu * VW, my = cv * VH;
			drawBtn3D(vc, tr, e, mat, consumers, 174, 4, 16, 14, "−", cu >= 0 && inside(mx, my, 174, 4, 16, 14), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 193, 4, 16, 14, "+", cu >= 0 && inside(mx, my, 193, 4, 16, 14), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 213, 4, 22, 14, "2D", cu >= 0 && inside(mx, my, 213, 4, 22, 14), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 238, 4, 16, 14, "×", cu >= 0 && inside(mx, my, 238, 4, 16, 14), alpha);

			// Title text
			String title = remoteOwner == null ? "✦ STARFALL 3D" : ("✦ " + remoteOwner + " · 3D");
			drawText3D(tr, title, 8, 7, Render.mulAlpha(0xFFFFFFFF, alpha), mat, consumers);

			// Left tab buttons
			for (int i = 0; i < TAB_NAMES.length; i++) {
				float ty = 26 + i * 18;
				boolean sel = (i == activeTab);
				boolean hov = cu >= 0 && inside(mx, my, 6, ty, 56, 15);
				int tb = sel ? Render.mulAlpha(Render.withAlpha(Theme.accent, 140), alpha)
					: (hov ? Render.mulAlpha(0x88324058, alpha) : Render.mulAlpha(0x55182030, alpha));
				rect(vc, e, 6, ty, 56, 15, 0.3f, tb);
				int tc = i == 0 ? 0xFFFFDF59 : (sel ? 0xFFFFFFFF : 0xFFD0DAE8);
				drawText3D(tr, L.t(TAB_NAMES[i]), 10, ty + 4, Render.mulAlpha(tc, alpha), mat, consumers);
			}

			// Module cards 2x4 grid
			List<Module> list = currentModules(activeTab);
			int start = activePage * 8;
			int colW = 90, rowH = 27;
			for (int i = 0; i < 8 && start + i < list.size(); i++) {
				Module m = list.get(start + i);
				float cx = 68 + (i % 2) * (colW + 6);
				float cy = 26 + (i / 2) * (rowH + 4);
				boolean hov = cu >= 0 && inside(mx, my, cx, cy, colW, rowH);
				int cardBg = m.isEnabled()
					? Render.mulAlpha(Render.withAlpha(Theme.accent, hov ? 125 : 82), alpha)
					: Render.mulAlpha(hov ? 0x95242F44 : 0x70151C2B, alpha);
				rect(vc, e, cx, cy, colW, rowH, 0.3f, cardBg);
				rect(vc, e, cx, cy, 2.5f, rowH, 0.45f, Render.mulAlpha(m.isEnabled() ? 0xFF5CE882 : 0xFF4A5568, alpha));

				String lbl = tr.trimToWidth(m.label(), colW - 22);
				drawText3D(tr, lbl, cx + 6, cy + 4, Render.mulAlpha(0xFFFFFFFF, alpha), mat, consumers);
				drawText3D(tr, m.favorite ? "★" : "☆", cx + colW - 12, cy + 4, Render.mulAlpha(m.favorite ? 0xFFFFDF59 : 0xFF708096, alpha), mat, consumers);
				drawText3D(tr, m.isEnabled() ? "ON" : "OFF", cx + 6, cy + 15, Render.mulAlpha(m.isEnabled() ? 0xFF7BFF9A : 0xFF8A96A8, alpha), mat, consumers);
			}

			// Footer pagination + scale info
			int maxPage = Math.max(0, (list.size() - 1) / 8);
			drawBtn3D(vc, tr, e, mat, consumers, 68, 150, 24, 13, "‹", cu >= 0 && inside(mx, my, 68, 150, 24, 13), alpha);
			drawBtn3D(vc, tr, e, mat, consumers, 230, 150, 24, 13, "›", cu >= 0 && inside(mx, my, 230, 150, 24, 13), alpha);
			String foot = (activePage + 1) + "/" + (maxPage + 1) + " · " + Math.round(scale * 100) + "%";
			drawText3D(tr, foot, 136, 153, Render.mulAlpha(0xFFB8C4D8, alpha), mat, consumers);

			// Live glowing cursor dot on panel
			if (cu >= 0f && cv >= 0f && cu <= 1f && cv <= 1f) {
				float gx = cu * VW, gy = cv * VH;
				rect(vc, e, gx - 3f, gy - 3f, 6f, 6f, 0.9f, Render.mulAlpha(0xFFFFFFFF, alpha));
				rect(vc, e, gx - 5f, gy - 5f, 10f, 10f, 0.8f, Render.mulAlpha(Render.withAlpha(Theme.accent, 145), alpha));
			}

			// Click ripple flash visible to you & friends!
			long sinceClk = System.currentTimeMillis() - clkMs;
			if (sinceClk >= 0 && sinceClk < 450L) {
				float f = 1f - sinceClk / 450f;
				float rx = clkU * VW, ry = clkV * VH;
				float sz = 6f + (1f - f) * 14f;
				rect(vc, e, rx - sz * 0.5f, ry - sz * 0.5f, sz, sz, 0.95f, Render.mulAlpha(Render.withAlpha(0xFFFFDF59, Math.round(170 * f)), alpha));
			}
		} finally {
			ms.pop();
		}
	}

	/** Renders a friend's open vanilla Minecraft menu (Pause, Options, Inventory, etc.) in 3D with live cursor & clicks! */
	private static void renderVanillaProjection3D(WorldRenderContext ctx, MinecraftClient mc, Vec3d cam, RemoteMenu rm) {
		MatrixStack ms = ctx.matrices();
		VertexConsumerProvider consumers = ctx.consumers();
		VertexConsumer vc = consumers.getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		TextRenderer tr = mc.textRenderer;

		float w = 1.32f * rm.scale;
		float h = 0.86f * rm.scale;
		float vw = 210f, vh = 136f;
		float pxScale = w / vw;
		float a = rm.alpha;

		ms.push();
		try {
			ms.translate(rm.pos.x - cam.x, rm.pos.y - cam.y, rm.pos.z - cam.z);
			ms.multiply(new Quaternionf().rotateY((float) Math.toRadians(-rm.yaw)));
			ms.translate(-w * 0.5f, h * 0.5f, 0.0f);
			ms.scale(pxScale, -pxScale, pxScale);

			Entry e = ms.peek();
			Matrix4f mat = e.getPositionMatrix();

			rect(vc, e, 0, 0, vw, vh, 0f, Render.mulAlpha(0xBA101622, a));
			int rim = Render.mulAlpha(0xFF5FA8FF, a);
			rect(vc, e, -1.5f, -1.5f, vw + 3f, 2f, 0.2f, rim);
			rect(vc, e, -1.5f, vh - 0.5f, vw + 3f, 2f, 0.2f, rim);
			rect(vc, e, -1.5f, 0, 2f, vh, 0.2f, rim);
			rect(vc, e, vw - 0.5f, 0, 2f, vh, 0.2f, rim);

			drawText3D(tr, rm.ownerName + " · " + rm.title, 8, 7, Render.mulAlpha(0xFFFFFFFF, a), mat, consumers);
			rect(vc, e, 6, 20, vw - 12, 1f, 0.2f, Render.mulAlpha(0x66FFFFFF, a));

			// Stylized Minecraft menu button wireframes
			for (int row = 0; row < 4; row++) {
				rect(vc, e, 24, 28 + row * 22, vw - 48, 16, 0.25f, Render.mulAlpha(0x6026324A, a));
			}
			drawText3D(tr, L.t("Меню Minecraft (кликни чтобы управлять)"), 14, vh - 14, Render.mulAlpha(0xFFA8B8D0, a), mat, consumers);

			// Live cursor of the friend
			float gx = rm.cursorU * vw, gy = rm.cursorV * vh;
			rect(vc, e, gx - 3f, gy - 3f, 6f, 6f, 0.85f, Render.mulAlpha(0xFFFFFFFF, a));
			rect(vc, e, gx - 5f, gy - 5f, 10f, 10f, 0.75f, Render.mulAlpha(0x995FA8FF, a));

			// Show what button the friend just clicked!
			long since = System.currentTimeMillis() - rm.clickMs;
			if (since >= 0 && since < 1600L && !rm.clickLabel.isEmpty()) {
				float f = Math.min(1f, (1600L - since) / 500f);
				rect(vc, e, gx - 8f, gy - 8f, 16f, 16f, 0.9f, Render.mulAlpha(Render.withAlpha(0xFFFFDF59, Math.round(160 * f)), a));
				drawText3D(tr, "▸ " + rm.clickLabel, Math.max(8, Math.min(vw - 80, gx + 6)), Math.max(22, gy - 6),
					Render.mulAlpha(0xFFFFDF59, a * f), mat, consumers);
			}
		} finally {
			ms.pop();
		}
	}

	private static void drawBtn3D(VertexConsumer vc, TextRenderer tr, Entry e, Matrix4f mat, VertexConsumerProvider consumers,
	                              float x, float y, float w, float h, String label, boolean hovered, float alpha) {
		int col = hovered ? Render.mulAlpha(Render.withAlpha(Theme.accent, 190), alpha) : Render.mulAlpha(0x751B2436, alpha);
		rect(vc, e, x, y, w, h, 0.35f, col);
		int tw = tr.getWidth(label);
		drawText3D(tr, label, x + (w - tw) * 0.5f, y + (h - 8f) * 0.5f, Render.mulAlpha(0xFFFFFFFF, alpha), mat, consumers);
	}

	private static void drawText3D(TextRenderer tr, String text, float x, float y, int color, Matrix4f mat, VertexConsumerProvider consumers) {
		Matrix4f m = new Matrix4f(mat).translate(0f, 0f, 0.65f);
		tr.draw(text, x, y, color, false, m, consumers, TextRenderer.TextLayerType.NORMAL, 0, FULL_BRIGHT);
	}

	private static boolean inside(float mx, float my, float x, float y, float w, float h) {
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}

	private static void rect(VertexConsumer vc, Entry e, float x, float y, float w, float h, float z, int c) {
		// Double-sided quad so panel can be inspected from front & back!
		vc.vertex(e, x, y, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x, y + h, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x + w, y + h, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x + w, y, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);

		vc.vertex(e, x + w, y, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x + w, y + h, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x, y + h, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
		vc.vertex(e, x, y, z).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, -1);
	}

	private static void beam(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, float r, int c) {
		vc.vertex(e, x1 - r, y1, z1).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x1 + r, y1, z1).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x2 + r, y2, z2).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);
		vc.vertex(e, x2 - r, y2, z2).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 0, 1);

		vc.vertex(e, x1, y1 - r, z1).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 1, 0);
		vc.vertex(e, x1, y1 + r, z1).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 1, 0);
		vc.vertex(e, x2, y2 + r, z2).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 1, 0);
		vc.vertex(e, x2, y2 - r, z2).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, 0, 1, 0);
	}
}
