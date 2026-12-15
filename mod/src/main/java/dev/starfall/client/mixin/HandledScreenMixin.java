package dev.starfall.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.starfall.client.gui.InventoryTheme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({HandledScreen.class, InventoryScreen.class})
public abstract class HandledScreenMixin {
	@WrapOperation(method = "renderBackground", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V"))
	private void starfall$themedBackground(HandledScreen<?> screen, DrawContext ctx, float delta, int mouseX, int mouseY, Operation<Void> original) {
		if (!InventoryTheme.draw(screen, ctx, mouseX, mouseY)) original.call(screen, ctx, delta, mouseX, mouseY);
	}

	/** Titles are dark grey on the vanilla texture; on a themed panel they use the theme's text colour. */
	@WrapOperation(method = "drawForeground", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)V"))
	private void starfall$themedTitle(DrawContext ctx, TextRenderer tr, Text text, int x, int y, int color, boolean shadow, Operation<Void> original) {
		boolean themed = InventoryTheme.isThemed((HandledScreen<?>) (Object) this);
		original.call(ctx, tr, text, x, y, themed ? InventoryTheme.titleColor() : color, themed || shadow);
	}
}
