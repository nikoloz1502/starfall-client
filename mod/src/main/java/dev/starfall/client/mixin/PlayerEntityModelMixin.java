package dev.starfall.client.mixin;

import dev.starfall.client.emotes.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies live procedural Starfall Emotes to both local and remote Starfall players. */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin extends BipedEntityModel<PlayerEntityRenderState> {
	protected PlayerEntityModelMixin(net.minecraft.client.model.ModelPart root) {
		super(root);
	}

	@Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
	private void starfall$applyEmote(PlayerEntityRenderState state, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null) return;
		Entity e = mc.world.getEntityById(state.id);
		if (!(e instanceof PlayerEntity player)) return;

		Emotes.Pose p = Emotes.poseFor(player.getUuid(), state.age / 20f);
		if (p == null) return;

		// Vertical body bounce (ModelPart originY is in model pixels, +Y is down, 16px = 1 block)
		float dyPx = -p.bodyY * 16f;
		this.head.originY += dyPx;
		this.body.originY += dyPx;
		this.rightArm.originY += dyPx;
		this.leftArm.originY += dyPx;
		this.rightLeg.originY += dyPx;
		this.leftLeg.originY += dyPx;

		// Whole-body tilt / rotation (backflip, breakdance spin, swagger lean)
		this.body.pitch = p.bodyPitch;
		this.body.yaw = p.bodyYaw;
		this.body.roll = p.bodyRoll;

		this.head.pitch = p.headX + p.bodyPitch * 0.7f;
		this.head.yaw = p.headY + p.bodyYaw;
		this.head.roll = p.headZ + p.bodyRoll;

		this.rightArm.pitch = p.rArmX + p.bodyPitch * 0.5f;
		this.rightArm.yaw = p.rArmY + p.bodyYaw;
		this.rightArm.roll = p.rArmZ + p.bodyRoll;

		this.leftArm.pitch = p.lArmX + p.bodyPitch * 0.5f;
		this.leftArm.yaw = p.lArmY + p.bodyYaw;
		this.leftArm.roll = p.lArmZ + p.bodyRoll;

		this.rightLeg.pitch = p.rLegX + p.bodyPitch * 0.65f;
		this.rightLeg.yaw = p.rLegY + p.bodyYaw;
		this.rightLeg.roll = p.rLegZ + p.bodyRoll;

		this.leftLeg.pitch = p.lLegX + p.bodyPitch * 0.65f;
		this.leftLeg.yaw = p.lLegY + p.bodyYaw;
		this.leftLeg.roll = p.lLegZ + p.bodyRoll;
	}
}
