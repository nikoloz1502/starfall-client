package dev.starfall.client.module.combat;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Floating "-3.5" numbers near the crosshair for the damage your hits deal. */
public class DamageNumbersModule extends Module {
	private final SliderSetting size = add(new SliderSetting("size", "Размер", 0.75, 2.5, 0.25, 1.25, "x"));
	private final SliderSetting duration = add(new SliderSetting("duration", "Длительность", 400, 2000, 100, 1000, " мс"));
	private final BoolSetting hearts = add(new BoolSetting("hearts", "В сердечках (÷2)", false));

	private record Popup(String text, int color, float dx, float dy, long born, float scale) {
	}

	private final List<Popup> popups = new ArrayList<>();

	public DamageNumbersModule() {
		super("damagenumbers", "Числа урона", "Всплывающий урон у прицела, золотой на критах", Category.COMBAT, true);
	}

	public void onDamage(float amount, boolean crit) {
		if (!isEnabled() || amount <= 0.01f) return;
		float shown = hearts.on() ? amount / 2f : amount;
		String text = (crit ? "✦ -" : "-") + (shown == Math.floor(shown) ? String.valueOf((int) shown) : String.format(Locale.ROOT, "%.1f", shown));
		int color = crit ? 0xFFFFD25B : Render.lerpColor(0xFFFFFFFF, 0xFFFF4B5C, Math.min(1f, amount / 10f));
		ThreadLocalRandom r = ThreadLocalRandom.current();
		popups.add(new Popup(text, color, (r.nextFloat() - 0.5f) * 40f, -8f - r.nextFloat() * 8f, System.currentTimeMillis(),
			crit ? 1.3f : 1f + Math.min(0.5f, amount / 20f)));
		if (popups.size() > 12) popups.remove(0);
	}

	public void render(DrawContext ctx) {
		if (!isEnabled() || popups.isEmpty()) return;
		var tr = MinecraftClient.getInstance().textRenderer;
		long now = System.currentTimeMillis();
		float dur = duration.getFloat();
		int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
		Iterator<Popup> it = popups.iterator();
		while (it.hasNext()) {
			Popup p = it.next();
			float t = (now - p.born()) / dur;
			if (t >= 1f) {
				it.remove();
				continue;
			}
			float pop = t < 0.12f ? 0.6f + t / 0.12f * 0.6f : 1.2f - Math.min(0.2f, (t - 0.12f) * 0.6f);
			float a = t > 0.6f ? 1f - (t - 0.6f) / 0.4f : 1f;
			float s = size.getFloat() * p.scale() * pop;
			var m = ctx.getMatrices();
			m.pushMatrix();
			m.translate(cx + p.dx() * (0.6f + t * 0.4f), cy + p.dy() - t * 22f);
			m.scale(s, s);
			ctx.drawCenteredTextWithShadow(tr, p.text(), 0, -4, Render.mulAlpha(p.color(), a));
			m.popMatrix();
		}
	}
}
