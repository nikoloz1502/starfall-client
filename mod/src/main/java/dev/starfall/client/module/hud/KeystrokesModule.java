package dev.starfall.client.module.hud;

import dev.starfall.client.util.L;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.util.ClickCounter;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.Render;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;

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
	public void draw(DrawContext ctx, boolean editor) {
		timer.tick();
		GameOptions o = mc().options;
		int y = 0;
		key(ctx, 0, label(o.forwardKey), K + GAP, y, K, K, o.forwardKey.isPressed());
		y += K + GAP;
		key(ctx, 1, label(o.leftKey), 0, y, K, K, o.leftKey.isPressed());
		key(ctx, 2, label(o.backKey), K + GAP, y, K, K, o.backKey.isPressed());
		key(ctx, 3, label(o.rightKey), (K + GAP) * 2, y, K, K, o.rightKey.isPressed());
		y += K + GAP;
		if (mouse.on()) {
			int mw = (W - GAP) / 2;
			key(ctx, 4, cps.on() ? ClickCounter.left() + " CPS" : L.t("ЛКМ"), 0, y, mw, K, o.attackKey.isPressed());
			key(ctx, 5, cps.on() ? ClickCounter.right() + " CPS" : L.t("ПКМ"), mw + GAP, y, W - mw - GAP, K, o.useKey.isPressed());
			y += K + GAP;
		}
		if (space.on()) {
			key(ctx, 6, null, 0, y, W, 12, o.jumpKey.isPressed());
		}
	}

	private void key(DrawContext ctx, int idx, String label, int x, int y, int w, int h, boolean pressed) {
		anim[idx] = timer.approach(anim[idx], pressed ? 1f : 0f, 18f);
		float t = anim[idx];
		int idle = background.on() ? bgColor() : 0x00000000;
		boolean themed = themed();
		if (themed && dev.starfall.client.util.Theme.glass && dev.starfall.client.util.Theme.smooth && background.on()) {
			dev.starfall.client.util.Smooth.liquidGlass(ctx, x, y, w, h, Math.min(5, h / 2f), Math.min(1f, bgOpacity.getFloat() / 40f), dev.starfall.client.util.Theme.accent);
			idle = 0;
		}
		int pressedBg = themed ? Render.withAlpha(dev.starfall.client.util.Theme.accent, 0xE0) : 0xD0FFFFFF;
		int bg = Render.lerpColor(idle, pressedBg, t);
		if (themed) {
			Render.round(ctx, x, y, w, h, bg, dev.starfall.client.util.Theme.radius);
			int rim = Render.lerpColor(Render.withAlpha(dev.starfall.client.util.Theme.LINE, 110), dev.starfall.client.util.Theme.accent, t);
			Render.roundOutline(ctx, x, y, w, h, rim, dev.starfall.client.util.Theme.radius);
		} else {
			Render.round(ctx, x, y, w, h, bg);
			Render.roundOutline(ctx, x, y, w, h, Render.lerpColor(0x28FFFFFF, 0x90FFFFFF, t));
		}
		int fg = Render.lerpColor(textColor(idx * 0.1f), themed ? 0xFFFFFFFF : 0xFF111111, t);
		if (label == null) {
			int lw = w / 2;
			ctx.fill(x + (w - lw) / 2, y + h / 2, x + (w + lw) / 2, y + h / 2 + 1, fg);
		} else {
			int tw = font().getWidth(label);
			ctx.drawText(font(), label, x + (w - tw) / 2, y + (h - 8) / 2, fg, shadow.on() && t < 0.5f);
		}
	}

	private static String label(KeyBinding binding) {
		String s = binding.getBoundKeyLocalizedText().getString();
		if (s.length() > 3) s = s.substring(0, 3);
		return s.toUpperCase();
	}
}
