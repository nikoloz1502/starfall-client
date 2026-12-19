package dev.starfall.client.gui;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.WorldMenu3D;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.social.FriendSync;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Full 2D Starfall-styled editor for a friend's CURRENTLY OPEN 3D menu:
 *  - Opens ONLY by entering the friend's visible 3D menu in the world
 *  - Auto-closes immediately if the friend closes their menu!
 *  - Displays the friend's REAL module states & REAL setting values
 *  - Lets you toggle modules, star favorites, open ANY module's settings, and edit Bool/Mode/Slider/Color/Action settings live!
 */
public class RemoteMenuControlScreen extends StarfallWindow {
	private static final Category[] CATS = {Category.HUD, Category.COMBAT, Category.GAMEPLAY, Category.VISUAL, Category.PERFORMANCE};
	private static final String[] TABS = {"★ Избранное", "Все", "HUD", "Бой", "Игра", "Визуал", "Производ."};

	private final String friendName;
	private final UUID friendUuid;
	private int tab = 1;
	private int scroll = 0;
	@Nullable
	private Module activeModule = null;
	private int setScroll = 0;
	@Nullable
	private SliderSetting draggingSlider = null;
	private int dragX, dragW;
	private long lastDragSendMs;

	public RemoteMenuControlScreen(@Nullable Screen parent, String friendName, UUID friendUuid) {
		super(parent, L.t("Меню игрока: ") + friendName);
		this.friendName = friendName;
		this.friendUuid = friendUuid;
	}

	@Override
	protected void init() {
		super.init();
		WorldMenu3D.RemoteMenu rm = WorldMenu3D.getRemote(friendUuid);
		if (rm != null) {
			this.tab = rm.tab;
			if (!rm.openModId.isEmpty()) {
				this.activeModule = FriendSync.findModule(rm.openModId);
			}
			FriendSync.sendMenuControl(friendUuid, friendName, "REQSNAP", activeModule != null ? activeModule.id : "");
		}
	}

	@Override
	public void tick() {
		super.tick();
		// Strictly enforce: remote menu is ONLY usable while the friend's menu is open!
		if (WorldMenu3D.getRemote(friendUuid) == null) {
			Toasts.push(L.t("Меню 3D"), friendName + L.t(" закрыл своё меню"));
			this.close();
		}
	}

	private List<Module> filteredModules(@Nullable WorldMenu3D.RemoteMenu rm) {
		List<Module> out = new ArrayList<>();
		for (Module m : ModuleManager.all()) {
			if (!m.category.listed()) continue;
			boolean fav = rm != null && rm.hasSnapshot ? rm.favMods.contains(m.id) : m.favorite;
			if (tab == 0 && !fav) continue;
			if (tab >= 2 && tab - 2 < CATS.length && m.category != CATS[tab - 2]) continue;
			out.add(m);
		}
		if (tab == 1) {
			out.sort((a, b) -> {
				boolean fa = rm != null && rm.hasSnapshot ? rm.favMods.contains(a.id) : a.favorite;
				boolean fb = rm != null && rm.hasSnapshot ? rm.favMods.contains(b.id) : b.favorite;
				return Boolean.compare(fb, fa);
			});
		}
		return out;
	}

	private List<Setting<?>> visibleSettings(Module m) {
		List<Setting<?>> out = new ArrayList<>();
		for (Setting<?> s : m.settings) {
			if (s.isVisible()) out.add(s);
		}
		return out;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		WorldMenu3D.RemoteMenu rm = WorldMenu3D.getRemote(friendUuid);
		if (rm == null) return;

		int x = contentX(), y = contentY(), w = contentW(), h = contentH();
		int sideW = 112;
		int cx = x + sideW + 8;
		int cw = w - sideW - 8;

		// Left sidebar (matching 2D StarfallScreen)
		Render.roundT(ctx, x, y, sideW, h, Render.mulAlpha(Theme.SIDEBAR, a));
		for (int i = 0; i < TABS.length; i++) {
			int ty = y + 6 + i * 24;
			boolean sel = activeModule == null && tab == i;
			boolean hov = Render.inside(mx, my, x + 5, ty, sideW - 10, 20);
			int bg = sel ? Render.withAlpha(Theme.accent, 64) : (hov ? Theme.CARD_HOVER : Theme.CARD);
			Render.roundT(ctx, x + 5, ty, sideW - 10, 20, Render.mulAlpha(bg, a));
			if (sel) Render.round(ctx, x + 5, ty + 4, 2, 12, Render.mulAlpha(Theme.accent, a), 1);
			int tc = i == 0 ? 0xFFFFDF59 : (sel ? Theme.TEXT : Theme.SUBTEXT);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(L.t(TABS[i]), sideW - 22), x + 12, ty + 6, Render.mulAlpha(tc, a), false);
		}

		// Sidebar bottom: Interface settings + MC menu quick actions
		int uiY = y + h - 78;
		Panels.labeledButton(ctx, textRenderer, L.t("Интерфейс"), x + 5, uiY, sideW - 10, 18, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Настройки MC"), x + 5, uiY + 22, sideW - 10, 16, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Инвентарь"), x + 5, uiY + 41, sideW - 10, 16, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Закрыть 3D"), x + 5, uiY + 60, sideW - 10, 16, mx, my, a);

		if (activeModule != null) {
			renderModuleSettings(ctx, rm, activeModule, cx, y, cw, h, mx, my, a);
		} else {
			renderModuleGrid(ctx, rm, cx, y, cw, h, mx, my, a);
		}
	}

	private void renderModuleGrid(DrawContext ctx, WorldMenu3D.RemoteMenu rm, int cx, int y, int cw, int h, int mx, int my, float a) {
		// Top bar: category title + scale controls
		ctx.drawText(textRenderer, L.t(TABS[tab]) + (rm.hasSnapshot ? "" : "  (" + L.t("синхронизация...") + ")"), cx + 2, y + 4, Render.mulAlpha(Theme.TEXT, a), false);
		Panels.labeledButton(ctx, textRenderer, "3D −", cx + cw - 76, y, 36, 16, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, "3D +", cx + cw - 36, y, 36, 16, mx, my, a);

		int gy = y + 22;
		int gh = h - 24;
		List<Module> list = filteredModules(rm);
		int colW = (cw - 8) / 2;
		int rowH = 42;
		int rows = (list.size() + 1) / 2;
		int maxScroll = Math.max(0, rows * (rowH + 6) - gh);
		scroll = Math.max(0, Math.min(maxScroll, scroll));

		ctx.enableScissor(cx, gy, cx + cw, gy + gh);
		for (int i = 0; i < list.size(); i++) {
			Module m = list.get(i);
			int mxCard = cx + (i % 2) * (colW + 8);
			int myCard = gy + (i / 2) * (rowH + 6) - scroll;
			if (myCard + rowH < gy || myCard > gy + gh) continue;

			boolean on = rm.hasSnapshot ? rm.enabledMods.contains(m.id) : false;
			boolean fav = rm.hasSnapshot ? rm.favMods.contains(m.id) : false;
			boolean hov = Render.inside(mx, my, mxCard, myCard, colW, rowH);
			int bg = on ? Theme.CARD_ON : (hov ? Theme.CARD_HOVER : Theme.CARD);
			Render.roundT(ctx, mxCard, myCard, colW, rowH, Render.mulAlpha(bg, a));
			if (on) Render.round(ctx, mxCard, myCard + 5, 2, rowH - 10, Render.mulAlpha(Theme.accent, a), 1);

			ctx.drawText(textRenderer, textRenderer.trimToWidth(m.label(), colW - 46), mxCard + 8, myCard + 6, Render.mulAlpha(Theme.TEXT, a), false);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(m.info(), colW - 48), mxCard + 8, myCard + 18, Render.mulAlpha(Theme.MUTED, a), false);

			if (!m.settings.isEmpty()) {
				boolean gHov = Render.inside(mx, my, mxCard + colW - 36, myCard + 2, 16, 16);
				ctx.drawText(textRenderer, "⚙", mxCard + colW - 31, myCard + 6, Render.mulAlpha(gHov ? Theme.accent : Theme.SUBTEXT, a), false);
			}
			ctx.drawText(textRenderer, fav ? "★" : "☆", mxCard + colW - 16, myCard + 6, Render.mulAlpha(fav ? 0xFFFFDF59 : Theme.MUTED, a), false);

			// 2D toggle pill
			int px = mxCard + colW - 32, py = myCard + rowH - 15;
			Render.round(ctx, px, py, 24, 10, Render.mulAlpha(on ? Theme.accent : Theme.LINE, a), 5);
			Render.round(ctx, on ? px + 14 : px + 2, py + 2, 6, 6, Render.mulAlpha(0xFFFFFFFF, a), 3);
			ctx.drawText(textRenderer, on ? "ON" : "OFF", mxCard + 8, myCard + rowH - 12, Render.mulAlpha(on ? 0xFF66F290 : Theme.MUTED, a), false);
		}
		ctx.disableScissor();
	}

	private void renderModuleSettings(DrawContext ctx, WorldMenu3D.RemoteMenu rm, Module mod, int cx, int y, int cw, int h, int mx, int my, float a) {
		Panels.labeledButton(ctx, textRenderer, "← " + L.t("Назад"), cx, y, 64, 18, mx, my, a);
		ctx.drawText(textRenderer, textRenderer.trimToWidth(mod.label(), cw - 150), cx + 72, y + 5, Render.mulAlpha(Theme.TEXT, a), false);

		boolean on = rm.hasSnapshot ? rm.enabledMods.contains(mod.id) : false;
		if (mod.isToggleable()) {
			int px = cx + cw - 36, py = y + 3;
			Render.round(ctx, px, py, 32, 13, Render.mulAlpha(on ? Theme.accent : Theme.LINE, a), 6);
			Render.round(ctx, on ? px + 20 : px + 2, py + 2, 9, 9, Render.mulAlpha(0xFFFFFFFF, a), 4);
		}

		ctx.drawText(textRenderer, textRenderer.trimToWidth(mod.info(), cw - 4), cx + 2, y + 23, Render.mulAlpha(Theme.SUBTEXT, a), false);

		int sy = y + 38;
		int sh = h - 40;
		List<Setting<?>> sets = visibleSettings(mod);
		Map<String, String> vals = rm.modSettings.get(mod.id);
		int rowH = 28;
		int maxScroll = Math.max(0, sets.size() * (rowH + 4) - sh);
		setScroll = Math.max(0, Math.min(maxScroll, setScroll));

		ctx.enableScissor(cx, sy, cx + cw, sy + sh);
		for (int i = 0; i < sets.size(); i++) {
			Setting<?> s = sets.get(i);
			int ry = sy + i * (rowH + 4) - setScroll;
			if (ry + rowH < sy || ry > sy + sh) continue;
			boolean hov = Render.inside(mx, my, cx, ry, cw, rowH);
			Render.roundT(ctx, cx, ry, cw, rowH, Render.mulAlpha(hov ? Theme.CARD_HOVER : Theme.CARD, a));
			ctx.drawText(textRenderer, textRenderer.trimToWidth(s.label(), cw - 180), cx + 8, ry + 10, Render.mulAlpha(Theme.TEXT, a), false);

			if (s instanceof BoolSetting bs) {
				boolean v = WorldMenu3D.remoteBool(vals, bs);
				int px = cx + cw - 36, py = ry + 8;
				Render.round(ctx, px, py, 28, 12, Render.mulAlpha(v ? Theme.accent : Theme.LINE, a), 6);
				Render.round(ctx, v ? px + 17 : px + 2, py + 2, 8, 8, Render.mulAlpha(0xFFFFFFFF, a), 4);
			} else if (s instanceof ModeSetting ms) {
				int idx = WorldMenu3D.remoteMode(vals, ms);
				String txt = textRenderer.trimToWidth(L.t(ms.modes[idx]), 108);
				Panels.labeledButton(ctx, textRenderer, "‹", cx + cw - 156, ry + 5, 18, 18, mx, my, a);
				Panels.labeledButton(ctx, textRenderer, "›", cx + cw - 24, ry + 5, 18, 18, mx, my, a);
				ctx.drawCenteredTextWithShadow(textRenderer, txt, cx + cw - 81, ry + 10, Render.mulAlpha(Theme.accent, a));
			} else if (s instanceof SliderSetting sl) {
				double v = WorldMenu3D.remoteSlider(vals, sl);
				double frac = Math.max(0.0, Math.min(1.0, (v - sl.min) / Math.max(1e-6, sl.max - sl.min)));
				int sx = cx + cw - 156, sw = 112;
				Render.round(ctx, sx, ry + 16, sw, 4, Render.mulAlpha(Theme.LINE, a), 2);
				Render.round(ctx, sx, ry + 16, (int) Math.round(sw * frac), 4, Render.mulAlpha(Theme.accent, a), 2);
				Render.round(ctx, sx + (int) Math.round(sw * frac) - 3, ry + 13, 6, 10, Render.mulAlpha(0xFFFFFFFF, a), 3);
				String vTxt = WorldMenu3D.formatSlider(sl, v);
				ctx.drawText(textRenderer, vTxt, cx + cw - 38, ry + 10, Render.mulAlpha(Theme.SUBTEXT, a), false);
			} else if (s instanceof ColorSetting cs) {
				int col = WorldMenu3D.remoteColor(vals, cs);
				Render.round(ctx, cx + cw - 72, ry + 6, 26, 16, Render.mulAlpha(col, a), 3);
				Panels.labeledButton(ctx, textRenderer, L.t("Цвет"), cx + cw - 42, ry + 5, 36, 18, mx, my, a);
			} else if (s instanceof ActionSetting as) {
				Panels.labeledButton(ctx, textRenderer, textRenderer.trimToWidth(as.buttonLabel(), 96), cx + cw - 108, ry + 5, 100, 18, mx, my, a);
			}
		}
		ctx.disableScissor();
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		WorldMenu3D.RemoteMenu rm = WorldMenu3D.getRemote(friendUuid);
		if (rm == null) return false;

		double mx = click.x(), my = click.y();
		int x = contentX(), y = contentY(), w = contentW(), h = contentH();
		int sideW = 112;
		int cx = x + sideW + 8;
		int cw = w - sideW - 8;

		// Sidebar tabs
		for (int i = 0; i < TABS.length; i++) {
			int ty = y + 6 + i * 24;
			if (Render.inside(mx, my, x + 5, ty, sideW - 10, 20)) {
				tab = i;
				scroll = 0;
				activeModule = null;
				rm.tab = i;
				FriendSync.sendMenuControl(friendUuid, friendName, "TAB", String.valueOf(i));
				UiSounds.click(true);
				return true;
			}
		}

		// Sidebar bottom buttons
		int uiY = y + h - 78;
		if (Render.inside(mx, my, x + 5, uiY, sideW - 10, 18)) {
			openRemoteModule(rm, ModuleManager.INTERFACE);
			return true;
		}
		if (Render.inside(mx, my, x + 5, uiY + 22, sideW - 10, 16)) {
			FriendSync.sendMenuControl(friendUuid, friendName, "MCCLICK", "OPTIONS");
			UiSounds.click(true);
			return true;
		}
		if (Render.inside(mx, my, x + 5, uiY + 41, sideW - 10, 16)) {
			FriendSync.sendMenuControl(friendUuid, friendName, "MCCLICK", "INVENTORY");
			UiSounds.click(true);
			return true;
		}
		if (Render.inside(mx, my, x + 5, uiY + 60, sideW - 10, 16)) {
			FriendSync.sendMenuControl(friendUuid, friendName, "CLOSE3D", "");
			UiSounds.click(false);
			this.close();
			return true;
		}

		if (activeModule != null) {
			return clickModuleSettings(rm, activeModule, cx, y, cw, h, mx, my);
		}
		return clickModuleGrid(rm, cx, y, cw, h, mx, my, click.button());
	}

	private void openRemoteModule(WorldMenu3D.RemoteMenu rm, Module mod) {
		this.activeModule = mod;
		this.setScroll = 0;
		rm.openModId = mod.id;
		FriendSync.sendMenuControl(friendUuid, friendName, "OPENMOD", mod.id);
		FriendSync.sendMenuControl(friendUuid, friendName, "REQSNAP", mod.id);
		UiSounds.click(true);
	}

	private boolean clickModuleGrid(WorldMenu3D.RemoteMenu rm, int cx, int y, int cw, int h, double mx, double my, int button) {
		if (Render.inside(mx, my, cx + cw - 76, y, 36, 16)) {
			FriendSync.sendMenuControl(friendUuid, friendName, "SCALE", String.format(Locale.ROOT, "%.2f", Math.max(0.5f, rm.scale - 0.15f)));
			UiSounds.click(true);
			return true;
		}
		if (Render.inside(mx, my, cx + cw - 36, y, 36, 16)) {
			FriendSync.sendMenuControl(friendUuid, friendName, "SCALE", String.format(Locale.ROOT, "%.2f", Math.min(2.2f, rm.scale + 0.15f)));
			UiSounds.click(true);
			return true;
		}

		int gy = y + 22, gh = h - 24;
		if (!Render.inside(mx, my, cx, gy, cw, gh)) return false;
		List<Module> list = filteredModules(rm);
		int colW = (cw - 8) / 2, rowH = 42;
		for (int i = 0; i < list.size(); i++) {
			Module m = list.get(i);
			int mxCard = cx + (i % 2) * (colW + 8);
			int myCard = gy + (i / 2) * (rowH + 6) - scroll;
			if (Render.inside(mx, my, mxCard, myCard, colW, rowH)) {
				boolean starHit = Render.inside(mx, my, mxCard + colW - 20, myCard, 20, 18);
				boolean gearHit = !m.settings.isEmpty() && (button == 1 || Render.inside(mx, my, mxCard + colW - 38, myCard, 18, 18));
				if (starHit) {
					if (rm.favMods.contains(m.id)) rm.favMods.remove(m.id); else rm.favMods.add(m.id);
					FriendSync.sendMenuControl(friendUuid, friendName, "FAV", m.id);
					UiSounds.click(true);
				} else if (gearHit) {
					openRemoteModule(rm, m);
				} else if (m.isToggleable()) {
					if (rm.enabledMods.contains(m.id)) rm.enabledMods.remove(m.id); else rm.enabledMods.add(m.id);
					FriendSync.sendMenuControl(friendUuid, friendName, "TOGGLE", m.id);
					UiSounds.click(true);
				}
				return true;
			}
		}
		return false;
	}

	private boolean clickModuleSettings(WorldMenu3D.RemoteMenu rm, Module mod, int cx, int y, int cw, int h, double mx, double my) {
		if (Render.inside(mx, my, cx, y, 64, 18)) {
			activeModule = null;
			rm.openModId = "";
			FriendSync.sendMenuControl(friendUuid, friendName, "OPENMOD", "");
			UiSounds.click(true);
			return true;
		}
		if (mod.isToggleable() && Render.inside(mx, my, cx + cw - 38, y + 1, 36, 17)) {
			if (rm.enabledMods.contains(mod.id)) rm.enabledMods.remove(mod.id); else rm.enabledMods.add(mod.id);
			FriendSync.sendMenuControl(friendUuid, friendName, "TOGGLE", mod.id);
			UiSounds.click(true);
			return true;
		}

		int sy = y + 38, sh = h - 40;
		if (!Render.inside(mx, my, cx, sy, cw, sh)) return false;
		List<Setting<?>> sets = visibleSettings(mod);
		Map<String, String> vals = rm.modSettings.computeIfAbsent(mod.id, k -> new ConcurrentHashMap<>());
		int rowH = 28;
		for (int i = 0; i < sets.size(); i++) {
			Setting<?> s = sets.get(i);
			int ry = sy + i * (rowH + 4) - setScroll;
			if (!Render.inside(mx, my, cx, ry, cw, rowH)) continue;

			if (s instanceof BoolSetting bs) {
				boolean next = !WorldMenu3D.remoteBool(vals, bs);
				vals.put(s.id, next ? "1" : "0");
				FriendSync.sendMenuControl(friendUuid, friendName, "SET", mod.id + "|" + s.id + "|" + (next ? "1" : "0"));
				UiSounds.click(next);
			} else if (s instanceof ModeSetting ms) {
				int dir = Render.inside(mx, my, cx + cw - 156, ry, 24, rowH) ? -1 : 1;
				int next = Math.floorMod(WorldMenu3D.remoteMode(vals, ms) + dir, ms.modes.length);
				vals.put(s.id, String.valueOf(next));
				FriendSync.sendMenuControl(friendUuid, friendName, "SET", mod.id + "|" + s.id + "|" + next);
				UiSounds.click(true);
			} else if (s instanceof SliderSetting sl) {
				int sx = cx + cw - 156, sw = 112;
				draggingSlider = sl;
				dragX = sx;
				dragW = sw;
				applyRemoteSlider(rm, mod, sl, mx);
				UiSounds.click(true);
			} else if (s instanceof ColorSetting) {
				FriendSync.sendMenuControl(friendUuid, friendName, "SET", mod.id + "|" + s.id + "|+1");
				UiSounds.click(true);
			} else if (s instanceof ActionSetting) {
				FriendSync.sendMenuControl(friendUuid, friendName, "SET", mod.id + "|" + s.id + "|RUN");
				UiSounds.click(true);
			}
			return true;
		}
		return false;
	}

	private void applyRemoteSlider(WorldMenu3D.RemoteMenu rm, Module mod, SliderSetting sl, double mx) {
		double frac = Math.max(0.0, Math.min(1.0, (mx - dragX) / Math.max(1.0, dragW)));
		double raw = sl.min + (sl.max - sl.min) * frac;
		double snapped = Math.max(sl.min, Math.min(sl.max, Math.round((raw - sl.min) / sl.step) * sl.step + sl.min));
		String sv = String.format(Locale.ROOT, "%.3f", snapped);
		rm.modSettings.computeIfAbsent(mod.id, k -> new ConcurrentHashMap<>()).put(sl.id, sv);
		long now = System.currentTimeMillis();
		if (now - lastDragSendMs > 70L) {
			lastDragSendMs = now;
			FriendSync.sendMenuControl(friendUuid, friendName, "SET", mod.id + "|" + sl.id + "|" + sv);
		}
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		if (draggingSlider != null && activeModule != null) {
			WorldMenu3D.RemoteMenu rm = WorldMenu3D.getRemote(friendUuid);
			if (rm != null) {
				applyRemoteSlider(rm, activeModule, draggingSlider, click.x());
				return true;
			}
		}
		return super.mouseDragged(click, dx, dy);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (draggingSlider != null && activeModule != null) {
			WorldMenu3D.RemoteMenu rm = WorldMenu3D.getRemote(friendUuid);
			if (rm != null) {
				lastDragSendMs = 0L;
				applyRemoteSlider(rm, activeModule, draggingSlider, click.x());
			}
			draggingSlider = null;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double hAmt, double vAmt) {
		if (activeModule != null) {
			setScroll = Math.max(0, setScroll - (int) Math.round(vAmt * 22));
		} else {
			scroll = Math.max(0, scroll - (int) Math.round(vAmt * 26));
		}
		return true;
	}
}
