package dev.starfall.client.module.hud;

import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.BoolSetting;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffectUtil;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class PotionsModule extends HudModule {
	private final BoolSetting hideVanilla = add(new BoolSetting("hide_vanilla", "Скрыть ванильные значки", false));

	private List<StatusEffectInstance> preview;

	public PotionsModule() {
		super("potions", "Эффекты", "Активные эффекты зелий и их время", true, 0.80f, 0.30f);
	}

	public boolean hideVanillaIcons() {
		return isEnabled() && hideVanilla.on();
	}

	private List<StatusEffectInstance> effects(boolean editor) {
		List<StatusEffectInstance> out = new ArrayList<>();
		if (mc().player != null) {
			for (StatusEffectInstance e : mc().player.getStatusEffects()) if (e.shouldShowIcon()) out.add(e);
		}
		if (out.isEmpty() && editor) {
			if (preview == null) {
				preview = List.of(
					new StatusEffectInstance(StatusEffects.SPEED, 2400, 1),
					new StatusEffectInstance(StatusEffects.NIGHT_VISION, 6000, 0));
			}
			out.addAll(preview);
		}
		return out;
	}

	@Override
	public boolean shouldRender() {
		return !effects(false).isEmpty();
	}

	private String name(StatusEffectInstance e) {
		String n = e.getEffectType().value().getName().getString();
		if (e.getAmplifier() > 0) n += " " + Text.translatable("enchantment.level." + (e.getAmplifier() + 1)).getString();
		return n;
	}

	private String duration(StatusEffectInstance e) {
		float tickRate = mc().world != null ? mc().world.getTickManager().getTickRate() : 20f;
		return StatusEffectUtil.getDurationText(e, 1.0f, tickRate).getString();
	}

	@Override
	public int getWidth(boolean editor) {
		int w = 0;
		for (StatusEffectInstance e : effects(editor)) w = Math.max(w, Math.max(font().getWidth(name(e)), font().getWidth(duration(e))));
		return 26 + w + 6;
	}

	@Override
	public int getHeight(boolean editor) {
		return Math.max(1, effects(editor).size()) * 22 + 2;
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		drawBackground(ctx, getWidth(editor), getHeight(editor));
		int y = 2;
		int i = 0;
		for (StatusEffectInstance e : effects(editor)) {
			ctx.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(e.getEffectType()), 3, y + 1, 18, 18);
			text(ctx, name(e), 25, y + 1, textColor(i * 0.1f));
			text(ctx, duration(e), 25, y + 11, 0xFFAAB0BC);
			y += 22;
			i++;
		}
	}
}
