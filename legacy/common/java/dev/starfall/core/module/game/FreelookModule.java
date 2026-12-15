package dev.starfall.core.module.game;

import dev.starfall.core.Sf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.Module;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ModeSetting;

public class FreelookModule extends Module {
	private final ModeSetting mode = add(new ModeSetting("mode", "Режим", 0, "Удерживать", "Переключать"));
	private final BoolSetting invert = add(new BoolSetting("invert", "Инвертировать по вертикали", false));
	private boolean active;
	private boolean toggled;
	private boolean keyWas;
	private float yaw, pitch;
	private int saved = -1;

	public FreelookModule() {
		super("freelook", "Свободный обзор", "Осмотреться вокруг, не поворачивая персонажа (по умолч. Left Alt)", Category.GAMEPLAY, true);
		defaultKey(342); // GLFW LEFT_ALT
	}

	public boolean isActive() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	@Override
	public void onTick() {
		boolean want = false;
		boolean down = key >= 0 && Sf.platform.keyDown(key) && !Sf.platform.screenOpen();
		if (isEnabled() && Sf.platform.inWorld()) {
			if (mode.is(0)) {
				want = down;
			} else {
				if (down && !keyWas) toggled = !toggled;
				want = toggled;
			}
		} else {
			toggled = false;
		}
		keyWas = down;
		if (want && !active) {
			yaw = Sf.platform.playerYaw();
			pitch = Sf.platform.playerPitch();
			saved = Sf.platform.perspective();
			active = true;
		} else if (!want && active) {
			active = false;
			if (saved >= 0) Sf.platform.setPerspective(saved);
		}
		if (active && Sf.platform.perspective() != 1) Sf.platform.setPerspective(1);
	}

	/** Called from the player's look handler: turns the free camera instead of the player. */
	public boolean consumeLook(double dx, double dy) {
		if (!active) return false;
		yaw += (float) dx * 0.15f;
		pitch = Math.max(-90f, Math.min(90f, pitch + (float) dy * 0.15f * (invert.on() ? -1 : 1)));
		return true;
	}
}
