package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
	@Inject(method = "write", at = @At("HEAD"))
	private void starfall$beforeWrite(CallbackInfo ci) {
		ModuleManager.FULLBRIGHT.beforeOptionsSave();
	}

	@Inject(method = "write", at = @At("TAIL"))
	private void starfall$afterWrite(CallbackInfo ci) {
		ModuleManager.FULLBRIGHT.afterOptionsSave();
	}
}
