package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.util.L;

import java.util.Locale;

public class SpeedModule extends TextHudModule {
	private boolean has;
	private double lx, lz;
	private double speed;

	public SpeedModule() {
		super("speed", "Скорость", "Горизонтальная скорость в блоках/сек", false, 0.005f, 0.17f, 58);
	}

	@Override
	public void onTick() {
		if (!Sf.platform.inWorld()) {
			has = false;
			return;
		}
		double x = Sf.platform.x(), z = Sf.platform.z();
		if (has) {
			double dx = x - lx, dz = z - lz;
			speed = Math.sqrt(dx * dx + dz * dz) * 20.0;
		}
		lx = x;
		lz = z;
		has = true;
	}

	@Override
	protected String text(boolean editor) {
		return String.format(Locale.ROOT, L.t("%.2f б/с"), speed);
	}
}
