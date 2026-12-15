package dev.starfall.v116.mixin;

import dev.starfall.core.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
	@Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
	private void starfall$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (MinecraftClient.getInstance().currentScreen == null && Hooks.scroll(vertical)) ci.cancel();
	}
}
