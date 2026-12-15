package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.util.L;
import dev.starfall.core.util.Render;

import java.util.Locale;

/** Shows hidden food saturation: a text element and a golden bar drawn over the vanilla hunger bar. */
public class SaturationModule extends TextHudModule {
	private final BoolSetting overlay = add(new BoolSetting("overlay", "Золотая полоса над голодом", true));
	private final BoolSetting showFood = add(new BoolSetting("food", "Показывать и голод в тексте", true));

	public SaturationModule() {
		super("saturation", "Насыщение", "Скрытое насыщение еды: число и золотая полоса над шкалой голода", true, 0.005f, 0.21f, 70);
	}

	@Override
	protected String text(boolean editor) {
		boolean live = Sf.platform.inWorld();
		float sat = live ? Sf.platform.saturation() : 5.6f;
		int food = live ? Sf.platform.hunger() : 18;
		String s = String.format(Locale.ROOT, L.t("Насыщение %.1f"), sat);
		return showFood.on() ? s + L.t("  |  Голод ") + food : s;
	}

	/** Bar over the hunger icons (right of the hotbar), only in survival/adventure. */
	public void renderOverlay(G ctx) {
		if (!isEnabled() || !overlay.on() || !Sf.platform.inWorld() || !Sf.platform.survivalLike()) return;
		float sat = Math.min(20f, Sf.platform.saturation());
		int right = ctx.width() / 2 + 91;
		int y = ctx.height() - 39 - 3;
		int width = 81;
		ctx.fill(right - width, y, right, y + 2, 0x80000000);
		int w = Math.round(width * sat / 20f);
		if (w > 0) ctx.fill(right - w, y, right, y + 2, Render.lerpColor(0xFFFFB627, 0xFFFFE27A, (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0))));
	}
}
