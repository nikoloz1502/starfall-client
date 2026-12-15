package dev.starfall.client.mixin;

import dev.starfall.client.skins.SkinEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hit effects of weapon skins (particles only, the attack itself is untouched). */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Inject(method = "attackEntity", at = @At("HEAD"))
	private void starfall$hitEffect(PlayerEntity player, Entity target, CallbackInfo ci) {
		if (player != MinecraftClient.getInstance().player) return;
		try {
			SkinEffects.onAttack(target);
		} catch (RuntimeException ignored) {
		}
	}
}
