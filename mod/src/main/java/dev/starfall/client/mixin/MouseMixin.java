package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.render.WorldMenu3D;
import dev.starfall.client.util.ClickCounter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public abstract class MouseMixin {
	@Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
	private void starfall$countClick(long window, MouseInput input, int action, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (action == 1) {
			if (mc.currentScreen == null) {
				if (WorldMenu3D.handleMouseClick(input.button())) {
					ci.cancel();
					return;
				}
				ClickCounter.click(input.button());
			} else {
				double scale = mc.getWindow().getScaleFactor();
				WorldMenu3D.onVanillaScreenClick(mc.currentScreen, mc.mouse.getX() / scale, mc.mouse.getY() / scale);
			}
		}
	}

	@Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
	private void starfall$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (window == mc.getWindow().getHandle() && mc.currentScreen == null) {
			if (WorldMenu3D.handleMouseScroll(vertical)) {
				ci.cancel();
				return;
			}
			if (ModuleManager.ZOOM.onScroll(vertical)) ci.cancel();
		}
	}
}
