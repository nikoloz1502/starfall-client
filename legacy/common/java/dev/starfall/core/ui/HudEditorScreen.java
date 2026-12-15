package dev.starfall.core.ui;

import dev.starfall.core.Config;
import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.module.ModuleManager;
import dev.starfall.core.util.L;
import dev.starfall.core.util.Render;
import dev.starfall.core.util.Theme;

import java.util.ArrayList;
import java.util.List;

/** Drag HUD elements around, scroll to resize, right-click to open their settings. */
public class HudEditorScreen extends SfScreen {
	private static final int SNAP = 4;
	private final StarfallScreen menu;
	private HudModule dragging;
	private double grabX, grabY;
	private boolean snapX, snapY;

	public HudEditorScreen(StarfallScreen menu) {
		super(null);
		this.menu = menu;
	}

	@Override
	public boolean renderBackground(G g) {
		if (!Sf.platform.inWorld()) return false;
		g.fill(0, 0, width, height, 0x50000000);
		return true;
	}

	private List<HudModule> enabled() {
		List<HudModule> out = new ArrayList<HudModule>();
		for (HudModule m : ModuleManager.hud()) if (m.isEnabled()) out.add(m);
		return out;
	}

	private HudModule at(double mx, double my) {
		List<HudModule> list = enabled();
		for (int i = list.size() - 1; i >= 0; i--) {
			HudModule m = list.get(i);
			int x = m.screenX(width, true), y = m.screenY(height, true);
			int w = Math.round(m.getWidth(true) * m.scale.getFloat()), h = Math.round(m.getHeight(true) * m.scale.getFloat());
			if (Render.inside(mx, my, x, y, w, h)) return m;
		}
		return null;
	}

	private int doneX() {
		return width / 2 - 102;
	}

	private int btnY() {
		return height - 28;
	}

	@Override
	public void render(G ctx, int mouseX, int mouseY, float delta) {
		Theme.update();
		if (dragging != null && snapX) ctx.fill(width / 2, 0, width / 2 + 1, height, Render.withAlpha(Theme.accent, 160));
		if (dragging != null && snapY) ctx.fill(0, height / 2, width, height / 2 + 1, Render.withAlpha(Theme.accent, 160));
		HudModule hovered = dragging != null ? dragging : at(mouseX, mouseY);
		for (HudModule m : enabled()) {
			int x = m.screenX(width, true), y = m.screenY(height, true);
			int w = Math.round(m.getWidth(true) * m.scale.getFloat()), h = Math.round(m.getHeight(true) * m.scale.getFloat());
			boolean hot = m == hovered;
			ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, hot ? Render.withAlpha(Theme.accent, 50) : 0x18FFFFFF);
			Render.outline(ctx, x - 1, y - 1, w + 2, h + 2, hot ? Theme.accent : 0x50FFFFFF);
			m.renderAt(ctx, true);
			if (hot) {
				String label = m.label() + "  " + Math.round(m.scale.get() * 100) + "%";
				int ly = y - 11 >= 0 ? y - 11 : y + h + 3;
				ctx.textShadow(label, x, ly, Theme.accent);
			}
		}
		String help = L.t("Перетаскивайте элементы  •  Колесо — размер  •  ПКМ — настройки");
		int hw = ctx.textWidth(help) + 16;
		Render.round(ctx, (width - hw) / 2, 6, hw, 16, 0xC0101217);
		ctx.centered(help, width / 2, 10, Theme.SUBTEXT);
		if (enabled().isEmpty()) ctx.centered(L.t("Нет включённых HUD-модулей — включите их в меню Starfall"), width / 2, height / 2, Theme.TEXT);
		Panels.labeledButton(ctx, L.t("Готово"), doneX(), btnY(), 100, 20, mouseX, mouseY, 1f);
		Panels.labeledButton(ctx, L.t("Меню Starfall"), width / 2 + 2, btnY(), 100, 20, mouseX, mouseY, 1f);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (Render.inside(mx, my, doneX(), btnY(), 100, 20)) {
			Sf.platform.playClick(1f);
			close();
			return true;
		}
		if (Render.inside(mx, my, width / 2 + 2, btnY(), 100, 20)) {
			Sf.platform.playClick(1f);
			Config.save();
			Sf.platform.openScreen(menu);
			return true;
		}
		HudModule m = at(mx, my);
		if (m == null) return false;
		if (button == 1) {
			Config.save();
			Sf.platform.openScreen(new StarfallScreen(menu.parent, m));
			return true;
		}
		dragging = m;
		grabX = mx - m.screenX(width, true);
		grabY = my - m.screenY(height, true);
		return true;
	}

	@Override
	public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		if (dragging == null) return false;
		float w = dragging.getWidth(true) * dragging.scale.getFloat();
		float h = dragging.getHeight(true) * dragging.scale.getFloat();
		double nx = mx - grabX, ny = my - grabY;
		snapX = Math.abs(nx + w / 2 - width / 2.0) < SNAP;
		snapY = Math.abs(ny + h / 2 - height / 2.0) < SNAP;
		if (snapX) nx = width / 2.0 - w / 2;
		if (snapY) ny = height / 2.0 - h / 2;
		if (Math.abs(nx) < SNAP) nx = 0;
		if (Math.abs(ny) < SNAP) ny = 0;
		if (Math.abs(nx + w - width) < SNAP) nx = width - w;
		if (Math.abs(ny + h - height) < SNAP) ny = height - h;
		nx = Math.max(0, Math.min(width - w, nx));
		ny = Math.max(0, Math.min(height - h, ny));
		dragging.x = (float) (nx / width);
		dragging.y = (float) (ny / height);
		return true;
	}

	@Override
	public boolean mouseReleased(double mx, double my, int button) {
		dragging = null;
		snapX = snapY = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double amount) {
		HudModule m = at(mx, my);
		if (m != null && amount != 0) {
			m.scale.set(m.scale.get() + (amount > 0 ? 0.05 : -0.05));
			return true;
		}
		return false;
	}

	@Override
	public void close() {
		Config.save();
		Sf.platform.closeTo(null);
	}
}
