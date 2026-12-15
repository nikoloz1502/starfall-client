package dev.starfall.client.module;

import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** A HUD element that shows several left-aligned lines. */
public abstract class LinesHudModule extends HudModule {
	protected LinesHudModule(String id, String name, String description, boolean enabled, float x, float y) {
		super(id, name, description, enabled, x, y);
	}

	protected abstract List<String> lines(boolean editor);

	@Override
	public int getWidth(boolean editor) {
		int w = 0;
		for (String line : lines(editor)) w = Math.max(w, font().getWidth(line));
		return w + 10;
	}

	@Override
	public int getHeight(boolean editor) {
		return lines(editor).size() * 10 + 6;
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		List<String> lines = lines(editor);
		drawBackground(ctx, getWidth(editor), getHeight(editor));
		for (int i = 0; i < lines.size(); i++) text(ctx, lines.get(i), 5, 4 + i * 10, textColor(i * 0.08f));
	}
}
