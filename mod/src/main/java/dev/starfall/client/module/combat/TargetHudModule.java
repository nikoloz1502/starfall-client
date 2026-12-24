package dev.starfall.client.module.combat;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Locale;

/** Highly customizable Target HUD with 5 visual styles, color/gamma HP bar, armor bar, distance & hit flash. */
public class TargetHudModule extends HudModule {
	private final ModeSetting style = add(new ModeSetting("style", "Стиль Target HUD", 0,
		"Карточка Starfall", "Неон Кибер", "Жидкое стекло", "Минимал", "Компакт"));
	private final ModeSetting barColorMode = add(new ModeSetting("bar_color_mode", "Цвет полосы HP", 0,
		"По здоровью (Зелёный → Красный)", "Акцент / Гамма темы", "Радуга", "Свой цвет"));
	private final ColorSetting customBarColor = add(new ColorSetting("bar_color", "Свой цвет полосы HP", 0xFF5B8CFF))
		.visibleWhen(() -> barColorMode.is(3));
	private final SliderSetting showTime = add(new SliderSetting("show_time", "Показывать после удара", 1, 10, 0.5, 4, " с"));
	private final SliderSetting barHeight = add(new SliderSetting("bar_height", "Толщина полосы HP", 4, 12, 1, 7, "px"));
	private final SliderSetting cornerRadius = add(new SliderSetting("radius", "Скругление углов", 0, 12, 1, 6, "px"));
	private final BoolSetting model = add(new BoolSetting("model", "3D-модель цели", true));
	private final BoolSetting showArmor = add(new BoolSetting("armor", "Полоса брони цели", true));
	private final BoolSetting showDistance = add(new BoolSetting("distance", "Дистанция до цели", true));
	private final BoolSetting showPercent = add(new BoolSetting("percent", "Здоровье в процентах (%)", false));
	private final BoolSetting compare = add(new BoolSetting("compare", "Кто побеждает (сравнение HP)", true));
	private final BoolSetting hitFlash = add(new BoolSetting("hit_flash", "Вспышка при уроне цели", true));

	private final FrameTimer timer = new FrameTimer();
	private float shownHealth = -1, trailHealth = -1, fade;
	private LivingEntity last;

	public TargetHudModule() {
		super("targethud", "Target HUD", "Кастомизируемая панель цели: 5 стилей, цвета/гамма HP, броня, дистанция и 3D-модель", Category.COMBAT, true, 0.5f, 0.62f);
	}

	@Override
	public int getWidth(boolean editor) {
		if (style.is(4)) return model.on() ? 140 : 112;
		return model.on() ? 172 : 132;
	}

	@Override
	public int getHeight(boolean editor) {
		if (style.is(4)) return 36;
		return showArmor.on() ? 60 : 54;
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

	private int resolveBarColor(float hpFrac, float posFrac) {
		return switch (barColorMode.get()) {
			case 1 -> Theme.gradientAt(posFrac);
			case 2 -> Render.hsv(((System.currentTimeMillis() % 4000L) / 4000f + posFrac * 0.45f) % 1f, 0.78f, 1f);
			case 3 -> customBarColor.argb();
			default -> Render.hsv(Math.min(1f, Math.max(0f, hpFrac)) / 3f, 0.74f, 1f);
		};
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
		int W = getWidth(editor);
		int H = getHeight(editor);
		float a = editor ? 1f : fade;
		float max = Math.max(1f, t.getMaxHealth());
		float hp = Math.max(0f, t.getHealth());
		float absorb = t.getAbsorptionAmount();
		shownHealth = timer.approach(shownHealth, hp, 12f);
		trailHealth = trailHealth < shownHealth ? shownHealth : timer.approach(trailHealth, shownHealth, 3f);

		int st = style.get();
		int r = Math.min(cornerRadius.getInt(), H / 2);
		float hurtK = hitFlash.on() && t.hurtTime > 0 ? Math.min(1f, t.hurtTime / 10f) : 0f;

		// Background by selected style
		if (background.on()) {
			if (st == 2) { // Liquid Glass
				Smooth.liquidGlass(ctx, 0, 0, W, H, Math.max(6, r), a, Theme.accent);
			} else if (st == 1) { // Neon Cyber
				Render.shadow(ctx, 0, 0, W, H, r, a * 0.9f);
				Render.glow(ctx, 0, 0, W, H, Theme.accent, 0.55f * a);
				Render.round(ctx, 0, 0, W, H, Render.mulAlpha(0xD8090D18, a), r);
				Render.roundOutline(ctx, 0, 0, W, H, Render.mulAlpha(Theme.accent, a), r);
			} else if (st == 3) { // Minimal
				Render.round(ctx, 0, 0, W, H, Render.mulAlpha(0x980A0D14, a), r);
				ctx.fill(0, H - 2, W, H, Render.mulAlpha(Theme.accent, a));
			} else { // Starfall Card or Compact
				Render.shadow(ctx, 0, 0, W, H, r, a * 0.8f);
				if (Theme.glow) Render.glow(ctx, 0, 0, W, H, Theme.accent, 0.25f * a);
				Render.round(ctx, 0, 0, W, H, Render.mulAlpha(bgColor() | 0xA8000000, a), r);
				Render.roundOutline(ctx, 0, 0, W, H, Render.mulAlpha(Render.withAlpha(Theme.LINE, 185), a), r);
				ctx.fillGradient(3, 1, W - 3, 14, Render.mulAlpha(0x18FFFFFF, a), 0x00FFFFFF);
			}
			if (hurtK > 0.02f) {
				Render.round(ctx, 0, 0, W, H, Render.mulAlpha(Render.withAlpha(0xFFFF3A52, Math.round(hurtK * 95f)), a), r);
			}
		}

		if (st == 0 || st == 4) {
			Render.round(ctx, 2, 6, 2, H - 12, Render.mulAlpha(Theme.accent, a), 1);
		}

		int textX = 9;
		if (model.on()) {
			int box = st == 4 ? 26 : 40;
			int mx = 7, my = (H - box) / 2;
			Render.round(ctx, mx, my, box, box, Render.mulAlpha(0x55060912, a), Math.min(4, r));
			Render.roundOutline(ctx, mx, my, box, box, Render.mulAlpha(Render.withAlpha(hurtK > 0.1f ? 0xFFFF4D62 : Theme.accent, 115), a), Math.min(4, r));
			if (a > 0.5f) {
				int sc = st == 4 ? (t instanceof PlayerEntity ? 11 : 9) : (t instanceof PlayerEntity ? 17 : 14);
				InventoryScreen.drawEntity(ctx, mx, my, mx + box, my + box, sc, 0.0625f, 25, 15, t);
			}
			textX = mx + box + 6;
		}

		String name = t.getDisplayName().getString();
		int maxTextW = W - textX - 8;
		if (font().getWidth(name) > maxTextW) name = font().trimToWidth(name, Math.max(16, maxTextW - 6)) + "…";
		ctx.drawText(font(), name, textX, st == 4 ? 5 : 7, Render.mulAlpha(textColor(0), a), shadow.on());

		int bx = textX;
		int by = st == 4 ? 17 : 20;
		int bw = W - textX - 8;
		int bh = st == 4 ? Math.min(6, barHeight.getInt()) : barHeight.getInt();
		int br = Math.min(bh / 2, 4);
		Render.round(ctx, bx, by, bw, bh, Render.mulAlpha(0x75000000, a), br);

		int trail = Math.round(bw * Math.min(1f, trailHealth / max));
		int fill = Math.round(bw * Math.min(1f, shownHealth / max));
		if (trail > fill) Render.round(ctx, bx, by, trail, bh, Render.mulAlpha(0xFFFFFFFF, a * 0.55f), br);

		float hpFrac = Math.min(1f, hp / max);
		int leftCol = resolveBarColor(hpFrac, 0f);
		int rightCol = resolveBarColor(hpFrac, 1f);
		if (fill > 0) {
			if (leftCol == rightCol || fill < 8) {
				Render.round(ctx, bx, by, fill, bh, Render.mulAlpha(leftCol, a), br);
			} else {
				int segs = Math.min(16, Math.max(2, fill / 5));
				for (int i = 0; i < segs; i++) {
					int sx0 = bx + (i * fill) / segs;
					int sx1 = bx + ((i + 1) * fill) / segs;
					int c = resolveBarColor(hpFrac, i / (float) Math.max(1, segs - 1));
					ctx.fill(sx0, by, sx1, by + bh, Render.mulAlpha(c, a));
				}
			}
			if (fill > 6 && bh >= 5) {
				ctx.fill(bx + 2, by + 1, bx + fill - 2, by + 2, Render.mulAlpha(0x58FFFFFF, a));
			}
		}
		if (absorb > 0f) {
			int aw = Math.min(bw, Math.round(bw * Math.min(1f, absorb / max)));
			ctx.fill(bx, by + bh - 1, bx + aw, by + bh, Render.mulAlpha(0xFFFFD84D, a));
		}

		if (st == 4) {
			// Compact single-line HP & distance
			String info = showPercent.on() ? Math.round(hpFrac * 100f) + "%" : String.format(Locale.ROOT, "%.1f ❤", hp);
			ctx.drawText(font(), info, bx, by + bh + 2, Render.mulAlpha(leftCol, a), shadow.on());
			return;
		}

		int rowY = by + bh + 3;
		String hpText = showPercent.on()
			? String.format(Locale.ROOT, "%.0f%% (%.1f)", hpFrac * 100f, hp)
			: String.format(Locale.ROOT, "%.1f ❤%s", hp, absorb > 0.1f ? String.format(Locale.ROOT, " +%.0f", absorb) : "");
		ctx.drawText(font(), hpText, bx, rowY, Render.mulAlpha(leftCol, a), shadow.on());

		boolean self = mc().player == null || t == mc().player;
		if (showDistance.on() && !self) {
			String dist = String.format(Locale.ROOT, L.t("%.1f м"), mc().player.distanceTo(t));
			ctx.drawText(font(), dist, W - 8 - font().getWidth(dist), rowY, Render.mulAlpha(0xFFB8C2D6, a), shadow.on());
		}

		int nextY = rowY + 11;
		if (showArmor.on()) {
			int arm = t.getArmor();
			Render.round(ctx, bx, nextY, bw, 3, Render.mulAlpha(0x55000000, a), 1);
			if (arm > 0) {
				int aw = Math.round(bw * Math.min(1f, arm / 20f));
				Render.round(ctx, bx, nextY, aw, 3, Render.mulAlpha(0xFF7CC4FF, a), 1);
			}
			nextY += 5;
		}

		if (compare.on() && !self && nextY + 9 <= H - 2) {
			float mine = mc().player.getHealth() / Math.max(1f, mc().player.getMaxHealth());
			float theirs = hp / max;
			boolean win = mine > theirs + 0.05f, lose = mine + 0.05f < theirs;
			int stCol = win ? 0xFF4BE08A : lose ? 0xFFFF5E73 : 0xFFFFD25B;
			String stTxt = win ? L.t("Побеждаешь") : lose ? L.t("Проигрываешь") : L.t("Ничья");
			int pillW = font().getWidth(stTxt) + 8;
			Render.round(ctx, bx, nextY, pillW, 10, Render.mulAlpha(Render.withAlpha(stCol, 45), a), 3);
			ctx.drawText(font(), stTxt, bx + 4, nextY + 1, Render.mulAlpha(stCol, a), false);
		} else if (editor && nextY + 9 <= H - 2) {
			ctx.drawText(font(), L.t("Предпросмотр"), bx, nextY + 1, Render.mulAlpha(0xFFB8C2D6, a), shadow.on());
		}
	}
}
