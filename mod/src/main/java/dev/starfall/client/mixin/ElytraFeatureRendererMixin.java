package dev.starfall.client.mixin;

import dev.starfall.client.skins.WeaponSkins;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.starfall.client.skins.WingFlap;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;

/** Skinned wings: a cape or an elytra texture from the player's profile would otherwise be drawn instead. */
@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraFeatureRendererMixin {
	@Inject(method = "getTexture", at = @At("HEAD"), cancellable = true)
	private static void starfall$wings(BipedEntityRenderState state, CallbackInfoReturnable<Identifier> cir) {
		if (WeaponSkins.isSkinned(state.equippedChestStack)) cir.setReturnValue(null);
	}

	/** Your own skinned wings are drawn by SkinWings instead (jointed and flapping), so the elytra itself is skipped. */
	@Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
		at = @At("HEAD"), cancellable = true)
	private void starfall$ownWings(MatrixStack m, OrderedRenderCommandQueue queue, int light, BipedEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
		if (state instanceof WingFlap w && w.starfall$flap()) ci.cancel();
	}
}
