package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
	/** PvP layout: in the game (no screen open) a key from the layout does its layout action instead of its own. */
	@Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
	private void starfall$pvpLayout(long window, int action, KeyInput input, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (window == mc.getWindow().getHandle() && ModuleManager.PVP_LAYOUT.onKey(mc, input.key(), action)) ci.cancel();
	}
}
