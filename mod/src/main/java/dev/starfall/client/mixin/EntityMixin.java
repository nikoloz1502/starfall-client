package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
	private void starfall$freelook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		if (ModuleManager.FREELOOK.consumeLook((Entity) (Object) this, cursorDeltaX, cursorDeltaY)) ci.cancel();
	}
}
