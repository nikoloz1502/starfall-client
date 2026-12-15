package dev.starfall.v116.mixin;

import dev.starfall.core.gfx.Xf;
import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3f;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Shadow
	protected abstract void renderFirstPersonItem(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress,
												  ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vcp, int light);

	/** Custom swing styles replace vanilla's swing only for held items; the bare hand keeps the vanilla punch. */
	@Redirect(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"),
		require = 0)
	private void starfall$swing(HeldItemRenderer self, AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress,
								ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
		float swing = ModuleManager.HANDS.takeSwing(swingProgress, !item.isEmpty());
		renderFirstPersonItem(player, tickDelta, pitch, hand, swing, item, equipProgress, matrices, vcp, light);
	}

	@Inject(method = "renderFirstPersonItem",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER, ordinal = 0),
		require = 0)
	private void starfall$moveHand(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress,
								   ItemStack item, float equipProgress, final MatrixStack matrices, VertexConsumerProvider vcp, int light, CallbackInfo ci) {
		Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		ModuleManager.HANDS.apply(new Xf() {
			public void translate(float x, float y, float z) {
				matrices.translate(x, y, z);
			}

			public void rotate(float deg, float x, float y, float z) {
				Vec3f axis = x != 0 ? Vec3f.POSITIVE_X : y != 0 ? Vec3f.POSITIVE_Y : Vec3f.POSITIVE_Z;
				matrices.multiply(axis.getDegreesQuaternion(deg));
			}

			public void scale(float x, float y, float z) {
				matrices.scale(x, y, z);
			}
		}, arm == Arm.RIGHT, !item.isEmpty());
	}

	@ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
	private float starfall$noEquip(float equipProgress) {
		return ModuleManager.HANDS.skipEquipAnimation() ? 0f : equipProgress;
	}

	/** After every hit vanilla lowers the item while the attack cooldown refills; with a custom swing that dip fights it. */
	@Redirect(method = "updateHeldItems",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getAttackCooldownProgress(F)F"),
		require = 0)
	private float starfall$noCooldownDip(ClientPlayerEntity player, float baseTime) {
		return ModuleManager.HANDS.customSwing() ? 1f : player.getAttackCooldownProgress(baseTime);
	}
}
