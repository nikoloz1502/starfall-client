package dev.starfall.client.gui;

import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.FriendSync;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Remote Menu Controller: control a friend's Starfall 3D menu, Starfall modules,
 * AND Minecraft menus at any time (when allowed by the friend).
 */
public final class RemoteMenuControlScreen extends StarfallWindow {
	private final String friendName;
	private final UUID friendUuid;
	private final List<Module> modules = new ArrayList<>();
	private int scroll;
	private float scale = 1.0f;
	private String lastSent = "";

	private static final String[][] MC_ACTIONS = {
		{"PAUSE", "Меню паузы"},
		{"OPTIONS", "Настройки"},
		{"INVENTORY", "Инвентарь"},
		{"ADVANCEMENTS", "Достижения"},
		{"STATS", "Статистика"},
		{"RESUME", "Закрыть меню"}
	};

	public RemoteMenuControlScreen(@Nullable Screen parent, String friendName, UUID friendUuid) {
		super(parent, "Управление меню: " + friendName);
		this.friendName = friendName;
		this.friendUuid = friendUuid;
		for (Module m : ModuleManager.all()) {
			if (m.category.listed() && m.isToggleable()) modules.add(m);
		}
	}

	@Override
	protected int prefWidth() {
		return 468;
	}

	@Override
	protected int prefHeight() {
		return 310;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int x = contentX(), y = contentY(), w = contentW();

		// Top bar: Remote 3D Menu actions (Open 3D, Close 3D, Open 2D, Scale -, Scale +)
		ctx.drawText(textRenderer, L.t("3D-меню и клиент друга:"), x, y + 3, Render.mulAlpha(Theme.accent, a), false);
		int by = y + 15;
		int bw = (w - 16) / 5;
		Panels.labeledButton(ctx, textRenderer, L.t("Открыть 3D"), x, by, bw, 17, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Закрыть 3D"), x + (bw + 4), by, bw, 17, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Открыть 2D"), x + (bw + 4) * 2, by, bw, 17, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Размер −"), x + (bw + 4) * 3, by, bw, 17, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Размер +"), x + (bw + 4) * 4, by, w - (bw + 4) * 4, 17, mx, my, a);

		// Row 2: Minecraft menu controls
		ctx.drawText(textRenderer, L.t("Меню самого Minecraft:"), x, y + 38, Render.mulAlpha(Theme.SUBTEXT, a), false);
		int my2 = y + 50;
		int mw = (w - 20) / 6;
		for (int i = 0; i < MC_ACTIONS.length; i++) {
			Panels.labeledButton(ctx, textRenderer, L.t(MC_ACTIONS[i][1]), x + i * (mw + 4), my2, mw, 16, mx, my, a);
		}

		// Scrollable list of client modules to toggle on friend's client
		ctx.drawText(textRenderer, L.t("Модули клиента (клик — переключить у друга):"), x, y + 73, Render.mulAlpha(Theme.SUBTEXT, a), false);
		if (!lastSent.isEmpty()) {
			int sw = textRenderer.getWidth(lastSent);
			ctx.drawText(textRenderer, lastSent, x + w - sw, y + 73, Render.mulAlpha(0xFF5CE882, a), false);
		}

		int ly = y + 86, lh = contentH() - 88;
		Render.round(ctx, x, ly, w, lh, Render.mulAlpha(0x45090D16, a), 5);
		ctx.enableScissor(x, ly, x + w, ly + lh);

		int cols = 3;
		int cw = (w - 16) / cols;
		int rh = 20;
		for (int i = 0; i < modules.size(); i++) {
			int col = i % cols, row = i / cols;
			int rx = x + 4 + col * (cw + 4);
			int ry = ly + 4 + row * (rh + 4) - scroll;
			if (ry + rh < ly || ry > ly + lh) continue;
			boolean hv = Render.inside(mx, my, rx, ry, cw, rh) && my >= ly && my <= ly + lh;
			Render.roundT(ctx, rx, ry, cw, rh, Render.mulAlpha(hv ? Theme.CARD_HOVER : Theme.CARD, a));
			Render.roundOutline(ctx, rx, ry, cw, rh, Render.mulAlpha(hv ? Theme.accent : Theme.LINE, a * 0.7f), 4);
			String lbl = textRenderer.trimToWidth(modules.get(i).label(), cw - 10);
			ctx.drawCenteredTextWithShadow(textRenderer, lbl, rx + cw / 2, ry + 6, Render.mulAlpha(Theme.TEXT, a));
		}
		ctx.disableScissor();
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), y = contentY(), w = contentW();

		int by = y + 15;
		int bw = (w - 16) / 5;
		if (Render.inside(mx, my, x, by, bw, 17)) {
			send("OPEN3D", "", L.t("Открыто 3D-меню"));
			return true;
		}
		if (Render.inside(mx, my, x + (bw + 4), by, bw, 17)) {
			send("CLOSE3D", "", L.t("Закрыто 3D-меню"));
			return true;
		}
		if (Render.inside(mx, my, x + (bw + 4) * 2, by, bw, 17)) {
			send("OPEN2D", "", L.t("Открыто 2D-меню"));
			return true;
		}
		if (Render.inside(mx, my, x + (bw + 4) * 3, by, bw, 17)) {
			scale = Math.max(0.5f, scale - 0.15f);
			send("SCALE", String.format(java.util.Locale.ROOT, "%.2f", scale), L.t("Размер: ") + Math.round(scale * 100) + "%");
			return true;
		}
		if (Render.inside(mx, my, x + (bw + 4) * 4, by, w - (bw + 4) * 4, 17)) {
			scale = Math.min(2.2f, scale + 0.15f);
			send("SCALE", String.format(java.util.Locale.ROOT, "%.2f", scale), L.t("Размер: ") + Math.round(scale * 100) + "%");
			return true;
		}

		int my2 = y + 50, mw = (w - 20) / 6;
		for (int i = 0; i < MC_ACTIONS.length; i++) {
			if (Render.inside(mx, my, x + i * (mw + 4), my2, mw, 16)) {
				send("MCCLICK", MC_ACTIONS[i][0], L.t(MC_ACTIONS[i][1]));
				return true;
			}
		}

		int ly = y + 86, lh = contentH() - 88;
		if (my >= ly && my <= ly + lh) {
			int cols = 3, cw = (w - 16) / cols, rh = 20;
			for (int i = 0; i < modules.size(); i++) {
				int rx = x + 4 + (i % cols) * (cw + 4);
				int ry = ly + 4 + (i / cols) * (rh + 4) - scroll;
				if (Render.inside(mx, my, rx, ry, cw, rh)) {
					Module m = modules.get(i);
					send("TOGGLE", m.id, "⇄ " + m.label());
					return true;
				}
			}
		}
		return false;
	}

	private void send(String action, String arg, String status) {
		click();
		FriendSync.sendMenuControl(friendUuid, action, arg);
		lastSent = status;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		int rows = (modules.size() + 2) / 3;
		int maxScroll = Math.max(0, rows * 24 - (contentH() - 94));
		scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (verticalAmount * 24.0)));
		return true;
	}
}
