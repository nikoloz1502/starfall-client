package dev.starfall.v116;

import dev.starfall.core.ui.SfScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

/** Shows a shared Starfall screen as a 1.16.5 Screen. */
public final class ScreenAdapter116 extends Screen {
	public final SfScreen screen;
	private final G116 g = new G116();

	public ScreenAdapter116(SfScreen screen) {
		super(new LiteralText("Starfall"));
		this.screen = screen;
	}

	@Override
	protected void init() {
		screen.resize(width, height);
	}

	@Override
	public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
		g.with(matrices);
		if (!screen.renderBackground(g)) renderBackground(matrices);
		screen.render(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		return screen.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		return screen.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		return screen.mouseDragged(mouseX, mouseY, button, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		return screen.mouseScrolled(mouseX, mouseY, amount);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (screen.keyPressed(keyCode)) return true;
		if (keyCode == 256) {
			screen.close();
			return true;
		}
		return false;
	}

	@Override
	public boolean charTyped(char chr, int modifiers) {
		return screen.charTyped(chr);
	}

	@Override
	public boolean isPauseScreen() {
		return screen.shouldPause();
	}

	@Override
	public void onClose() {
		screen.close();
	}

	@Override
	public void removed() {
		screen.removed();
	}
}
