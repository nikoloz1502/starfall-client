package dev.starfall.client.mixin;

import dev.starfall.client.LauncherProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({AbstractClientPlayerEntity.class})
public abstract class LocalPlayerSkinMixin {
   @Inject(
      method = {"method_52814"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void starfall$localSkin(CallbackInfoReturnable<SkinTextures> result) {
      if ((Object)this == MinecraftClient.getInstance().player && LauncherProfile.skin() != null) {
         result.setReturnValue(LauncherProfile.skin());
      }
   }
}
