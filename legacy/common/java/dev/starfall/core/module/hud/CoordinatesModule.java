package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.module.LinesHudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.util.L;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CoordinatesModule extends LinesHudModule {
	private final BoolSetting decimals = add(new BoolSetting("decimals", "Дробные координаты", false));
	private final BoolSetting direction = add(new BoolSetting("direction", "Направление", true));
	private final BoolSetting biome = add(new BoolSetting("biome", "Биом", true));
	private final BoolSetting nether = add(new BoolSetting("nether", "Координаты Незера", false));

	public CoordinatesModule() {
		super("coords", "Координаты", "X / Y / Z, направление и биом", true, 0.005f, 0.30f);
	}

	@Override
	protected List<String> lines(boolean editor) {
		List<String> out = new ArrayList<String>();
		if (!Sf.platform.inWorld()) {
			out.add("X: 128");
			out.add("Y: 64");
			out.add("Z: -256");
			if (direction.on()) out.add(L.t("Север (-Z)"));
			if (biome.on()) out.add(L.t("Равнины"));
			if (nether.on()) out.add(L.t("Незер: 16, -32"));
			return out;
		}
		double x = Sf.platform.x(), y = Sf.platform.y(), z = Sf.platform.z();
		if (decimals.on()) {
			out.add(String.format(Locale.ROOT, "X: %.1f", x));
			out.add(String.format(Locale.ROOT, "Y: %.1f", y));
			out.add(String.format(Locale.ROOT, "Z: %.1f", z));
		} else {
			out.add("X: " + (int) Math.floor(x));
			out.add("Y: " + (int) Math.floor(y));
			out.add("Z: " + (int) Math.floor(z));
		}
		if (direction.on()) {
			String f = Sf.platform.facing();
			if ("north".equals(f)) out.add(L.t("Север (-Z)"));
			else if ("south".equals(f)) out.add(L.t("Юг (+Z)"));
			else if ("east".equals(f)) out.add(L.t("Восток (+X)"));
			else if ("west".equals(f)) out.add(L.t("Запад (-X)"));
			else out.add("?");
		}
		if (biome.on()) out.add(Sf.platform.biome());
		if (nether.on()) {
			boolean inNether = Sf.platform.inNether();
			double f = inNether ? 8.0 : 0.125;
			out.add((inNether ? L.t("Верхний мир: ") : L.t("Незер: ")) + (int) Math.floor(x * f) + ", " + (int) Math.floor(z * f));
		}
		return out;
	}
}
