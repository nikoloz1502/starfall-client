package dev.starfall.v116.mixin;

import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
public class GameOptionsMixin {
	/** Fullbright never ends up in options.txt. */
	@Inject(method = "write", at = @At("HEAD"))
	private void starfall$beforeSave(CallbackInfo ci) {
		if (ModuleManager.FULLBRIGHT != null) ModuleManager.FULLBRIGHT.beforeOptionsSave();
	}

	@Inject(method = "write", at = @At("TAIL"))
	private void starfall$afterSave(CallbackInfo ci) {
		if (ModuleManager.FULLBRIGHT != null) ModuleManager.FULLBRIGHT.afterOptionsSave();
	}
}
