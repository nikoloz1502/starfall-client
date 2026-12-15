package dev.starfall.core.module.game;

import dev.starfall.core.Sf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.Module;
import dev.starfall.core.setting.SliderSetting;

public class FullbrightModule extends Module {
	private final SliderSetting level = add(new SliderSetting("level", "Яркость", 1, 15, 0.5, 10));
	private Double original;
	private boolean applied;

	public FullbrightModule() {
		super("fullbright", "Фулбрайт", "Видно в темноте без факелов и ночного зрения", Category.VISUAL, false);
	}

	@Override
	public void onTick() {
		if (isEnabled()) {
			if (original == null) {
				double cur = Sf.platform.gamma();
				original = cur <= 1.0 ? cur : 1.0;
			}
			Sf.platform.setGamma(level.get());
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
		if (original != null) Sf.platform.setGamma(original);
		original = null;
		applied = false;
	}

	/** Put the real value back while options.txt is written so the boosted value is never saved. */
	public void beforeOptionsSave() {
		if (applied && original != null) Sf.platform.setGamma(original);
	}

	public void afterOptionsSave() {
		if (applied && original != null) Sf.platform.setGamma(level.get());
	}
}
