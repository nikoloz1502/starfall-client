package dev.starfall.v189.mixin;

import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
	/** Freelook: mouse movement turns the free camera instead of the player (1.8.9 subtracts pitch). */
	@Inject(method = "increaseTransforms", at = @At("HEAD"), cancellable = true)
	private void starfall$freelook(float dx, float dy, CallbackInfo ci) {
		if ((Object) this == MinecraftClient.getInstance().player && ModuleManager.FREELOOK.consumeLook(dx, -dy)) ci.cancel();
	}
}
