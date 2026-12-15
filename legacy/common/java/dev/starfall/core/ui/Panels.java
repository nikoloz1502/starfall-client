package dev.starfall.core.ui;

import dev.starfall.core.gfx.G;
import dev.starfall.core.util.Render;
import dev.starfall.core.util.Smooth;
import dev.starfall.core.util.Theme;

/** Shared drawing for every Starfall-styled surface (same as the 1.21.11 client). */
public final class Panels {
	private Panels() {
	}

	public static void glassFrame(G ctx, int x, int y, int w, int h, float alpha) {
		if (Theme.smooth) {
			float r = Theme.radius * 1.5f;
			Smooth.liquidGlass(ctx, x, y, w, h, r, alpha * 0.9f, Theme.accent);
			return;
		}
		Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(0x60FFFFFF, alpha), Theme.radius);
		ctx.gradient(x + 3, y + 1, x + w - 3, y + Math.min(24, h / 3), Render.mulAlpha(0x22FFFFFF, alpha), 0x00FFFFFF);
	}

	public static void window(G ctx, int x, int y, int w, int h, float alpha) {
		if (Theme.glow) Render.glow(ctx, x, y, w, h, Theme.accent, 0.9f * alpha);
		Render.roundT(ctx, x, y, w, h, Render.mulAlpha(Theme.BACKDROP, alpha));
		if (Theme.glass) glassFrame(ctx, x, y, w, h, alpha);
	}

	public static void button(G ctx, int x, int y, int w, int h, boolean hovered, boolean active, float alpha) {
		if (Theme.glass && Theme.smooth) {
			float r = Math.min(h / 2f, Theme.radius * 1.5f + 1);
			Smooth.liquidGlass(ctx, x, y, w, h, r, alpha * (active ? (hovered ? 1.25f : 0.9f) : 0.45f), Theme.accent);
			if (hovered && active) Smooth.outline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha), r, Math.max(1, Math.round(Smooth.scale(ctx) * 0.67f)));
			return;
		}
		int bg = !active ? Render.mulAlpha(Theme.CARD, 0.55f) : hovered ? Theme.CARD_HOVER : Theme.CARD;
		Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, alpha), Math.min(Theme.radius, 3));
		if (hovered && active) {
			Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha), Math.min(Theme.radius, 3));
			ctx.fill(x + 3, y + h - 1, x + w - 3, y + h, Render.mulAlpha(Theme.accent, alpha));
		} else if (Theme.glass) {
			Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(0x30FFFFFF, alpha), Math.min(Theme.radius, 3));
		}
	}

	public static boolean labeledButton(G ctx, String label, int x, int y, int w, int h, int mx, int my, float alpha) {
		boolean hovered = Render.inside(mx, my, x, y, w, h);
		button(ctx, x, y, w, h, hovered, true, alpha);
		ctx.centered(label, x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, alpha));
		return hovered;
	}

	public static void slot(G ctx, int x, int y, int size) {
		if (Theme.glass && Theme.smooth) {
			Smooth.rect(ctx, x, y, size, size, 0x26000000, 3);
			Smooth.outline(ctx, x, y, size, size, 0x40FFFFFF, 3, 1);
			Smooth.hairline(ctx, x + 3, x + size - 3, y + 1f / Smooth.scale(ctx), 0x60FFFFFF);
			return;
		}
		Render.round(ctx, x, y, size, size, Theme.glass ? 0x30000000 : Render.lerpColor(Theme.CARD, 0xFF000000, 0.35f), 2);
		Render.roundOutline(ctx, x, y, size, size, Theme.glass ? 0x30FFFFFF : Theme.LINE, 2);
	}
}
