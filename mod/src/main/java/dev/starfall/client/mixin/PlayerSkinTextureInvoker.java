package dev.starfall.client.mixin;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.PlayerSkinTextureDownloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({PlayerSkinTextureDownloader.class})
public interface PlayerSkinTextureInvoker {
   @Invoker("method_65863")
   static NativeImage starfall$remap(NativeImage image, String origin) {
      throw new AssertionError();
   }
}
