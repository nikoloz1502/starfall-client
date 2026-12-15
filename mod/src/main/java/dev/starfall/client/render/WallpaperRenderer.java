package dev.starfall.client.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.ShapeIndexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;
import dev.starfall.client.util.Theme;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class WallpaperRenderer {
   private static final long START = System.nanoTime();
   private static final RenderPipeline PIPELINE = pipeline(false);
   private static final RenderPipeline LEGACY_PIPELINE = pipeline(true);
   private static boolean failed;
   private static boolean legacyFailed;

   private static RenderPipeline pipeline(boolean legacy) {
      String name = legacy ? "legacy_wallpaper" : "wallpaper";
      return RenderPipeline.builder(new Snippet[0])
         .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
         .withLocation(Identifier.of("starfall", "pipeline/" + name))
         .withVertexShader(Identifier.of("starfall", "core/wallpaper"))
         .withFragmentShader(Identifier.of("starfall", "core/" + name))
         .withoutBlend()
         .withDepthWrite(false)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withCull(false)
         .withVertexFormat(VertexFormats.POSITION, DrawMode.QUADS)
         .build();
   }

   private WallpaperRenderer() {
   }

   public static boolean render() {
      InterfaceModule ui = ModuleManager.INTERFACE;
      boolean legacy = ui.legacyWallpaperLook();
      if (ui.selectedWallpaper() != 6 && (legacy ? !legacyFailed : !failed)) {
         MinecraftClient mc = MinecraftClient.getInstance();

         try {
            float time = ui.animations.on() ? 4.0F + (float)(System.nanoTime() - START) / 1.0E9F * ui.wallpaperSpeed.getFloat() : 4.0F;
            float aspect = (float)mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight());
            int a = Theme.accent;
            int index = ui.selectedWallpaper();
            float flags = (ui.wallpaperAccent.on() ? 1.0F : 0.0F) + (ui.smoothShapes.on() ? 0.0F : 4.0F);
            GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms()
               .write(
                  new Matrix4f(),
                  new Vector4f(time, index, aspect, flags),
                  new Vector3f((a >> 16 & 0xFF) / 255.0F, (a >> 8 & 0xFF) / 255.0F, (a & 0xFF) / 255.0F),
                  new Matrix4f()
               );
            ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(DrawMode.QUADS);
            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Starfall wallpaper", mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty());

            try {
               pass.setPipeline(legacy ? LEGACY_PIPELINE : PIPELINE);
               pass.setUniform("DynamicTransforms", uniforms);
               pass.setVertexBuffer(0, FullscreenQuad.buffer());
               pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
               pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
            } catch (Throwable var14) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var13) {
                     var14.addSuppressed(var13);
                  }
               }

               throw var14;
            }

            if (pass != null) {
               pass.close();
            }

            return true;
         } catch (Throwable var15) {
            if (legacy) {
               legacyFailed = true;
            } else {
               failed = true;
            }

            StarfallClient.LOG.error("Wallpaper shader disabled after an error", var15);
            return false;
         }
      } else {
         return false;
      }
   }
}
