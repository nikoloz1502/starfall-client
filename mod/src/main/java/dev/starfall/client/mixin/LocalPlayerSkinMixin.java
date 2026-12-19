package dev.starfall.client.mixin;

import dev.starfall.client.LauncherProfile;
import dev.starfall.client.module.ModuleManager;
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
      method = {"getSkin"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void starfall$localSkin(CallbackInfoReturnable<SkinTextures> result) {
      AbstractClientPlayerEntity self = (AbstractClientPlayerEntity)(Object)this;
      if (self == MinecraftClient.getInstance().player) {
         if (LauncherProfile.skin() != null) {
            result.setReturnValue(LauncherProfile.skin());
         }
         return;
      }
      if (ModuleManager.SKINS != null && ModuleManager.SKINS.showOthers.on()) {
         SkinTextures remote = LauncherProfile.remoteSkin(self.getUuid());
         if (remote != null) {
            result.setReturnValue(remote);
         }
      }
   }
}
