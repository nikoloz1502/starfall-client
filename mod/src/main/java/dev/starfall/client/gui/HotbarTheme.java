package dev.starfall.client.gui;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;

import java.util.function.BiConsumer;

/**
 * Starfall customizable & freely draggable Hotbar + Status Bars:
 *  - 7 distinct visual styles (Starfall Glass, Liquid Glass Capsule, Neon Cyber, Minimal Strip,
 *    Minecraft Classic+, Floating Dock, Transparent)
 *  - Horizontal & Vertical orientation, custom scale, drag anywhere in HudEditorScreen!
 */
public final class HotbarTheme {
	private static final FrameTimer TIMER = new FrameTimer();
	private static float selPos = -1, selVel = 0, shownHealth = -1, shownFood = -1;

	private HotbarTheme() {
	}

	public static void register() {
		replace(VanillaHudElements.HOTBAR, HotbarTheme::hotbar);
		replace(VanillaHudElements.HEALTH_BAR, HotbarTheme::health);
		replace(VanillaHudElements.FOOD_BAR, HotbarTheme::food);
		replace(VanillaHudElements.ARMOR_BAR, HotbarTheme::armor);
		replace(VanillaHudElements.AIR_BAR, HotbarTheme::air);
		HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, vanilla -> (ctx, tick) -> {
			if (active() && ourXp()) xp(ctx);
			else vanilla.render(ctx, tick);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, vanilla -> (ctx, tick) -> {
			if (active() && ourXp()) level(ctx);
			else vanilla.render(ctx, tick);
		});
	}

	private static void replace(Identifier id, BiConsumer<DrawContext, RenderTickCounter> ours) {
		HudElementRegistry.replaceElement(id, (HudElement vanilla) -> (ctx, tick) -> {
			if (active()) ours.accept(ctx, tick);
			else vanilla.render(ctx, tick);
		});
	}

	private static MinecraftClient mc() {
		return MinecraftClient.getInstance();
	}

	private static InterfaceModule ui() {
		return ModuleManager.INTERFACE;
	}

	public static boolean active() {
		MinecraftClient mc = mc();
		return ui().customHotbar.on() && mc.player != null && mc.interactionManager != null
			&& mc.interactionManager.getCurrentGameMode() != GameMode.SPECTATOR;
	}

	private static boolean statusBars() {
		return mc().interactionManager.hasStatusBars() && mc().getCameraEntity() instanceof PlayerEntity;
	}

	private static boolean ourXp() {
		MinecraftClient mc = mc();
		return ui().customXp.on() && !mc.player.networkHandler.getWaypointHandler().hasWaypoint()
			&& mc.player.getJumpingMount() == null && mc.interactionManager.hasExperienceBar();
	}

	private static boolean isVertical() {
		return ui().hotbarOrientation.is(1);
	}

	private static float hotbarScale() {
		return ui().hotbarScale.getFloat();
	}

	/** Returns screen-space bounding box [x, y, w, h] of the hotbar for HudEditorScreen dragging. */
	public static float[] bounds(int sw, int sh) {
		float sc = hotbarScale();
		float w = (isVertical() ? 22f : 182f) * sc;
		float h = (isVertical() ? 182f : 22f) * sc;
		float x = (ui().hotbarPosX.getFloat() / 100f) * Math.max(0f, sw - w);
		float y = (ui().hotbarPosY.getFloat() / 100f) * Math.max(0f, sh - h);
		return new float[]{x, y, w, h};
	}

	/** Updates hotbar position from HudEditorScreen pixel coordinates. */
	public static void setPosition(int sw, int sh, double nx, double ny) {
		float[] b = bounds(sw, sh);
		float maxX = Math.max(1f, sw - b[2]);
		float maxY = Math.max(1f, sh - b[3]);
		double px = Math.max(0.0, Math.min(100.0, (nx / maxX) * 100.0));
		double py = Math.max(0.0, Math.min(100.0, (ny / maxY) * 100.0));
		ui().hotbarPosX.set(px);
		ui().hotbarPosY.set(py);
	}

	/** Draws a clean preview of the hotbar inside HudEditorScreen so it can be dragged anywhere. */
	public static void renderEditorPreview(DrawContext ctx) {
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		float[] b = bounds(sw, sh);
		float sc = hotbarScale();
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(b[0], b[1]);
		m.scale(sc, sc);
		drawHotbarBody(ctx, null, 0, isVertical(), true);
		m.popMatrix();
	}

	// ---------------------------------------------------------------- styled surfaces

	private static void drawSurface(DrawContext ctx, float x, float y, float w, float h, int style) {
		switch (style) {
			case 1 -> { // Liquid Glass Capsule
				float r = Math.min(w, h) * 0.45f;
				Smooth.rect(ctx, x - 1, y + 1.5f, w + 2, h + 1.5f, 0x36000000, r + 1f);
				Smooth.rect(ctx, x, y, w, h, Render.withAlpha(Theme.BACKDROP, 0x62), r);
				Smooth.liquidGlass(ctx, x, y, w, h, r, 1.05f, Theme.accent);
			}
			case 2 -> { // Neon Cyber
				Smooth.rect(ctx, x, y, w, h, 0xCC0A0E18, 4f);
				Smooth.outline(ctx, x, y, w, h, Theme.accent, 4f, 1);
				if (Theme.glow) Smooth.glow(ctx, x, y, w, h, Theme.accent, 0.48f, 4f);
				ctx.fill(Math.round(x + 6), Math.round(y), Math.round(x + w - 6), Math.round(y + 1), Render.withAlpha(Theme.accent, 230));
			}
			case 3 -> { // Minimal Strip
				Smooth.rect(ctx, x, y, w, h, 0x820B0F18, 3f);
				ctx.fill(Math.round(x), Math.round(y + h - 1), Math.round(x + w), Math.round(y + h), Render.withAlpha(Theme.accent, 150));
			}
			case 4 -> { // Minecraft Classic+
				int ix = Math.round(x), iy = Math.round(y), iw = Math.round(w), ih = Math.round(h);
				ctx.fill(ix - 1, iy - 1, ix + iw + 1, iy + ih + 1, 0xE8161A22);
				ctx.fill(ix, iy, ix + iw, iy + ih, 0xD82B303B);
				ctx.fill(ix, iy, ix + iw, iy + 1, 0x66FFFFFF);
				ctx.fill(ix, iy, ix + 1, iy + ih, 0x48FFFFFF);
				ctx.fill(ix, iy + ih - 1, ix + iw, iy + ih, 0x88000000);
				ctx.fill(ix + iw - 1, iy, ix + iw, iy + ih, 0x77000000);
			}
			case 5 -> { // Floating Dock (macOS / iOS style)
				float r = 9f;
				Smooth.rect(ctx, x - 2, y + 2.5f, w + 4, h + 2.5f, 0x48000000, r + 1.5f);
				Smooth.rect(ctx, x, y, w, h, Render.withAlpha(Theme.BACKDROP, 0xB8), r);
				Smooth.outline(ctx, x, y, w, h, 0x55FFFFFF, r, 1);
				Smooth.hairline(ctx, x + r, x + w - r, y + 1f / Smooth.scale(), 0x48FFFFFF);
			}
			case 6 -> { // Transparent (ultra clean)
				Smooth.rect(ctx, x, y, w, h, 0x26000000, 5f);
			}
			default -> { // 0: Starfall (Glass / Theme default)
				float r = 6f;
				if (Theme.smooth) Smooth.rect(ctx, x - 1, y + 1.5f, w + 2, h + 1.5f, 0x38000000, r + 1f);
				if (Theme.liquidGlass) {
					if (!Theme.glass) Smooth.rect(ctx, x, y, w, h, Render.withAlpha(Theme.BACKDROP, 0x70), r);
					Smooth.liquidGlass(ctx, x, y, w, h, r, 1f, Theme.accent);
				} else if (Theme.glass) {
					Render.round(ctx, (int) x, (int) y, (int) w, (int) h, 0x40FFFFFF, 2);
				} else {
					int bg = Render.withAlpha(Theme.BACKDROP, 0xDF);
					if (Theme.smooth) {
						Smooth.rect(ctx, x, y, w, h, bg, r);
						Smooth.outline(ctx, x, y, w, h, Render.withAlpha(Theme.LINE, 0xB8), r, 1);
						Smooth.hairline(ctx, x + r, x + w - r, y + 1f / Smooth.scale(), 0x2CFFFFFF);
					} else {
						Render.round(ctx, (int) x, (int) y, (int) w, (int) h, bg, 2);
						Render.roundOutline(ctx, (int) x, (int) y, (int) w, (int) h, Render.withAlpha(Theme.LINE, 0xB8), 2);
					}
				}
			}
		}
	}

	private static void shape(DrawContext ctx, float x, float y, float w, float h, int color, float r) {
		if (Theme.smooth) Smooth.rect(ctx, x, y, w, h, color, r);
		else ctx.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), color);
	}

	private static void smallText(DrawContext ctx, String s, float x, float y, int color, float scale) {
		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(scale, scale);
		ctx.drawText(mc().textRenderer, s, 0, 0, color, true);
		m.popMatrix();
	}

	// ---------------------------------------------------------------- hotbar

	private static void hotbar(DrawContext ctx, RenderTickCounter tick) {
		TIMER.tick();
		PlayerEntity p = mc().player;
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		float[] b = bounds(sw, sh);
		float sc = hotbarScale();
		boolean vert = isVertical();

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(b[0], b[1]);
		m.scale(sc, sc);
		drawHotbarBody(ctx, tick, p.getInventory().getSelectedSlot(), vert, false);

		int seed = 1;
		for (int i = 0; i < 9; i++) {
			int ix = vert ? 3 : 3 + i * 20;
			int iy = vert ? 3 + i * 20 : 3;
			item(ctx, ix, iy, tick, p, p.getInventory().getStack(i), seed++);
		}

		ItemStack off = p.getOffHandStack();
		if (!off.isEmpty()) {
			int style = ui().hotbarStyle.get();
			boolean left = p.getMainArm().getOpposite() == Arm.LEFT;
			float ox = vert ? 0f : (left ? -26f : 186f);
			float oy = vert ? 186f : 0f;
			drawSurface(ctx, ox, oy, 22, 22, style);
			item(ctx, Math.round(ox) + 3, Math.round(oy) + 3, tick, p, off, seed);
		}
		m.popMatrix();
	}

	private static void drawHotbarBody(DrawContext ctx, RenderTickCounter tick, int sel, boolean vert, boolean preview) {
		int style = ui().hotbarStyle.get();
		float w = vert ? 22f : 182f;
		float h = vert ? 182f : 22f;
		drawSurface(ctx, 0f, 0f, w, h, style);

		// Individual slots
		for (int i = 0; i < 9; i++) {
			float sx = vert ? 2f : 2f + i * 20f;
			float sy = vert ? 2f + i * 20f : 2f;
			if (style == 4) { // Minecraft Classic+ recessed slot
				int ix = Math.round(sx), iy = Math.round(sy);
				ctx.fill(ix, iy, ix + 18, iy + 18, 0x8012161E);
				ctx.fill(ix, iy, ix + 18, iy + 1, 0x9005070A);
				ctx.fill(ix, iy, ix + 1, iy + 18, 0x8005070A);
				ctx.fill(ix, iy + 17, ix + 18, iy + 18, 0x38FFFFFF);
				ctx.fill(ix + 17, iy, ix + 18, iy + 18, 0x2CFFFFFF);
			} else if (style != 6) {
				int slotCol = style == 2 ? 0x45121B2E : (style == 5 ? 0x36FFFFFF : (Theme.glass ? 0x22000000 : 0x30000000));
				shape(ctx, sx, sy, 18, 18, slotCol, style == 1 || style == 5 ? 6f : 4f);
			}
		}

		// Smoothly gliding active slot highlight
		float target = 1f + sel * 20f;
		float pos;
		if (preview) {
			pos = target;
			selVel = 0f;
		} else {
			float prev = selPos < 0 ? target : selPos;
			selPos = selPos < 0 ? target : TIMER.approach(selPos, target, 19f);
			selVel = Math.abs(selPos - prev) * 0.25f;
			pos = selPos;
		}
		float hx = vert ? 1f : pos;
		float hy = vert ? pos : 1f;

		if (style == 1 || (style == 0 && Theme.liquidGlass)) {
			Smooth.liquidGlassPill(ctx, hx, hy, 20, 20, 6.5f, 1.0f, Theme.accent, selVel);
			if (Theme.glow) Smooth.glow(ctx, hx, hy, 20, 20, Theme.accent, 0.45f, 6.5f);
		} else if (style == 2) { // Neon Cyber highlight
			shape(ctx, hx, hy, 20, 20, Render.withAlpha(Theme.accent, 0x58), 4f);
			Smooth.outline(ctx, hx, hy, 20, 20, 0xFFFFFFFF, 4f, 1);
			if (Theme.glow) Smooth.glow(ctx, hx, hy, 20, 20, Theme.accent, 0.72f, 4f);
		} else if (style == 3) { // Minimal underline
			shape(ctx, hx, hy, 20, 20, Render.withAlpha(Theme.accent, 0x35), 3f);
			if (vert) ctx.fill(Math.round(hx), Math.round(hy + 2), Math.round(hx + 2), Math.round(hy + 18), Theme.accent);
			else ctx.fill(Math.round(hx + 2), Math.round(hy + 18), Math.round(hx + 18), Math.round(hy + 20), Theme.accent);
		} else if (style == 4) { // Minecraft Classic+ crisp white-gold selector
			int ix = Math.round(hx), iy = Math.round(hy);
			Render.outline(ctx, ix, iy, 20, 20, 0xFFE6ECF5);
			Render.outline(ctx, ix + 1, iy + 1, 18, 18, Theme.accent);
		} else if (style == 5) { // Floating Dock pill + dot indicator
			Smooth.rect(ctx, hx, hy, 20, 20, Render.withAlpha(Theme.accent, 0x48), 7f);
			Smooth.outline(ctx, hx, hy, 20, 20, Render.withAlpha(Theme.accent, 0xD0), 7f, 1);
			if (!vert) Smooth.rect(ctx, hx + 7.5f, hy + 18.5f, 5f, 1.8f, Theme.accent, 0.9f);
		} else {
			shape(ctx, hx, hy, 20, 20, Render.withAlpha(Theme.accent, 0x50), 5);
			if (Theme.smooth) {
				Smooth.outline(ctx, hx, hy, 20, 20, Theme.accent, 5, Math.max(1, Math.round(Smooth.scale() * 0.67f)));
				if (Theme.glow) Smooth.glow(ctx, hx, hy, 20, 20, Theme.accent, 0.6f, 5);
			} else {
				Render.outline(ctx, Math.round(hx), Math.round(hy), 20, 20, Theme.accent);
			}
		}
	}

	private static void item(DrawContext ctx, int x, int y, RenderTickCounter tick, PlayerEntity p, ItemStack stack, int seed) {
		if (stack.isEmpty()) return;
		float f = stack.getBobbingAnimationTime() - tick.getTickProgress(false);
		var m = ctx.getMatrices();
		if (f > 0) {
			float g = 1f + f / 5f;
			m.pushMatrix();
			m.translate(x + 8, y + 12);
			m.scale(1f / g, (g + 1f) / 2f);
			m.translate(-(x + 8), -(y + 12));
		}
		ctx.drawItem(p, stack, x, y, seed);
		if (f > 0) m.popMatrix();
		ctx.drawStackOverlay(mc().textRenderer, stack, x, y);
	}

	// ---------------------------------------------------------------- status bars anchored to hotbar

	/** Anchor [anchorLeftX, anchorTopY, scale] for status bars (follows horizontal hotbar, stays bottom-center for vertical). */
	private static float[] statusAnchor(DrawContext ctx) {
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		if (isVertical()) {
			return new float[]{sw / 2f - 91f, sh - 2f, 1f};
		}
		float[] b = bounds(sw, sh);
		float sc = hotbarScale();
		// If hotbar is dragged near top of screen, flip bars BELOW the hotbar so they stay visible!
		if (b[1] < 32f * sc) {
			return new float[]{b[0], b[1] + b[3] + 28f * sc, sc};
		}
		return new float[]{b[0], b[1] + b[3], sc};
	}

	public static float[] foodBar(DrawContext ctx) {
		float[] a = statusAnchor(ctx);
		float sc = a[2];
		return new float[]{a[0] + 101f * sc, a[1] - 39f * sc, 81f * sc, 8f * sc};
	}

	private static void bar(DrawContext ctx, float x, float y, float w, float hgt, float frac, int color, String label, boolean rightAligned) {
		shape(ctx, x, y, w, hgt, Theme.glass ? 0x40000000 : 0x90000000, hgt / 2);
		float fw = Math.max(0, Math.min(1, frac)) * w;
		if (fw > 0.5f) {
			shape(ctx, rightAligned ? x + w - fw : x, y, fw, hgt, color, hgt / 2);
			if (Theme.smooth) Smooth.hairline(ctx, (rightAligned ? x + w - fw : x) + hgt / 2, (rightAligned ? x + w : x + fw) - hgt / 2,
				y + 1f / Smooth.scale(), 0x60FFFFFF);
		}
		if (Theme.glass && Theme.smooth) Smooth.outline(ctx, x, y, w, hgt, 0x50FFFFFF, hgt / 2, 1);
		if (label != null && ui().barNumbers.on()) {
			float s = 0.75f;
			float tw = mc().textRenderer.getWidth(label) * s;
			smallText(ctx, label, rightAligned ? x + w - tw - 3 : x + 3, y + (hgt - 8 * s) / 2 + 0.5f, 0xFFFFFFFF, s);
		}
	}

	private static void health(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		float[] a = statusAnchor(ctx);
		float max = Math.max(1f, p.getMaxHealth()), hp = Math.max(0, p.getHealth()), absorb = p.getAbsorptionAmount();
		shownHealth = shownHealth < 0 ? hp : TIMER.approach(shownHealth, hp, 10f);
		int color = p.hasStatusEffect(StatusEffects.POISON) ? 0xFF6BBF3A : p.hasStatusEffect(StatusEffects.WITHER) ? 0xFF4A4A4A
			: p.isFrozen() ? 0xFF8FD3FF : 0xFFE8424F;
		if (hp <= 4 && (System.currentTimeMillis() / 300) % 2 == 0) color = Render.lerpColor(color, 0xFFFFFFFF, 0.35f);
		if (p.hurtTime > 0) color = Render.lerpColor(color, 0xFFFFFFFF, p.hurtTime / 20f);
		String label = "❤ " + (int) Math.ceil(hp) + (absorb > 0 ? " +" + (int) Math.ceil(absorb) : "");

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		bar(ctx, 0, -39, 81, 8, shownHealth / max, color, label, false);
		if (absorb > 0) shape(ctx, 0, -42, 81 * Math.min(1f, absorb / max), 2, 0xFFFFD25B, 1);
		m.popMatrix();
	}

	private static void food(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		if (p.getVehicle() instanceof LivingEntity) return;
		float[] a = statusAnchor(ctx);
		int food = p.getHungerManager().getFoodLevel();
		shownFood = shownFood < 0 ? food : TIMER.approach(shownFood, food, 10f);
		int color = p.hasStatusEffect(StatusEffects.HUNGER) ? 0xFF7FA34A : 0xFFE39A3B;

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		bar(ctx, 101, -39, 81, 8, shownFood / 20f, color, food + " ◆", true);
		if (ModuleManager.SATURATION.isEnabled()) {
			float sat = Math.min(20f, p.getHungerManager().getSaturationLevel());
			if (sat > 0) shape(ctx, 101 + 81 * (1 - sat / 20f), -31.5f, 81 * sat / 20f, 1.5f, 0xFFFFE27A, 0.75f);
		}
		m.popMatrix();
	}

	private static void armor(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		int armor = mc().player.getArmor();
		if (armor <= 0) return;
		float[] a = statusAnchor(ctx);
		boolean absorbing = mc().player.getAbsorptionAmount() > 0;

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		bar(ctx, 0, -(absorbing ? 47 : 44), 81, 3, armor / 20f, 0xFF8FB7E8, null, false);
		m.popMatrix();
	}

	private static void air(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		int max = p.getMaxAir(), air = Math.min(p.getAir(), max);
		if (!p.isSubmergedIn(FluidTags.WATER) && air >= max) return;
		float[] a = statusAnchor(ctx);

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		bar(ctx, 101, -44, 81, 3, Math.max(0, air) / (float) max, 0xFF7FE0FF, null, true);
		m.popMatrix();
	}

	private static void xp(DrawContext ctx) {
		PlayerEntity p = mc().player;
		float[] a = statusAnchor(ctx);

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		shape(ctx, 0, -27, 182, 3, Theme.glass ? 0x40000000 : 0x90000000, 1.5f);
		float fw = 182 * Math.max(0, Math.min(1, p.experienceProgress));
		if (fw > 0.5f) shape(ctx, 0, -27, fw, 3, Render.lerpColor(0xFF7CF25A, Theme.accent, 0.35f), 1.5f);
		m.popMatrix();
	}

	private static void level(DrawContext ctx) {
		int lvl = mc().player.experienceLevel;
		if (lvl <= 0) return;
		float[] a = statusAnchor(ctx);
		String s = String.valueOf(lvl);
		float sc = 0.85f;
		float tw = mc().textRenderer.getWidth(s) * sc;

		var m = ctx.getMatrices();
		m.pushMatrix();
		m.translate(a[0], a[1]);
		m.scale(a[2], a[2]);
		smallText(ctx, s, 91f - tw / 2f, -38.5f, 0xFF8CF86A, sc);
		m.popMatrix();
	}
}
