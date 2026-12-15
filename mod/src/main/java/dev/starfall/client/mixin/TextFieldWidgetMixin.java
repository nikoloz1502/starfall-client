package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TextFieldWidget.class)
public abstract class TextFieldWidgetMixin {
	@WrapOperation(method = "renderWidget", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
	private void starfall$themedField(DrawContext ctx, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
		if (!ModuleManager.INTERFACE.themeWidgets.on()) {
			original.call(ctx, pipeline, sprite, x, y, w, h);
			return;
		}
		boolean focused = sprite.getPath().contains("highlighted");
		Render.round(ctx, x, y, w, h, Theme.glass ? 0x40000000 : Render.lerpColor(Theme.CARD, 0xFF000000, 0.3f), 2);
		Render.roundOutline(ctx, x, y, w, h, focused ? Theme.accent : Theme.LINE, 2);
	}
}
