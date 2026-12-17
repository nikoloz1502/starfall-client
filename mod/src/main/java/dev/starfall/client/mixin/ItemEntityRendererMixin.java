package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.ItemPhysicsModule;
import dev.starfall.client.render.ItemPhysicsState;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Realistic Item Physics renderer for Minecraft 1.21.11:
 * Items tumble naturally in mid-air and lie flat on block surfaces instead of hovering and spinning.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin extends EntityRenderer<ItemEntity, ItemEntityRenderState> {
	@Shadow @Final private Random random;

	protected ItemEntityRendererMixin(EntityRendererFactory.Context context) {
		super(context);
	}

	@Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V", at = @At("TAIL"))
	private void starfall$updatePhysics(ItemEntity entity, ItemEntityRenderState state, float tickProgress, CallbackInfo ci) {
		ItemPhysicsModule m = ModuleManager.ITEM_PHYSICS;
		if (m == null || !m.isEnabled()) return;
		boolean isBlock = entity.getStack().getItem() instanceof BlockItem && m.blockFlat.on();
		ItemPhysicsState.Tracker.update(
			(ItemPhysicsState) state,
			entity.getId(),
			entity.isOnGround(),
			entity.isTouchingWater(),
			isBlock,
			m.spinSpeed.getFloat(),
			m.layFlat.on()
		);
	}

	@Inject(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
		at = @At("HEAD"), cancellable = true)
	private void starfall$renderPhysics(ItemEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState, CallbackInfo ci) {
		ItemPhysicsModule m = ModuleManager.ITEM_PHYSICS;
		if (m == null || !m.isEnabled()) return;
		if (state.itemRenderState.isEmpty()) return;

		ItemPhysicsState ps = (ItemPhysicsState) state;
		Box box = state.itemRenderState.getModelBoundingBox();
		float sc = m.scale.getFloat();

		matrices.push();

		// Vertical resting offset so the item sits cleanly on top of the block surface without z-fighting
		float yOff;
		if (ps.starfall$isBlock()) {
			yOff = (float) (-box.minY) * sc + 0.005f;
		} else if (m.layFlat.on()) {
			yOff = 0.032f * sc;
		} else {
			yOff = (float) (-box.minY) * sc + 0.02f;
		}
		if (ps.starfall$inWater() && m.waterBob.on()) {
			yOff += (float) Math.sin(state.age * 0.14f + state.uniqueOffset) * 0.055f + 0.06f;
		}

		matrices.translate(0.0f, yOff, 0.0f);
		matrices.scale(sc, sc, sc);

		// Stable horizontal rest yaw + tumbling pitch & roll
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ps.starfall$yaw()));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(ps.starfall$pitch()));
		if (Math.abs(ps.starfall$roll()) > 0.01f) {
			matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ps.starfall$roll()));
		}

		ItemEntityRenderer.render(matrices, queue, state.light, state, this.random, box);
		matrices.pop();

		super.render(state, matrices, queue, cameraState);
		ci.cancel();
	}
}
