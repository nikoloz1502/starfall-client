package dev.starfall.client.render;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.social.FriendSync;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

/**
 * High-resolution 2x anti-aliased 2D-style UI rasterizer for the 3D World Menu!
 * Renders the exact sleek rounded-card / Liquid Glass look of the main 2D StarfallScreen
 * into a smooth dynamic GPU texture so the 3D menu is visually identical to the 2D menu (not voxel/blocky!).
 */
public final class WorldMenu2DRaster {
	private static final int S = 2; // 2x supersampling -> 760 x 464 crisp texture
	private static final int W = 380 * S;
	private static final int H = 232 * S;
	private static final int SIDE_W = 92 * S;

	private static final class Slot {
		final Identifier texId;
		NativeImageBackedTexture texture;
		BufferedImage canvas;
		long lastDrawMs;
		int lastStateHash;
		Slot(Identifier texId) { this.texId = texId; }
	}

	private static final java.util.Map<String, Slot> SLOTS = new java.util.HashMap<>();
	private static Font fontTitle, fontBold, fontRegular, fontSmall;

	private WorldMenu2DRaster() {
	}

	private static void ensureFonts() {
		if (fontRegular != null) return;
		String fam = "Segoe UI";
		fontTitle = new Font(fam, Font.BOLD, 11 * S);
		fontBold = new Font(fam, Font.BOLD, 9 * S);
		fontRegular = new Font(fam, Font.PLAIN, 8 * S);
		fontSmall = new Font(fam, Font.PLAIN, 7 * S);
	}

	private static Color argb(int c) {
		return new Color((c >> 16) & 255, (c >> 8) & 255, c & 255, (c >>> 24) & 255);
	}

	private static Color argb(int c, int alpha) {
		return new Color((c >> 16) & 255, (c >> 8) & 255, c & 255, Math.max(0, Math.min(255, alpha)));
	}

	/** Updates (throttled ~30 FPS) and returns the GPU texture Identifier for the 2D-style 3D menu quad! */
	public static Identifier renderToTexture(MinecraftClient mc,
	                                         String[] tabNames, int activeTab, int activePage,
	                                         String activeModId, int activeSetPage, float scale,
	                                         float cu, float cv, float clkU, float clkV, long clkMs,
	                                         List<Module> modules, List<Setting<?>> settings,
	                                         @Nullable WorldMenu3D.RemoteMenu remote) {
		ensureFonts();
		String slotKey = remote == null ? "local" : ("r_" + remote.owner.toString().replace("-", ""));
		Slot slot = SLOTS.computeIfAbsent(slotKey, k -> new Slot(Identifier.of("starfall", "dynamic/menu_3d_2d_" + k)));
		if (slot.canvas == null) {
			slot.canvas = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
		}
		if (slot.texture == null) {
			slot.texture = new NativeImageBackedTexture(() -> "Starfall 2D-in-3D " + slotKey, new NativeImage(W, H, true));
			mc.getTextureManager().registerTexture(slot.texId, slot.texture);
		}

		long now = System.currentTimeMillis();
		boolean rippling = (now - clkMs >= 0 && now - clkMs < 460L);
		int qx = Math.round(cu * 190f), qy = Math.round(cv * 116f);
		int hash = activeTab * 31 + activePage * 97 + activeModId.hashCode() * 13 + activeSetPage * 7
			+ qx * 503 + qy * 1009 + Theme.accent + Theme.BACKDROP + (Theme.liquidGlass ? 1 : 0)
			+ Math.round(scale * 20) + (remote != null ? remote.owner.hashCode() : 0);
		if (!rippling && hash == slot.lastStateHash && now - slot.lastDrawMs < 250L) {
			return slot.texId;
		}
		if (now - slot.lastDrawMs < 28L) {
			return slot.texId;
		}
		slot.lastDrawMs = now;
		slot.lastStateHash = hash;

		BufferedImage canvas = slot.canvas;
		Graphics2D g = canvas.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.setComposite(java.awt.AlphaComposite.Clear);
			g.fillRect(0, 0, W, H);
			g.setComposite(java.awt.AlphaComposite.SrcOver);

			int rad = Math.max(10, Theme.radius * 2) * S / 2;
			int bgA = Theme.liquidGlass ? 210 : 240;

			// Rounded main window panel with Liquid Glass specular gradient
			RoundRectangle2D win = new RoundRectangle2D.Float(2, 2, W - 4, H - 4, rad * 2, rad * 2);
			g.setClip(win);
			g.setColor(argb(Theme.BACKDROP, bgA));
			g.fill(win);

			// Left sidebar
			g.setColor(argb(Theme.SIDEBAR, Theme.liquidGlass ? 222 : 246));
			g.fillRect(0, 0, SIDE_W, H);
			g.setColor(argb(Theme.LINE, 160));
			g.fillRect(SIDE_W, 0, S, H);

			if (Theme.liquidGlass) {
				// iOS-style Liquid Glass top sheen & accent frost glow
				g.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 42), 0, 56 * S, new Color(255, 255, 255, 0)));
				g.fillRect(0, 0, W, 56 * S);
				g.setPaint(new GradientPaint(0, H - 42 * S, new Color(0, 0, 0, 0), 0, H, argb(Theme.accent, 34)));
				g.fillRect(0, H - 42 * S, W, 42 * S);
			}

			// Brand header
			g.setFont(fontTitle);
			String brand = remote == null ? "✦ STARFALL" : ("✦ " + clip(g, remote.ownerName, SIDE_W - 20 * S));
			g.setColor(argb(Theme.TEXT, 255));
			g.drawString(brand, 8 * S, 17 * S);
			g.setFont(fontSmall);
			g.setColor(argb(Theme.MUTED, 230));
			g.drawString(remote == null ? ("v" + StarfallClient.VERSION) : L.t("Меню друга"), 9 * S, 25 * S);
			g.setColor(argb(Theme.LINE, 140));
			g.fillRect(8 * S, 29 * S, SIDE_W - 16 * S, S);

			float mx = cu * 380f, my = cv * 232f;

			// Sidebar tabs
			for (int i = 0; i < tabNames.length; i++) {
				int ty = (34 + i * 20) * S;
				boolean sel = activeModId.isEmpty() && i == activeTab;
				boolean hov = cu >= 0 && inside(mx, my, 6, 34 + i * 20, 80, 17);
				RoundRectangle2D pill = new RoundRectangle2D.Float(6 * S, ty, 80 * S, 17 * S, 10, 10);
				if (sel) {
					g.setColor(argb(Theme.accent, 78));
					g.fill(pill);
					g.setColor(argb(Theme.accent, 255));
					g.fillRoundRect(6 * S, ty + 3 * S, 3 * S, 11 * S, 4, 4);
				} else if (hov) {
					g.setColor(argb(Theme.CARD_HOVER, 200));
					g.fill(pill);
				} else {
					g.setColor(argb(Theme.CARD, 95));
					g.fill(pill);
				}
				g.setFont(sel ? fontBold : fontRegular);
				g.setColor(i == 0 ? new Color(255, 223, 89) : argb(sel ? Theme.TEXT : Theme.SUBTEXT, 255));
				g.drawString(clip(g, L.t(tabNames[i]), 68 * S), 13 * S, ty + 11.5f * S);
			}

			// Sidebar bottom: Interface button + scale
			g.setColor(argb(Theme.LINE, 140));
			g.fillRect(8 * S, 184 * S, SIDE_W - 16 * S, S);
			boolean uiHov = (cu >= 0 && inside(mx, my, 6, 190, 80, 18)) || ModuleManager.INTERFACE.id.equals(activeModId);
			drawBtn(g, 6, 190, 80, 18, L.t("Интерфейс"), uiHov);
			g.setFont(fontSmall);
			g.setColor(argb(Theme.MUTED, 230));
			g.drawString(Math.round(scale * 100) + "%", 10 * S, 220 * S);

			// Top content header bar
			g.setColor(argb(Theme.LINE, 140));
			g.fillRect(98 * S, 26 * S, (380 - 104) * S, S);
			drawBtn(g, 278, 6, 18, 16, "−", cu >= 0 && inside(mx, my, 278, 6, 18, 16));
			drawBtn(g, 299, 6, 18, 16, "+", cu >= 0 && inside(mx, my, 299, 6, 18, 16));
			drawBtn(g, 320, 6, 30, 16, remote == null ? "2D" : L.t("Зайти"), cu >= 0 && inside(mx, my, 320, 6, 30, 16));
			drawBtn(g, 353, 6, 19, 16, "×", cu >= 0 && inside(mx, my, 353, 6, 19, 16));

			if (!activeModId.isEmpty()) {
				Module mod = FriendSync.findModule(activeModId);
				if (mod != null) {
					drawBtn(g, 98, 6, 58, 16, "← " + L.t("Назад"), cu >= 0 && inside(mx, my, 98, 6, 58, 16));
					g.setFont(fontBold);
					g.setColor(argb(Theme.TEXT, 255));
					g.drawString(clip(g, mod.label(), 112 * S), 162 * S, 17 * S);

					boolean modOn = remote != null && remote.hasSnapshot ? remote.enabledMods.contains(mod.id) : mod.isEnabled();
					boolean modFav = remote != null && remote.hasSnapshot ? remote.favMods.contains(mod.id) : mod.favorite;
					g.setFont(fontSmall);
					g.setColor(argb(Theme.SUBTEXT, 235));
					g.drawString(clip(g, mod.info(), 196 * S), 100 * S, 40 * S);
					if (mod.category.listed()) {
						g.setFont(fontTitle);
						g.setColor(modFav ? new Color(255, 223, 89) : argb(Theme.MUTED, 210));
						g.drawString(modFav ? "★" : "☆", 309 * S, 41 * S);
					}
					if (mod.isToggleable()) {
						drawToggle(g, 332, 31, 36, 13, modOn);
					}

					Map<String, String> remoteVals = remote != null ? remote.modSettings.get(mod.id) : null;
					int start = activeSetPage * 6;
					for (int i = 0; i < 6 && start + i < settings.size(); i++) {
						Setting<?> s = settings.get(start + i);
						int ry = 50 + i * 25;
						boolean rHov = cu >= 0 && inside(mx, my, 98, ry, 274, 22);
						g.setColor(argb(rHov ? Theme.CARD_HOVER : Theme.CARD, 215));
						g.fillRoundRect(98 * S, ry * S, 274 * S, 22 * S, 12, 12);
						g.setFont(fontRegular);
						g.setColor(argb(Theme.TEXT, 255));
						g.drawString(clip(g, s.label(), 120 * S), 105 * S, (ry + 14) * S);

						if (s instanceof BoolSetting bs) {
							boolean val = remote != null ? WorldMenu3D.remoteBool(remoteVals, bs) : bs.on();
							drawToggle(g, 338, ry + 5, 28, 12, val);
						} else if (s instanceof ModeSetting msSet) {
							int idx = remote != null ? WorldMenu3D.remoteMode(remoteVals, msSet) : msSet.get();
							drawBtn(g, 250, ry + 3, 16, 16, "‹", cu >= 0 && inside(mx, my, 250, ry + 3, 16, 16));
							drawBtn(g, 352, ry + 3, 16, 16, "›", cu >= 0 && inside(mx, my, 352, ry + 3, 16, 16));
							g.setFont(fontBold);
							g.setColor(argb(Theme.accent, 255));
							String txt = clip(g, L.t(msSet.modes[idx]), 78 * S);
							int tw = g.getFontMetrics().stringWidth(txt);
							g.drawString(txt, 309 * S - tw / 2, (ry + 14) * S);
						} else if (s instanceof SliderSetting sl) {
							double val = remote != null ? WorldMenu3D.remoteSlider(remoteVals, sl) : sl.get();
							double frac = Math.max(0.0, Math.min(1.0, (val - sl.min) / Math.max(1e-6, sl.max - sl.min)));
							drawBtn(g, 224, ry + 4, 15, 14, "−", cu >= 0 && inside(mx, my, 224, ry + 4, 15, 14));
							drawBtn(g, 354, ry + 4, 15, 14, "+", cu >= 0 && inside(mx, my, 354, ry + 4, 15, 14));
							g.setColor(argb(Theme.LINE, 210));
							g.fillRoundRect(243 * S, (ry + 13) * S, 108 * S, 4 * S, 4 * S, 4 * S);
							g.setColor(argb(Theme.accent, 255));
							g.fillRoundRect(243 * S, (ry + 13) * S, (int) Math.round(108 * S * frac), 4 * S, 4 * S, 4 * S);
							int kx = 243 * S + (int) Math.round(108 * S * frac);
							g.setColor(Color.WHITE);
							g.fill(new Ellipse2D.Float(kx - 4 * S, (ry + 11) * S, 8 * S, 8 * S));
							g.setFont(fontSmall);
							g.setColor(argb(Theme.SUBTEXT, 240));
							String vs = WorldMenu3D.formatSlider(sl, val);
							g.drawString(vs, 297 * S - g.getFontMetrics().stringWidth(vs) / 2, (ry + 10) * S);
						} else if (s instanceof ColorSetting cs) {
							int col = remote != null ? WorldMenu3D.remoteColor(remoteVals, cs) : cs.argb();
							g.setColor(argb(col, 255));
							g.fillRoundRect(314 * S, (ry + 4) * S, 24 * S, 14 * S, 8, 8);
							drawBtn(g, 342, ry + 4, 26, 14, "↻", cu >= 0 && inside(mx, my, 342, ry + 4, 26, 14));
						} else if (s instanceof ActionSetting as) {
							drawBtn(g, 286, ry + 3, 82, 16, clip(g, as.buttonLabel(), 72 * S), rHov);
						}
					}

					int maxP = Math.max(0, (settings.size() - 1) / 6);
					drawBtn(g, 98, 206, 30, 18, "‹", cu >= 0 && inside(mx, my, 98, 206, 30, 18));
					drawBtn(g, 342, 206, 30, 18, "›", cu >= 0 && inside(mx, my, 342, 206, 30, 18));
					g.setFont(fontSmall);
					g.setColor(argb(Theme.MUTED, 230));
					String foot = L.t("Настройки") + " · " + (activeSetPage + 1) + "/" + (maxP + 1);
					g.drawString(foot, 235 * S - g.getFontMetrics().stringWidth(foot) / 2, 218 * S);
				}
			} else {
				g.setFont(fontTitle);
				g.setColor(argb(Theme.TEXT, 255));
				g.drawString(L.t(tabNames[activeTab]), 100 * S, 18 * S);

				int start = activePage * 8;
				int colW = 134, rowH = 39;
				for (int i = 0; i < 8 && start + i < modules.size(); i++) {
					Module m = modules.get(start + i);
					boolean mOn = remote != null && remote.hasSnapshot ? remote.enabledMods.contains(m.id) : m.isEnabled();
					boolean mFav = remote != null && remote.hasSnapshot ? remote.favMods.contains(m.id) : m.favorite;
					int cx = 98 + (i % 2) * (colW + 6);
					int cy = 32 + (i / 2) * (rowH + 4);
					boolean hov = cu >= 0 && inside(mx, my, cx, cy, colW, rowH);
					int baseCard = mOn ? Theme.CARD_ON : (hov ? Theme.CARD_HOVER : Theme.CARD);

					RoundRectangle2D card = new RoundRectangle2D.Float(cx * S, cy * S, colW * S, rowH * S, 14, 14);
					g.setColor(argb(baseCard, 224));
					g.fill(card);
					g.setStroke(new BasicStroke(1.5f));
					g.setColor(argb(mOn ? Theme.accent : Theme.LINE, mOn ? 185 : 90));
					g.draw(card);
					if (mOn) {
						g.setColor(argb(Theme.accent, 255));
						g.fillRoundRect(cx * S + 2, cy * S + 8, 4, (rowH - 8) * S, 4, 4);
					}

					g.setFont(fontBold);
					g.setColor(argb(Theme.TEXT, 255));
					g.drawString(clip(g, m.label(), (colW - 42) * S), (cx + 8) * S, (cy + 13) * S);
					g.setFont(fontSmall);
					g.setColor(argb(Theme.MUTED, 225));
					g.drawString(clip(g, m.info(), (colW - 44) * S), (cx + 8) * S, (cy + 23) * S);

					if (!m.settings.isEmpty()) {
						boolean gHov = cu >= 0 && inside(mx, my, cx + colW - 34, cy, 16, 16);
						g.setFont(fontBold);
						g.setColor(argb(gHov ? Theme.accent : Theme.SUBTEXT, 255));
						g.drawString("⚙", (cx + colW - 30) * S, (cy + 13) * S);
					}
					g.setFont(fontBold);
					g.setColor(mFav ? new Color(255, 223, 89) : argb(Theme.MUTED, 210));
					g.drawString(mFav ? "★" : "☆", (cx + colW - 15) * S, (cy + 13) * S);

					drawToggle(g, cx + colW - 32, cy + rowH - 14, 25, 10, mOn);
					g.setFont(fontSmall);
					g.setColor(mOn ? new Color(102, 242, 144) : argb(Theme.MUTED, 220));
					g.drawString(mOn ? "ON" : "OFF", (cx + 8) * S, (cy + rowH - 6) * S);
				}

				int maxPage = Math.max(0, (modules.size() - 1) / 8);
				drawBtn(g, 98, 206, 30, 18, "‹", cu >= 0 && inside(mx, my, 98, 206, 30, 18));
				drawBtn(g, 342, 206, 30, 18, "›", cu >= 0 && inside(mx, my, 342, 206, 30, 18));
				g.setFont(fontSmall);
				g.setColor(argb(Theme.MUTED, 230));
				String foot = (activePage + 1) + " / " + (maxPage + 1) + (remote != null ? ("  ·  " + L.t("ПКМ: зайти в 2D")) : "");
				g.drawString(foot, 235 * S - g.getFontMetrics().stringWidth(foot) / 2, 218 * S);
			}

			// Smooth glowing cursor circle
			if (cu >= 0f && cv >= 0f && cu <= 1f && cv <= 1f) {
				float gx = cu * W, gy = cv * H;
				g.setColor(argb(Theme.accent, 140));
				g.fill(new Ellipse2D.Float(gx - 11, gy - 11, 22, 22));
				g.setColor(Color.WHITE);
				g.fill(new Ellipse2D.Float(gx - 5, gy - 5, 10, 10));
			}

			// Smooth click ripple ring
			long sinceClk = now - clkMs;
			if (sinceClk >= 0 && sinceClk < 450L) {
				float f = 1f - sinceClk / 450f;
				float rx = clkU * W, ry = clkV * H;
				float sz = 12f + (1f - f) * 38f;
				g.setStroke(new BasicStroke(3f));
				g.setColor(new Color(255, 223, 89, Math.round(200 * f)));
				g.draw(new Ellipse2D.Float(rx - sz * 0.5f, ry - sz * 0.5f, sz, sz));
			}

			// Crisp rounded outer Liquid Glass border
			g.setClip(null);
			g.setStroke(new BasicStroke(3f));
			g.setColor(argb(Theme.accent, Theme.liquidGlass ? 210 : 230));
			g.draw(win);
		} finally {
			g.dispose();
		}

		// Fast direct ARGB -> NativeImage upload
		NativeImage img = slot.texture.getImage();
		if (img != null) {
			for (int y = 0; y < H; y++) {
				for (int x = 0; x < W; x++) {
					img.setColorArgb(x, y, canvas.getRGB(x, y));
				}
			}
			slot.texture.upload();
		}
		return slot.texId;
	}

	private static void drawBtn(Graphics2D g, int x, int y, int w, int h, String label, boolean hov) {
		RoundRectangle2D r = new RoundRectangle2D.Float(x * S, y * S, w * S, h * S, 10, 10);
		g.setColor(argb(hov ? Theme.accent : Theme.CARD_HOVER, hov ? 210 : 195));
		g.fill(r);
		g.setFont(fontRegular);
		g.setColor(argb(Theme.TEXT, 255));
		FontMetrics fm = g.getFontMetrics();
		int tw = fm.stringWidth(label);
		g.drawString(label, x * S + (w * S - tw) / 2, y * S + (h * S + fm.getAscent() - fm.getDescent()) / 2);
	}

	private static void drawToggle(Graphics2D g, int x, int y, int w, int h, boolean on) {
		int sx = x * S, sy = y * S, sw = w * S, sh = h * S;
		g.setColor(argb(on ? Theme.accent : Theme.LINE, 255));
		g.fillRoundRect(sx, sy, sw, sh, sh, sh);
		int knob = sh - 4;
		int kx = on ? (sx + sw - knob - 2) : (sx + 2);
		g.setColor(Color.WHITE);
		g.fill(new Ellipse2D.Float(kx, sy + 2, knob, knob));
	}

	private static String clip(Graphics2D g, String text, int maxPx) {
		if (text == null) return "";
		FontMetrics fm = g.getFontMetrics();
		if (fm.stringWidth(text) <= maxPx) return text;
		int end = text.length();
		while (end > 1 && fm.stringWidth(text.substring(0, end) + "…") > maxPx) end--;
		return text.substring(0, end) + "…";
	}

	private static boolean inside(float x, float y, float rx, float ry, float rw, float rh) {
		return x >= rx && x <= rx + rw && y >= ry && y <= ry + rh;
	}
}
