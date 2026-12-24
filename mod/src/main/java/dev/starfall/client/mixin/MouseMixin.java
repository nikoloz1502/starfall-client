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
		if (mc.currentScreen != null) {
			double scale = mc.getWindow().getScaleFactor();
			double mx = mc.mouse.getX() / scale;
			double my = mc.mouse.getY() / scale;
			if (dev.starfall.client.render.ScreenPetRenderer.onMouseButton(mx, my, input.button(), action)) {
				ci.cancel();
				return;
			}
			if (action == 1) {
				WorldMenu3D.onVanillaScreenClick(mc.currentScreen, mx, my);
			}
		} else if (action == 1) {
			if (WorldMenu3D.handleMouseClick(input.button())) {
				ci.cancel();
				return;
			}
			ClickCounter.click(input.button());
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
