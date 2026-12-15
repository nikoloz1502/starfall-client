package dev.starfall.core.module.game;

import dev.starfall.core.Sf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.util.L;

public class ToggleSprintModule extends TextHudModule {
	private final BoolSetting showText = add(new BoolSetting("show", "Показывать статус на экране", true));
	private boolean toggled;
	private boolean forced;

	public ToggleSprintModule() {
		super("togglesprint", "Авто-спринт", "Нажмите клавишу бега один раз — спринт включится и останется", Category.GAMEPLAY, true, 0.005f, 0.96f, 0);
	}

	@Override
	public void onTick() {
		boolean vanillaToggle = Sf.platform.vanillaToggleSprint();
		if (!isEnabled() || vanillaToggle || !Sf.platform.inWorld()) {
			if (forced) release();
			if (!isEnabled()) toggled = false;
			return;
		}
		while (Sf.platform.bindingWasPressed("sprint")) toggled = !toggled;
		if (toggled) {
			Sf.platform.setBindingPressed("sprint", true);
			forced = true;
		} else if (forced) {
			release();
		}
	}

	private void release() {
		forced = false;
		Sf.platform.setBindingPressed("sprint", Sf.platform.bindingPhysicallyDown("sprint"));
	}

	@Override
	public boolean shouldRender() {
		return showText.on() && !text(false).isEmpty();
	}

	@Override
	protected String text(boolean editor) {
		if (editor) return L.t("[Спринт (переключён)]");
		if (!Sf.platform.inWorld()) return "";
		if (toggled) return L.t("[Спринт (переключён)]");
		if (Sf.platform.bindingDown("sprint")) return L.t("[Спринт (зажат)]");
		if (Sf.platform.sprinting()) return L.t("[Спринт]");
		return "";
	}
}
