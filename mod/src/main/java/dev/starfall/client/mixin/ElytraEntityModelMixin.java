package dev.starfall.client.mixin;

import dev.starfall.client.skins.WingFlap;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.ElytraEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skinned wings are a bit bigger than an elytra and flap: slowly while standing, harder while flying. */
@Mixin(ElytraEntityModel.class)
public abstract class ElytraEntityModelMixin {
	@Shadow
	@Final
	private ModelPart leftWing;

	@Shadow
	@Final
	private ModelPart rightWing;

	@Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("TAIL"))
	private void starfall$flap(BipedEntityRenderState state, CallbackInfo ci) {
		boolean flap = state instanceof WingFlap w && w.starfall$flap();
		float size = flap ? 1.3f : 1f;
		for (ModelPart p : new ModelPart[]{leftWing, rightWing}) {
			p.xScale = size;
			p.yScale = size;
			p.zScale = size;
		}
		if (!flap) return;
		float t = state.age;
		float d = state.isGliding ? MathHelper.sin(t * 0.42f) * 0.5f : MathHelper.sin(t * 0.1f) * 0.16f + 0.06f;
		leftWing.roll += d;
		rightWing.roll -= d;
		leftWing.yaw += d * 0.35f;
		rightWing.yaw -= d * 0.35f;
	}
}
