package dev.starfall.client.module.game;

import dev.starfall.client.mixin.SimpleOptionAccessor;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.SimpleOption;

public class FullbrightModule extends Module {
	private final SliderSetting level = add(new SliderSetting("level", "Яркость", 1, 15, 0.5, 10));

	/** The player's own brightness, restored when the module is off and whenever options are saved. */
	private Double original;
	private boolean applied;

	public FullbrightModule() {
		super("fullbright", "Фулбрайт", "Видно в темноте без факелов и ночного зрения", Category.VISUAL, false);
	}

	private static SimpleOption<Double> gamma() {
		return MinecraftClient.getInstance().options.getGamma();
	}

	private static void setRaw(double value) {
		((SimpleOptionAccessor) (Object) gamma()).starfall$setValue(value);
	}

	@Override
	public void onTick(MinecraftClient mc) {
		if (isEnabled()) {
			if (original == null) {
				double cur = gamma().getValue();
				original = cur <= 1.0 ? cur : 1.0;
			}
			setRaw(level.get());
			applied = true;
		} else if (applied) {
			restore();
		}
	}

	@Override
	protected void onDisable() {
		restore();
	}

	private void restore() {
		if (original != null) setRaw(original);
		original = null;
		applied = false;
	}

	/** Put the real value back while options.txt is written so the boosted value is never saved. */
	public void beforeOptionsSave() {
		if (applied && original != null) setRaw(original);
	}

	public void afterOptionsSave() {
		if (applied && original != null) setRaw(level.get());
	}
}
