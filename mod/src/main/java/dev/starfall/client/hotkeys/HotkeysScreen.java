package dev.starfall.client.hotkeys;

import dev.starfall.client.util.L;
import dev.starfall.client.Config;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.module.Module;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Edit hotkeys: key, what it does and the message/command or module. */
public class HotkeysScreen extends StarfallWindow {
	private static final int ROW = 26;
	@Nullable
	private Hotkeys.Hotkey capturing;
	private final List<TextFieldWidget> fields = new ArrayList<>();
	private int scroll;

	public HotkeysScreen(@Nullable Screen parent) {
		super(parent, "Горячие клавиши");
	}

	@Override
	protected int prefWidth() {
		return 460;
	}

	@Override
	protected int prefHeight() {
		return 300;
	}

	private int rowY(int i) {
		return contentY() + 22 + i * ROW - scroll;
	}

	@Override
	protected void initContent() {
		fields.clear();
		List<Hotkeys.Hotkey> list = Hotkeys.all();
		for (int i = 0; i < list.size(); i++) {
			Hotkeys.Hotkey h = list.get(i);
			if (h.action != 0) {
				fields.add(null);
				continue;
			}
			int y = rowY(i);
			TextFieldWidget f = new TextFieldWidget(textRenderer, contentX() + 222, y + 3, contentW() - 250, 16, Text.literal(L.t("Команда")));
			f.setMaxLength(256);
			f.setText(h.value);
			f.setPlaceholder(Text.literal(L.t("/команда или сообщение")));
			f.setChangedListener(v -> h.value = v);
			f.visible = y >= contentY() + 18 && y + ROW <= contentY() + contentH();
			addDrawableChild(f);
			fields.add(f);
		}
	}

	private void rebuild() {
		Config.save();
		clearAndInit();
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int x = contentX(), w = contentW();
		ctx.drawText(textRenderer, L.t("Клавиша"), x + 4, contentY() + 4, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, L.t("Действие"), x + 92, contentY() + 4, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, L.t("Значение"), x + 222, contentY() + 4, Render.mulAlpha(Theme.MUTED, a), false);
		List<Hotkeys.Hotkey> list = Hotkeys.all();
		ctx.enableScissor(x, contentY() + 18, x + w, contentY() + contentH() - 24);
		for (int i = 0; i < list.size(); i++) {
			Hotkeys.Hotkey h = list.get(i);
			int y = rowY(i);
			Render.roundT(ctx, x, y, w, ROW - 4, Render.mulAlpha(Theme.CARD, a));
			String key = capturing == h ? L.t("Нажмите...") : Hotkeys.keyName(h.key);
			Panels.button(ctx, x + 4, y + 3, 82, 16, Render.inside(mx, my, x + 4, y + 3, 82, 16) || capturing == h, true, a);
			ctx.drawCenteredTextWithShadow(textRenderer, key, x + 45, y + 7, Render.mulAlpha(capturing == h ? Theme.accent : Theme.TEXT, a));
			Panels.button(ctx, x + 92, y + 3, 124, 16, Render.inside(mx, my, x + 92, y + 3, 124, 16), true, a);
			ctx.drawCenteredTextWithShadow(textRenderer, L.t(Hotkeys.ACTIONS[h.action]), x + 154, y + 7, Render.mulAlpha(Theme.TEXT, a));
			if (h.action == 1) {
				Panels.button(ctx, x + 222, y + 3, w - 250, 16, Render.inside(mx, my, x + 222, y + 3, w - 250, 16), true, a);
				ctx.drawCenteredTextWithShadow(textRenderer, "‹ " + h.describe() + " ›", x + 222 + (w - 250) / 2, y + 7, Render.mulAlpha(Theme.TEXT, a));
			} else if (h.action != 0) {
				ctx.drawText(textRenderer, L.t("без значения"), x + 226, y + 7, Render.mulAlpha(Theme.MUTED, a), false);
			}
			boolean dh = Render.inside(mx, my, x + w - 22, y + 3, 18, 16);
			Panels.button(ctx, x + w - 22, y + 3, 18, 16, dh, true, a);
			ctx.drawCenteredTextWithShadow(textRenderer, "×", x + w - 13, y + 7, Render.mulAlpha(dh ? 0xFFFF5B6E : Theme.SUBTEXT, a));
		}
		ctx.disableScissor();
		if (list.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, L.t("Пока нет горячих клавиш — нажмите «Добавить»"), x + w / 2, contentY() + 50, Render.mulAlpha(Theme.MUTED, a));
		int by = contentY() + contentH() - 20;
		Panels.labeledButton(ctx, textRenderer, L.t("+ Добавить"), x, by, 100, 18, mx, my, a);
		ctx.drawText(textRenderer, L.t("Клавиши работают в игре, когда не открыто меню"), x + 110, by + 5, Render.mulAlpha(Theme.MUTED, a), false);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), w = contentW();
		if (Render.inside(mx, my, x, contentY() + contentH() - 20, 100, 18)) {
			click();
			Hotkeys.add();
			rebuild();
			return true;
		}
		List<Hotkeys.Hotkey> list = Hotkeys.all();
		for (int i = 0; i < list.size(); i++) {
			Hotkeys.Hotkey h = list.get(i);
			int y = rowY(i);
			if (y < contentY() + 18 || y > contentY() + contentH() - 24) continue;
			if (Render.inside(mx, my, x + 4, y + 3, 82, 16)) {
				click();
				capturing = h;
				return true;
			}
			if (Render.inside(mx, my, x + 92, y + 3, 124, 16)) {
				click();
				h.action = Math.floorMod(h.action + (click.button() == 1 ? -1 : 1), Hotkeys.ACTIONS.length);
				h.value = h.action == 1 ? ModuleManager.ZOOM.id : "";
				rebuild();
				return true;
			}
			if (h.action == 1 && Render.inside(mx, my, x + 222, y + 3, w - 250, 16)) {
				click();
				List<Module> toggleable = ModuleManager.all().stream().filter(Module::isToggleable).toList();
				int idx = toggleable.indexOf(Hotkeys.moduleById(h.value));
				int next = Math.floorMod(idx + (click.button() == 1 ? -1 : 1), toggleable.size());
				h.value = toggleable.get(next).id;
				return true;
			}
			if (Render.inside(mx, my, x + w - 22, y + 3, 18, 16)) {
				click();
				list.remove(i);
				rebuild();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		int max = Math.max(0, Hotkeys.all().size() * ROW - (contentH() - 46));
		scroll = Math.max(0, Math.min(max, scroll - (int) (v * 20)));
		clearAndInit();
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (capturing != null) {
			int k = input.key();
			if (k == GLFW.GLFW_KEY_BACKSPACE || k == GLFW.GLFW_KEY_DELETE) capturing.key = -1;
			else if (k != GLFW.GLFW_KEY_ESCAPE) capturing.key = k;
			capturing = null;
			Config.save();
			return true;
		}
		return super.keyPressed(input);
	}
}
