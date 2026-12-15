package dev.starfall.core.gfx;

import dev.starfall.core.Sf;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The smooth (anti-aliased) Inter font of the 1.21.11 client, for versions without TTF font support: glyphs are
 * rasterised with Java2D at 4× oversampling into 256-character atlas pages, created on first use and kept.
 * Metrics follow Minecraft's ttf provider with size 9: the line is 9 GUI px tall and the baseline sits ~7 px down.
 */
public final class SmoothFont {
	private static final float SIZE = 9f;
	private static final int OS = 4;
	private static final int PAD = 2;

	private static Font font;
	private static boolean failed;
	private static float ascentPx;
	private static int cellW, cellH;
	private static final Map<Integer, Page> PAGES = new HashMap<Integer, Page>();

	private static final class Page {
		Tex tex;
		final float[] advance = new float[256];
		final boolean[] has = new boolean[256];
	}

	private SmoothFont() {
	}

	/** Whether Starfall text should use the smooth font right now (the "smooth font" interface option). */
	public static boolean active() {
		return !failed && Sf.smoothFont();
	}

	private static boolean ensureFont() {
		if (font != null) return true;
		if (failed) return false;
		try (InputStream in = SmoothFont.class.getResourceAsStream("/assets/starfall/font/inter.ttf")) {
			Font base = Font.createFont(Font.TRUETYPE_FONT, in);
			BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = probe.createGraphics();
			FontMetrics fm = g.getFontMetrics(base.deriveFont(100f));
			float k = (SIZE * OS) / (fm.getAscent() + fm.getDescent());
			font = base.deriveFont(100f * k);
			fm = g.getFontMetrics(font);
			ascentPx = fm.getAscent();
			cellH = fm.getAscent() + fm.getDescent() + PAD * 2;
			cellW = Math.max(cellH, fm.getMaxAdvance() > 0 ? fm.getMaxAdvance() + PAD * 2 : cellH);
			g.dispose();
			return true;
		} catch (Throwable t) {
			failed = true; // no fonts available (e.g. headless without font support): keep the vanilla font
			return false;
		}
	}

	private static Page page(int index) {
		Page p = PAGES.get(index);
		if (p != null) return p;
		p = new Page();
		PAGES.put(index, p);
		if (!ensureFont()) return p;
		int w = cellW * 16, h = cellH * 16;
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setFont(font);
		g.setColor(java.awt.Color.WHITE);
		FontMetrics fm = g.getFontMetrics();
		for (int i = 0; i < 256; i++) {
			char c = (char) (index * 256 + i);
			if (!font.canDisplay(c) || Character.isISOControl(c)) continue;
			p.has[i] = true;
			p.advance[i] = (float) fm.getStringBounds(String.valueOf(c), g).getWidth() / OS;
			g.drawString(String.valueOf(c), (i % 16) * cellW + PAD, (i / 16) * cellH + PAD + ascentPx);
		}
		g.dispose();
		int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
		p.tex = Sf.platform.createTexture("font_" + index, w, h, argb);
		return p;
	}

	private static String strip(String s) {
		if (s.indexOf('§') < 0) return s;
		StringBuilder b = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§' && i + 1 < s.length()) {
				i++;
				continue;
			}
			b.append(c);
		}
		return b.toString();
	}

	public static float width(String s) {
		s = strip(s);
		float w = 0;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			Page p = page(c >> 8);
			if (p.has[c & 255]) w += p.advance[c & 255];
			else w += Sf.platform.vanillaCharWidth(c);
		}
		return w;
	}

	static void draw(G g, String s, float x, float y, int color, boolean shadow) {
		s = strip(s);
		if (shadow) run(g, s, x + 0.6f, y + 0.6f, (color & 0xFF000000) | ((color & 0xFCFCFC) >> 2), true, false);
		run(g, s, x, y, color, false, shadow);
	}

	private static void run(G g, String s, float x, float y, int color, boolean shadowPass, boolean wantShadow) {
		float cx = x;
		float gw = (float) cellW / OS, gh = (float) cellH / OS, off = (float) PAD / OS;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			Page p = page(c >> 8);
			int k = c & 255;
			if (p.has[k] && p.tex != null) {
				if (c != ' ') {
					float u0 = (float) ((k % 16) * cellW) / p.tex.width, v0 = (float) ((k / 16) * cellH) / p.tex.height;
					float u1 = u0 + (float) cellW / p.tex.width, v1 = v0 + (float) cellH / p.tex.height;
					g.quad(p.tex, cx - off, y - off + 0.2f, gw, gh, u0, v0, u1, v1, color);
				}
				cx += p.advance[k];
			} else {
				// a symbol Inter doesn't have (✦, ⚙ …): use the game's font for it, like the 1.21 font fallback
				if (!shadowPass) g.vanillaText(String.valueOf(c), cx, y, color, wantShadow);
				cx += Sf.platform.vanillaCharWidth(c);
			}
		}
	}
}
