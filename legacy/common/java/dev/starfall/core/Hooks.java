package dev.starfall.core;

import dev.starfall.core.gfx.G;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.module.ModuleManager;
import dev.starfall.core.ui.HudEditorScreen;
import dev.starfall.core.ui.StarfallScreen;
import dev.starfall.core.util.ClickCounter;
import dev.starfall.core.util.Theme;

/** Calls from the version-specific mixins into the shared code. */
public final class Hooks {
	private static boolean menuKeyWas;
	private static boolean leftWas, rightWas;

	private Hooks() {
	}

	/** End of every client tick. */
	public static void tick() {
		Platform p = Sf.platform;
		boolean menuKey = p.keyDown(Keys.RIGHT_SHIFT);
		if (menuKey && !menuKeyWas && !p.screenOpen()) p.openScreen(new StarfallScreen(null));
		menuKeyWas = menuKey;
		ModuleManager.tick();
	}

	/** After the vanilla HUD is drawn. */
	public static void renderHud(G g) {
		Platform p = Sf.platform;
		pollClicks(p);
		Theme.update();
		if (p.hudHidden() || p.debugHud()) return;
		if (p.currentScreen() instanceof HudEditorScreen) return;
		ModuleManager.SATURATION.renderOverlay(g);
		for (HudModule m : ModuleManager.hud()) {
			if (m.isEnabled() && m.shouldRender()) m.renderAt(g, false);
		}
	}

	/** Mouse buttons are polled every frame so clicks count even when no mixin sees them (CPS). */
	private static void pollClicks(Platform p) {
		boolean l = p.mouseDown(0), r = p.mouseDown(1);
		if (!p.screenOpen()) {
			if (l && !leftWas) ClickCounter.click(0);
			if (r && !rightWas) ClickCounter.click(1);
		}
		leftWas = l;
		rightWas = r;
	}

	/** Field of view multiplier hook (zoom). */
	public static float fov(float fov) {
		return ModuleManager.ZOOM.modifyFov(fov);
	}

	/** Whether the vanilla crosshair should be replaced; draws Starfall's when so. */
	public static boolean customCrosshair(G g) {
		Theme.update();
		if (!ModuleManager.CROSSHAIR.shouldDraw()) return false;
		ModuleManager.CROSSHAIR.render(g);
		return true;
	}

	public static boolean scroll(double amount) {
		return ModuleManager.ZOOM.onScroll(amount);
	}
}
