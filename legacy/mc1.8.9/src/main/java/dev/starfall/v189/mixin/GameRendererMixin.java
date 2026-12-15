package dev.starfall.v189.mixin;

import dev.starfall.core.Hooks;
import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Unique
	private float starfall$yaw, starfall$pitch, starfall$prevYaw, starfall$prevPitch;
	@Unique
	private boolean starfall$swapped;

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void starfall$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (changingFov) cir.setReturnValue(Hooks.fov(cir.getReturnValue()));
	}

	/** Freelook: the camera is placed with the free yaw/pitch, then the player gets its own rotation back. */
	@Inject(method = "transformCamera", at = @At("HEAD"))
	private void starfall$freelookStart(float tickDelta, CallbackInfo ci) {
		Entity e = MinecraftClient.getInstance().getCameraEntity();
		starfall$swapped = ModuleManager.FREELOOK.isActive() && e != null;
		if (!starfall$swapped) return;
		starfall$yaw = e.yaw;
		starfall$pitch = e.pitch;
		starfall$prevYaw = e.prevYaw;
		starfall$prevPitch = e.prevPitch;
		e.yaw = e.prevYaw = ModuleManager.FREELOOK.yaw();
		e.pitch = e.prevPitch = ModuleManager.FREELOOK.pitch();
	}

	@Inject(method = "transformCamera", at = @At("TAIL"))
	private void starfall$freelookEnd(float tickDelta, CallbackInfo ci) {
		if (!starfall$swapped) return;
		Entity e = MinecraftClient.getInstance().getCameraEntity();
		e.yaw = starfall$yaw;
		e.pitch = starfall$pitch;
		e.prevYaw = starfall$prevYaw;
		e.prevPitch = starfall$prevPitch;
		starfall$swapped = false;
	}
}
