package dev.starfall.core.module.game;

import dev.starfall.core.Sf;
import dev.starfall.core.module.Category;
import dev.starfall.core.module.Module;
import dev.starfall.core.setting.BoolSetting;
import dev.starfall.core.setting.SliderSetting;
import dev.starfall.core.util.FrameTimer;

public class ZoomModule extends Module {
	private final SliderSetting factor = add(new SliderSetting("factor", "Кратность", 2, 15, 0.5, 4, "x"));
	private final BoolSetting smoothCamera = add(new BoolSetting("smooth", "Плавная камера", true));
	private final BoolSetting scroll = add(new BoolSetting("scroll", "Колесо мыши меняет зум", true));
	private final BoolSetting animate = add(new BoolSetting("animate", "Анимация", true));
	private final FrameTimer timer = new FrameTimer();
	private float current = 1f;
	private float extra = 1f;
	private boolean wasZooming;
	private Boolean savedSmooth;

	public ZoomModule() {
		super("zoom", "Зум", "Приближение камеры по клавише (по умолч. C)", Category.GAMEPLAY, true);
		defaultKey(67); // GLFW C
	}

	public boolean isZooming() {
		return isEnabled() && key >= 0 && Sf.platform.keyDown(key) && !Sf.platform.screenOpen() && Sf.platform.inWorld();
	}

	@Override
	public void onTick() {
		boolean zooming = isZooming();
		if (zooming && !wasZooming) {
			extra = 1f;
			if (smoothCamera.on()) {
				savedSmooth = Sf.platform.smoothCamera();
				Sf.platform.setSmoothCamera(true);
			}
		} else if (!zooming && wasZooming && savedSmooth != null) {
			Sf.platform.setSmoothCamera(savedSmooth);
			savedSmooth = null;
		}
		wasZooming = zooming;
	}

	public float modifyFov(float fov) {
		timer.tick();
		float target = isZooming() ? (float) (factor.get() * extra) : 1f;
		current = animate.on() ? timer.approach(current, target, 14f) : target;
		return current <= 1.0001f ? fov : fov / current;
	}

	/** @return true if the scroll was used for zoom and must not reach the hotbar. */
	public boolean onScroll(double vertical) {
		if (!isZooming() || !scroll.on() || vertical == 0) return false;
		extra *= vertical > 0 ? 1.15f : 1f / 1.15f;
		float total = (float) (factor.get() * extra);
		if (total < 1.5f) extra = 1.5f / factor.getFloat();
		if (total > 50f) extra = 50f / factor.getFloat();
		return true;
	}
}
