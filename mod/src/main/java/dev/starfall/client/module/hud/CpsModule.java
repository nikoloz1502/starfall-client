package dev.starfall.client.module.hud;

import dev.starfall.client.module.TextHudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.util.ClickCounter;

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
