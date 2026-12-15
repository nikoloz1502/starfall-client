package dev.starfall.v116.mixin;

import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
	/** Freelook: mouse movement turns the free camera instead of the player. */
	@Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
	private void starfall$freelook(double dx, double dy, CallbackInfo ci) {
		if ((Object) this == MinecraftClient.getInstance().player && ModuleManager.FREELOOK.consumeLook(dx, dy)) ci.cancel();
	}
}
