package dev.starfall.client.module.hud;

import dev.starfall.client.util.L;
import dev.starfall.client.module.TextHudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.util.Render;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.world.GameMode;

import java.util.Locale;

/** Shows hidden food saturation: a text element and a golden bar drawn over the vanilla hunger bar. */
public class SaturationModule extends TextHudModule {
	private final BoolSetting overlay = add(new BoolSetting("overlay", "Золотая полоса над голодом", true));
	private final BoolSetting showFood = add(new BoolSetting("food", "Показывать и голод в тексте", true));

	public SaturationModule() {
		super("saturation", "Насыщение", "Скрытое насыщение еды: число и золотая полоса над шкалой голода", true, 0.005f, 0.21f, 70);
	}

	private HungerManager hunger() {
		return mc().player != null ? mc().player.getHungerManager() : null;
	}

	@Override
	protected String text(boolean editor) {
		HungerManager h = hunger();
		float sat = h != null ? h.getSaturationLevel() : 5.6f;
		int food = h != null ? h.getFoodLevel() : 18;
		String s = String.format(Locale.ROOT, L.t("Насыщение %.1f"), sat);
		return showFood.on() ? s + L.t("  |  Голод ") + food : s;
	}

	/** Bar over the hunger icons (right of the hotbar), only in survival/adventure. */
	public void renderOverlay(DrawContext ctx) {
		if (!isEnabled() || !overlay.on() || mc().player == null || mc().interactionManager == null) return;
		if (dev.starfall.client.gui.HotbarTheme.active()) return; // shown inside the Starfall food bar
		GameMode mode = mc().interactionManager.getCurrentGameMode();
		if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) return;
		HungerManager h = hunger();
		float sat = Math.min(20f, h.getSaturationLevel());
		int right = ctx.getScaledWindowWidth() / 2 + 91;
		int y = ctx.getScaledWindowHeight() - 39 - 3;
		int width = 81;
		ctx.fill(right - width, y, right, y + 2, 0x80000000);
		int w = Math.round(width * sat / 20f);
		if (w > 0) ctx.fill(right - w, y, right, y + 2, Render.lerpColor(0xFFFFB627, 0xFFFFE27A, (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0))));
	}
}
