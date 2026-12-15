package dev.starfall.client.gui;

import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.waypoints.Waypoints;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** Waypoints of the server you are on: GPS, show/hide, edit (click the name), delete. */
public class WaypointListScreen extends StarfallWindow {
	private static final int ROW = 22;
	private int scroll;

	public WaypointListScreen(@Nullable Screen parent) {
		super(parent, "Мои точки");
	}

	@Override
	protected int prefWidth() {
		return 440;
	}

	@Override
	protected int prefHeight() {
		return 300;
	}

	private int listTop() {
		return contentY() + 26;
	}

	private int listBottom() {
		return contentY() + contentH();
	}

	private int rowY(int i) {
		return listTop() + i * ROW - scroll;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int x = contentX(), w = contentW();
		List<Waypoints.Waypoint> list = Waypoints.list();
		Waypoints.Waypoint gps = Waypoints.gps();
		Panels.labeledButton(ctx, textRenderer, L.t("+ Новая точка"), x, contentY(), 110, 18, mx, my, a);
		if (gps != null) Panels.labeledButton(ctx, textRenderer, L.t("Убрать GPS"), x + 116, contentY(), 90, 18, mx, my, a);
		if (list.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Точек пока нет. Нажми GPS в чате или на координаты в сообщении."), x + w / 2, listTop() + 30, Render.mulAlpha(Theme.MUTED, a));
			return;
		}
		String dim = Waypoints.dim(client);
		ctx.enableScissor(x, listTop(), x + w, listBottom());
		for (int i = 0; i < list.size(); i++) {
			int y = rowY(i);
			if (y + ROW < listTop() || y > listBottom()) continue;
			Waypoints.Waypoint p = list.get(i);
			Render.roundT(ctx, x, y, w, ROW - 3, Render.mulAlpha(Theme.CARD, a));
			Render.round(ctx, x + 5, y + 5, 9, 9, Render.mulAlpha(p.color, p.visible ? a : a * 0.35f), 2);
			String info = p.x + " " + p.y + " " + p.z;
			if (!p.dim.equals(dim)) info += " · " + p.dim.replace("minecraft:", "");
			else if (client.player != null) info += " · " + String.format(Locale.ROOT, L.t("%.0f м"), Math.sqrt(client.player.squaredDistanceTo(p.x + 0.5, p.y, p.z + 0.5)));
			String name = textRenderer.trimToWidth(p.name, 120);
			ctx.drawText(textRenderer, name, x + 20, y + 6, Render.mulAlpha(p == gps ? Theme.accent : Theme.TEXT, a), false);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(info, w - 20 - 128 - 150), x + 148, y + 6, Render.mulAlpha(Theme.MUTED, a), false);
			Panels.labeledButton(ctx, textRenderer, p == gps ? "✔ GPS" : "GPS", x + w - 146, y + 1, 48, 16, mx, my, a);
			Panels.labeledButton(ctx, textRenderer, L.t(p.visible ? "Видна" : "Скрыта"), x + w - 94, y + 1, 70, 16, mx, my, a);
			Panels.labeledButton(ctx, textRenderer, "×", x + w - 20, y + 1, 18, 16, mx, my, a);
		}
		ctx.disableScissor();
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), w = contentW();
		if (Render.inside(mx, my, x, contentY(), 110, 18)) {
			click();
			client.setScreen(new WaypointEditScreen(this, null));
			return true;
		}
		Waypoints.Waypoint gps = Waypoints.gps();
		if (gps != null && Render.inside(mx, my, x + 116, contentY(), 90, 18)) {
			click();
			Waypoints.setGps(null);
			return true;
		}
		if (my < listTop() || my > listBottom()) return false;
		List<Waypoints.Waypoint> list = Waypoints.list();
		for (int i = 0; i < list.size(); i++) {
			int y = rowY(i);
			Waypoints.Waypoint p = list.get(i);
			if (Render.inside(mx, my, x + w - 146, y + 1, 48, 16)) {
				click();
				Waypoints.setGps(p == gps ? null : p);
				return true;
			}
			if (Render.inside(mx, my, x + w - 94, y + 1, 70, 16)) {
				click();
				p.visible = !p.visible;
				Waypoints.save();
				return true;
			}
			if (Render.inside(mx, my, x + w - 20, y + 1, 18, 16)) {
				click();
				Waypoints.remove(p);
				return true;
			}
			if (Render.inside(mx, my, x, y, w - 150, ROW - 3)) {
				click();
				client.setScreen(new WaypointEditScreen(this, p));
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		int max = Math.max(0, Waypoints.list().size() * ROW - (listBottom() - listTop()));
		scroll = Math.max(0, Math.min(max, scroll - (int) (v * 20)));
		return true;
	}
}
