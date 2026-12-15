package dev.starfall.v189.mixin;

import dev.starfall.core.Hooks;
import dev.starfall.v189.G189;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Unique
	private final G189 starfall$g = new G189();

	@Shadow
	protected abstract boolean showCrosshair();

	@Inject(method = "render", at = @At("TAIL"))
	private void starfall$hud(float tickDelta, CallbackInfo ci) {
		Hooks.renderHud(starfall$g.frame());
	}

	/** The custom crosshair replaces the vanilla one (drawn right where vanilla would draw it). */
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;showCrosshair()Z"))
	private boolean starfall$crosshair(InGameHud hud) {
		if (!showCrosshair()) return false;
		return !Hooks.customCrosshair(starfall$g.frame());
	}
}
