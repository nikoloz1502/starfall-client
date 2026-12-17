package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Drag HUD elements AND the Starfall Hotbar anywhere on screen, scroll to resize, right-click for settings. */
public class HudEditorScreen extends Screen {
	private static final int SNAP = 4;

	private final StarfallScreen parent;
	@Nullable
	private HudModule dragging;
	private boolean draggingHotbar;
	private double grabX, grabY;
	private boolean snapX, snapY;

	public HudEditorScreen(StarfallScreen parent) {
		super(Text.literal("Редактор HUD"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Готово")), b -> close())
			.dimensions(width / 2 - 154, height - 28, 100, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Меню Starfall")), b -> {
			Config.save();
			client.setScreen(parent);
		}).dimensions(width / 2 - 50, height - 28, 100, 20).build());
		addDrawableChild(ButtonWidget.builder(Text.literal(L.t("Сброс хотбара")), b -> {
			ModuleManager.INTERFACE.hotbarPosX.set(50.0);
			ModuleManager.INTERFACE.hotbarPosY.set(100.0);
			ModuleManager.INTERFACE.hotbarScale.set(1.0);
			Config.save();
		}).dimensions(width / 2 + 54, height - 28, 100, 20).build());
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		Config.save();
		client.setScreen(null);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
		if (client.world == null) {
			super.renderBackground(ctx, mouseX, mouseY, delta);
		} else {
			ctx.fill(0, 0, width, height, 0x50000000);
		}
	}

	private List<HudModule> enabled() {
		return ModuleManager.hud().stream().filter(HudModule::isEnabled).toList();
	}

	@Nullable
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

	private boolean overHotbar(double mx, double my) {
		if (!ModuleManager.INTERFACE.customHotbar.on()) return false;
		float[] b = HotbarTheme.bounds(width, height);
		return Render.inside(mx, my, Math.round(b[0]), Math.round(b[1]), Math.round(b[2]), Math.round(b[3]));
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		Theme.update();
		// centre guides
		if ((dragging != null || draggingHotbar) && snapX) ctx.fill(width / 2, 0, width / 2 + 1, height, Render.withAlpha(Theme.accent, 160));
		if ((dragging != null || draggingHotbar) && snapY) ctx.fill(0, height / 2, width, height / 2 + 1, Render.withAlpha(Theme.accent, 160));

		HudModule hovered = dragging != null ? dragging : (draggingHotbar ? null : at(mouseX, mouseY));
		boolean hotbarHot = draggingHotbar || (hovered == null && overHotbar(mouseX, mouseY));

		// Draggable Hotbar preview
		if (ModuleManager.INTERFACE.customHotbar.on()) {
			float[] b = HotbarTheme.bounds(width, height);
			int bx = Math.round(b[0]), by = Math.round(b[1]), bw = Math.round(b[2]), bh = Math.round(b[3]);
			ctx.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, hotbarHot ? Render.withAlpha(Theme.accent, 50) : 0x18FFFFFF);
			Render.outline(ctx, bx - 1, by - 1, bw + 2, bh + 2, hotbarHot ? Theme.accent : 0x60FFFFFF);
			HotbarTheme.renderEditorPreview(ctx);
			if (hotbarHot) {
				String label = L.t("Хотбар") + "  " + Math.round(ModuleManager.INTERFACE.hotbarScale.get() * 100) + "%";
				int ly = by - 11 >= 0 ? by - 11 : by + bh + 3;
				ctx.drawTextWithShadow(textRenderer, label, bx, ly, Theme.accent);
			}
		}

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
				ctx.drawTextWithShadow(textRenderer, label, x, ly, Theme.accent);
			}
		}

		String help = L.t("Перетаскивайте HUD и Хотбар  •  Колесо — размер  •  ПКМ — настройки");
		int hw = textRenderer.getWidth(help) + 20;
		Render.shadow(ctx, (width - hw) / 2, 6, hw, 18, 4, 0.8f);
		Render.round(ctx, (width - hw) / 2, 6, hw, 18, Render.withAlpha(Theme.BACKDROP, 232), 4);
		Render.roundOutline(ctx, (width - hw) / 2, 6, hw, 18, Render.withAlpha(Theme.accent, 120), 4);
		ctx.drawCenteredTextWithShadow(textRenderer, help, width / 2, 11, Theme.TEXT);

		super.render(ctx, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		HudModule m = at(click.x(), click.y());
		if (m != null) {
			if (click.button() == 1) {
				Config.save();
				client.setScreen(new StarfallScreen(parent, m));
				return true;
			}
			dragging = m;
			grabX = click.x() - m.screenX(width, true);
			grabY = click.y() - m.screenY(height, true);
			return true;
		}
		if (overHotbar(click.x(), click.y())) {
			if (click.button() == 1) {
				Config.save();
				client.setScreen(new StarfallScreen(parent, ModuleManager.INTERFACE));
				return true;
			}
			float[] b = HotbarTheme.bounds(width, height);
			draggingHotbar = true;
			grabX = click.x() - b[0];
			grabY = click.y() - b[1];
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (draggingHotbar) {
			float[] b = HotbarTheme.bounds(width, height);
			float w = b[2], h = b[3];
			double nx = click.x() - grabX, ny = click.y() - grabY;
			snapX = Math.abs(nx + w / 2 - width / 2.0) < SNAP;
			snapY = Math.abs(ny + h / 2 - height / 2.0) < SNAP;
			if (snapX) nx = width / 2.0 - w / 2;
			if (snapY) ny = height / 2.0 - h / 2;
			if (Math.abs(nx) < SNAP) nx = 0;
			if (Math.abs(ny) < SNAP) ny = 0;
			if (Math.abs(nx + w - width) < SNAP) nx = width - w;
			if (Math.abs(ny + h - height) < SNAP) ny = height - h;
			HotbarTheme.setPosition(width, height, nx, ny);
			return true;
		}
		if (dragging == null) return super.mouseDragged(click, offsetX, offsetY);
		float w = dragging.getWidth(true) * dragging.scale.getFloat();
		float h = dragging.getHeight(true) * dragging.scale.getFloat();
		double nx = click.x() - grabX, ny = click.y() - grabY;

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
	public boolean mouseReleased(Click click) {
		dragging = null;
		draggingHotbar = false;
		snapX = snapY = false;
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		HudModule m = at(mouseX, mouseY);
		if (m != null && verticalAmount != 0) {
			m.scale.set(m.scale.get() + (verticalAmount > 0 ? 0.05 : -0.05));
			return true;
		}
		if (overHotbar(mouseX, mouseY) && verticalAmount != 0) {
			ModuleManager.INTERFACE.hotbarScale.set(ModuleManager.INTERFACE.hotbarScale.get() + (verticalAmount > 0 ? 0.05 : -0.05));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}
}
