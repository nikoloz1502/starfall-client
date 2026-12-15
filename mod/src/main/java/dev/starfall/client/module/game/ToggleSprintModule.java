package dev.starfall.client.module.game;

import dev.starfall.client.util.L;
import dev.starfall.client.module.Category;
import dev.starfall.client.module.TextHudModule;
import dev.starfall.client.setting.BoolSetting;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

public class ToggleSprintModule extends TextHudModule {
	private final BoolSetting showText = add(new BoolSetting("show", "Показывать статус на экране", true));

	private boolean toggled;
	private boolean forced;

	public ToggleSprintModule() {
		super("togglesprint", "Авто-спринт", "Нажмите клавишу бега один раз — спринт включится и останется", Category.GAMEPLAY, true, 0.005f, 0.96f, 0);
	}

	public boolean isToggled() {
		return toggled;
	}

	@Override
	public void onTick(MinecraftClient mc) {
		KeyBinding sprint = mc.options.sprintKey;
		// vanilla "Toggle" sprint mode already does this; don't fight it
		boolean vanillaToggle = mc.options.getSprintToggled().getValue();
		if (!isEnabled() || vanillaToggle || mc.player == null) {
			if (forced) release(mc, sprint);
			if (!isEnabled()) toggled = false;
			return;
		}
		while (sprint.wasPressed()) toggled = !toggled;
		if (toggled) {
			sprint.setPressed(true);
			forced = true;
		} else if (forced) {
			release(mc, sprint);
		}
	}

	private void release(MinecraftClient mc, KeyBinding sprint) {
		forced = false;
		InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(sprint);
		boolean held = key.getCategory() == InputUtil.Type.KEYSYM && InputUtil.isKeyPressed(mc.getWindow(), key.getCode());
		sprint.setPressed(held);
	}

	@Override
	public boolean shouldRender() {
		return showText.on() && !text(false).isEmpty();
	}

	@Override
	protected String text(boolean editor) {
		if (editor) return L.t("[Спринт (переключён)]");
		MinecraftClient mc = mc();
		if (mc.player == null) return "";
		if (toggled) return L.t("[Спринт (переключён)]");
		if (mc.options.sprintKey.isPressed()) return L.t("[Спринт (зажат)]");
		if (mc.player.isSprinting()) return L.t("[Спринт]");
		return "";
	}
}
