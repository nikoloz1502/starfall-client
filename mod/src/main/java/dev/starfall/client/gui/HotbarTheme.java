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

/** Starfall-styled bottom panel: hotbar slots, health, hunger, armor, air and experience, following the menu theme. */
public final class HotbarTheme {
	private static final FrameTimer TIMER = new FrameTimer();
	private static float selX = -1, selVel = 0, shownHealth = -1, shownFood = -1;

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

	/** Our panel is used when enabled and the player is not spectating. */
	public static boolean active() {
		MinecraftClient mc = mc();
		return ModuleManager.INTERFACE.customHotbar.on() && mc.player != null && mc.interactionManager != null
			&& mc.interactionManager.getCurrentGameMode() != GameMode.SPECTATOR;
	}

	private static boolean statusBars() {
		return mc().interactionManager.hasStatusBars() && mc().getCameraEntity() instanceof PlayerEntity;
	}

	private static boolean ourXp() {
		MinecraftClient mc = mc();
		return ModuleManager.INTERFACE.customXp.on() && !mc.player.networkHandler.getWaypointHandler().hasWaypoint()
			&& mc.player.getJumpingMount() == null && mc.interactionManager.hasExperienceBar();
	}

	// ---------------------------------------------------------------- surfaces

	private static void surface(DrawContext ctx, float x, float y, float w, float h, float r) {
		if (Theme.smooth) {
			Smooth.rect(ctx, x - 1, y + 1.5f, w + 2, h + 1.5f, 0x38000000, r + 1f);
		}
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
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		float x = cx - 91, y = h - 22;
		surface(ctx, x, y, 182, 22, 6);
		for (int i = 0; i < 9; i++) shape(ctx, x + 2 + i * 20, y + 2, 18, 18, Theme.glass ? 0x22000000 : 0x30000000, 4);

		int sel = p.getInventory().getSelectedSlot();
		float target = x + 1 + sel * 20;
		float prevSelX = selX < 0 ? target : selX;
		selX = selX < 0 ? target : TIMER.approach(selX, target, 19f);
		selVel = Math.abs(selX - prevSelX) * 0.25f;
		if (Theme.liquidGlass) {
			Smooth.liquidGlassPill(ctx, selX, y + 1, 20, 20, 6.5f, 1.0f, Theme.accent, selVel);
			if (Theme.glow) Smooth.glow(ctx, selX, y + 1, 20, 20, Theme.accent, 0.45f, 6.5f);
		} else {
			shape(ctx, selX, y + 1, 20, 20, Render.withAlpha(Theme.accent, 0x50), 5);
			if (Theme.smooth) {
				Smooth.outline(ctx, selX, y + 1, 20, 20, Theme.accent, 5, Math.max(1, Math.round(Smooth.scale() * 0.67f)));
				if (Theme.glow) Smooth.glow(ctx, selX, y + 1, 20, 20, Theme.accent, 0.6f, 5);
			} else {
				Render.outline(ctx, Math.round(selX), (int) y + 1, 20, 20, Theme.accent);
			}
		}

		int seed = 1;
		for (int i = 0; i < 9; i++) item(ctx, cx - 90 + i * 20 + 2, h - 19, tick, p, p.getInventory().getStack(i), seed++);

		ItemStack off = p.getOffHandStack();
		if (!off.isEmpty()) {
			boolean left = p.getMainArm().getOpposite() == Arm.LEFT;
			float ox = left ? x - 26 : x + 182 + 4;
			surface(ctx, ox, y, 22, 22, 6);
			item(ctx, Math.round(ox) + 3, h - 19, tick, p, off, seed);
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

	// ---------------------------------------------------------------- bars

	/** Geometry of the food bar, for the saturation overlay. */
	public static float[] foodBar(DrawContext ctx) {
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		return new float[]{cx + 10, h - 39, 81, 8};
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
		if (label != null && ModuleManager.INTERFACE.barNumbers.on()) {
			float s = 0.75f;
			float tw = mc().textRenderer.getWidth(label) * s;
			smallText(ctx, label, rightAligned ? x + w - tw - 3 : x + 3, y + (hgt - 8 * s) / 2 + 0.5f, 0xFFFFFFFF, s);
		}
	}

	private static void health(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		float max = Math.max(1f, p.getMaxHealth()), hp = Math.max(0, p.getHealth()), absorb = p.getAbsorptionAmount();
		shownHealth = shownHealth < 0 ? hp : TIMER.approach(shownHealth, hp, 10f);
		int color = p.hasStatusEffect(StatusEffects.POISON) ? 0xFF6BBF3A : p.hasStatusEffect(StatusEffects.WITHER) ? 0xFF4A4A4A
			: p.isFrozen() ? 0xFF8FD3FF : 0xFFE8424F;
		if (hp <= 4 && (System.currentTimeMillis() / 300) % 2 == 0) color = Render.lerpColor(color, 0xFFFFFFFF, 0.35f);
		if (p.hurtTime > 0) color = Render.lerpColor(color, 0xFFFFFFFF, p.hurtTime / 20f);
		String label = "❤ " + (int) Math.ceil(hp) + (absorb > 0 ? " +" + (int) Math.ceil(absorb) : "");
		bar(ctx, cx - 91, h - 39, 81, 8, shownHealth / max, color, label, false);
		if (absorb > 0) shape(ctx, cx - 91, h - 42, 81 * Math.min(1f, absorb / max), 2, 0xFFFFD25B, 1);
	}

	private static void food(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		if (p.getVehicle() instanceof LivingEntity) return; // vanilla shows the mount's health there
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		int food = p.getHungerManager().getFoodLevel();
		shownFood = shownFood < 0 ? food : TIMER.approach(shownFood, food, 10f);
		int color = p.hasStatusEffect(StatusEffects.HUNGER) ? 0xFF7FA34A : 0xFFE39A3B;
		bar(ctx, cx + 10, h - 39, 81, 8, shownFood / 20f, color, food + " ◆", true);
		if (ModuleManager.SATURATION.isEnabled()) {
			float sat = Math.min(20f, p.getHungerManager().getSaturationLevel());
			if (sat > 0) shape(ctx, cx + 10 + 81 * (1 - sat / 20f), h - 31.5f, 81 * sat / 20f, 1.5f, 0xFFFFE27A, 0.75f);
		}
	}

	private static void armor(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		int armor = mc().player.getArmor();
		if (armor <= 0) return;
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		boolean absorbing = mc().player.getAbsorptionAmount() > 0;
		bar(ctx, cx - 91, h - (absorbing ? 47 : 44), 81, 3, armor / 20f, 0xFF8FB7E8, null, false);
	}

	private static void air(DrawContext ctx, RenderTickCounter tick) {
		if (!statusBars()) return;
		PlayerEntity p = mc().player;
		int max = p.getMaxAir(), air = Math.min(p.getAir(), max);
		if (!p.isSubmergedIn(FluidTags.WATER) && air >= max) return;
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		bar(ctx, cx + 10, h - 44, 81, 3, Math.max(0, air) / (float) max, 0xFF7FE0FF, null, true);
	}

	private static void xp(DrawContext ctx) {
		PlayerEntity p = mc().player;
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		shape(ctx, cx - 91, h - 27, 182, 3, Theme.glass ? 0x40000000 : 0x90000000, 1.5f);
		float fw = 182 * Math.max(0, Math.min(1, p.experienceProgress));
		if (fw > 0.5f) shape(ctx, cx - 91, h - 27, fw, 3, Render.lerpColor(0xFF7CF25A, Theme.accent, 0.35f), 1.5f);
	}

	private static void level(DrawContext ctx) {
		int lvl = mc().player.experienceLevel;
		if (lvl <= 0) return;
		int cx = ctx.getScaledWindowWidth() / 2, h = ctx.getScaledWindowHeight();
		String s = String.valueOf(lvl);
		float sc = 0.85f;
		float tw = mc().textRenderer.getWidth(s) * sc;
		smallText(ctx, s, cx - tw / 2, h - 38.5f, 0xFF8CF86A, sc);
	}

	@SuppressWarnings("unused")
	private static InterfaceModule ui() {
		return ModuleManager.INTERFACE;
	}
}
