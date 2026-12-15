package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.util.ClickCounter;
import dev.starfall.core.util.FrameTimer;
import dev.starfall.core.util.L;
import dev.starfall.core.util.Render;
import dev.starfall.core.util.Smooth;
import dev.starfall.core.util.Theme;

public class KeystrokesModule extends HudModule {
	private static final int K = 22, GAP = 2, W = K * 3 + GAP * 2;
	private final BoolSetting mouse = add(new BoolSetting("mouse", "Кнопки мыши", true));
	private final BoolSetting cps = add(new BoolSetting("cps", "CPS на кнопках мыши", true));
	private final BoolSetting space = add(new BoolSetting("space", "Пробел", true));
	private final float[] anim = new float[7];
	private final FrameTimer timer = new FrameTimer();

	public KeystrokesModule() {
		super("keystrokes", "Клавиши", "Показывает нажатия WASD, мыши и пробела", true, 0.86f, 0.62f);
	}

	@Override
	public int getWidth(boolean editor) {
		return W;
	}

	@Override
	public int getHeight(boolean editor) {
		int h = K * 2 + GAP;
		if (mouse.on()) h += GAP + K;
		if (space.on()) h += GAP + 12;
		return h;
	}

	@Override
	public void draw(G ctx, boolean editor) {
		timer.tick();
		int y = 0;
		key(ctx, 0, label("forward"), K + GAP, y, K, K, down("forward"));
		y += K + GAP;
		key(ctx, 1, label("left"), 0, y, K, K, down("left"));
		key(ctx, 2, label("back"), K + GAP, y, K, K, down("back"));
		key(ctx, 3, label("right"), (K + GAP) * 2, y, K, K, down("right"));
		y += K + GAP;
		if (mouse.on()) {
			int mw = (W - GAP) / 2;
			key(ctx, 4, cps.on() ? ClickCounter.left() + " CPS" : L.t("ЛКМ"), 0, y, mw, K, down("attack"));
			key(ctx, 5, cps.on() ? ClickCounter.right() + " CPS" : L.t("ПКМ"), mw + GAP, y, W - mw - GAP, K, down("use"));
			y += K + GAP;
		}
		if (space.on()) key(ctx, 6, null, 0, y, W, 12, down("jump"));
	}

	private static boolean down(String binding) {
		return Sf.platform.bindingDown(binding);
	}

	private void key(G ctx, int idx, String label, int x, int y, int w, int h, boolean pressed) {
		anim[idx] = timer.approach(anim[idx], pressed ? 1f : 0f, 18f);
		float t = anim[idx];
		int idle = background.on() ? bgColor() : 0x00000000;
		boolean themed = themed();
		if (themed && Theme.glass && Theme.smooth && background.on()) {
			Smooth.liquidGlass(ctx, x, y, w, h, Math.min(5, h / 2f), Math.min(1f, bgOpacity.getFloat() / 40f), Theme.accent);
			idle = 0;
		}
		int pressedBg = themed ? Render.withAlpha(Theme.accent, 0xE0) : 0xD0FFFFFF;
		int bg = Render.lerpColor(idle, pressedBg, t);
		if (themed) Render.round(ctx, x, y, w, h, bg, Theme.radius);
		else Render.round(ctx, x, y, w, h, bg);
		int fg = Render.lerpColor(textColor(idx * 0.1f), themed ? 0xFFFFFFFF : 0xFF111111, t);
		if (label == null) {
			int lw = w / 2;
			ctx.fill(x + (w - lw) / 2, y + h / 2, x + (w + lw) / 2, y + h / 2 + 1, fg);
		} else {
			int tw = width(label);
			ctx.text(label, x + (w - tw) / 2, y + (h - 8) / 2, fg, shadow.on() && t < 0.5f);
		}
	}

	private static String label(String binding) {
		String s = Sf.platform.bindingLabel(binding);
		if (s.length() > 3) s = s.substring(0, 3);
		return s.toUpperCase();
	}
}
