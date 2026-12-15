package dev.starfall.core.ui;

import dev.starfall.core.Config;
import dev.starfall.core.Keys;
import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.module.InterfaceModule;
import dev.starfall.core.module.Module;
import dev.starfall.core.module.ModuleManager;
import dev.starfall.core.setting.ActionSetting;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ColorSetting;
import dev.starfall.core.setting.ModeSetting;
import dev.starfall.core.setting.Setting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.FrameTimer;
import dev.starfall.core.util.L;
import dev.starfall.core.util.Render;
import dev.starfall.core.util.Theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Starfall menu (Right Shift), ported from the 1.21.11 client: module cards by category, per-module settings,
 * interface settings and the HUD editor. Drawn in virtual coordinates scaled/animated around the screen centre.
 */
public class StarfallScreen extends SfScreen {
	private static final int SIDEBAR = 120;
	private static final int GAP = 6;
	private static final int ROW_H = 24;
	private static final Category[] LISTED = {Category.HUD, Category.COMBAT, Category.GAMEPLAY, Category.VISUAL, Category.PERFORMANCE};

	private Category category;
	private Module page;
	private final TextField search = new TextField(32, "");

	private final FrameTimer timer = new FrameTimer();
	private final InterfaceModule ui = ModuleManager.INTERFACE;

	private float open;
	private boolean closing;
	private Object closeTarget;
	private boolean closeToScreen;
	private float pageTime = 10f;
	private int pageDir = 1;
	private float indicatorY = -1, panelShift;
	private float scroll, scrollTarget, maxScroll, scrollbarAlpha;
	private final float[] sideHover = new float[LISTED.length + 3];
	private float alpha = 1f;
	private float curScale = 1f, curTy;
	private float editorHover;
	private float styleAnim = -1;

	private SliderSetting dragging;
	private int dragX, dragW;
	/** Module whose key is being rebound (waiting for a key press). */
	private Module bindingKey;

	private int px, py, pw, ph, cx, cy, cw, ch;

	public StarfallScreen(Object parent) {
		this(parent, null);
	}

	public StarfallScreen(Object parent, Module openSettings) {
		super(parent);
		this.page = openSettings;
		search.onChange(new Runnable() {
			public void run() {
				scrollTarget = 0;
			}
		});
	}

	@Override
	protected void init() {
		layout();
	}

	private float speed() {
		return ui.animations.on() ? ui.animSpeed.getFloat() : 1000f;
	}

	private boolean livePreview() {
		return Sf.platform.inWorld() && page == ModuleManager.CROSSHAIR;
	}

	/** Categories that have at least one module on this version. */
	private boolean hasModules(Category c) {
		for (Module m : ModuleManager.all()) if (m.category == c) return true;
		return false;
	}

	private void layout() {
		float s = ui.scale.getFloat();
		int vw = (int) (width / s), vh = (int) (height / s);
		pw = Math.min(vw - 16, 500);
		ph = Math.min(vh - 16, 312);
		px = (width - pw) / 2 - Math.round(panelShift);
		py = (height - ph) / 2;
		cx = px + SIDEBAR + 12;
		cy = py + 38;
		cw = pw - SIDEBAR - 24;
		ch = ph - 48;
		search.x = px + pw - 12 - 120 + 6;
		search.y = py + 14;
		search.w = 108;
		search.h = 10;
	}

	private void setPage(Category newCategory, Module newPage, int dir) {
		category = newCategory;
		page = newPage;
		pageTime = 0f;
		pageDir = dir;
		scroll = scrollTarget = 0;
		dragging = null;
		bindingKey = null;
		search.focused = false;
	}

	@Override
	public void close() {
		closeTo(parent, false);
	}

	private void closeTo(Object target, boolean isScreen) {
		Config.save();
		if (!ui.animations.on()) {
			finishClose(target, isScreen);
			return;
		}
		closing = true;
		closeTarget = target;
		closeToScreen = isScreen;
	}

	private void finishClose(Object target, boolean isScreen) {
		if (isScreen) Sf.platform.openScreen((SfScreen) target);
		else Sf.platform.closeTo(target);
	}

	private void click(boolean on) {
		if (ui.sounds.on()) Sf.platform.playClick(on ? 1.15f : 0.9f);
	}

	private double vx(double mx) {
		return (mx - width / 2.0) / curScale + width / 2.0;
	}

	private double vy(double my) {
		return (my - height / 2.0 - curTy) / curScale + height / 2.0;
	}

	private int c(int color) {
		return Render.mulAlpha(color, alpha);
	}

	// ------------------------------------------------------------------ render

	@Override
	public boolean renderBackground(G g) {
		float e = Render.easeOut(open);
		if (!Sf.platform.inWorld()) return false; // the game's own menu background, dimmed in render()
		if (livePreview()) return true;
		g.fill(0, 0, width, height, Render.withAlpha(0x000000, (int) (ui.dim.get() * 2.55 * e)));
		return true;
	}

	@Override
	public void render(G ctx, int mouseX, int mouseY, float delta) {
		Theme.update();
		float dt = timer.tick();
		float sp = speed();
		open = closing ? Math.max(0f, open - dt * 5.5f * sp) : Math.min(1f, open + dt * 4.5f * sp);
		if (closing && open <= 0f) {
			closing = false;
			finishClose(closeTarget, closeToScreen);
			return;
		}
		pageTime += dt * sp;
		scroll = timer.approach(scroll, scrollTarget, 16f * Math.min(sp, 3f));
		panelShift = timer.approach(panelShift, livePreview() ? Math.max(0, (width / ui.scale.getFloat() - 500) / 2f - 8) : 0f, 9f * sp);
		layout();

		float e = Render.easeOut(open);
		if (!Sf.platform.inWorld()) ctx.fill(0, 0, width, height, Render.withAlpha(0x000000, (int) (ui.dim.get() * 2.55 * e)));
		int style = ui.animations.on() ? ui.openStyle.get() : 2;
		alpha = e;
		curScale = ui.scale.getFloat() * (style == 0 ? 0.9f + 0.1f * e : 1f);
		curTy = style == 1 ? (1f - e) * 28f : 0f;
		int mx = (int) vx(mouseX), my = (int) vy(mouseY);
		if (closing) mx = my = -10000;

		ctx.push();
		ctx.translate(width / 2f, height / 2f + curTy);
		ctx.scale(curScale, curScale);
		ctx.translate(-width / 2f, -height / 2f);

		if (Theme.glow) Render.glow(ctx, px, py, pw, ph, Theme.accent, 0.9f * alpha);
		Render.roundT(ctx, px, py, pw, ph, c(Theme.BACKDROP));
		Render.roundT(ctx, px, py, SIDEBAR, ph, c(Theme.SIDEBAR));
		if (!Theme.glass) ctx.fill(px + SIDEBAR - 4, py, px + SIDEBAR, py + ph, c(Theme.SIDEBAR));
		ctx.fill(px + SIDEBAR, py + 6, px + SIDEBAR + 1, py + ph - 6, c(Theme.LINE));
		if (Theme.glass) Panels.glassFrame(ctx, px, py, pw, ph, alpha);

		renderSidebar(ctx, mx, my);

		float pe = Render.easeOut(Math.min(1f, pageTime * 4f));
		float saved = alpha;
		alpha *= pe;
		ctx.push();
		ctx.translate((1f - pe) * 14f * pageDir, 0);
		if (page == null) renderGrid(ctx, mx, my);
		else renderSettings(ctx, mx, my, page);
		ctx.pop();
		alpha = saved;

		search.visible = page == null && alpha > 0.6f;
		search.render(ctx, c(Theme.TEXT));
		ctx.pop();
	}

	private void renderSidebar(G ctx, int mx, int my) {
		ctx.push();
		ctx.translate(px + 13, py + 13);
		ctx.scale(1.75f, 1.75f);
		ctx.text("✦", 0, 0, c(Theme.accent), false);
		ctx.text("STARFALL", 9, 0, c(Theme.TEXT), false);
		ctx.pop();
		ctx.text("v" + Sf.platform.clientVersion(), px + 14, py + 31, c(Theme.MUTED), false);
		renderStyleSwitch(ctx, mx, my);
		String langLabel = L.english() ? "EN" : "RU";
		boolean lh = Render.inside(mx, my, px + SIDEBAR - 32, py + 28, 24, 12);
		Render.round(ctx, px + SIDEBAR - 32, py + 28, 24, 12, c(lh ? Theme.accent : Theme.CARD), 3);
		ctx.centered(langLabel, px + SIDEBAR - 20, py + 30, c(Theme.TEXT));

		int selIndex = -1;
		if (page == null) selIndex = category == null ? 0 : indexOf(category) + 1;
		else if (page == ui) selIndex = LISTED.length + 1;
		int targetY = selIndex < 0 ? -1 : itemY(selIndex);
		if (targetY >= 0) {
			indicatorY = indicatorY < 0 ? targetY : timer.approach(indicatorY, targetY, 14f * speed());
			int iy = Math.round(indicatorY);
			Render.roundT(ctx, px + 8, iy, SIDEBAR - 16, 20, c(Theme.CARD));
			Render.round(ctx, px + 8, iy + 5, 2, 10, c(Theme.accent), 0);
		}

		for (int i = 0; i <= LISTED.length + 1; i++) {
			if (i >= 1 && i <= LISTED.length && !hasModules(LISTED[i - 1])) continue;
			int y = itemY(i);
			boolean hovered = Render.inside(mx, my, px + 8, y, SIDEBAR - 16, 20);
			sideHover[i] = timer.approach(sideHover[i], hovered ? 1f : 0f, 14f * speed());
			if (sideHover[i] > 0.01f && i != selIndex) Render.roundT(ctx, px + 8, y, SIDEBAR - 16, 20, c(Render.mulAlpha(Theme.CARD, sideHover[i] * 0.6f)));
			boolean selected = i == selIndex;
			int textColor = Render.lerpColor(Theme.SUBTEXT, Theme.TEXT, Math.max(selected ? 1f : 0f, sideHover[i]));
			int tx = px + 16 + Math.round(sideHover[i] * 2);
			if (i == LISTED.length + 1) {
				ctx.text(L.t("⚙ Интерфейс"), tx, y + 6, c(textColor), false);
				continue;
			}
			Category cat = i == 0 ? null : LISTED[i - 1];
			ctx.text(cat == null ? L.t("Все") : cat.label(), tx, y + 6, c(textColor), false);
			int on = 0, total = 0;
			for (Module mod : ModuleManager.all()) {
				if (!mod.category.listed() || (cat != null && mod.category != cat)) continue;
				total++;
				if (mod.isEnabled()) on++;
			}
			String count = on + "/" + total;
			ctx.text(count, px + SIDEBAR - 14 - ctx.textWidth(count), y + 6, c(selected ? Theme.accent : Theme.MUTED), false);
		}

		int by = py + ph - 30;
		boolean hb = Render.inside(mx, my, px + 8, by, SIDEBAR - 16, 20);
		editorHover = timer.approach(editorHover, hb ? 1f : 0f, 14f * speed());
		if (Theme.glow && editorHover > 0.01f) Render.glow(ctx, px + 8, by, SIDEBAR - 16, 20, Theme.accent, editorHover * alpha * 0.7f);
		Render.roundT(ctx, px + 8, by, SIDEBAR - 16, 20, c(Render.lerpColor(Theme.accent, 0xFFFFFFFF, editorHover * 0.18f)));
		ctx.centered(L.t("Редактор HUD"), px + SIDEBAR / 2, by + 6, c(0xFFFFFFFF));
	}

	private int itemY(int i) {
		if (i == LISTED.length + 1) return py + ph - 54;
		int row = 0;
		for (int k = 1; k <= Math.min(i, LISTED.length); k++) {
			if (k < i && hasModules(LISTED[k - 1])) row++;
		}
		return py + 70 + (i == 0 ? 0 : row + 1) * 22;
	}

	private static int indexOf(Category c) {
		for (int i = 0; i < LISTED.length; i++) if (LISTED[i] == c) return i;
		return -1;
	}

	private void renderStyleSwitch(G ctx, int mx, int my) {
		int x = px + 8, y = py + 44, w = SIDEBAR - 16, h = 16;
		float target = ui.smoothShapes.on() ? 1f : 0f;
		styleAnim = styleAnim < 0 ? target : timer.approach(styleAnim, target, 14f * speed());
		Render.round(ctx, x, y, w, h, c(Render.lerpColor(Theme.CARD, 0xFF000000, 0.25f)), 3);
		int half = w / 2;
		int kx = x + 1 + Math.round(styleAnim * (half - 1));
		Render.round(ctx, kx, y + 1, half - 1, h - 2, c(Theme.accent), 3);
		boolean hl = Render.inside(mx, my, x, y, half, h), hr = Render.inside(mx, my, x + half, y, half, h);
		ctx.centered(L.t("Пиксели"), x + half / 2, y + 4, c(styleAnim < 0.5f ? 0xFFFFFFFF : hl ? Theme.TEXT : Theme.SUBTEXT));
		ctx.centered(L.t("Плавно"), x + half + half / 2, y + 4, c(styleAnim >= 0.5f ? 0xFFFFFFFF : hr ? Theme.TEXT : Theme.SUBTEXT));
	}

	// ---- module grid

	private List<Module> visibleModules() {
		String q = search.getText().trim().toLowerCase(Locale.ROOT);
		List<Module> out = new ArrayList<Module>();
		for (Module m : ModuleManager.all()) {
			if (!m.category.listed()) continue;
			if (category != null && m.category != category) continue;
			if (!q.isEmpty() && !m.label().toLowerCase(Locale.ROOT).contains(q) && !m.info().toLowerCase(Locale.ROOT).contains(q)) continue;
			out.add(m);
		}
		return out;
	}

	private int columns() {
		int mode = ui.columns.get();
		if (mode > 0) return mode + 1;
		return cw >= 340 ? 3 : 2;
	}

	private int cardWidth() {
		int cols = columns();
		return (cw - GAP * (cols - 1)) / cols;
	}

	private int cardHeight() {
		return ui.compact.on() ? 34 : 52;
	}

	private void renderGrid(G ctx, int mx, int my) {
		ctx.text(category == null ? L.t("Все модули") : category.label(), cx, py + 16, c(Theme.TEXT), false);
		int sx = px + pw - 12 - 120;
		Render.roundT(ctx, sx, py + 9, 120, 18, c(search.focused ? Theme.CARD_HOVER : Theme.CARD));
		if (search.focused) Render.roundOutline(ctx, sx, py + 9, 120, 18, c(Theme.accent), Theme.radius);
		if (search.getText().isEmpty() && !search.focused) ctx.text(L.t("Поиск модулей..."), search.x, search.y, c(0xFF555555), false);

		List<Module> list = visibleModules();
		int cols = columns(), cardW = cardWidth(), cardH = cardHeight();
		int rows = (list.size() + cols - 1) / cols;
		maxScroll = Math.max(0, rows * (cardH + GAP) - GAP - ch);
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));

		ctx.scissor(cx - 6, cy - 4, cx + cw + 6, cy + ch);
		boolean inContent = Render.inside(mx, my, cx, cy, cw, ch);
		for (int i = 0; i < list.size(); i++) {
			Module mod = list.get(i);
			float local = Render.easeOut((pageTime - i * 0.03f) * 4.5f);
			if (local <= 0f) continue;
			int x = cx + (i % cols) * (cardW + GAP);
			int y = cy + (i / cols) * (cardH + GAP) - Math.round(scroll) + Math.round((1f - local) * 8f);
			float saved = alpha;
			alpha *= local;

			boolean hovered = inContent && Render.inside(mx, my, x, y, cardW, cardH);
			mod.hover = timer.approach(mod.hover, hovered ? 1f : 0f, 14f * speed());
			mod.anim = timer.approach(mod.anim, mod.isEnabled() ? 1f : 0f, 12f * speed());

			if (Theme.glow && mod.hover > 0.01f) Render.glow(ctx, x, y, cardW, cardH, Theme.accent, mod.hover * alpha * 0.55f);
			int bg = Render.lerpColor(Render.lerpColor(Theme.CARD, Theme.CARD_ON, mod.anim), Theme.CARD_HOVER, mod.hover);
			Render.roundT(ctx, x, y, cardW, cardH, c(bg));
			if (mod.anim > 0.01f) {
				int lineW = Math.round((cardW - 8) * Render.easeOut(mod.anim));
				ctx.fill(x + cardW / 2 - lineW / 2, y, x + cardW / 2 + lineW / 2, y + 1, c(Render.mulAlpha(Theme.accent, mod.anim)));
			}

			ctx.text(mod.label(), x + 8, y + 8, c(Theme.TEXT), false);
			if (!ui.compact.on()) {
				String info = mod.info();
				String desc = ctx.trim(info, cardW - 16);
				if (desc.length() < info.length()) desc = ctx.trim(info, cardW - 22) + "…";
				ctx.text(desc, x + 8, y + 20, c(Theme.SUBTEXT), false);
			}

			int dy = y + cardH - 17;
			boolean dotsHover = inContent && Render.inside(mx, my, x + 5, dy, 20, 13);
			if (dotsHover) Render.round(ctx, x + 5, dy, 20, 13, c(Theme.LINE), 2);
			int dc = dotsHover ? Theme.TEXT : Theme.MUTED;
			for (int d = 0; d < 3; d++) ctx.fill(x + 9 + d * 5, dy + 6, x + 11 + d * 5, dy + 8, c(dc));
			Render.toggle(ctx, x + cardW - 30, dy, mod.anim, alpha);
			alpha = saved;
		}
		if (list.isEmpty()) ctx.centered(L.t("Ничего не найдено"), cx + cw / 2, cy + 30, c(Theme.MUTED));
		ctx.noScissor();
		renderScrollbar(ctx, mx, my);
	}

	private void renderScrollbar(G ctx, int mx, int my) {
		boolean show = maxScroll > 0 && (Render.inside(mx, my, cx, cy, cw + 10, ch) || Math.abs(scroll - scrollTarget) > 0.5f);
		scrollbarAlpha = timer.approach(scrollbarAlpha, show ? 1f : maxScroll > 0 ? 0.35f : 0f, 8f);
		if (maxScroll <= 0 || scrollbarAlpha < 0.01f) return;
		int thumb = Math.max(20, (int) (ch * (ch / (float) (ch + maxScroll))));
		int ty = cy + (int) ((ch - thumb) * (scroll / maxScroll));
		Render.round(ctx, cx + cw + 4, ty, 3, thumb, c(Render.mulAlpha(Theme.accent, scrollbarAlpha * 0.8f)), 2);
	}

	// ---- settings page

	private List<Setting<?>> visibleSettings(Module m) {
		List<Setting<?>> out = new ArrayList<Setting<?>>();
		for (Setting<?> s : m.settings) if (s.isVisible()) out.add(s);
		return out;
	}

	private void renderSettings(G ctx, int mx, int my, Module mod) {
		boolean backHover = Render.inside(mx, my, cx - 2, py + 9, 54, 18);
		Render.roundT(ctx, cx - 2, py + 9, 54, 18, c(backHover ? Theme.CARD_HOVER : Theme.CARD));
		ctx.text(L.t("‹ Назад"), cx + 6 - (backHover ? 1 : 0), py + 14, c(Theme.TEXT), false);
		ctx.text(mod.label(), cx + 62, py + 14, c(Theme.TEXT), false);
		if (mod.isToggleable()) {
			mod.anim = timer.approach(mod.anim, mod.isEnabled() ? 1f : 0f, 12f * speed());
			Render.toggle(ctx, cx + cw - 22, py + 12, mod.anim, alpha);
		}
		if (livePreview()) {
			String hint = L.t("живой предпросмотр");
			ctx.text(hint, cx + cw - (mod.isToggleable() ? 30 : 0) - ctx.textWidth(hint), py + 14, c(Theme.accent), false);
		}

		List<Setting<?>> settings = visibleSettings(mod);
		int extraRows = (mod.hasKey() ? 1 : 0) + (mod instanceof HudModule ? 1 : 0) + 1;
		int contentH = 16 + (settings.size() + extraRows) * (ROW_H + 4);
		maxScroll = Math.max(0, contentH - ch);
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));

		ctx.scissor(cx - 4, cy, cx + cw + 4, cy + ch);
		int y = cy - Math.round(scroll);
		ctx.text(ctx.trim(mod.info(), cw - 4), cx + 2, y + 2, c(Theme.SUBTEXT), false);
		y += 16;
		int i = 0;
		for (Setting<?> s : settings) {
			float local = Render.easeOut((pageTime - i * 0.025f) * 5f);
			float saved = alpha;
			alpha *= local;
			renderSettingRow(ctx, mx, my, s, y + Math.round((1f - local) * 6f));
			alpha = saved;
			y += ROW_H + 4;
			i++;
		}
		if (mod.hasKey()) {
			boolean waiting = bindingKey == mod;
			String keyText = waiting ? L.t("Нажмите клавишу…") : mod.key < 0 ? L.t("Нет") : Sf.platform.keyName(mod.key);
			y = buttonRow(ctx, mx, my, y, L.t("Клавиша"), keyText, waiting);
		}
		if (mod instanceof HudModule) y = buttonRow(ctx, mx, my, y, L.t("Позиция на экране"), L.t("Сбросить"), false);
		buttonRow(ctx, mx, my, y, L.t("Все настройки модуля"), L.t("По умолчанию"), false);
		ctx.noScissor();
		renderScrollbar(ctx, mx, my);
	}

	private int buttonRow(G ctx, int mx, int my, int y, String label, String button, boolean highlight) {
		Render.roundT(ctx, cx, y, cw, ROW_H, c(Theme.CARD));
		ctx.text(label, cx + 8, y + 8, c(Theme.TEXT), false);
		int bw = ctx.textWidth(button) + 14;
		int bx = cx + cw - 6 - bw;
		boolean h = highlight || Render.inside(mx, my, bx, y + 4, bw, ROW_H - 8);
		Render.round(ctx, bx, y + 4, bw, ROW_H - 8, c(h ? Theme.accent : Theme.LINE), Math.min(Theme.radius, 2));
		ctx.text(button, bx + 7, y + 8, c(Theme.TEXT), false);
		return y + ROW_H + 4;
	}

	private void renderSettingRow(G ctx, int mx, int my, Setting<?> s, int y) {
		boolean rowHover = Render.inside(mx, my, cx, y, cw, ROW_H);
		Render.roundT(ctx, cx, y, cw, ROW_H, c(rowHover ? Theme.CARD_HOVER : Theme.CARD));
		ctx.text(s.label(), cx + 8, y + 8, c(Theme.TEXT), false);
		int right = cx + cw - 8;
		if (s instanceof BoolSetting) {
			BoolSetting b = (BoolSetting) s;
			b.anim = timer.approach(b.anim, b.on() ? 1f : 0f, 12f * speed());
			Render.toggle(ctx, right - 22, y + 6, b.anim, alpha);
		} else if (s instanceof SliderSetting) {
			SliderSetting sl = (SliderSetting) s;
			int tw = 110, tx = right - 46 - tw;
			int ty = y + ROW_H / 2 - 1;
			Render.round(ctx, tx, ty - 1, tw, 4, c(Theme.SWITCH_OFF), 2);
			int fill = (int) Math.round(tw * sl.fraction());
			if (fill > 0) Render.round(ctx, tx, ty - 1, Math.max(4, fill), 4, c(Theme.accent), 2);
			boolean active = dragging == sl || Render.inside(mx, my, tx - 6, y, tw + 12, ROW_H);
			int kw = active ? 10 : 8;
			Render.round(ctx, tx + fill - kw / 2, ty - (active ? 5 : 4), kw, active ? 12 : 10, c(0xFFFFFFFF), 4);
			String v = sl.display();
			ctx.text(v, right - ctx.textWidth(v), y + 8, c(active ? Theme.TEXT : Theme.SUBTEXT), false);
		} else if (s instanceof ColorSetting) {
			ColorSetting col = (ColorSetting) s;
			int[] pal = col.palette;
			int x = right - pal.length * 13 + 3;
			for (int p : pal) {
				boolean sel = (p | 0xFF000000) == col.argb();
				boolean h = Render.inside(mx, my, x - 1, y + 6, 12, 12);
				int sz = h || sel ? 12 : 10;
				Render.round(ctx, x + 5 - sz / 2, y + 12 - sz / 2, sz, sz, c(p), 4);
				if (sel) Render.roundOutline(ctx, x + 5 - sz / 2 - 1, y + 12 - sz / 2 - 1, sz + 2, sz + 2, c(0xFFFFFFFF), 4);
				x += 13;
			}
		} else if (s instanceof ModeSetting) {
			ModeSetting md = (ModeSetting) s;
			String v = md.mode();
			int bw = Math.max(96, ctx.textWidth(v) + 34);
			int bx = right - bw;
			boolean hl = Render.inside(mx, my, bx, y + 4, bw / 2, ROW_H - 8);
			boolean hr = Render.inside(mx, my, bx + bw / 2, y + 4, bw / 2, ROW_H - 8);
			Render.round(ctx, bx, y + 4, bw, ROW_H - 8, c(hl || hr ? Theme.CARD_HOVER : Theme.LINE), Math.min(Theme.radius, 2));
			ctx.text("‹", bx + 6, y + 8, c(hl ? Theme.accent : Theme.MUTED), false);
			ctx.text("›", bx + bw - 10, y + 8, c(hr ? Theme.accent : Theme.MUTED), false);
			ctx.centered(v, bx + bw / 2, y + 8, c(Theme.TEXT));
		} else if (s instanceof ActionSetting) {
			ActionSetting act = (ActionSetting) s;
			int bw = ctx.textWidth(L.t(act.button)) + 14;
			int bx = right + 2 - bw;
			boolean h = Render.inside(mx, my, bx, y + 4, bw, ROW_H - 8);
			Render.round(ctx, bx, y + 4, bw, ROW_H - 8, c(h ? Theme.accent : Theme.LINE), Math.min(Theme.radius, 2));
			ctx.text(L.t(act.button), bx + 7, y + 8, c(Theme.TEXT), false);
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(double rawX, double rawY, int button) {
		if (closing) return true;
		double mx = vx(rawX), my = vy(rawY);
		if (page == null && search.mouseClicked(mx, my)) return true;
		search.focused = false;
		if (!Render.inside(mx, my, px, py, pw, ph)) return false;
		if (clickSidebar(mx, my)) return true;
		if (page == null) return clickGrid(mx, my, button);
		return clickSettings(mx, my, button, page);
	}

	private boolean clickSidebar(double mx, double my) {
		if (Render.inside(mx, my, px + SIDEBAR - 32, py + 28, 24, 12)) {
			ui.language.set(L.english() ? 1 : 2);
			click(true);
			Config.save();
			return true;
		}
		int sx = px + 8, sy = py + 44, sw = SIDEBAR - 16;
		if (Render.inside(mx, my, sx, sy, sw, 16)) {
			boolean smooth = mx >= sx + sw / 2.0;
			if (ui.smoothShapes.on() != smooth) {
				ui.smoothShapes.set(smooth);
				Theme.update();
				click(true);
			}
			return true;
		}
		for (int i = 0; i <= LISTED.length + 1; i++) {
			if (i >= 1 && i <= LISTED.length && !hasModules(LISTED[i - 1])) continue;
			int y = itemY(i);
			if (!Render.inside(mx, my, px + 8, y, SIDEBAR - 16, 20)) continue;
			click(true);
			if (i == LISTED.length + 1) {
				setPage(category, ui, 1);
			} else {
				Category target = i == 0 ? null : LISTED[i - 1];
				int from = page != null ? LISTED.length + 2 : category == null ? 0 : indexOf(category) + 1;
				setPage(target, null, i >= from ? 1 : -1);
			}
			return true;
		}
		if (Render.inside(mx, my, px + 8, py + ph - 30, SIDEBAR - 16, 20)) {
			click(true);
			Config.save();
			Sf.platform.openScreen(new HudEditorScreen(this));
			return true;
		}
		return false;
	}

	private boolean clickGrid(double mx, double my, int button) {
		if (!Render.inside(mx, my, cx, cy, cw, ch)) return false;
		List<Module> list = visibleModules();
		int cols = columns(), cardW = cardWidth(), cardH = cardHeight();
		for (int i = 0; i < list.size(); i++) {
			int x = cx + (i % cols) * (cardW + GAP);
			int y = cy + (i / cols) * (cardH + GAP) - Math.round(scroll);
			if (!Render.inside(mx, my, x, y, cardW, cardH)) continue;
			Module mod = list.get(i);
			if (button == 1 || Render.inside(mx, my, x + 5, y + cardH - 17, 20, 13)) {
				click(true);
				setPage(category, mod, 1);
			} else {
				mod.toggle();
				click(mod.isEnabled());
			}
			return true;
		}
		return false;
	}

	private boolean clickSettings(double mx, double my, int button, Module mod) {
		if (Render.inside(mx, my, cx - 2, py + 9, 54, 18)) {
			click(false);
			setPage(category, null, -1);
			return true;
		}
		if (mod.isToggleable() && Render.inside(mx, my, cx + cw - 22, py + 12, 22, 12)) {
			mod.toggle();
			click(mod.isEnabled());
			return true;
		}
		if (!Render.inside(mx, my, cx, cy, cw, ch)) return false;
		int y = cy - Math.round(scroll) + 16;
		int right = cx + cw - 8;
		for (Setting<?> s : visibleSettings(mod)) {
			if (Render.inside(mx, my, cx, y, cw, ROW_H)) {
				if (s instanceof BoolSetting) {
					BoolSetting b = (BoolSetting) s;
					b.toggle();
					click(b.on());
				} else if (s instanceof SliderSetting) {
					SliderSetting sl = (SliderSetting) s;
					int tw = 110, tx = right - 46 - tw;
					if (Render.inside(mx, my, tx - 6, y, tw + 12, ROW_H)) {
						dragging = sl;
						dragX = tx;
						dragW = tw;
						sl.setFraction((mx - tx) / tw);
					}
				} else if (s instanceof ColorSetting) {
					ColorSetting col = (ColorSetting) s;
					int x = right - col.palette.length * 13 + 3;
					for (int p : col.palette) {
						if (Render.inside(mx, my, x - 1, y + 6, 12, 12)) {
							col.set(p);
							click(true);
						}
						x += 13;
					}
				} else if (s instanceof ModeSetting) {
					ModeSetting md = (ModeSetting) s;
					int bw = Math.max(96, dev.starfall.core.gfx.G.width(md.mode()) + 34);
					boolean leftHalf = mx < right - bw / 2.0;
					md.cycle(button == 1 || leftHalf ? -1 : 1);
					click(true);
				} else if (s instanceof ActionSetting) {
					((ActionSetting) s).run();
					click(true);
				}
				return true;
			}
			y += ROW_H + 4;
		}
		if (mod.hasKey()) {
			if (Render.inside(mx, my, cx, y, cw, ROW_H)) {
				bindingKey = bindingKey == mod ? null : mod;
				click(true);
				return true;
			}
			y += ROW_H + 4;
		}
		if (mod instanceof HudModule) {
			if (Render.inside(mx, my, cx, y, cw, ROW_H)) {
				((HudModule) mod).resetPosition();
				click(true);
				return true;
			}
			y += ROW_H + 4;
		}
		if (Render.inside(mx, my, cx, y, cw, ROW_H)) {
			mod.resetToDefaults();
			click(true);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		if (dragging != null) {
			dragging.setFraction((vx(mx) - dragX) / dragW);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(double mx, double my, int button) {
		dragging = null;
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		double mx = vx(mouseX), my = vy(mouseY);
		if (Render.inside(mx, my, cx, cy, cw + 10, ch)) {
			scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) amount * 28));
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(int key) {
		if (closing) return true;
		if (bindingKey != null) {
			if (key == Keys.ESCAPE) {
				bindingKey = null;
			} else {
				bindingKey.key = key == Keys.BACKSPACE || key == Keys.DELETE ? -1 : key;
				bindingKey = null;
				Config.save();
			}
			click(true);
			return true;
		}
		if (search.keyPressed(key)) return true;
		if (key == Keys.ESCAPE && page != null) {
			click(false);
			setPage(category, null, -1);
			return true;
		}
		if (key == Keys.ESCAPE || (!search.focused && key == Keys.RIGHT_SHIFT)) {
			close();
			return true;
		}
		return false;
	}

	@Override
	public boolean charTyped(char ch) {
		return page == null && search.charTyped(ch);
	}
}
