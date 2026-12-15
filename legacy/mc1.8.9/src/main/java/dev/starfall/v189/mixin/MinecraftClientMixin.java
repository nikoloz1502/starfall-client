package dev.starfall.v189.mixin;

import dev.starfall.core.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void starfall$tick(CallbackInfo ci) {
		Hooks.tick();
	}

	/** While zooming, the mouse wheel changes the zoom instead of the hotbar slot. */
	@Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;scrollInHotbar(I)V"), require = 0)
	private void starfall$scroll(PlayerInventory inventory, int direction) {
		if (!Hooks.scroll(direction)) inventory.scrollInHotbar(direction);
	}
}
