package dev.starfall.core.ui;

import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;

/** A Starfall screen; each Minecraft version wraps it in its own Screen subclass. */
public abstract class SfScreen {
	public int width, height;
	/** The version-specific screen to return to (null = back to the game). */
	public Object parent;

	protected SfScreen(Object parent) {
		this.parent = parent;
	}

	public final void resize(int w, int h) {
		width = w;
		height = h;
		init();
	}

	protected void init() {
	}

	/** Dim/background drawn before render(); return false to let the version draw its default background. */
	public boolean renderBackground(G g) {
		return false;
	}

	public abstract void render(G g, int mouseX, int mouseY, float delta);

	public boolean mouseClicked(double mx, double my, int button) {
		return false;
	}

	public boolean mouseReleased(double mx, double my, int button) {
		return false;
	}

	public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		return false;
	}

	public boolean mouseScrolled(double mx, double my, double amount) {
		return false;
	}

	/** GLFW key code; returning false for Escape closes the screen. */
	public boolean keyPressed(int key) {
		return false;
	}

	public boolean charTyped(char c) {
		return false;
	}

	public boolean shouldPause() {
		return false;
	}

	public void close() {
		Sf.platform.closeTo(parent);
	}

	public void removed() {
	}
}
