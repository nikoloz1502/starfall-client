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
	private static final int W = 164, H = 54;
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

		int r = Math.min(Math.max(Theme.radius, 3), 5);
		if (background.on()) {
			Render.shadow(ctx, 0, 0, W, H, r, a * 0.8f);
			if (Theme.glow) Render.glow(ctx, 0, 0, W, H, Theme.accent, 0.25f * a);
			Render.round(ctx, 0, 0, W, H, Render.mulAlpha(bgColor() | 0xA8000000, a), r);
			Render.roundOutline(ctx, 0, 0, W, H, Render.mulAlpha(Render.withAlpha(Theme.LINE, 180), a), r);
			ctx.fillGradient(3, 1, W - 3, 14, Render.mulAlpha(0x16FFFFFF, a), 0x00FFFFFF);
		}
		Render.round(ctx, 2, 7, 2, H - 14, Render.mulAlpha(Theme.accent, a), 1);

		Render.round(ctx, 8, 7, 40, 40, Render.mulAlpha(0x55060912, a), 4);
		Render.roundOutline(ctx, 8, 7, 40, 40, Render.mulAlpha(Render.withAlpha(Theme.accent, 95), a), 4);
		if (model.on() && a > 0.5f) {
			InventoryScreen.drawEntity(ctx, 8, 7, 48, 47, t instanceof PlayerEntity ? 17 : 14, 0.0625f, 25, 15, t);
		}

		String name = t.getDisplayName().getString();
		if (font().getWidth(name) > W - 60) name = font().trimToWidth(name, W - 66) + "…";
		ctx.drawText(font(), name, 54, 7, Render.mulAlpha(textColor(0), a), shadow.on());

		int bx = 54, by = 20, bw = W - 62, bh = 7;
		Render.round(ctx, bx, by, bw, bh, Render.mulAlpha(0x70000000, a), 3);
		int trail = Math.round(bw * Math.min(1f, trailHealth / max));
		int fill = Math.round(bw * Math.min(1f, shownHealth / max));
		if (trail > fill) Render.round(ctx, bx, by, trail, bh, Render.mulAlpha(0xFFFFFFFF, a * 0.55f), 3);
		int hpColor = Render.hsv(Math.min(1f, hp / max) / 3f, 0.72f, 1f);
		if (fill > 0) {
			Render.round(ctx, bx, by, fill, bh, Render.mulAlpha(hpColor, a), 3);
			if (fill > 6) ctx.fill(bx + 2, by + 1, bx + fill - 2, by + 2, Render.mulAlpha(0x50FFFFFF, a));
		}

		String hpText = String.format(Locale.ROOT, "%.1f ❤", hp);
		ctx.drawText(font(), hpText, 54, 30, Render.mulAlpha(hpColor, a), shadow.on());
		boolean self = mc().player == null || t == mc().player;
		if (!self) {
			String dist = String.format(Locale.ROOT, L.t("%.1f м"), mc().player.distanceTo(t));
			ctx.drawText(font(), dist, W - 8 - font().getWidth(dist), 30, Render.mulAlpha(0xFFB8C2D6, a), shadow.on());
		}
		if (compare.on() && !self) {
			float mine = mc().player.getHealth() / Math.max(1f, mc().player.getMaxHealth());
			float theirs = hp / max;
			boolean win = mine > theirs + 0.05f, lose = mine + 0.05f < theirs;
			int stCol = win ? 0xFF4BE08A : lose ? 0xFFFF5E73 : 0xFFFFD25B;
			String stTxt = win ? L.t("Побеждаешь") : lose ? L.t("Проигрываешь") : L.t("Ничья");
			int pillW = font().getWidth(stTxt) + 8;
			Render.round(ctx, 54, 40, pillW, 10, Render.mulAlpha(Render.withAlpha(stCol, 42), a), 3);
			ctx.drawText(font(), stTxt, 58, 41, Render.mulAlpha(stCol, a), false);
		} else if (editor) {
			ctx.drawText(font(), L.t("Предпросмотр"), 54, 41, Render.mulAlpha(0xFFB8C2D6, a), shadow.on());
		}
	}
}
