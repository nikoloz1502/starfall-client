package dev.starfall.core.module.hud;

import dev.starfall.core.module.TextHudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.util.ClickCounter;

public class CpsModule extends TextHudModule {
	private final BoolSetting showRight = add(new BoolSetting("right", "Показывать ПКМ", true));

	public CpsModule() {
		super("cps", "CPS", "Клики в секунду (ЛКМ | ПКМ)", true, 0.005f, 0.05f, 58);
	}

	@Override
	protected String text(boolean editor) {
		return showRight.on() ? ClickCounter.left() + " | " + ClickCounter.right() + " CPS" : ClickCounter.left() + " CPS";
	}
}
