package dev.starfall.client.mixin;

import dev.starfall.client.emotes.Emotes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies true hierarchical pelvis-pivot 3D skeletal kinematics for Starfall Emotes.
 * Every limb's pivot is transformed around the pelvis (0, 12, 0) using the body rotation quaternion,
 * so arms, legs, head & torso stay 100% locked together during flips, spins, leans & dances!
 */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin extends BipedEntityModel<PlayerEntityRenderState> {
	protected PlayerEntityModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
	private void starfall$applyEmote(PlayerEntityRenderState state, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null) return;
		Entity e = mc.world.getEntityById(state.id);
		if (!(e instanceof PlayerEntity player)) return;

		Emotes.Pose p = Emotes.poseFor(player.getUuid(), state.age / 20f);
		if (p == null) {
			if (dev.starfall.client.render.WorldMenu3D.isHandPointing(player.getUuid())) {
				float[] uv = dev.starfall.client.render.WorldMenu3D.handAimUV(player.getUuid());
				this.rightArm.pitch = -1.35f + (uv[1] - 0.5f) * 0.72f;
				this.rightArm.yaw = (0.5f - uv[0]) * 0.78f - 0.12f;
				this.rightArm.roll = 0.08f;
			}
			return;
		}

		// Pelvis center in Minecraft model-pixel space (+Y is down, 16px = 1 block)
		float pelvisX = p.bodyX * 16f;
		float pelvisY = 12.0f - p.bodyY * 16f;
		float pelvisZ = p.bodyZ * 16f;

		// Root body quaternion (ZYX Euler matching Minecraft ModelPart.applyTransform)
		Quaternionf rootQ = new Quaternionf().rotationZYX(p.bodyRoll, p.bodyYaw, p.bodyPitch);

		// Transform each part's origin relative to pelvis (0, 12, 0) and compose its local quaternion!
		applyPart(this.body,     0.0f, -12.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, 0f, 0f, 0f);
		applyPart(this.head,     0.0f, -12.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, p.headX, p.headY, p.headZ);
		applyPart(this.rightArm, -5.0f, -10.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, p.rArmX, p.rArmY, p.rArmZ);
		applyPart(this.leftArm,   5.0f, -10.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, p.lArmX, p.lArmY, p.lArmZ);
		applyPart(this.rightLeg, -1.9f,   0.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, p.rLegX, p.rLegY, p.rLegZ);
		applyPart(this.leftLeg,   1.9f,   0.0f, 0.0f, pelvisX, pelvisY, pelvisZ, rootQ, p.lLegX, p.lLegY, p.lLegZ);
	}

	@Unique
	private static void applyPart(
		ModelPart part,
		float relX, float relY, float relZ,
		float pelvisX, float pelvisY, float pelvisZ,
		Quaternionf rootQ,
		float localPitch, float localYaw, float localRoll
	) {
		Vector3f off = new Vector3f(relX, relY, relZ);
		rootQ.transform(off);
		part.originX = pelvisX + off.x;
		part.originY = pelvisY + off.y;
		part.originZ = pelvisZ + off.z;

		Quaternionf combined = new Quaternionf(rootQ).mul(new Quaternionf().rotationZYX(localRoll, localYaw, localPitch));
		Vector3f euler = combined.getEulerAnglesZYX(new Vector3f());
		part.pitch = euler.x;
		part.yaw = euler.y;
		part.roll = euler.z;
	}
}
