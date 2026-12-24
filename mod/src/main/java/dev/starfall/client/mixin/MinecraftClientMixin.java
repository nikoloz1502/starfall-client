package dev.starfall.client.mixin;

import dev.starfall.client.gui.StarfallOptionsScreen;
import dev.starfall.client.gui.StarfallPauseScreen;
import dev.starfall.client.gui.StarfallTitleScreen;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	/** Swap vanilla TitleScreen, Esc GameMenuScreen & OptionsScreen for Starfall's smooth custom menus. */
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
	private Screen starfall$customScreens(Screen screen) {
		if (screen == null) return null;
		if (screen.getClass() == TitleScreen.class) {
			if (StarfallTitleScreen.showVanillaOnce) {
				StarfallTitleScreen.showVanillaOnce = false;
				return screen;
			}
			if (ModuleManager.INTERFACE.customTitle.on()) return new StarfallTitleScreen();
		} else if (screen.getClass() == GameMenuScreen.class && ((GameMenuScreen) screen).shouldShowMenu()) {
			if (StarfallPauseScreen.showVanillaOnce) {
				StarfallPauseScreen.showVanillaOnce = false;
				return screen;
			}
			if (ModuleManager.INTERFACE.customPause.on()) return new StarfallPauseScreen();
		} else if (screen.getClass() == OptionsScreen.class) {
			if (StarfallOptionsScreen.showVanillaOnce) {
				StarfallOptionsScreen.showVanillaOnce = false;
				return screen;
			}
			if (ModuleManager.INTERFACE.customOptions.on()) {
				return new StarfallOptionsScreen(((MinecraftClient) (Object) this).currentScreen);
			}
		}
		return screen;
	}
}
