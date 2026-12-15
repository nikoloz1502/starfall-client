package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.module.ModuleManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
	/** Every vanilla button face is drawn in the Starfall style instead of the stone texture. */
	@WrapOperation(method = "drawButton", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V"))
	private void starfall$themedButton(DrawContext ctx, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
		if (!ModuleManager.INTERFACE.themeWidgets.on()) {
			original.call(ctx, pipeline, sprite, x, y, w, h, color);
			return;
		}
		String path = sprite.getPath();
		boolean disabled = path.contains("disabled");
		boolean hovered = path.contains("highlighted");
		Panels.button(ctx, x, y, w, h, hovered, !disabled, (color >>> 24) / 255f);
	}
}
