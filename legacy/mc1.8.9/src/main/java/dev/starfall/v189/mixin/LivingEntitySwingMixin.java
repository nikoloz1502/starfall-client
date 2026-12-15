package dev.starfall.v189.mixin;

import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntitySwingMixin {
	/** 1.8.9 names the swing duration getMiningSpeedMultiplier (6 ticks, changed by haste/mining fatigue). */
	@Inject(method = "getMiningSpeedMultiplier", at = @At("RETURN"), cancellable = true)
	private void starfall$swingDuration(CallbackInfoReturnable<Integer> cir) {
		if ((Object) this != MinecraftClient.getInstance().player || ModuleManager.HANDS == null) return;
		float f = ModuleManager.HANDS.swingDurationFactor();
		if (f != 1f) cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValueI() * f)));
	}
}
