package dev.starfall.client.module.game;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.Render;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.GameMode;

/**
 * Advanced Starfall Crosshair:
 *  - 9 styles (Cross, Cross+Dot, Dot, Circle, Circle+Dot, Circle+Cross, T-Shape, Chevron, Diamond)
 *  - 1-click Pro Presets
 *  - Smooth dynamic spread (sprint, jump, attack swing, bow draw tension)
 *  - Smart target color switching (hostile/player vs passive) + Rainbow option
 *  - Integrated 1.9+ attack cooldown indicator (bar or radial arc) & hit confirmation flash
 */
public class CrosshairModule extends Module {
	private final ModeSetting style = add(new ModeSetting("style", "Стиль прицела", 1,
		"Крест", "Крест + точка", "Точка", "Круг", "Круг + точка", "Круг + крест", "Буква T", "Стрелка (Шеврон)", "Ромб"));
	private final ActionSetting nextPreset = add(new ActionSetting("preset", "Готовый пресет", "Следующий", this::cyclePreset));
	private final ColorSetting color = add(new ColorSetting("color", "Основной цвет", 0xFF5BE37D));
	private final BoolSetting rainbow = add(new BoolSetting("rainbow", "Радужный перелив", false));
	private final BoolSetting targetColor = add(new BoolSetting("target_color", "Менять цвет при наведении на цель", true));
	private final ColorSetting hostileColor = add(new ColorSetting("hostile_color", "Цвет врагов и игроков", 0xFFFF4B5C))
		.visibleWhen(() -> targetColor.on());
	private final ColorSetting passiveColor = add(new ColorSetting("passive_color", "Цвет мирных мобов", 0xFF4FD1C5))
		.visibleWhen(() -> targetColor.on());

	private final SliderSetting size = add(new SliderSetting("size", "Длина линий / радиус", 1, 14, 1, 5));
	private final SliderSetting gap = add(new SliderSetting("gap", "Отступ от центра", 0, 10, 1, 2));
	private final SliderSetting thickness = add(new SliderSetting("thickness", "Толщина", 1, 4, 1, 1));
	private final SliderSetting dotSize = add(new SliderSetting("dot_size", "Размер точки", 1, 4, 1, 1));
	private final SliderSetting opacity = add(new SliderSetting("opacity", "Прозрачность", 20, 100, 5, 100, "%"));
	private final BoolSetting outline = add(new BoolSetting("outline", "Чёткая обводка", true));
	private final BoolSetting dynamicSpread = add(new BoolSetting("dynamic", "Динамический разлёт (движение / лук)", true));
	private final BoolSetting hitFlash = add(new BoolSetting("hit_flash", "Вспышка при попадании", true));
	private final ModeSetting attackIndicator = add(new ModeSetting("cooldown", "Индикатор перезарядки атаки", 1, "Выкл", "Полоска снизу", "Дуга вокруг"));
	private final BoolSetting showThirdPerson = add(new BoolSetting("third_person", "Показывать от 3-го лица (F5)", false));

	private final FrameTimer timer = new FrameTimer();
	private float dynGap = 0f;
	private int presetIdx = 0;

	public CrosshairModule() {
		super("crosshair", "Прицел", "Продвинутый прицел: 9 форм, пресеты, динамический разлёт, подсветка целей и индикатор атаки", Category.VISUAL, false);
	}

	private void cyclePreset() {
		presetIdx = (presetIdx + 1) % 5;
		switch (presetIdx) {
			case 0 -> { // PvP Dot
				style.set(2); dotSize.set(2.0); thickness.set(2.0); outline.set(true); color.set(0xFF4CF4FF); dynamicSpread.set(false);
			}
			case 1 -> { // CS Classic Cross
				style.set(0); size.set(5.0); gap.set(2.0); thickness.set(1.0); outline.set(true); color.set(0xFF5BE37D); dynamicSpread.set(true);
			}
			case 2 -> { // Starfall Circle+Dot
				style.set(4); size.set(6.0); gap.set(2.0); thickness.set(1.0); dotSize.set(1.0); outline.set(true); color.set(0xFFA88BFF); dynamicSpread.set(true);
			}
			case 3 -> { // Cyber Chevron
				style.set(7); size.set(5.0); gap.set(2.0); thickness.set(1.0); outline.set(true); color.set(0xFFFFD84D); dynamicSpread.set(true);
			}
			case 4 -> { // Thin T-Shape
				style.set(6); size.set(5.0); gap.set(2.0); thickness.set(1.0); outline.set(true); color.set(0xFFFFFFFF); dynamicSpread.set(true);
			}
		}
		dev.starfall.client.Config.save();
	}

	public boolean shouldDraw(MinecraftClient mc) {
		if (mc.options.hudHidden) return false;
		if (!showThirdPerson.on() && !mc.options.getPerspective().isFirstPerson()) return false;
		return mc.interactionManager == null || mc.interactionManager.getCurrentGameMode() != GameMode.SPECTATOR;
	}

	public void render(DrawContext ctx) {
		MinecraftClient mc = MinecraftClient.getInstance();
		timer.tick();
		int cx = ctx.getScaledWindowWidth() / 2;
		int cy = ctx.getScaledWindowHeight() / 2;

		// Dynamic spread computation
		float targetDyn = 0f;
		if (dynamicSpread.on() && mc.player != null) {
			if (!mc.player.isOnGround()) targetDyn += 2.8f;
			else if (mc.player.isSprinting()) targetDyn += 1.8f;
			else if (mc.player.getVelocity().horizontalLengthSquared() > 0.004) targetDyn += 0.9f;

			if (mc.player.handSwinging) targetDyn += 2.2f;
			if (mc.player.isUsingItem()) {
				var item = mc.player.getActiveItem().getItem();
				if (item instanceof BowItem || item instanceof CrossbowItem) {
					float draw = Math.min(1f, mc.player.getItemUseTime() / 20f);
					targetDyn -= draw * 2.2f;
				}
			}
		}

		// Hit flash impulse
		float hitBoost = 0f;
		if (hitFlash.on()) {
			long since = System.currentTimeMillis() - CombatTracker.lastHitMarker;
			if (since >= 0 && since < 170L) {
				hitBoost = 1f - since / 170f;
				targetDyn += hitBoost * 2.4f;
			}
		}
		dynGap = timer.approach(dynGap, targetDyn, 18f);

		// Determine active crosshair color
		int baseCol = rainbow.on()
			? Render.hsv((float) ((System.nanoTime() * 1.4e-10) % 1.0), 0.85f, 1.0f)
			: color.argb();

		if (targetColor.on() && mc.crosshairTarget instanceof EntityHitResult ehr) {
			Entity ent = ehr.getEntity();
			if (ent instanceof PlayerEntity || ent instanceof HostileEntity) {
				baseCol = hostileColor.argb();
			} else if (ent instanceof LivingEntity) {
				baseCol = passiveColor.argb();
			}
		}
		if (hitBoost > 0.01f) {
			baseCol = Render.lerpColor(baseCol, 0xFFFFFFFF, hitBoost * 0.72f);
		}

		float alpha = opacity.getFloat() / 100f;
		int mainCol = Render.mulAlpha(baseCol, alpha);
		int outCol = Render.mulAlpha(0xCC000000, alpha);

		int effGap = Math.max(0, Math.round(gap.getFloat() + dynGap));
		if (outline.on()) shape(ctx, cx, cy, outCol, 1, effGap);
		shape(ctx, cx, cy, mainCol, 0, effGap);

		// Optional hit confirmation corner ticks
		if (hitBoost > 0.05f) {
			int hc = Render.mulAlpha(0xFFFF5566, alpha * hitBoost);
			int d0 = Math.max(3, effGap + 2);
			int d1 = d0 + 3;
			for (int k = d0; k <= d1; k++) {
				ctx.fill(cx - k, cy - k, cx - k + 1, cy - k + 1, hc);
				ctx.fill(cx + k, cy - k, cx + k + 1, cy - k + 1, hc);
				ctx.fill(cx - k, cy + k, cx - k + 1, cy + k + 1, hc);
				ctx.fill(cx + k, cy + k, cx + k + 1, cy + k + 1, hc);
			}
		}

		// Integrated 1.9+ attack cooldown indicator
		if (!attackIndicator.is(0) && mc.player != null) {
			float cd = mc.player.getAttackCooldownProgress(0.0f);
			if (cd < 0.995f) {
				renderCooldown(ctx, cx, cy, cd, mainCol, outCol, effGap);
			}
		}
	}

	private void renderCooldown(DrawContext ctx, int cx, int cy, float cd, int col, int outCol, int effGap) {
		if (attackIndicator.is(1)) { // Crisp bar below crosshair
			int bw = 16;
			int bx = cx - bw / 2;
			int by = cy + Math.max(9, effGap + size.getInt() + 4);
			ctx.fill(bx - 1, by - 1, bx + bw + 1, by + 3, outCol);
			int fw = Math.max(1, Math.round(bw * cd));
			ctx.fill(bx, by, bx + fw, by + 2, col);
		} else { // Radial arc around crosshair
			double r = Math.max(7, effGap + size.getInt() + 3);
			int steps = 28;
			int filled = Math.round(steps * cd);
			for (int i = 0; i < filled; i++) {
				double a = -Math.PI / 2.0 + (Math.PI * 2.0 * i / steps);
				int px = cx + (int) Math.round(Math.cos(a) * r);
				int py = cy + (int) Math.round(Math.sin(a) * r);
				ctx.fill(px, py, px + 1, py + 1, col);
			}
		}
	}

	private void shape(DrawContext ctx, int cx, int cy, int c, int grow, int g) {
		int t = thickness.getInt();
		int s = size.getInt();
		int ds = dotSize.getInt();
		int lo = -(t - 1) / 2 - grow;
		int hi = t / 2 + 1 + grow;
		int dLo = -(ds - 1) / 2 - grow;
		int dHi = ds / 2 + 1 + grow;

		switch (style.get()) {
			case 0, 1, 6 -> { // Cross, Cross+Dot, T-Shape
				ctx.fill(cx - g - s - grow, cy + lo, cx - g + grow, cy + hi, c);
				ctx.fill(cx + 1 + g - grow, cy + lo, cx + 1 + g + s + grow, cy + hi, c);
				ctx.fill(cx + lo, cy + 1 + g - grow, cx + hi, cy + 1 + g + s + grow, c);
				if (style.get() != 6) ctx.fill(cx + lo, cy - g - s - grow, cx + hi, cy - g + grow, c);
				if (style.get() == 1) ctx.fill(cx + dLo, cy + dLo, cx + dHi, cy + dHi, c);
			}
			case 2 -> { // Dot
				int r = Math.max(1, ds) + 1;
				ctx.fill(cx - r / 2 - grow, cy - r / 2 - grow, cx - r / 2 + r + grow, cy - r / 2 + r + grow, c);
			}
			case 3, 4, 5 -> { // Circle, Circle+Dot, Circle+Cross
				double radius = g + s * 0.55 + 2.0;
				int steps = (int) Math.max(28, radius * 9);
				for (int i = 0; i < steps; i++) {
					double a = Math.PI * 2.0 * i / steps;
					int px = cx + (int) Math.round(Math.cos(a) * radius);
					int py = cy + (int) Math.round(Math.sin(a) * radius);
					ctx.fill(px + lo, py + lo, px + hi, py + hi, c);
				}
				if (style.get() == 4) {
					ctx.fill(cx + dLo, cy + dLo, cx + dHi, cy + dHi, c);
				} else if (style.get() == 5) {
					int rOut = (int) Math.round(radius);
					int arm = Math.max(2, s / 2 + 1);
					ctx.fill(cx - rOut - arm - grow, cy + lo, cx - rOut + grow, cy + hi, c);
					ctx.fill(cx + rOut - grow, cy + lo, cx + rOut + arm + grow, cy + hi, c);
					ctx.fill(cx + lo, cy - rOut - arm - grow, cx + hi, cy - rOut + grow, c);
					ctx.fill(cx + lo, cy + rOut - grow, cx + hi, cy + rOut + arm + grow, c);
				}
			}
			case 7 -> { // Chevron (Arrow)
				for (int i = 0; i <= s; i++) {
					ctx.fill(cx - i + lo, cy + g + i + lo, cx - i + hi, cy + g + i + hi, c);
					ctx.fill(cx + i + lo, cy + g + i + lo, cx + i + hi, cy + g + i + hi, c);
				}
				ctx.fill(cx + dLo, cy + dLo, cx + dHi, cy + dHi, c);
			}
			case 8 -> { // Diamond
				int rad = Math.max(3, g + s / 2 + 2);
				for (int i = 0; i <= rad; i++) {
					int j = rad - i;
					ctx.fill(cx + i + lo, cy - j + lo, cx + i + hi, cy - j + hi, c);
					ctx.fill(cx + i + lo, cy + j + lo, cx + i + hi, cy + j + hi, c);
					ctx.fill(cx - i + lo, cy - j + lo, cx - i + hi, cy - j + hi, c);
					ctx.fill(cx - i + lo, cy + j + lo, cx - i + hi, cy + j + hi, c);
				}
				ctx.fill(cx + dLo, cy + dLo, cx + dHi, cy + dHi, c);
			}
		}
	}
}
