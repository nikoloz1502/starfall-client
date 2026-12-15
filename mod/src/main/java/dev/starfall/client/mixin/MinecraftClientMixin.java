package dev.starfall.client.mixin;

import dev.starfall.client.gui.StarfallTitleScreen;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	/** Swap the vanilla main menu for the Starfall one (unless the player asked for the classic menu). */
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
	private Screen starfall$titleScreen(Screen screen) {
		if (screen != null && screen.getClass() == TitleScreen.class) {
			if (StarfallTitleScreen.showVanillaOnce) {
				StarfallTitleScreen.showVanillaOnce = false;
				return screen;
			}
			if (ModuleManager.INTERFACE.customTitle.on()) return new StarfallTitleScreen();
		}
		return screen;
	}
}
