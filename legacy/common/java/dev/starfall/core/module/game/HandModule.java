package dev.starfall.core.module.game;

import dev.starfall.core.gfx.Xf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.Module;
import dev.starfall.core.setting.ActionSetting;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.ModeSetting;
import dev.starfall.core.setting.Setting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.L;

/** Moves, rotates and resizes the first-person hands and held items; custom swing styles for held items only. */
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
		.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return !swing.is(0) && !swing.is(8);
			}
		});

	private float swingProgress;
	private boolean customNow;

	public HandModule() {
		super("hands", "Руки", "Положение, размер, поворот рук и анимации взмаха", Category.VISUAL, false);
		add(new ActionSetting("reset_hands", "Положение рук", "Сбросить", new Runnable() {
			public void run() {
				for (Setting<?> s : settings) s.reset();
			}
		}));
		for (Setting<?> s : left.all) s.visibleWhen(new Setting.Visible() {
			public boolean get() {
				return !mirror.on();
			}
		});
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

	/**
	 * Stores the real swing progress and returns what vanilla should use: 0 when we animate it ourselves. Any held item
	 * gets the custom style; an empty hand keeps vanilla's punch.
	 */
	public float takeSwing(float progress, boolean hasItem) {
		swingProgress = progress;
		customNow = customSwing() && hasItem;
		return customNow ? 0f : progress;
	}

	/** Multiplier for the swing duration (only the local player, purely visual). */
	public float swingDurationFactor() {
		return isEnabled() ? swingSpeed.getFloat() : 1f;
	}

	public boolean skipEquipAnimation() {
		return isEnabled() && noEquip.on();
	}

	private static float easeInOut(float t) {
		return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
	}

	/** Called right after the hand's matrix push; everything drawn for this hand is transformed. */
	public void apply(Xf t, boolean isRight, boolean hasItem) {
		if (!isEnabled()) return;
		boolean custom = customSwing() && hasItem && customNow;
		if (itemsOnly.on() && !hasItem) return;
		Side s = isRight || mirror.on() ? right : left;
		float m = !isRight && mirror.on() ? -1f : 1f;
		float sideSign = isRight ? 1f : -1f;

		t.translate(s.x.getFloat() * m * 0.6f, s.y.getFloat() * 0.6f, -s.z.getFloat() * 0.6f);
		float px = sideSign * 0.56f, py = -0.52f, pz = -0.72f;
		t.translate(px, py, pz);
		if (s.rotX.get() != 0) t.rotate(s.rotX.getFloat(), 1, 0, 0);
		if (s.rotY.get() != 0) t.rotate(s.rotY.getFloat() * m, 0, 1, 0);
		if (s.rotZ.get() != 0) t.rotate(s.rotZ.getFloat() * m, 0, 0, 1);
		float k = s.size.getFloat();
		t.scale(k, k, k);
		if (custom && swingProgress > 0f) applySwing(t, sideSign, swingProgress);
		t.translate(-px, -py, -pz);
	}

	private void applySwing(Xf t, float side, float p) {
		float e = easeInOut(Math.min(1f, p));
		float bell = (float) Math.sin(Math.PI * e);
		float k = swingPower.getFloat();
		switch (swing.get()) {
			case 1:
				t.translate(0, 0.05f * bell * k, -0.12f * bell * k);
				t.rotate(side * -22f * bell * k, 0, 1, 0);
				t.rotate(side * -14f * bell * k, 0, 0, 1);
				t.rotate(-55f * bell * k, 1, 0, 0);
				break;
			case 2:
				t.translate(0, 0.08f * bell * k, -0.05f * bell * k);
				t.rotate(-95f * bell * k, 1, 0, 0);
				break;
			case 3:
				t.rotate(side * -360f * e, 0, 0, 1);
				break;
			case 4:
				t.translate(-side * 0.05f * bell * k, 0.02f * bell * k, -0.45f * bell * k);
				t.rotate(-12f * bell * k, 1, 0, 0);
				break;
			case 5:
				t.translate(-side * 0.32f * bell * k, 0.04f * bell * k, -0.08f * bell * k);
				t.rotate(side * 30f * bell * k, 0, 1, 0);
				break;
			case 6:
				t.translate(0, -0.12f * bell * k, -0.05f * bell * k);
				t.rotate(side * -40f * bell * k, 0, 1, 0);
				t.rotate(side * -25f * bell * k, 0, 0, 1);
				t.rotate(-75f * bell * k, 1, 0, 0);
				break;
			case 7:
				t.rotate(side * (70f * e - 35f) * k * (bell > 0.01f ? 1 : 0), 0, 1, 0);
				t.rotate(-20f * bell * k, 1, 0, 0);
				break;
			default:
				break;
		}
	}
}
