package dev.starfall.client.module.combat;

import dev.starfall.client.mixin.OverlayTextureAccessor;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;

/**
 * Colour of the flash mobs and players get when they take damage (vanilla: semi-transparent red).
 * Works by repainting the "hurt" half of the game's 16×16 entity overlay texture.
 */
public class HitColorModule extends Module {
	private static final int VANILLA = 0xB2FF0000;
	private static final int[] PALETTE = {0xFFFF0000, 0xFFFF5B6E, 0xFFFF9A4D, 0xFFFFD25B, 0xFF5BE37D, 0xFF4FD1C5, 0xFF5B8CFF, 0xFF9B7BFF, 0xFFE05BFF, 0xFFFFFFFF};

	private final ColorSetting color = add(new ColorSetting("color", "Цвет вспышки", 0xFF5B8CFF, PALETTE));
	private final SliderSetting opacity = add(new SliderSetting("opacity", "Яркость вспышки", 0, 100, 5, 70, "%"));
	private final BoolSetting accent = add(new BoolSetting("accent", "В цвет акцента меню", false));
	private final BoolSetting rainbow = add(new BoolSetting("rainbow", "Радужная вспышка", false));

	private int applied = VANILLA;

	public HitColorModule() {
		super("hitcolor", "Hit Color", "Свой цвет вспышки мобов и игроков при уроне (вместо красного)", Category.COMBAT, false);
	}

	private int wanted() {
		if (!isEnabled()) return VANILLA;
		int rgb = rainbow.on() ? Render.chroma(0) : accent.on() ? Theme.accent : color.argb();
		int a = Math.round(opacity.getFloat() * 2.55f);
		return a << 24 | (rgb & 0xFFFFFF);
	}

	@Override
	public void onTick(MinecraftClient mc) {
		if (mc.gameRenderer == null) return;
		int want = wanted();
		if (want == applied) return;
		NativeImageBackedTexture tex = ((OverlayTextureAccessor) mc.gameRenderer.getOverlayTexture()).starfall$texture();
		NativeImage image = tex.getImage();
		if (image == null) return;
		for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) image.setColorArgb(x, y, want);
		tex.upload();
		applied = want;
	}
}
