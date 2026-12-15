package dev.starfall.client.module.game;

import dev.starfall.client.util.L;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.Setting;
import dev.starfall.client.setting.SliderSetting;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

/** Moves, rotates and resizes the first-person hands and held items. */
public class HandModule extends Module {
	private final BoolSetting itemsOnly = add(new BoolSetting("items_only", "Двигать только предметы (пустая рука — обычная)", true));
	private final Side right = new Side("r", L.t("Правая"));
	private final BoolSetting mirror = add(new BoolSetting("mirror", "Левая рука — зеркально правой", true));
	private final Side left = new Side("l", L.t("Левая"));
	private final BoolSetting noEquip = add(new BoolSetting("no_equip", "Без анимации смены предмета", false));
	private final ModeSetting swing = add(new ModeSetting("swing", "Анимация взмаха", 1, "Ванильная", "Плавная", "Рубящая", "Вращение", "Выпад",
		"Скольжение", "Стиль 1.7", "Веер", "Без взмаха"));
	private final SliderSetting swingSpeed = add(new SliderSetting("swing_speed", "Длительность взмаха", 0.5, 2.5, 0.05, 1.0, "x"));
	private final SliderSetting swingPower = add(new SliderSetting("swing_power", "Сила взмаха", 0.25, 2, 0.05, 1, "x"))
		.visibleWhen(() -> !this.swing.is(0) && !this.swing.is(8));

	/** Real swing progress of the hand being drawn; vanilla's own swing is zeroed while a custom style is active. */
	private float swingProgress;
	private final ActionSetting reset = add(new ActionSetting("reset_hands", "Положение рук", "Сбросить", () -> {
		for (Setting<?> s : this.settings) s.reset();
	}));

	public HandModule() {
		super("hands", "Руки", "Положение, размер, поворот рук и анимации взмаха", Category.VISUAL, false);
		for (Setting<?> s : left.all) s.visibleWhen(() -> !this.mirror.on());
	}

	private final class Side {
		final SliderSetting x, y, z, size, rotX, rotY, rotZ;
		final Setting<?>[] all;

		Side(String p, String title) {
			x = add(new SliderSetting(p + "_x", title + ": влево / вправо", -1, 1, 0.01, 0));
			y = add(new SliderSetting(p + "_y", title + ": вниз / вверх", -1, 1, 0.01, 0));
			z = add(new SliderSetting(p + "_z", title + ": ближе / дальше", -1, 1, 0.01, 0));
			size = add(new SliderSetting(p + "_size", title + ": размер", 0.3, 1.6, 0.01, 1, "x"));
			rotX = add(new SliderSetting(p + "_rx", title + ": наклон", -180, 180, 1, 0, "°"));
			rotY = add(new SliderSetting(p + "_ry", title + ": поворот", -180, 180, 1, 0, "°"));
			rotZ = add(new SliderSetting(p + "_rz", title + ": крен", -180, 180, 1, 0, "°"));
			all = new Setting<?>[]{x, y, z, size, rotX, rotY, rotZ};
		}
	}

	public boolean customSwing() {
		return isEnabled() && !swing.is(0);
	}

	/** Whether the hand being drawn right now uses the custom style (items yes, the bare hand no). */
	private boolean customNow;

	/**
	 * Stores the real swing progress and returns what vanilla should use: 0 when we animate it ourselves. Swords, tools,
	 * blocks and any other held item get the custom style; an empty hand keeps vanilla's punch.
	 */
	public float takeSwing(float progress, ItemStack item) {
		swingProgress = progress;
		customNow = customSwing() && item != null && !item.isEmpty();
		return customNow ? 0f : progress;
	}

	/** Multiplier for the swing duration (only the local player, purely visual). */
	public float swingDurationFactor() {
		return isEnabled() ? swingSpeed.getFloat() : 1f;
	}

	private static float easeInOut(float t) {
		return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
	}

	public boolean skipEquipAnimation() {
		return isEnabled() && noEquip.on();
	}

	/** Called right after the hand's matrices.push(); everything drawn for this hand is transformed. */
	public void apply(MatrixStack matrices, Arm arm, ItemStack item) {
		if (!isEnabled()) return;
		boolean custom = customSwing() && item != null && !item.isEmpty();
		if (itemsOnly.on() && (item == null || item.isEmpty())) return;
		boolean isRight = arm == Arm.RIGHT;
		Side s = isRight || mirror.on() ? right : left;
		// in mirror mode the left hand reflects sideways movement and turning
		float m = !isRight && mirror.on() ? -1f : 1f;
		float sideSign = isRight ? 1f : -1f;

		matrices.translate(s.x.getFloat() * m * 0.6f, s.y.getFloat() * 0.6f, -s.z.getFloat() * 0.6f);

		// rotate and scale around the hand itself, not the camera
		float px = sideSign * 0.56f, py = -0.52f, pz = -0.72f;
		matrices.translate(px, py, pz);
		if (s.rotX.get() != 0) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(s.rotX.getFloat()));
		if (s.rotY.get() != 0) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s.rotY.getFloat() * m));
		if (s.rotZ.get() != 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s.rotZ.getFloat() * m));
		float k = s.size.getFloat();
		matrices.scale(k, k, k);
		if (custom && customNow && swingProgress > 0f) applySwing(matrices, sideSign, swingProgress);
		matrices.translate(-px, -py, -pz);
	}

	/** Custom swing around the hand pivot; p is 0..1 over the swing. */
	private void applySwing(MatrixStack m, float side, float p) {
		float e = easeInOut(Math.min(1f, p));
		float bell = (float) Math.sin(Math.PI * e); // 0 → 1 → 0, eased at both ends
		float k = swingPower.getFloat();
		switch (swing.get()) {
			case 1 -> { // smooth vanilla-like arc
				m.translate(0, 0.05f * bell * k, -0.12f * bell * k);
				m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -22f * bell * k));
				m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -14f * bell * k));
				m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-55f * bell * k));
			}
			case 2 -> { // chop down
				m.translate(0, 0.08f * bell * k, -0.05f * bell * k);
				m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-95f * bell * k));
			}
			case 3 -> m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -360f * e)); // full spin
			case 4 -> { // stab forward
				m.translate(-side * 0.05f * bell * k, 0.02f * bell * k, -0.45f * bell * k);
				m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-12f * bell * k));
			}
			case 5 -> { // slide across
				m.translate(-side * 0.32f * bell * k, 0.04f * bell * k, -0.08f * bell * k);
				m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 30f * bell * k));
			}
			case 6 -> { // old 1.7-style low swing
				m.translate(0, -0.12f * bell * k, -0.05f * bell * k);
				m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -40f * bell * k));
				m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -25f * bell * k));
				m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-75f * bell * k));
			}
			case 7 -> { // horizontal fan sweep
				m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (70f * e - 35f) * k * (bell > 0.01f ? 1 : 0)));
				m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20f * bell * k));
			}
			default -> {
			}
		}
	}
}
