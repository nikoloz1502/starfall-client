package dev.starfall.v189.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.starfall.core.gfx.Xf;
import dev.starfall.core.module.ModuleManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Shadow
	private ItemStack mainHand;
	@Shadow
	private float equipProgress;
	@Shadow
	private float lastEquipProgress;

	@Unique
	private static final Xf GL = new Xf() {
		public void translate(float x, float y, float z) {
			GlStateManager.translate(x, y, z);
		}

		public void rotate(float deg, float x, float y, float z) {
			GlStateManager.rotate(deg, x, y, z);
		}

		public void scale(float x, float y, float z) {
			GlStateManager.scale(x, y, z);
		}
	};

	@Inject(method = "renderArmHoldingItem", at = @At("HEAD"))
	private void starfall$noEquip(float tickDelta, CallbackInfo ci) {
		if (ModuleManager.HANDS.skipEquipAnimation()) equipProgress = lastEquipProgress = 1f;
	}

	/** Custom swing styles replace vanilla's swing only for held items; the bare hand keeps the vanilla punch. */
	@Redirect(method = "renderArmHoldingItem",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;getHandSwingProgress(F)F"))
	private float starfall$swing(AbstractClientPlayerEntity player, float tickDelta) {
		return ModuleManager.HANDS.takeSwing(player.getHandSwingProgress(tickDelta), mainHand != null);
	}

	@Inject(method = "renderArmHoldingItem",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;pushMatrix()V", shift = At.Shift.AFTER, ordinal = 0))
	private void starfall$moveHand(float tickDelta, CallbackInfo ci) {
		ModuleManager.HANDS.apply(GL, true, mainHand != null);
	}
}
