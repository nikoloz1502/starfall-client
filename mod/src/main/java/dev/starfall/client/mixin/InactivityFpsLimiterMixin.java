package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.InactivityFpsLimiter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({InactivityFpsLimiter.class})
public abstract class InactivityFpsLimiterMixin {
   @Shadow
   @Final
   private MinecraftClient field_52731;

   @Inject(
      method = {"method_61937"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void starfall$limitBackgroundFrames(CallbackInfoReturnable<Integer> result) {
      int vanilla = result.getReturnValueI();
      int limit = ModuleManager.OPTIMIZE.frameLimit(vanilla, this.field_52731.isWindowFocused());
      if (limit < vanilla) {
         result.setReturnValue(limit);
      }
   }
}
