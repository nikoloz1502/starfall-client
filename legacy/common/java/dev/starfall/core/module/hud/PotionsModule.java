package dev.starfall.core.module.hud;

import dev.starfall.core.Platform;
import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.setting.BoolSetting;

import java.util.ArrayList;
import java.util.List;

public class PotionsModule extends HudModule {
	private final BoolSetting hideVanilla = add(new BoolSetting("hide_vanilla", "Скрыть ванильные значки", false));

	public PotionsModule() {
		super("potions", "Эффекты", "Активные эффекты зелий и их время", true, 0.80f, 0.30f);
	}

	public boolean hideVanillaIcons() {
		return isEnabled() && hideVanilla.on();
	}

	private List<Platform.Effect> effects(boolean editor) {
		List<Platform.Effect> out = new ArrayList<Platform.Effect>();
		if (Sf.platform.inWorld()) out.addAll(Sf.platform.effects());
		if (out.isEmpty() && editor) out.addAll(Sf.platform.previewEffects());
		return out;
	}

	@Override
	public boolean shouldRender() {
		return !effects(false).isEmpty();
	}

	@Override
	public int getWidth(boolean editor) {
		int w = 0;
		for (Platform.Effect e : effects(editor)) w = Math.max(w, Math.max(width(e.name), width(e.duration)));
		return 26 + w + 6;
	}

	@Override
	public int getHeight(boolean editor) {
		return Math.max(1, effects(editor).size()) * 22 + 2;
	}

	@Override
	public void draw(G ctx, boolean editor) {
		drawBackground(ctx, getWidth(editor), getHeight(editor));
		int y = 2;
		int i = 0;
		for (Platform.Effect e : effects(editor)) {
			ctx.effectIcon(e.icon, 3, y + 1);
			text(ctx, e.name, 25, y + 1, textColor(i * 0.1f));
			text(ctx, e.duration, 25, y + 11, 0xFFAAB0BC);
			y += 22;
			i++;
		}
	}
}
