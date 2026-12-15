package dev.starfall.client.mixin;

import dev.starfall.client.render.WallpaperRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	/** Menus outside a world show the animated Starfall wallpaper instead of the panorama. */
	@Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$wallpaper(DrawContext context, float deltaTicks, CallbackInfo ci) {
		if (WallpaperRenderer.render()) ci.cancel();
	}
}
