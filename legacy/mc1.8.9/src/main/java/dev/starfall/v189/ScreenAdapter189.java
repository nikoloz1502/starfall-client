package dev.starfall.v189;

import dev.starfall.core.ui.SfScreen;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Mouse;

/** Shows a shared Starfall screen as a 1.8.9 Screen (LWJGL 2 input translated to GLFW codes). */
public final class ScreenAdapter189 extends Screen {
	public final SfScreen screen;
	private final G189 g = new G189();
	private int lastX, lastY;

	public ScreenAdapter189(SfScreen screen) {
		this.screen = screen;
	}

	@Override
	public void init() {
		screen.resize(width, height);
	}

	@Override
	public void render(int mouseX, int mouseY, float delta) {
		g.frame();
		if (!screen.renderBackground(g)) renderBackground();
		screen.render(g, mouseX, mouseY, delta);
		lastX = mouseX;
		lastY = mouseY;
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		screen.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	protected void mouseReleased(int mouseX, int mouseY, int button) {
		screen.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	protected void mouseDragged(int mouseX, int mouseY, int button, long time) {
		screen.mouseDragged(mouseX, mouseY, button, mouseX - lastX, mouseY - lastY);
	}

	@Override
	public void handleMouse() {
		super.handleMouse();
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			int mx = Mouse.getEventX() * width / client.width;
			int my = height - Mouse.getEventY() * height / client.height - 1;
			screen.mouseScrolled(mx, my, wheel > 0 ? 1 : -1);
		}
	}

	@Override
	protected void keyPressed(char c, int keyCode) {
		int glfw = Keys189.toGlfw(keyCode);
		if (screen.keyPressed(glfw)) return;
		if (keyCode == 1) {
			screen.close();
			return;
		}
		if (c >= 32 && c != 127) screen.charTyped(c);
	}

	@Override
	public boolean shouldPauseGame() {
		return screen.shouldPause();
	}

	@Override
	public void removed() {
		screen.removed();
	}
}
