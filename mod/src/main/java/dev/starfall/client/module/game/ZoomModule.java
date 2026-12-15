package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.FrameTimer;
import net.minecraft.client.MinecraftClient;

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
	}

	public boolean isZooming() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return isEnabled() && keyBinding != null && keyBinding.isPressed() && mc.currentScreen == null && mc.player != null;
	}

	@Override
	public void onTick(MinecraftClient mc) {
		boolean zooming = isZooming();
		if (zooming && !wasZooming) {
			extra = 1f;
			if (smoothCamera.on()) {
				savedSmooth = mc.options.smoothCameraEnabled;
				mc.options.smoothCameraEnabled = true;
			}
		} else if (!zooming && wasZooming && savedSmooth != null) {
			mc.options.smoothCameraEnabled = savedSmooth;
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
