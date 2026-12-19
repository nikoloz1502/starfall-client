package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CameraShakeModule;
import dev.starfall.client.render.ColorGradeRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerLikeState;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Shadow
	@Final
	private MinecraftClient client;

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void starfall$zoom(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (changingFov) cir.setReturnValue(ModuleManager.ZOOM.modifyFov(cir.getReturnValueF()));
	}

	/** Post-shader sky (Photon / Iris), motion blur & colour grading run on the finished world image before HUD. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;drawEntityOutlinesFramebuffer()V", shift = At.Shift.AFTER), require = 0)
	private void starfall$colorGrade(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
		dev.starfall.client.sky.SkyShaderRenderer.renderPostShader();
		dev.starfall.client.render.VanillaShaderRenderer.render();
		dev.starfall.client.render.MotionBlurRenderer.render();
		ColorGradeRenderer.render();
	}

	@Inject(method = "bobView", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$bob(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
		CameraShakeModule m = ModuleManager.CAMERA_SHAKE;
		if (!m.isEnabled()) return;
		ci.cancel();
		if (!(client.getCameraEntity() instanceof AbstractClientPlayerEntity player)) return;
		float k = m.walk.getFloat() / 100f, r = m.walkTilt.getFloat() / 100f;
		ClientPlayerLikeState state = player.getState();
		float f = state.getReverseLerpedDistanceMoved(tickProgress);
		float g = state.lerpMovement(tickProgress);
		matrices.translate(MathHelper.sin(f * (float) Math.PI) * g * 0.5F * k, -Math.abs(MathHelper.cos(f * (float) Math.PI) * g) * k, 0.0F);
		matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(f * (float) Math.PI) * g * 3.0F * r));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(Math.abs(MathHelper.cos(f * (float) Math.PI - 0.2F) * g) * 5.0F * r));
	}

	@Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$hurt(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
		CameraShakeModule m = ModuleManager.CAMERA_SHAKE;
		if (!m.isEnabled()) return;
		ci.cancel();
		if (!(client.getCameraEntity() instanceof LivingEntity living)) return;
		float f = living.hurtTime - tickProgress;
		if (living.isDead()) {
			float g = Math.min(living.deathTime + tickProgress, 20.0F);
			matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(40.0F - 8000.0F / (g + 200.0F)));
		}
		if (f < 0.0F || living.maxHurtTime <= 0) return;
		f /= living.maxHurtTime;
		f = MathHelper.sin(f * f * f * f * (float) Math.PI);
		float yaw = living.getDamageTiltYaw();
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
		matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-f * 14.0F * m.hurt.getFloat() / 100f));
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
	}
}
