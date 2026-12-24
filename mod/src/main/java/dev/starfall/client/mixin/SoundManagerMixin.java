package dev.starfall.client.mixin;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla Minecraft UI button click sounds with Starfall Client's clean studio UI sounds
 * so vanilla clicks never overlap or replace the client's audio feedback.
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
	private static boolean isVanillaUiClick(SoundInstance sound) {
		if (sound == null || !ModuleManager.INTERFACE.sounds.on()) return false;
		Identifier id = sound.getId();
		return id != null && id.equals(SoundEvents.UI_BUTTON_CLICK.value().id());
	}

	@Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$replaceVanillaClick(SoundInstance sound, CallbackInfoReturnable<SoundSystem.PlayResult> cir) {
		if (isVanillaUiClick(sound)) {
			UiSounds.click(true);
			cir.setReturnValue(SoundSystem.PlayResult.STARTED_SILENTLY);
		}
	}

	@Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;I)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void starfall$replaceVanillaClickDelayed(SoundInstance sound, int delay, CallbackInfo ci) {
		if (isVanillaUiClick(sound)) {
			UiSounds.click(true);
			ci.cancel();
		}
	}
}
