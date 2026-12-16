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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
	@Unique
	private float starfall$hoverAnim;
	@Unique
	private long starfall$lastNs;

	/** Every vanilla button face is drawn in the Starfall style with silky-smooth hover & Liquid Glass interpolation. */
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
		long now = System.nanoTime();
		float dt = this.starfall$lastNs == 0L ? 0.016F : Math.min(0.1F, (now - this.starfall$lastNs) / 1.0e9F);
		this.starfall$lastNs = now;
		float target = (!disabled && hovered) ? 1.0F : 0.0F;
		if (!ModuleManager.INTERFACE.animations.on()) {
			this.starfall$hoverAnim = target;
		} else {
			float rate = 15.0F * ModuleManager.INTERFACE.animSpeed.getFloat();
			this.starfall$hoverAnim += (target - this.starfall$hoverAnim) * (1.0F - (float) Math.exp(-dt * rate));
		}
		Panels.buttonSmooth(ctx, x, y, w, h, this.starfall$hoverAnim, !disabled, (color >>> 24) / 255f);
	}
}
