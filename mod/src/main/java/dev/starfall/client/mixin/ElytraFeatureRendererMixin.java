package dev.starfall.client.mixin;

import dev.starfall.client.skins.WeaponSkins;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skinned wings: a cape or an elytra texture from the player's profile would otherwise be drawn instead. */
@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraFeatureRendererMixin {
	@Inject(method = "getTexture", at = @At("HEAD"), cancellable = true)
	private static void starfall$wings(BipedEntityRenderState state, CallbackInfoReturnable<Identifier> cir) {
		if (WeaponSkins.isSkinned(state.equippedChestStack)) cir.setReturnValue(null);
	}
}
