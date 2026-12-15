package dev.starfall.core.module.hud;

import dev.starfall.core.Sf;
import dev.starfall.core.gfx.G;
import dev.starfall.core.module.HudModule;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ModeSetting;
import dev.starfall.core.util.Render;

import java.util.ArrayList;
import java.util.List;

public class ArmorModule extends HudModule {
	private final ModeSetting mode = add(new ModeSetting("mode", "Прочность", 0, "Число", "Проценты", "Скрыть"));
	private final BoolSetting hand = add(new BoolSetting("hand", "Предмет в руке", true));
	private final BoolSetting durabilityColor = add(new BoolSetting("dur_color", "Цвет по прочности", true));

	public ArmorModule() {
		super("armor", "Броня", "Броня и предмет в руке с прочностью", true, 0.005f, 0.52f);
	}

	private List<Object> items(boolean editor) {
		List<Object> out = new ArrayList<Object>();
		if (Sf.platform.inWorld()) {
			for (int i = 0; i < 4; i++) {
				Object s = Sf.platform.armor(i);
				if (s != null) out.add(s);
			}
			Object h = Sf.platform.mainHand();
			if (hand.on() && h != null) out.add(h);
		}
		if (out.isEmpty() && editor) {
			List<Object> pv = Sf.platform.previewItems();
			out.addAll(hand.on() ? pv : pv.subList(0, Math.min(4, pv.size())));
		}
		return out;
	}

	@Override
	public boolean shouldRender() {
		return !items(false).isEmpty();
	}

	private String label(Object s) {
		int left = Sf.platform.durability(s);
		if (left >= 0) {
			switch (mode.get()) {
				case 0: return String.valueOf(left);
				case 1: return Math.round(left * 100f / Math.max(1, Sf.platform.maxDurability(s))) + "%";
				default: return "";
			}
		}
		int count = Sf.platform.count(s);
		return count > 1 ? "x" + count : "";
	}

	@Override
	public int getWidth(boolean editor) {
		int w = 0;
		for (Object s : items(editor)) w = Math.max(w, width(label(s)));
		return 16 + 6 + (w > 0 ? w + 4 : 0);
	}

	@Override
	public int getHeight(boolean editor) {
		return Math.max(1, items(editor).size()) * 18 + 2;
	}

	@Override
	public void draw(G ctx, boolean editor) {
		List<Object> list = items(editor);
		drawBackground(ctx, getWidth(editor), getHeight(editor));
		int y = 2;
		for (Object s : list) {
			ctx.item(s, 3, y);
			String l = label(s);
			if (!l.isEmpty()) {
				int c = textColor(y * 0.01f);
				int left = Sf.platform.durability(s);
				if (durabilityColor.on() && left >= 0 && !chroma.on()) {
					float f = left / (float) Math.max(1, Sf.platform.maxDurability(s));
					c = Render.hsv(f / 3f, 0.75f, 1f);
				}
				text(ctx, l, 22, y + 4, c);
			}
			y += 18;
		}
	}
}
