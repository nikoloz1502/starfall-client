package dev.starfall.client.module.combat;

import dev.starfall.client.util.L;
import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Locale;

/** Panel with the last hit target: model, name, animated health bar, distance and who is winning. */
public class TargetHudModule extends HudModule {
	private static final int W = 150, H = 50;
	private final SliderSetting showTime = add(new SliderSetting("show_time", "Показывать после удара", 1, 10, 0.5, 4, " с"));
	private final BoolSetting model = add(new BoolSetting("model", "3D-модель цели", true));
	private final BoolSetting compare = add(new BoolSetting("compare", "Кто побеждает (сравнение HP)", true));

	private final FrameTimer timer = new FrameTimer();
	private float shownHealth = -1, trailHealth = -1, fade;
	private LivingEntity last;

	public TargetHudModule() {
		super("targethud", "Target HUD", "Панель цели при ударе: модель, здоровье, дистанция, кто побеждает", Category.COMBAT, true, 0.5f, 0.62f);
	}

	@Override
	public int getWidth(boolean editor) {
		return W;
	}

	@Override
	public int getHeight(boolean editor) {
		return H;
	}

	private LivingEntity current(boolean editor) {
		LivingEntity t = CombatTracker.target();
		if (t != null && CombatTracker.sinceLastHit() < showTime.get() * 1000) return t;
		return editor ? mc().player : null;
	}

	@Override
	public boolean shouldRender() {
		timer.tick();
		boolean visible = current(false) != null;
		fade = timer.approach(fade, visible ? 1f : 0f, 10f);
		return fade > 0.01f && (visible || last != null);
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		LivingEntity t = current(editor);
		if (t == null) t = last;
		if (t == null) return;
		if (t != last) {
			last = t;
			shownHealth = trailHealth = t.getHealth();
		}
		if (editor) timer.tick();
		float a = editor ? 1f : fade;
		float max = Math.max(1f, t.getMaxHealth());
		float hp = Math.max(0f, t.getHealth());
		shownHealth = timer.approach(shownHealth, hp, 12f);
		trailHealth = trailHealth < shownHealth ? shownHealth : timer.approach(trailHealth, shownHealth, 3f);

		if (background.on()) Render.round(ctx, 0, 0, W, H, Render.mulAlpha(bgColor() | 0x40000000, a), Math.min(Theme.radius, 3));
		Render.round(ctx, 0, 0, 2, H, Render.mulAlpha(Theme.accent, a), 0);

		Render.round(ctx, 5, 5, 40, 40, Render.mulAlpha(0x40000000, a), 2);
		if (model.on() && a > 0.5f) {
			InventoryScreen.drawEntity(ctx, 5, 5, 45, 45, t instanceof PlayerEntity ? 17 : 14, 0.0625f, 25, 15, t);
		}

		String name = t.getDisplayName().getString();
		if (font().getWidth(name) > W - 56) name = font().trimToWidth(name, W - 62) + "…";
		ctx.drawText(font(), name, 51, 6, Render.mulAlpha(textColor(0), a), shadow.on());

		int bx = 51, by = 19, bw = W - 57, bh = 6;
		Render.round(ctx, bx, by, bw, bh, Render.mulAlpha(0x60000000, a), 2);
		int trail = Math.round(bw * Math.min(1f, trailHealth / max));
		int fill = Math.round(bw * Math.min(1f, shownHealth / max));
		if (trail > fill) Render.round(ctx, bx, by, trail, bh, Render.mulAlpha(0xFFFFFFFF, a * 0.6f), 2);
		int hpColor = Render.hsv(Math.min(1f, hp / max) / 3f, 0.75f, 1f);
		if (fill > 0) Render.round(ctx, bx, by, fill, bh, Render.mulAlpha(hpColor, a), 2);

		String hpText = String.format(Locale.ROOT, "%.1f ❤", hp);
		ctx.drawText(font(), hpText, 51, 29, Render.mulAlpha(hpColor, a), shadow.on());
		boolean self = mc().player == null || t == mc().player;
		if (!self) {
			String dist = String.format(Locale.ROOT, L.t("%.1f м"), mc().player.distanceTo(t));
			ctx.drawText(font(), dist, W - 6 - font().getWidth(dist), 29, Render.mulAlpha(0xFFB8C0CC, a), shadow.on());
		}
		if (compare.on() && !self) {
			float mine = mc().player.getHealth() / Math.max(1f, mc().player.getMaxHealth());
			float theirs = hp / max;
			boolean win = mine > theirs + 0.05f, lose = mine + 0.05f < theirs;
			ctx.drawText(font(), win ? L.t("Побеждаешь") : lose ? L.t("Проигрываешь") : L.t("Ничья"), 51, 39,
				Render.mulAlpha(win ? 0xFF5BE37D : lose ? 0xFFFF5B6E : 0xFFFFD25B, a), shadow.on());
		} else if (editor) {
			ctx.drawText(font(), L.t("Предпросмотр"), 51, 39, Render.mulAlpha(0xFFB8C0CC, a), shadow.on());
		}
	}
}
