package dev.starfall.client.module.hud;

import dev.starfall.client.module.TextHudModule;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;

import java.util.Locale;

/**
 * AppleSkin-style saturation & food preview module:
 *  - Crisp golden AppleSkin outlines around each hunger icon (4-stage quarter fill per icon)
 *  - Pulsing preview of restored hunger & restored saturation while holding any edible item
 *  - Clean AppleSkin tooltip line showing +Hunger and +Saturation in inventories
 *  - Works seamlessly on BOTH vanilla hotbar AND Starfall's custom hotbar styles!
 */
public class SaturationModule extends TextHudModule {
	public final BoolSetting overlay = add(new BoolSetting("overlay", "Оверлей AppleSkin на еде", true));
	public final BoolSetting heldPreview = add(new BoolSetting("held_preview", "Превью еды в руке (мигание)", true));
	public final BoolSetting tooltips = add(new BoolSetting("tooltips", "Подсказка еды в инвентаре", true));
	public final BoolSetting showHudText = add(new BoolSetting("show_text", "Показывать текстовый виджет", false));
	public final BoolSetting showFood = add(new BoolSetting("food", "Показывать и голод в тексте", true));

	private static boolean tooltipRegistered = false;

	public SaturationModule() {
		super("saturation", "Насыщение (AppleSkin)", "Насыщенность еды как в AppleSkin: золотые контуры, превью еды в руке и подсказки", true, 0.005f, 0.21f, 70);
	}

	public static void registerTooltips() {
		if (tooltipRegistered) return;
		tooltipRegistered = true;
		ItemTooltipCallback.EVENT.register((stack, ctx, type, lines) -> {
			SaturationModule mod = dev.starfall.client.module.ModuleManager.SATURATION;
			if (mod == null || !mod.isEnabled() || !mod.tooltips.on() || stack == null || stack.isEmpty()) return;
			FoodComponent food = stack.get(DataComponentTypes.FOOD);
			if (food == null) return;
			int hunger = food.nutrition();
			float sat = food.saturation();
			if (hunger <= 0 && sat <= 0f) return;
			String txt = String.format(Locale.ROOT, "🍖 +%d %s  ·  ✦ +%.1f %s",
				hunger, L.t("Голод"), sat, L.t("Насыщение"));
			lines.add(Text.literal(txt).formatted(Formatting.GOLD));
		});
	}

	private HungerManager hunger() {
		return mc().player != null ? mc().player.getHungerManager() : null;
	}

	public static FoodComponent heldFood(PlayerEntity p) {
		if (p == null) return null;
		ItemStack main = p.getMainHandStack();
		FoodComponent f = main.get(DataComponentTypes.FOOD);
		if (f != null) return f;
		ItemStack off = p.getOffHandStack();
		return off.get(DataComponentTypes.FOOD);
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		if (!editor && !showHudText.on()) return;
		super.draw(ctx, editor);
	}

	@Override
	protected String text(boolean editor) {
		HungerManager h = hunger();
		float sat = h != null ? h.getSaturationLevel() : 5.6f;
		int food = h != null ? h.getFoodLevel() : 18;
		String s = String.format(Locale.ROOT, L.t("Насыщение %.1f"), sat);
		return showFood.on() ? s + L.t("  |  Голод ") + food : s;
	}

	/**
	 * AppleSkin-style saturation outlines + held-food restoration preview over the vanilla hunger bar.
	 * (When Starfall's custom hotbar is active, HotbarTheme calls drawAppleSkinIcons directly!)
	 */
	public void renderOverlay(DrawContext ctx) {
		if (!isEnabled() || !overlay.on() || mc().player == null || mc().interactionManager == null) return;
		if (dev.starfall.client.gui.HotbarTheme.active()) return;
		GameMode mode = mc().interactionManager.getCurrentGameMode();
		if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) return;
		PlayerEntity p = mc().player;
		HungerManager h = p.getHungerManager();
		int right = ctx.getScaledWindowWidth() / 2 + 91;
		int y = ctx.getScaledWindowHeight() - 39;
		drawAppleSkinIcons(ctx, right - 81, y, p, h.getFoodLevel(), h.getSaturationLevel(), false);
	}

	/**
	 * Draws crisp AppleSkin golden saturation outlines and pulsing held-food restoration preview
	 * across 10 hunger icon slots (81px wide, right-to-left).
	 */
	public void drawAppleSkinIcons(DrawContext ctx, int leftX, int y, PlayerEntity p, int foodLevel, float saturation, boolean starfallIcons) {
		if (!isEnabled() || !overlay.on()) return;
		float pulse = (float) (0.35 + 0.65 * (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 210.0)));

		FoodComponent held = heldPreview.on() ? heldFood(p) : null;
		int restoredFood = held != null ? Math.min(20, foodLevel + held.nutrition()) : foodLevel;
		float restoredSat = held != null ? Math.min(restoredFood, saturation + held.saturation()) : saturation;

		// 1. Pulsing hunger preview for held food (greenish-amber fill on icons that will be restored!)
		if (held != null && restoredFood > foodLevel) {
			int a = Math.round(pulse * 210f);
			int fillCol = (a << 24) | 0xF5A623;
			int hiCol = (a << 24) | 0xFFE58F;
			for (int i = 0; i < 10; i++) {
				int thresholdFull = (i + 1) * 2;
				int thresholdHalf = i * 2 + 1;
				if (restoredFood < thresholdHalf || foodLevel >= thresholdFull) continue;
				int ix = leftX + (9 - i) * 8 + (starfallIcons ? 0 : 1);
				boolean willFull = restoredFood >= thresholdFull;
				int w = willFull ? 7 : 4;
				int x0 = willFull ? ix : ix + 3;
				ctx.fill(x0, y + 1, x0 + w, y + 7, fillCol);
				ctx.fill(x0 + 1, y + 2, x0 + Math.max(2, w - 1), y + 4, hiCol);
			}
		}

		// 2. AppleSkin current golden saturation outlines (4-stage quarter border per icon, right-to-left)
		int goldMain = 0xFFFFD43B;
		int goldBright = 0xFFFFF3A8;
		int goldDark = 0xCC9A6500;
		for (int i = 0; i < 10; i++) {
			float iconSat = Math.max(0f, Math.min(2f, saturation - i * 2f));
			if (iconSat <= 0.05f) continue;
			int ix = leftX + (9 - i) * 8 + (starfallIcons ? 0 : 1);
			drawSaturationFrame(ctx, ix, y, iconSat / 2f, goldMain, goldBright, goldDark);
		}

		// 3. Pulsing AppleSkin preview of ADDED saturation from held food
		if (held != null && restoredSat > saturation + 0.05f) {
			int a = Math.round(pulse * 245f);
			int pMain = (a << 24) | 0xFFE45E;
			int pBright = (a << 24) | 0xFFFFFF;
			int pDark = (Math.round(pulse * 160f) << 24) | 0xB87A00;
			for (int i = 0; i < 10; i++) {
				float after = Math.max(0f, Math.min(2f, restoredSat - i * 2f));
				float before = Math.max(0f, Math.min(2f, saturation - i * 2f));
				if (after <= before + 0.05f) continue;
				int ix = leftX + (9 - i) * 8 + (starfallIcons ? 0 : 1);
				drawSaturationFrame(ctx, ix, y, after / 2f, pMain, pBright, pDark);
			}
		}
	}

	/** Draws a classic AppleSkin golden square/rounded frame around an 8x8 hunger icon according to fill fraction (0..1). */
	private static void drawSaturationFrame(DrawContext ctx, int x, int y, float frac, int col, int hi, int shadow) {
		int stages = frac >= 0.88f ? 4 : (frac >= 0.62f ? 3 : (frac >= 0.35f ? 2 : 1));
		// Stage 1: right edge (right-to-left growth like AppleSkin)
		ctx.fill(x + 6, y, x + 7, y + 7, col);
		ctx.fill(x + 7, y + 1, x + 8, y + 6, shadow);
		if (stages >= 2) {
			// Stage 2: top & bottom right half
			ctx.fill(x + 3, y - 1, x + 7, y, hi);
			ctx.fill(x + 3, y + 7, x + 7, y + 8, col);
		}
		if (stages >= 3) {
			// Stage 3: top & bottom left half
			ctx.fill(x, y - 1, x + 4, y, hi);
			ctx.fill(x, y + 7, x + 4, y + 8, col);
		}
		if (stages >= 4) {
			// Stage 4: full golden AppleSkin ring!
			ctx.fill(x - 1, y, x, y + 7, col);
			ctx.fill(x, y, x + 1, y + 1, hi);
		}
	}
}
