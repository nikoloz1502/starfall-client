package dev.starfall.client.mixin;

import dev.starfall.client.render.GlintTextures;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureManager.class)
public class TextureManagerMixin {
	@Inject(method = "getTexture", at = @At("HEAD"), cancellable = true)
	private void starfall$customGlint(Identifier id, CallbackInfoReturnable<AbstractTexture> cir) {
		AbstractTexture custom = GlintTextures.get(id);
		if (custom != null) {
			cir.setReturnValue(custom);
		}
	}
}
