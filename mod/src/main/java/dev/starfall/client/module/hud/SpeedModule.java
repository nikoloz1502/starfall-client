package dev.starfall.client.module.hud;

import dev.starfall.client.util.L;
import dev.starfall.client.module.TextHudModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

public class SpeedModule extends TextHudModule {
	private Vec3d last;
	private double speed;

	public SpeedModule() {
		super("speed", "Скорость", "Горизонтальная скорость в блоках/сек", false, 0.005f, 0.17f, 58);
	}

	@Override
	public void onTick(MinecraftClient mc) {
		if (mc.player == null) {
			last = null;
			return;
		}
		Vec3d pos = mc.player.getEntityPos();
		if (last != null) {
			double dx = pos.x - last.x, dz = pos.z - last.z;
			speed = Math.sqrt(dx * dx + dz * dz) * 20.0;
		}
		last = pos;
	}

	@Override
	protected String text(boolean editor) {
		return String.format(Locale.ROOT, L.t("%.2f б/с"), speed);
	}
}
