package dev.starfall.client.module;

import net.minecraft.client.gui.DrawContext;

/** A HUD element that shows one line of text in a box, like "144 FPS". */
public abstract class TextHudModule extends HudModule {
	private static final int PAD_X = 6;
	private static final int HEIGHT = 16;
	private final int minWidth;

	protected TextHudModule(String id, String name, String description, Category category, boolean enabled, float x, float y, int minWidth) {
		super(id, name, description, category, enabled, x, y);
		this.minWidth = minWidth;
	}

	protected TextHudModule(String id, String name, String description, boolean enabled, float x, float y, int minWidth) {
		this(id, name, description, Category.HUD, enabled, x, y, minWidth);
	}

	protected abstract String text(boolean editor);

	@Override
	public int getWidth(boolean editor) {
		return Math.max(minWidth, font().getWidth(text(editor)) + PAD_X * 2);
	}

	@Override
	public int getHeight(boolean editor) {
		return HEIGHT;
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		String s = text(editor);
		int w = getWidth(editor);
		drawBackground(ctx, w, HEIGHT);
		int tw = font().getWidth(s);
		text(ctx, s, (w - tw) / 2, 4, textColor(0));
	}
}
