package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Inject(method = "renderFirstPersonItem",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;push()V", shift = At.Shift.AFTER, ordinal = 0),
		require = 0)
	private void starfall$moveHand(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swingProgress,
								   ItemStack item, float equipProgress, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
		Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		ModuleManager.HANDS.apply(matrices, arm, item);
	}

	/** Custom swing styles replace vanilla's swing only for held items; the bare hand keeps the vanilla punch. */
	@ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
	private float starfall$swing(float swingProgress, @Local(argsOnly = true) ItemStack item) {
		return ModuleManager.HANDS.takeSwing(swingProgress, item);
	}

	@ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
	private float starfall$noEquip(float equipProgress) {
		return ModuleManager.HANDS.skipEquipAnimation() ? 0f : equipProgress;
	}

	/**
	 * After every hit vanilla lowers the held item while the attack cooldown refills. With a custom swing style that
	 * dip fights our own animation (the item jerks down mid-swing), so the cooldown is treated as full; switching items
	 * still plays the normal lower-and-raise animation.
	 */
	@Redirect(method = "updateHeldItems",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getHandEquippingProgress(F)F"),
		require = 0)
	private float starfall$noCooldownDip(ClientPlayerEntity player, float tickProgress) {
		return ModuleManager.HANDS.customSwing() ? 1f : player.getHandEquippingProgress(tickProgress);
	}
}
