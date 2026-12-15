package dev.starfall.v116.mixin;

import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
public class CameraMixin {
	/** Freelook: the camera orbits with the free yaw/pitch while the player keeps facing ahead. */
	@ModifyArgs(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V", ordinal = 0))
	private void starfall$freelook(Args args) {
		if (!ModuleManager.FREELOOK.isActive()) return;
		args.set(0, ModuleManager.FREELOOK.yaw());
		args.set(1, ModuleManager.FREELOOK.pitch());
	}
}
