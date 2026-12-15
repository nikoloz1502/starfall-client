package dev.starfall.core.util;

import dev.starfall.core.module.InterfaceModule;
import dev.starfall.core.module.ModuleManager;

/** Current menu colours; recomputed from the Interface settings every frame the menu is drawn (as in 1.21.11). */
public final class Theme {
	public static final int[] ACCENTS = {0xFF5B8CFF, 0xFF9B7BFF, 0xFFE05BFF, 0xFFFF5B6E, 0xFFFF9A4D, 0xFFFFD25B, 0xFF5BE37D, 0xFF4FD1C5};

	public static int accent = ACCENTS[0];

	public static int BACKDROP = 0xF0101217, SIDEBAR = 0xFF0B0D11, CARD = 0xFF1B1F27, CARD_HOVER = 0xFF232834, CARD_ON = 0xFF1E2533,
		LINE = 0xFF2A2F3A, TEXT = 0xFFE9ECF2, SUBTEXT = 0xFF8C93A3, MUTED = 0xFF5D6473, SWITCH_OFF = 0xFF353B48;
	public static int radius = 4;
	public static boolean glow = true;
	public static boolean glass;
	public static boolean smooth = true;

	private Theme() {
	}

	public static void update() {
		InterfaceModule ui = ModuleManager.INTERFACE;
		int opacity = (int) Math.round(ui.panelOpacity.get() * 2.55);
		int backdrop, sidebar;
		switch (ui.theme.get()) {
			case 1:
				backdrop = 0x0E1424; sidebar = 0x0A0F1C; CARD = 0xFF162038; CARD_HOVER = 0xFF1E2A48; CARD_ON = 0xFF1A2744;
				LINE = 0xFF283556; TEXT = 0xFFE6ECFA; SUBTEXT = 0xFF8D9BBA; MUTED = 0xFF5A6788; SWITCH_OFF = 0xFF2C3858;
				break;
			case 2:
				backdrop = 0x000000; sidebar = 0x000000; CARD = 0xFF0E0E10; CARD_HOVER = 0xFF18181C; CARD_ON = 0xFF121218;
				LINE = 0xFF222226; TEXT = 0xFFF2F2F2; SUBTEXT = 0xFF8E8E96; MUTED = 0xFF58585F; SWITCH_OFF = 0xFF2A2A30;
				break;
			case 3:
				backdrop = 0x1C1C1F; sidebar = 0x161618; CARD = 0xFF26262A; CARD_HOVER = 0xFF303035; CARD_ON = 0xFF2B2B31;
				LINE = 0xFF38383E; TEXT = 0xFFEDEDED; SUBTEXT = 0xFF9A9AA2; MUTED = 0xFF6A6A72; SWITCH_OFF = 0xFF3E3E45;
				break;
			case 4:
				backdrop = 0x150F22; sidebar = 0x100B1A; CARD = 0xFF211833; CARD_HOVER = 0xFF2B2042; CARD_ON = 0xFF271D3D;
				LINE = 0xFF372A52; TEXT = 0xFFF0E9FF; SUBTEXT = 0xFFA595C4; MUTED = 0xFF6E6290; SWITCH_OFF = 0xFF3A2D55;
				break;
			case 6: // Frutiger Aero: its own solid glossy aqua panels (the gloss comes from ThemeDecor, not the Glass theme)
				backdrop = 0x1D78C2; sidebar = 0x186AB0; CARD = 0xFF2F8FD8; CARD_HOVER = 0xFF44A3E6; CARD_ON = 0xFF3B9BE2;
				LINE = 0xFF6CBDF0; TEXT = 0xFFFFFFFF; SUBTEXT = 0xFFE4F6FF; MUTED = 0xFFB8DCF0; SWITCH_OFF = 0xFF5AA8DE;
				break;
			case 7: // Dreamcore: hazy daylight periwinkle with soft white
				backdrop = 0x6A82C4; sidebar = 0x5D74B6; CARD = 0xFF7D93D0; CARD_HOVER = 0xFF8EA3DA; CARD_ON = 0xFF8A9EE0;
				LINE = 0xFFA9BAEA; TEXT = 0xFFFFFFFF; SUBTEXT = 0xFFEAF0FF; MUTED = 0xFFC9D4F2; SWITCH_OFF = 0xFF93A5DA;
				break;
			case 8: // Weirdcore: washed-out, slightly wrong greys
				backdrop = 0x1E2224; sidebar = 0x181B1D; CARD = 0xFF2C3134; CARD_HOVER = 0xFF363C40; CARD_ON = 0xFF33383A;
				LINE = 0xFF41484C; TEXT = 0xFFF2F2EA; SUBTEXT = 0xFFB4BAB0; MUTED = 0xFF7C827A; SWITCH_OFF = 0xFF454C50;
				break;
			case 9: // Minecraft Weirdcore: grass and dirt under fog
				backdrop = 0x1E2616; sidebar = 0x182012; CARD = 0xFF2E3B22; CARD_HOVER = 0xFF384829; CARD_ON = 0xFF3A2E22;
				LINE = 0xFF45573A; TEXT = 0xFFEAF2DA; SUBTEXT = 0xFFAABA8E; MUTED = 0xFF7A8A64; SWITCH_OFF = 0xFF4A5A3A;
				break;
			case 10: // New Year: pine green, berry red and gold
				backdrop = 0x0F241A; sidebar = 0x0A1A12; CARD = 0xFF1B3628; CARD_HOVER = 0xFF244634; CARD_ON = 0xFF3C1C22;
				LINE = 0xFF2F4E3C; TEXT = 0xFFFFF7EA; SUBTEXT = 0xFFE6CC8E; MUTED = 0xFF8FA088; SWITCH_OFF = 0xFF314C3C;
				break;
			case 5:
				backdrop = 0xFFFFFF; sidebar = 0xFFFFFF; CARD = 0x1EFFFFFF; CARD_HOVER = 0x34FFFFFF; CARD_ON = 0x28FFFFFF;
				LINE = 0x40FFFFFF; TEXT = 0xFFFFFFFF; SUBTEXT = 0xFFE0E6F0; MUTED = 0xFFB4BCCB; SWITCH_OFF = 0x55FFFFFF;
				break;
			default:
				backdrop = 0x101217; sidebar = 0x0B0D11; CARD = 0xFF1B1F27; CARD_HOVER = 0xFF232834; CARD_ON = 0xFF1E2533;
				LINE = 0xFF2A2F3A; TEXT = 0xFFE9ECF2; SUBTEXT = 0xFF8C93A3; MUTED = 0xFF5D6473; SWITCH_OFF = 0xFF353B48;
		}
		glass = ui.theme.is(5);
		smooth = ui.smoothShapes.on();
		if (glass) {
			BACKDROP = backdrop | Math.round(opacity * 0.16f) << 24;
			SIDEBAR = sidebar | Math.round(opacity * 0.09f) << 24;
		} else {
			BACKDROP = backdrop | opacity << 24;
			SIDEBAR = sidebar | Math.min(255, opacity + 10) << 24;
		}
		float sat = ui.saturation.getFloat() / 100f;
		switch (ui.accentMode.get()) {
			case 1: accent = Render.hsv(ui.hue.getFloat() / 360f, sat, 1f); break;
			case 2: accent = Render.hsv((System.currentTimeMillis() % 6000L) / 6000f, sat, 1f); break;
			default: accent = ui.accent.argb();
		}
		switch (ui.corners.get()) {
			case 0: radius = 0; break;
			case 1: radius = 2; break;
			default: radius = 4;
		}
		glow = ui.glow.on();
	}
}
