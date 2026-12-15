package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererLabelMixin {
	@Inject(method = "hasLabel", at = @At("RETURN"), cancellable = true, require = 0)
	private void starfall$nametags(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
		var m = ModuleManager.NAMETAGS;
		if (!m.isEnabled() || !(entity instanceof PlayerEntity)) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (entity == mc.player) {
			if (m.showOwn.on() && MinecraftClient.isHudEnabled() && !mc.options.getPerspective().isFirstPerson() && !entity.isInvisible()) cir.setReturnValue(true);
		} else if (m.hideOthers.on()) {
			cir.setReturnValue(false);
		}
	}
}
