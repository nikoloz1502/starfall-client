package dev.starfall.client.module.visual;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.render.VanillaShaderPackInstaller;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;

/**
 * Starfall Vanilla+ built-in optimized GPU shader:
 *  - Preserves the authentic vanilla Minecraft look & crisp textures while adding soft depth AO,
 *    aerial perspective haze, gentle warm torch bloom, golden-hour light & soft sun shafts.
 *  - Runs in a single ultra-fast GPU pass with negligible FPS cost and zero external mods required.
 *  - Also bundles & installs the full Iris/OptiFine shaderpack "Starfall-Vanilla-Plus.zip" into shaderpacks/.
 */
public class VanillaShaderModule extends Module {
	public final ModeSetting preset = add(new ModeSetting("preset", "Стиль шейдера", 0,
		"Ваниль+ (Сбалансированный)", "Трейлер Minecraft", "Тёплый уют", "Макс. FPS (Чёткий)"));
	public final ModeSetting quality = add(new ModeSetting("quality", "Оптимизация (Качество)", 1,
		"Макс. FPS (Ультра-лёгкий)", "Сбалансированный", "Максимальный"));
	public final SliderSetting strength = add(new SliderSetting("strength", "Сила эффекта", 10, 100, 5, 85, "%"));
	public final SliderSetting bloom = add(new SliderSetting("bloom", "Свечение света и факелов", 0, 100, 5, 45, "%"));
	public final SliderSetting fog = add(new SliderSetting("fog", "Атмосферная дымка", 0, 100, 5, 55, "%"));
	public final SliderSetting ao = add(new SliderSetting("ao", "Мягкие тени углов (AO)", 0, 100, 5, 50, "%"));
	public final SliderSetting goldenHour = add(new SliderSetting("golden_hour", "Золотой час и лучи солнца", 0, 100, 5, 75, "%"));
	public final BoolSetting autoPauseIris = add(new BoolSetting("auto_pause_iris", "Отключать при активном Iris-шейдере", true));
	public final ActionSetting installIrisPack = add(new ActionSetting("install_iris_pack",
		"Iris-шейдерпак Starfall Vanilla+", "Установить в shaderpacks",
		() -> VanillaShaderPackInstaller.install(true)));

	public VanillaShaderModule() {
		super("vanilla_shader", "Ванильный шейдер",
			"Оптимизированный шейдер Starfall Vanilla+: сохраняет вайб ванили, добавляет мягкий свет, дымку, тени и свечение (+ Iris-пак)",
			Category.VISUAL, true);
	}
}
