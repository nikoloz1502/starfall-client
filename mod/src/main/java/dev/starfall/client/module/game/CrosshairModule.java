package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.GameMode;

public class CrosshairModule extends Module {
	private final ModeSetting style = add(new ModeSetting("style", "Стиль", 0, "Крест", "Крест + точка", "Точка", "Круг", "Буква T"));
	private final ColorSetting color = add(new ColorSetting("color", "Цвет", 0xFF5BE37D));
	private final SliderSetting size = add(new SliderSetting("size", "Длина линий", 1, 12, 1, 5));
	private final SliderSetting gap = add(new SliderSetting("gap", "Отступ от центра", 0, 8, 1, 2));
	private final SliderSetting thickness = add(new SliderSetting("thickness", "Толщина", 1, 3, 1, 1));
	private final BoolSetting outline = add(new BoolSetting("outline", "Обводка", true));

	public CrosshairModule() {
		super("crosshair", "Прицел", "Свой прицел вместо стандартного: стиль, цвет и размер", Category.VISUAL, false);
	}

	public boolean shouldDraw(MinecraftClient mc) {
		if (mc.options.hudHidden || !mc.options.getPerspective().isFirstPerson()) return false;
		return mc.interactionManager == null || mc.interactionManager.getCurrentGameMode() != GameMode.SPECTATOR;
	}

	public void render(DrawContext ctx) {
		int cx = ctx.getScaledWindowWidth() / 2;
		int cy = ctx.getScaledWindowHeight() / 2;
		if (outline.on()) shape(ctx, cx, cy, 0xC0000000, 1);
		shape(ctx, cx, cy, color.argb(), 0);
	}

	/** Draw the crosshair shape centred on pixel (cx, cy); grow widens every part for the outline. */
	private void shape(DrawContext ctx, int cx, int cy, int c, int grow) {
		int t = thickness.getInt();
		int s = size.getInt();
		int g = gap.getInt();
		int lo = -(t - 1) / 2 - grow;
		int hi = t / 2 + 1 + grow;
		switch (style.get()) {
			case 0, 1, 4 -> {
				// left / right
				ctx.fill(cx - g - s - grow, cy + lo, cx - g + grow, cy + hi, c);
				ctx.fill(cx + 1 + g - grow, cy + lo, cx + 1 + g + s + grow, cy + hi, c);
				// bottom
				ctx.fill(cx + lo, cy + 1 + g - grow, cx + hi, cy + 1 + g + s + grow, c);
				// top (not for T)
				if (style.get() != 4) ctx.fill(cx + lo, cy - g - s - grow, cx + hi, cy - g + grow, c);
				if (style.get() == 1) ctx.fill(cx + lo, cy + lo, cx + hi, cy + hi, c);
			}
			case 2 -> {
				int r = Math.max(1, t) + 1;
				ctx.fill(cx - r / 2 - grow, cy - r / 2 - grow, cx - r / 2 + r + grow, cy - r / 2 + r + grow, c);
			}
			default -> {
				double radius = g + s / 2.0 + 2;
				int steps = (int) Math.max(24, radius * 8);
				for (int i = 0; i < steps; i++) {
					double a = Math.PI * 2 * i / steps;
					int px = cx + (int) Math.round(Math.cos(a) * radius);
					int py = cy + (int) Math.round(Math.sin(a) * radius);
					ctx.fill(px + lo, py + lo, px + hi, py + hi, c);
				}
			}
		}
	}
}
