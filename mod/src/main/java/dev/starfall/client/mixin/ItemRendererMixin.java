package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Applies the player's custom skin tint color to all Starfall 3D & 2D weapon/tool/shield/totem skins! */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
	@Inject(method = "renderBakedItemQuads", at = @At("HEAD"), cancellable = true, require = 0)
	private static void starfall$tintSkinQuads(MatrixStack matrices, VertexConsumer vertices, List<BakedQuad> quads, int[] tints, int light, int overlay, CallbackInfo ci) {
		if (!ModuleManager.SKINS.isEnabled() || !ModuleManager.SKINS.tintEnabled.on() || quads == null || quads.isEmpty()) return;
		boolean hasStarfall = false;
		for (BakedQuad q : quads) {
			if (q != null && q.sprite() != null && "starfall".equals(q.sprite().getContents().getId().getNamespace())) {
				hasStarfall = true;
				break;
			}
		}
		if (!hasStarfall) return;
		float[] mul = ModuleManager.SKINS.tintRgbMul();
		MatrixStack.Entry entry = matrices.peek();
		for (BakedQuad quad : quads) {
			float r = 1f, g = 1f, b = 1f;
			if (quad.hasTint() && tints != null && quad.tintIndex() >= 0 && quad.tintIndex() < tints.length) {
				int c = tints[quad.tintIndex()];
				r = (c >> 16 & 255) / 255f;
				g = (c >> 8 & 255) / 255f;
				b = (c & 255) / 255f;
			}
			if (quad.sprite() != null && "starfall".equals(quad.sprite().getContents().getId().getNamespace())) {
				r *= mul[0];
				g *= mul[1];
				b *= mul[2];
			}
			vertices.quad(entry, quad, r, g, b, 1.0f, light, overlay);
		}
		ci.cancel();
	}
}
