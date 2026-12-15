package dev.starfall.client.gui;

import dev.starfall.client.Config;
import dev.starfall.client.hotkeys.Hotkeys;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.combat.PvpLayoutModule;
import dev.starfall.client.setting.KeySetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * PvP layout editor: for each action the key it uses in the game. "как в игре" = the Minecraft binding is used.
 * A key can belong to one action only; Backspace clears, Esc cancels.
 */
public class PvpLayoutScreen extends StarfallWindow {
	private static final int ROW = 22, SIDE = 112, SET_ROW = 20;
	private int capturing = -1;
	private int scroll;
	private TextFieldWidget nameField;

	public PvpLayoutScreen(@Nullable Screen parent) {
		super(parent, "PvP раскладка");
	}

	@Override
	protected int prefWidth() {
		return 540;
	}

	@Override
	protected int prefHeight() {
		return 350;
	}

	/** Right part of the window: the chosen set. The left column lists the sets. */
	private int rx() {
		return contentX() + SIDE + 8;
	}

	private int rw() {
		return contentW() - SIDE - 8;
	}

	@Override
	protected void initContent() {
		PvpLayoutModule m = ModuleManager.PVP_LAYOUT;
		Text caption = Text.literal(L.t("Название сета"));
		nameField = new TextFieldWidget(textRenderer, rx() + 1, contentY() + 1, rw() - 92, 18, caption);
		nameField.setPlaceholder(caption);
		nameField.setMaxLength(PvpLayoutModule.NAME_LENGTH);
		nameField.setText(m.active().name);
		nameField.setChangedListener(m::rename);
		addDrawableChild(nameField);
	}

	private int setY(int i) {
		return contentY() + 14 + i * SET_ROW;
	}

	private int listTop() {
		return contentY() + 58;
	}

	private int listBottom() {
		return contentY() + contentH() - 26;
	}

	private int rowY(int i) {
		return listTop() + i * ROW - scroll;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		PvpLayoutModule m = ModuleManager.PVP_LAYOUT;
		// sets column
		int sx = contentX();
		ctx.drawText(textRenderer, L.t("Сеты"), sx + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a), false);
		java.util.List<PvpLayoutModule.KeySet> sets = m.sets();
		for (int i = 0; i < sets.size(); i++) {
			int y = setY(i);
			boolean on = i == m.activeIndex(), hover = Render.inside(mx, my, sx, y, SIDE, SET_ROW - 3);
			Panels.button(ctx, sx, y, SIDE, SET_ROW - 3, hover || on, true, a);
			String name = textRenderer.trimToWidth(sets.get(i).name, SIDE - 16);
			ctx.drawText(textRenderer, (on ? "✔ " : "") + name, sx + 5, y + 5, Render.mulAlpha(on ? Theme.accent : Theme.TEXT, a), false);
		}
		if (sets.size() < PvpLayoutModule.MAX_SETS)
			Panels.labeledButton(ctx, textRenderer, L.t("+ Новый сет"), sx, setY(sets.size()), SIDE, SET_ROW - 3, mx, my, a);
		ctx.fill(sx + SIDE + 3, contentY(), sx + SIDE + 4, contentY() + contentH(), Render.mulAlpha(Theme.LINE, a));

		int x = rx(), w = rw();
		if (sets.size() > 1) Panels.labeledButton(ctx, textRenderer, L.t("Удалить сет"), x + w - 86, contentY() + 1, 86, 18, mx, my, a);
		ctx.drawText(textRenderer, L.t("В бою клавиши делают то, что указано справа. В инвентаре и меню — как в Minecraft"), x + 2, contentY() + 24, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, L.t("(F — в левую руку, Q — выбросить, цифры — в слот). Backspace — сбросить клавишу."), x + 2, contentY() + 35, Render.mulAlpha(Theme.MUTED, a), false);
		ctx.drawText(textRenderer, L.t("Действие"), x + 6, contentY() + 47, Render.mulAlpha(Theme.SUBTEXT, a), false);
		ctx.drawText(textRenderer, L.t("Клавиша в бою"), x + w - 150, contentY() + 47, Render.mulAlpha(Theme.SUBTEXT, a), false);

		ctx.enableScissor(x, listTop(), x + w, listBottom());
		for (int i = 0; i < PvpLayoutModule.COUNT; i++) {
			int y = rowY(i);
			if (y + ROW < listTop() || y > listBottom()) continue;
			Render.roundT(ctx, x, y, w, ROW - 3, Render.mulAlpha(Theme.CARD, a));
			String name = PvpLayoutModule.actionName(i);
			KeyBinding vanilla = PvpLayoutModule.binding(client, i);
			if (vanilla != null) name += "  §7(" + L.t("в игре") + ": " + vanilla.getBoundKeyLocalizedText().getString() + ")";
			ctx.drawText(textRenderer, name, x + 6, y + 6, Render.mulAlpha(i == PvpLayoutModule.TOTEM ? Theme.accent : Theme.TEXT, a), false);
			KeySetting k = m.keys[i];
			boolean hover = Render.inside(mx, my, x + w - 154, y + 2, 126, 15);
			Panels.button(ctx, x + w - 154, y + 2, 126, 15, hover || capturing == i, true, a);
			String label = capturing == i ? L.t("Нажмите клавишу…") : k.assigned() ? Hotkeys.keyName(k.get()) : L.t("как в игре");
			ctx.drawCenteredTextWithShadow(textRenderer, label, x + w - 91, y + 6,
				Render.mulAlpha(capturing == i ? Theme.accent : k.assigned() ? Theme.TEXT : Theme.MUTED, a));
			boolean dh = Render.inside(mx, my, x + w - 22, y + 2, 18, 15);
			if (k.assigned()) {
				Panels.button(ctx, x + w - 22, y + 2, 18, 15, dh, true, a);
				ctx.drawCenteredTextWithShadow(textRenderer, "×", x + w - 13, y + 6, Render.mulAlpha(dh ? 0xFFFF5B6E : Theme.SUBTEXT, a));
			}
		}
		ctx.disableScissor();

		int by = contentY() + contentH() - 20;
		Panels.labeledButton(ctx, textRenderer, L.t(m.isEnabled() ? "Раскладка: вкл." : "Раскладка: выкл."), x, by, 120, 18, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Сбросить всё"), x + 126, by, 100, 18, mx, my, a);
		ctx.drawText(textRenderer, textRenderer.trimToWidth(L.t("Тотем: одно нажатие, один тотем из инвентаря"), w - 232), x + 232, by + 5, Render.mulAlpha(Theme.MUTED, a), false);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		PvpLayoutModule m = ModuleManager.PVP_LAYOUT;
		double mx = click.x(), my = click.y();
		int sx = contentX();
		int count = m.sets().size();
		for (int i = 0; i < count; i++) {
			if (Render.inside(mx, my, sx, setY(i), SIDE, SET_ROW - 3)) {
				click();
				m.select(i);
				afterSetChange();
				return true;
			}
		}
		if (count < PvpLayoutModule.MAX_SETS && Render.inside(mx, my, sx, setY(count), SIDE, SET_ROW - 3)) {
			click();
			m.addSet();
			afterSetChange();
			setFocused(nameField);
			nameField.setFocused(true);
			return true;
		}
		int x = rx(), w = rw();
		if (count > 1 && Render.inside(mx, my, x + w - 86, contentY() + 1, 86, 18)) {
			click();
			m.deleteActive();
			afterSetChange();
			return true;
		}
		int by = contentY() + contentH() - 20;
		if (Render.inside(mx, my, x, by, 120, 18)) {
			click();
			m.toggle();
			Config.save();
			return true;
		}
		if (Render.inside(mx, my, x + 126, by, 100, 18)) {
			click();
			for (KeySetting k : m.keys) k.set(-1);
			capturing = -1;
			Config.save();
			return true;
		}
		if (my < listTop() || my > listBottom()) return false;
		for (int i = 0; i < PvpLayoutModule.COUNT; i++) {
			int y = rowY(i);
			if (Render.inside(mx, my, x + w - 154, y + 2, 126, 15)) {
				click();
				capturing = capturing == i ? -1 : i;
				return true;
			}
			if (m.keys[i].assigned() && Render.inside(mx, my, x + w - 22, y + 2, 18, 15)) {
				click();
				m.keys[i].set(-1);
				Config.save();
				return true;
			}
		}
		return false;
	}

	private void afterSetChange() {
		capturing = -1;
		scroll = 0;
		nameField.setText(ModuleManager.PVP_LAYOUT.active().name);
		setFocused(null);
		nameField.setFocused(false);
		Config.save();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
		int max = Math.max(0, PvpLayoutModule.COUNT * ROW - (listBottom() - listTop()));
		scroll = Math.max(0, Math.min(max, scroll - (int) (v * 20)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (capturing >= 0) {
			PvpLayoutModule m = ModuleManager.PVP_LAYOUT;
			int k = input.key();
			if (k == GLFW.GLFW_KEY_BACKSPACE || k == GLFW.GLFW_KEY_DELETE) m.keys[capturing].set(-1);
			else if (k != GLFW.GLFW_KEY_ESCAPE) {
				for (KeySetting other : m.keys) if (other.get() == k) other.set(-1); // one key — one action
				m.keys[capturing].set(k);
			}
			capturing = -1;
			Config.save();
			return true;
		}
		return super.keyPressed(input);
	}
}
