package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

public class FreelookModule extends Module {
	private final ModeSetting mode = add(new ModeSetting("mode", "Режим", 0, "Удерживать", "Переключать"));
	private final BoolSetting invert = add(new BoolSetting("invert", "Инвертировать по вертикали", false));

	private boolean active;
	private boolean toggled;
	private float yaw, pitch;
	private Perspective saved;

	public FreelookModule() {
		super("freelook", "Свободный обзор", "Осмотреться вокруг, не поворачивая персонажа (по умолч. Left Alt)", Category.GAMEPLAY, true);
	}

	public boolean isActive() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	@Override
	public void onTick(MinecraftClient mc) {
		boolean want = false;
		if (isEnabled() && keyBinding != null && mc.player != null) {
			if (mode.is(0)) {
				want = keyBinding.isPressed();
			} else {
				while (keyBinding.wasPressed()) toggled = !toggled;
				want = toggled;
			}
		} else {
			toggled = false;
		}

		if (want && !active) {
			yaw = mc.player.getYaw();
			pitch = mc.player.getPitch();
			saved = mc.options.getPerspective();
			active = true;
		} else if (!want && active) {
			active = false;
			if (saved != null) mc.options.setPerspective(saved);
		}
		if (active && mc.options.getPerspective() != Perspective.THIRD_PERSON_BACK) {
			mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
		}
	}

	/** Called from the entity's look handler: turns the free camera instead of the player. */
	public boolean consumeLook(Entity entity, double dx, double dy) {
		if (!active || entity != MinecraftClient.getInstance().player) return false;
		yaw += (float) dx * 0.15f;
		pitch = MathHelper.clamp(pitch + (float) dy * 0.15f * (invert.on() ? -1 : 1), -90f, 90f);
		return true;
	}
}
