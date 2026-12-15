package dev.starfall.core.ui;

import dev.starfall.core.Keys;
import dev.starfall.core.gfx.G;
import dev.starfall.core.util.Render;

/** Minimal borderless text field (the menu search box). */
public final class TextField {
	public int x, y, w, h;
	public boolean focused;
	public boolean visible = true;
	private String text = "";
	private final int maxLength;
	private final String placeholder;
	private Runnable onChange;

	public TextField(int maxLength, String placeholder) {
		this.maxLength = maxLength;
		this.placeholder = placeholder;
	}

	public void onChange(Runnable r) {
		onChange = r;
	}

	public String getText() {
		return text;
	}

	public void setText(String t) {
		text = t == null ? "" : t;
	}

	public void render(G g, int color) {
		if (!visible) return;
		if (text.isEmpty() && !focused) {
			g.text(placeholder, x, y, 0xFF555555, false);
		} else {
			String shown = text;
			while (g.textWidth(shown) > w - 6 && shown.length() > 0) shown = shown.substring(1);
			g.text(shown, x, y, color, false);
			if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
				int cx = x + g.textWidth(shown) + 1;
				g.fill(cx, y - 1, cx + 1, y + 9, color);
			}
		}
	}

	public boolean mouseClicked(double mx, double my) {
		focused = visible && Render.inside(mx, my, x - 6, y - 5, w + 12, h + 10);
		return focused;
	}

	public boolean keyPressed(int key) {
		if (!focused) return false;
		if (key == Keys.BACKSPACE && !text.isEmpty()) {
			text = text.substring(0, text.length() - 1);
			changed();
			return true;
		}
		if (key == Keys.ESCAPE || key == Keys.ENTER) {
			focused = false;
			return true;
		}
		return key != Keys.ESCAPE;
	}

	public boolean charTyped(char c) {
		if (!focused || c < 32 || c == 127 || c == '§') return false;
		if (text.length() >= maxLength) return true;
		text += c;
		changed();
		return true;
	}

	private void changed() {
		if (onChange != null) onChange.run();
	}
}
