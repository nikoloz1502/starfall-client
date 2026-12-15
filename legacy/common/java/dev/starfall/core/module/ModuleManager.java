package dev.starfall.core.module;

import dev.starfall.core.module.game.CrosshairModule;
import dev.starfall.core.module.game.HandModule;
import dev.starfall.core.module.game.ReplayModule;
import dev.starfall.core.replay.ReplayBridge;
import dev.starfall.core.module.game.FreelookModule;
import dev.starfall.core.module.game.FullbrightModule;
import dev.starfall.core.module.game.ToggleSprintModule;
import dev.starfall.core.module.game.ZoomModule;
import dev.starfall.core.module.hud.ArmorModule;
import dev.starfall.core.module.hud.ClockModule;
import dev.starfall.core.module.hud.CoordinatesModule;
import dev.starfall.core.module.hud.CpsModule;
import dev.starfall.core.module.hud.FpsModule;
import dev.starfall.core.module.hud.KeystrokesModule;
import dev.starfall.core.module.hud.PingModule;
import dev.starfall.core.module.hud.PotionsModule;
import dev.starfall.core.module.hud.SaturationModule;
import dev.starfall.core.module.hud.SpeedModule;

import java.util.ArrayList;
import java.util.List;

/** Every Starfall module, in the same order as the 1.21.11 client. */
public final class ModuleManager {
	private static final List<Module> MODULES = new ArrayList<Module>();
	private static final List<HudModule> HUD = new ArrayList<HudModule>();

	public static FpsModule FPS;
	public static CpsModule CPS;
	public static PingModule PING;
	public static ClockModule CLOCK;
	public static SpeedModule SPEED;
	public static CoordinatesModule COORDS;
	public static ArmorModule ARMOR;
	public static PotionsModule POTIONS;
	public static KeystrokesModule KEYSTROKES;
	public static SaturationModule SATURATION;
	public static ToggleSprintModule SPRINT;
	public static ZoomModule ZOOM;
	public static FreelookModule FREELOOK;
	public static FullbrightModule FULLBRIGHT;
	public static CrosshairModule CROSSHAIR;
	public static HandModule HANDS;
	public static ReplayModule REPLAY;
	public static InterfaceModule INTERFACE;

	private ModuleManager() {
	}

	private static <M extends Module> M add(M m) {
		MODULES.add(m);
		if (m instanceof HudModule) HUD.add((HudModule) m);
		return m;
	}

	public static void init() {
		if (!MODULES.isEmpty()) return;
		// the interface module first: other constructors may read the language
		INTERFACE = new InterfaceModule();
		FPS = add(new FpsModule());
		CPS = add(new CpsModule());
		PING = add(new PingModule());
		CLOCK = add(new ClockModule());
		SPEED = add(new SpeedModule());
		COORDS = add(new CoordinatesModule());
		ARMOR = add(new ArmorModule());
		POTIONS = add(new PotionsModule());
		KEYSTROKES = add(new KeystrokesModule());
		SATURATION = add(new SaturationModule());
		SPRINT = add(new ToggleSprintModule());
		ZOOM = add(new ZoomModule());
		FREELOOK = add(new FreelookModule());
		FULLBRIGHT = add(new FullbrightModule());
		CROSSHAIR = add(new CrosshairModule());
		HANDS = add(new HandModule());
		if (ReplayBridge.installed()) REPLAY = add(new ReplayModule());
		add(INTERFACE);
	}

	public static List<Module> all() {
		return MODULES;
	}

	public static List<HudModule> hud() {
		return HUD;
	}

	public static void tick() {
		for (Module m : MODULES) m.onTick();
	}
}
