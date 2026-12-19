package dev.starfall.client.gui;

import dev.starfall.client.account.AccountSwitcher;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Compact account switcher window for classic vanilla TitleScreen (just type a nickname and press Enter!). */
public class AccountSwitchScreen extends StarfallWindow {
	private TextFieldWidget nickField;
	private String status = "";
	private boolean statusErr = false;

	public AccountSwitchScreen(@Nullable Screen parent) {
		super(parent, L.t("Смена аккаунта"));
	}

	@Override
	protected void init() {
		super.init();
		int x = contentX(), y = contentY(), w = contentW();
		this.nickField = new TextFieldWidget(this.textRenderer, x + 6, y + 32, w - 12, 18, Text.literal(L.t("Никнейм")));
		this.nickField.setMaxLength(16);
		this.nickField.setText(AccountSwitcher.currentName());
		this.nickField.setPlaceholder(Text.literal(L.t("Введите новый ник (3–16 символов)...")));
		this.addDrawableChild(this.nickField);
		this.setFocused(this.nickField);
		this.nickField.setFocused(true);
	}

	private void applyNick() {
		String err = AccountSwitcher.switchToNickname(this.nickField.getText());
		if (err != null) {
			this.status = err;
			this.statusErr = true;
			UiSounds.click(false);
		} else {
			this.status = L.t("Аккаунт изменён на: ") + AccountSwitcher.currentName();
			this.statusErr = false;
			this.close();
		}
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int x = contentX(), y = contentY(), w = contentW();
		ctx.drawText(this.textRenderer, L.t("Текущий аккаунт: ") + AccountSwitcher.currentName(), x + 6, y + 6, Render.mulAlpha(Theme.TEXT, a), false);
		ctx.drawText(this.textRenderer, L.t("Просто введите любой ник и нажмите Enter:"), x + 6, y + 19, Render.mulAlpha(Theme.SUBTEXT, a), false);

		int by = y + 58;
		int btnW = AccountSwitcher.hasOriginalDifferent() ? (w - 18) / 2 : (w - 12);
		Panels.labeledButton(ctx, this.textRenderer, "✓ " + L.t("Сменить аккаунт"), x + 6, by, btnW, 20, mx, my, a);
		if (AccountSwitcher.hasOriginalDifferent()) {
			Panels.labeledButton(ctx, this.textRenderer, "↩ " + AccountSwitcher.originalName(), x + 12 + btnW, by, btnW, 20, mx, my, a);
		}

		if (!this.status.isEmpty()) {
			ctx.drawText(this.textRenderer, this.status, x + 6, by + 26, Render.mulAlpha(this.statusErr ? 0xFFFF6B7A : 0xFF66F290, a), false);
		}

		List<String> rec = AccountSwitcher.recent();
		if (!rec.isEmpty()) {
			int ry = by + 44;
			ctx.drawText(this.textRenderer, L.t("Недавние ники:"), x + 6, ry, Render.mulAlpha(Theme.MUTED, a), false);
			int cx = x + 6;
			int cy = ry + 13;
			for (String n : rec) {
				int cw = this.textRenderer.getWidth(n) + 14;
				if (cx + cw > x + w - 6) {
					cx = x + 6;
					cy += 21;
				}
				Panels.labeledButton(ctx, this.textRenderer, n, cx, cy, cw, 17, mx, my, a);
				cx += cw + 5;
			}
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), y = contentY(), w = contentW();
		int by = y + 58;
		int btnW = AccountSwitcher.hasOriginalDifferent() ? (w - 18) / 2 : (w - 12);

		if (Render.inside(mx, my, x + 6, by, btnW, 20)) {
			applyNick();
			return true;
		}
		if (AccountSwitcher.hasOriginalDifferent() && Render.inside(mx, my, x + 12 + btnW, by, btnW, 20)) {
			AccountSwitcher.restoreOriginal();
			this.close();
			return true;
		}

		List<String> rec = AccountSwitcher.recent();
		if (!rec.isEmpty()) {
			int cx = x + 6;
			int cy = by + 57;
			for (String n : rec) {
				int cw = this.textRenderer.getWidth(n) + 14;
				if (cx + cw > x + w - 6) {
					cx = x + 6;
					cy += 21;
				}
				if (Render.inside(mx, my, cx, cy, cw, 17)) {
					this.nickField.setText(n);
					applyNick();
					return true;
				}
				cx += cw + 5;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
			applyNick();
			return true;
		}
		return super.keyPressed(input);
	}
}
