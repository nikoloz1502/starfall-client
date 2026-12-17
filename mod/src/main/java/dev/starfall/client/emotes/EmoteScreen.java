package dev.starfall.client.emotes;

import dev.starfall.client.gui.Panels;
import dev.starfall.client.gui.StarfallWindow;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Sleek Liquid-Glass Emote Selector (opened with B or from the Starfall menu).
 * Supports 1-click selection or number keys 1..8, plus instant stop (0 / Stop button).
 */
public class EmoteScreen extends StarfallWindow {
	private final float[] hover = new float[Emotes.ALL.size()];
	private final FrameTimer anim = new FrameTimer();
	private float elapsed;

	public EmoteScreen(@Nullable Screen parent) {
		super(parent, "Эмоции Starfall");
	}

	@Override
	protected int prefWidth() {
		return 460;
	}

	@Override
	protected int prefHeight() {
		return 264;
	}

	private int cardW() {
		return (contentW() - 24) / 4;
	}

	private int cardH() {
		return (contentH() - 40) / 2;
	}

	private int cardX(int i) {
		return contentX() + (i % 4) * (cardW() + 8);
	}

	private int cardY(int i) {
		return contentY() + 18 + (i / 4) * (cardH() + 8);
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		anim.tick();
		elapsed += anim.delta();

		Emotes.Def active = Emotes.currentLocal();
		String status = active != null
			? L.t("Активна: ") + L.t(active.name()) + L.t("  ·  Видно всем игрокам Starfall")
			: L.t("Выбери эмоцию (клавиши 1–8)  ·  Видно всем игрокам Starfall");
		ctx.drawTextWithShadow(textRenderer, status, contentX() + 2, contentY() + 2, Render.mulAlpha(Theme.SUBTEXT, a));

		int stopW = 86;
		int stopX = contentX() + contentW() - stopW;
		int stopY = contentY() - 2;
		if (active != null) {
			Panels.labeledButton(ctx, textRenderer, L.t("Остановить"), stopX, stopY, stopW, 15, mx, my, a);
		}

		for (int i = 0; i < Emotes.ALL.size(); i++) {
			Emotes.Def d = Emotes.ALL.get(i);
			float in = Render.easeOut((elapsed - i * 0.035f) * 4.8f) * a;
			int x = cardX(i), y = cardY(i) + Math.round((1f - in) * 8f), w = cardW(), h = cardH();
			boolean hv = Render.inside(mx, my, x, y, w, h);
			boolean isOn = active == d;
			hover[i] = anim.approach(hover[i], (hv || isOn) ? 1f : 0f, 14f);

			if (Theme.glow && (hover[i] > 0.02f || isOn)) {
				Render.glow(ctx, x, y, w, h, Theme.accent, (isOn ? 0.72f : hover[i] * 0.55f) * in);
			}
			int bg = isOn
				? Render.lerpColor(Theme.CARD_HOVER, Theme.accent, 0.24f)
				: Render.lerpColor(Theme.CARD, Theme.CARD_HOVER, hover[i]);
			Render.roundT(ctx, x, y, w, h, Render.mulAlpha(bg, in));
			if (isOn) {
				Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, in), Theme.radius);
			}

			// Shortcut number pill in top-left
			String keyStr = String.valueOf(i + 1);
			Render.round(ctx, x + 5, y + 5, 13, 12, Render.mulAlpha(isOn ? Theme.accent : 0x701B2230, in), 3);
			ctx.drawCenteredTextWithShadow(textRenderer, keyStr, x + 11, y + 7, Render.mulAlpha(isOn ? 0xFFFFFFFF : Theme.MUTED, in));

			// Expressive glyph icon
			var m = ctx.getMatrices();
			m.pushMatrix();
			float sc = 1.85f + hover[i] * 0.28f;
			m.translate(x + w / 2f, y + h * 0.34f - hover[i] * 2f);
			m.scale(sc, sc);
			ctx.drawCenteredTextWithShadow(textRenderer, d.icon(), 0, -4, Render.mulAlpha(isOn ? 0xFFFFFFFF : Theme.accent, in));
			m.popMatrix();

			ctx.drawCenteredTextWithShadow(textRenderer, L.t(d.name()), x + w / 2, y + h - 28, Render.mulAlpha(Theme.TEXT, in));
			String sub = d.loop() ? L.t("Зациклена") : L.t("Разовая");
			ctx.drawCenteredTextWithShadow(textRenderer, sub, x + w / 2, y + h - 15, Render.mulAlpha(isOn ? Theme.accent : Theme.MUTED, in));
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		int stopW = 86;
		int stopX = contentX() + contentW() - stopW;
		int stopY = contentY() - 2;
		if (Emotes.currentLocal() != null && Render.inside(click.x(), click.y(), stopX, stopY, stopW, 15)) {
			click();
			Emotes.stop();
			close();
			return true;
		}
		for (int i = 0; i < Emotes.ALL.size(); i++) {
			if (Render.inside(click.x(), click.y(), cardX(i), cardY(i), cardW(), cardH())) {
				click();
				Emotes.play(Emotes.ALL.get(i).id());
				close();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		int k = input.key();
		if (k >= GLFW.GLFW_KEY_1 && k <= GLFW.GLFW_KEY_8) {
			int idx = k - GLFW.GLFW_KEY_1;
			if (idx < Emotes.ALL.size()) {
				click();
				Emotes.play(Emotes.ALL.get(idx).id());
				close();
				return true;
			}
		} else if (k == GLFW.GLFW_KEY_0 || k == GLFW.GLFW_KEY_BACKSPACE) {
			click();
			Emotes.stop();
			close();
			return true;
		}
		return super.keyPressed(input);
	}
}
