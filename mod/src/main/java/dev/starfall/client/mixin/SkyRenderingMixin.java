package dev.starfall.client.mixin;

import dev.starfall.client.sky.SkyShaderRenderer;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
	/** Draw the animated sky layer right after the sky colour, before sun, moon and stars. */
	@Inject(method = "renderTopSky", at = @At("TAIL"), require = 0)
	private void starfall$animatedSky(int skyColor, CallbackInfo ci) {
		SkyShaderRenderer.render(skyColor);
	}

	/** The animated sky fills the whole sphere, so the vanilla dark "void" disc under the horizon is not drawn over it. */
	@Inject(method = "renderSkyDark", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$noDarkVoid(CallbackInfo ci) {
		if (SkyShaderRenderer.coversWholeSky()) ci.cancel();
	}

	/** The sun's angle, so a theme sky can put its own sun replacement exactly where the sun is. */
	@Inject(method = "renderCelestialBodies", at = @At("HEAD"), require = 0)
	private void starfall$celestialAngle(MatrixStack matrices, float sunAngle, float moonAngle, float starAngle, MoonPhase phase, float alpha, float starBrightness, CallbackInfo ci) {
		SkyShaderRenderer.sunAngle = sunAngle;
	}

	/** Weirdcore has no sun or moon; Minecraft weirdcore draws missing-texture squares in their place. */
	@Inject(method = "renderSun", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$noSun(float alpha, MatrixStack matrices, CallbackInfo ci) {
		if (SkyShaderRenderer.hidesSunAndMoon()) ci.cancel();
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$noMoon(MoonPhase phase, float alpha, MatrixStack matrices, CallbackInfo ci) {
		if (SkyShaderRenderer.hidesSunAndMoon()) ci.cancel();
	}
}
