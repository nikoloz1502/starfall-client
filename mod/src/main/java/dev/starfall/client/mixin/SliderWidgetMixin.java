package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.starfall.client.gui.Panels;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin {
	@WrapOperation(method = "renderWidget", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V"))
	private void starfall$themedSlider(DrawContext ctx, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
		if (!ModuleManager.INTERFACE.themeWidgets.on()) {
			original.call(ctx, pipeline, sprite, x, y, w, h, color);
			return;
		}
		float a = (color >>> 24) / 255f;
		String path = sprite.getPath();
		if (path.contains("handle")) {
			boolean hot = path.contains("highlighted");
			Render.round(ctx, x + 1, y + 2, w - 2, h - 4, Render.mulAlpha(hot ? Theme.accent : 0xFFE8ECF4, a), 2);
		} else {
			Panels.button(ctx, x, y, w, h, path.contains("highlighted"), true, a);
		}
	}
}
