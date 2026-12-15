package dev.starfall.client.module.hud;

import dev.starfall.client.util.L;
import dev.starfall.client.module.LinesHudModule;
import dev.starfall.client.setting.BoolSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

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
		List<String> out = new ArrayList<>();
		ClientPlayerEntity p = mc().player;
		if (p == null) {
			out.add("X: 128");
			out.add("Y: 64");
			out.add("Z: -256");
			if (direction.on()) out.add(L.t("Север (-Z)"));
			if (biome.on()) out.add(L.t("Равнины"));
			if (nether.on()) out.add(L.t("Незер: 16, -32"));
			return out;
		}
		if (decimals.on()) {
			out.add(String.format(Locale.ROOT, "X: %.1f", p.getX()));
			out.add(String.format(Locale.ROOT, "Y: %.1f", p.getY()));
			out.add(String.format(Locale.ROOT, "Z: %.1f", p.getZ()));
		} else {
			BlockPos b = p.getBlockPos();
			out.add("X: " + b.getX());
			out.add("Y: " + b.getY());
			out.add("Z: " + b.getZ());
		}
		if (direction.on()) {
			out.add(switch (p.getHorizontalFacing()) {
				case NORTH -> L.t("Север (-Z)");
				case SOUTH -> L.t("Юг (+Z)");
				case EAST -> L.t("Восток (+X)");
				case WEST -> L.t("Запад (-X)");
				default -> "?";
			});
		}
		if (biome.on() && mc().world != null) {
			String name = mc().world.getBiome(p.getBlockPos()).getKey()
				.map(k -> Text.translatable("biome." + k.getValue().getNamespace() + "." + k.getValue().getPath()).getString())
				.orElse("?");
			out.add(name);
		}
		if (nether.on() && mc().world != null) {
			boolean inNether = mc().world.getRegistryKey() == net.minecraft.world.World.NETHER;
			double f = inNether ? 8.0 : 0.125;
			out.add((inNether ? L.t("Верхний мир: ") : L.t("Незер: ")) + (int) Math.floor(p.getX() * f) + ", " + (int) Math.floor(p.getZ() * f));
		}
		return out;
	}
}
