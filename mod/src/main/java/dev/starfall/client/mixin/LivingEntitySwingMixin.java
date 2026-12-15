package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySwingMixin {
	/** Slower/faster swing animation for your own player only (visual; attack timing is server-side). */
	@Inject(method = "getHandSwingDuration", at = @At("RETURN"), cancellable = true, require = 0)
	private void starfall$swingDuration(CallbackInfoReturnable<Integer> cir) {
		if ((Object) this != MinecraftClient.getInstance().player) return;
		float f = ModuleManager.HANDS.swingDurationFactor();
		if (f != 1f) cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValueI() * f)));
	}
}
