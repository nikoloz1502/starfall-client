package dev.starfall.client.module.combat;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ColorSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.Render;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;

/** Diagonal marks around the crosshair on every hit, red and bigger on a kill. */
public class HitmarkerModule extends Module {
	private final ColorSetting color = add(new ColorSetting("color", "Цвет при ударе", 0xFFFFFFFF));
	private final ColorSetting killColor = add(new ColorSetting("kill_color", "Цвет при убийстве", 0xFFFF5B6E));
	private final SliderSetting size = add(new SliderSetting("size", "Размер", 3, 12, 1, 5));
	private final SliderSetting duration = add(new SliderSetting("duration", "Длительность", 100, 800, 50, 300, " мс"));
	private final BoolSetting sound = add(new BoolSetting("sound", "Звук попадания", true));

	public HitmarkerModule() {
		super("hitmarkers", "Хитмаркеры", "Отметка вокруг прицела при попадании и убийстве", Category.COMBAT, true);
	}

	public void onHit() {
		if (isEnabled() && sound.on()) {
			MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.9f, 0.25f));
		}
	}

	public void onKill() {
		if (isEnabled() && sound.on()) {
			MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.6f, 0.35f));
		}
	}

	public void render(DrawContext ctx) {
		if (!isEnabled()) return;
		long now = System.currentTimeMillis();
		long dur = Math.round(duration.get());
		boolean kill = now - CombatTracker.lastKillMarker < dur * 2;
		long since = now - (kill ? CombatTracker.lastKillMarker : CombatTracker.lastHitMarker);
		long length = kill ? dur * 2 : dur;
		if (since > length) return;
		float t = 1f - since / (float) length;
		int c = Render.mulAlpha(kill ? killColor.argb() : color.argb(), t);
		int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
		int gap = 3 + Math.round((1 - t) * 2);
		int s = size.getInt() + (kill ? 2 : 0);
		for (int i = 0; i < s; i++) {
			int d = gap + i;
			ctx.fill(cx - d - 1, cy - d - 1, cx - d + 1, cy - d + 1, c);
			ctx.fill(cx + d, cy - d - 1, cx + d + 2, cy - d + 1, c);
			ctx.fill(cx - d - 1, cy + d, cx - d + 1, cy + d + 2, c);
			ctx.fill(cx + d, cy + d, cx + d + 2, cy + d + 2, c);
		}
	}
}
