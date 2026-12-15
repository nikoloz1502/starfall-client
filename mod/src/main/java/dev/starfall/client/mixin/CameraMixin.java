package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
	private void starfall$freelookRotation(Camera camera, float yaw, float pitch, Operation<Void> original) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (ModuleManager.FREELOOK.isActive() && mc.player != null && !mc.player.isSleeping()) {
			original.call(camera, ModuleManager.FREELOOK.yaw(), ModuleManager.FREELOOK.pitch());
		} else {
			original.call(camera, yaw, pitch);
		}
	}
}
