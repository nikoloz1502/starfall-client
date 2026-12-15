package dev.starfall.v116.mixin;

import dev.starfall.core.Hooks;
import dev.starfall.core.module.ModuleManager;
import dev.starfall.v116.G116;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {
	@Unique
	private final G116 starfall$g = new G116();

	@Inject(method = "render", at = @At("TAIL"))
	private void starfall$hud(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
		Hooks.renderHud(starfall$g.with(matrices));
	}

	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void starfall$crosshair(MatrixStack matrices, CallbackInfo ci) {
		if (Hooks.customCrosshair(starfall$g.with(matrices))) ci.cancel();
	}

	@Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
	private void starfall$effects(MatrixStack matrices, CallbackInfo ci) {
		if (ModuleManager.POTIONS.hideVanillaIcons()) ci.cancel();
	}
}
